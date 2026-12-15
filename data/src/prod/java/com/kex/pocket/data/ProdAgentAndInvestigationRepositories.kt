package com.kex.pocket.data

import com.kex.pocket.core.database.SnapshotCacheDao
import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.QuickPrompt
import com.kex.pocket.core.network.KexAgentApi
import com.kex.pocket.core.network.KexAgentMapper
import com.kex.pocket.core.network.OpenInvestigationRequestDto
import com.kex.pocket.core.network.RuntimeNetworkContext
import com.kex.pocket.core.network.a2a.A2aClient
import com.kex.pocket.core.network.a2a.A2aEpistemicMapper
import com.kex.pocket.core.network.a2a.A2aMessage
import com.kex.pocket.core.network.a2a.A2aRole
import com.kex.pocket.core.network.a2a.A2aStreamEvent
import com.kex.pocket.core.network.a2a.A2aTaskArtifactUpdateEvent
import com.kex.pocket.core.network.a2a.A2aTaskState
import com.kex.pocket.core.security.IdempotencyKeyGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production AgentRepository backed directly by the A2A Protocol (Agent Card + JSON-RPC SSE).
 * Supports incremental ArtifactUpdate appending, tasks/get reconciliation on stream drop,
 * task cancellation, and bounded in-memory history.
 */
@Singleton
class ProdAgentRepository @Inject constructor(
    private val a2aClient: A2aClient,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator
) : AgentRepository {

    private var activeTaskId: String? = null
    private var activeTaskState: A2aTaskState? = null
    // Le contextId est la conversation côté serveur : on reprend celui qu'il a attribué, jamais
    // l'identifiant de l'entité affichée (un incident n'est pas une conversation).
    private var activeContextId: String? = null
    private var activeEntityId: String = DEFAULT_ENTITY_ID
    private var agentCardLoaded: Boolean = false

    private val _activeContext = MutableStateFlow(
        AgentContextBanner(
            entityId = activeEntityId,
            title = "Kex-Core (A2A)",
            agentState = AgentState.ACTIVE,
            activeSkill = "SRE Diagnostics",
            mcpTools = listOf("a2a-jsonrpc", "mcp")
        )
    )
    override val activeContext: Flow<AgentContextBanner> = _activeContext.asStateFlow()

    private val _messages = MutableStateFlow<List<AgentMessage>>(emptyList())
    override val messages: Flow<List<AgentMessage>> = _messages.asStateFlow()

    private val _quickPrompts = MutableStateFlow(
        listOf(
            QuickPrompt("qp-health", "Diagnostic santé", "Effectue un diagnostic de santé global."),
            QuickPrompt("qp-lag", "Analyser lag Kafka", "Analyse le lag consumer Kafka en cours."),
            QuickPrompt("qp-actions", "Actions recommandées", "Liste les actions recommandées en attente.")
        )
    )
    override val quickPrompts: Flow<List<QuickPrompt>> = _quickPrompts.asStateFlow()

    override suspend fun focusOnEntity(entityId: String) {
        if (entityId != activeEntityId) {
            cancelActiveTask()
            activeContextId = null
        }
        activeEntityId = entityId
        ensureAgentCardDiscovered()
        _activeContext.update { it.copy(entityId = entityId) }
    }

    suspend fun cancelActiveTask() {
        val taskId = activeTaskId ?: return
        val state = activeTaskState
        activeTaskId = null
        activeTaskState = null
        // Une tâche terminée ne s'annule plus : le serveur répondrait -32002.
        if (state?.terminal == true) return
        a2aClient.cancelTask(taskId)
        _activeContext.update { it.copy(agentState = AgentState.PAUSED) }
    }

    override suspend fun sendPrompt(prompt: String) {
        ensureAgentCardDiscovered()
        appendMessage(
            AgentMessage(
                id = "usr-${UUID.randomUUID()}",
                isFromUser = true,
                senderLabel = "@vous",
                timestampLabel = "À l'instant",
                text = prompt
            )
        )
        _activeContext.update { it.copy(agentState = AgentState.INVESTIGATING) }

        val idemKey = idempotencyKeyGenerator.generate("a2a")
        var receivedAnyEvent = false
        var streamFailed = false

        a2aClient.streamMessage(
            prompt = prompt,
            contextId = activeContextId,
            taskId = continuableTaskId(),
            metadata = entityMetadata(),
            idempotencyKey = idemKey
        ).collect { event ->
            when (event) {
                is A2aStreamEvent.StatusUpdate -> {
                    receivedAnyEvent = true
                    trackTask(event.event.taskId, event.event.contextId, event.event.status.state)
                    val state = A2aEpistemicMapper.mapTaskStateToAgentState(event.event.status.state)
                    _activeContext.update { it.copy(agentState = state) }
                    event.event.status.message?.let { msg ->
                        appendMessage(
                            A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                                message = msg,
                                taskState = event.event.status.state,
                                senderFallback = _activeContext.value.title
                            )
                        )
                    }
                }

                is A2aStreamEvent.ArtifactUpdate -> {
                    receivedAnyEvent = true
                    trackTask(event.event.taskId, event.event.contextId, activeTaskState)
                    mergeArtifactUpdate(event.event)
                }

                is A2aStreamEvent.TaskSnapshot -> {
                    receivedAnyEvent = true
                    trackTask(event.task.id, event.task.contextId, event.task.status.state)
                    val state = A2aEpistemicMapper.mapTaskStateToAgentState(event.task.status.state)
                    _activeContext.update { it.copy(agentState = state) }
                    event.task.status.message?.let { msg ->
                        appendMessage(
                            A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                                message = msg,
                                taskState = event.task.status.state,
                                senderFallback = _activeContext.value.title
                            )
                        )
                    }
                }

                is A2aStreamEvent.MessageReply -> {
                    receivedAnyEvent = true
                    event.message.contextId?.let { activeContextId = it }
                    _activeContext.update { it.copy(agentState = AgentState.ACTIVE) }
                    appendMessage(
                        A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                            message = event.message,
                            taskState = A2aTaskState.COMPLETED,
                            senderFallback = _activeContext.value.title
                        )
                    )
                }

                is A2aStreamEvent.Error -> {
                    streamFailed = true
                }
            }
        }

        if (streamFailed) {
            handleStreamFailure(prompt, idemKey, receivedAnyEvent)
        }
    }

    /** On ne poursuit une tâche que si elle attend l'utilisateur ; une tâche terminée est close en v1.0. */
    private fun continuableTaskId(): String? = activeTaskId?.takeIf {
        activeTaskState == A2aTaskState.INPUT_REQUIRED || activeTaskState == A2aTaskState.AUTH_REQUIRED
    }

    private fun entityMetadata(): Map<String, String> =
        if (activeEntityId == DEFAULT_ENTITY_ID) emptyMap() else mapOf("entity_id" to activeEntityId)

    private fun trackTask(taskId: String, contextId: String?, state: A2aTaskState?) {
        activeTaskId = taskId
        activeTaskState = state
        if (!contextId.isNullOrBlank()) activeContextId = contextId
    }

    private fun mergeArtifactUpdate(update: A2aTaskArtifactUpdateEvent) {
        val incoming = A2aEpistemicMapper.mapA2aMessageToAgentMessage(
            message = A2aMessage(
                role = A2aRole.AGENT,
                parts = update.artifact.parts,
                messageId = update.artifact.artifactId
            ),
            senderFallback = update.artifact.name ?: _activeContext.value.title
        )
        // Une vue A2UI (DataPart en liste) n'a ni texte ni bloc lisible ici : pas de bulle vide.
        if (incoming.text == null && incoming.epistemicBlocks.isEmpty() && incoming.recommendationCta == null) return
        _messages.update { current ->
            val existingIdx = current.indexOfLast { it.id == update.artifact.artifactId }
            if (update.append && existingIdx >= 0) {
                val prev = current[existingIdx]
                val mergedText = listOfNotNull(prev.text, incoming.text).joinToString("")
                val merged = prev.copy(
                    text = mergedText.ifBlank { null },
                    epistemicBlocks = prev.epistemicBlocks + incoming.epistemicBlocks,
                    recommendationCta = incoming.recommendationCta ?: prev.recommendationCta
                )
                current.toMutableList().apply { set(existingIdx, merged) }
            } else {
                (current + incoming).takeLast(MAX_RETAINED_MESSAGES)
            }
        }
    }

    private suspend fun handleStreamFailure(prompt: String, idemKey: String, receivedAnyEvent: Boolean) {
        val taskId = activeTaskId
        if (receivedAnyEvent && taskId != null) {
            val reconciled = a2aClient.getTask(taskId).getOrNull()
            if (reconciled != null) {
                val state = A2aEpistemicMapper.mapTaskStateToAgentState(reconciled.status.state)
                _activeContext.update { it.copy(agentState = state) }
                reconciled.status.message?.let { msg ->
                    appendMessage(
                        A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                            message = msg,
                            taskState = reconciled.status.state,
                            senderFallback = _activeContext.value.title
                        )
                    )
                }
                return
            }
        }

        val unaryResult = a2aClient.sendMessage(
            prompt = prompt,
            contextId = activeContextId,
            taskId = continuableTaskId(),
            metadata = entityMetadata(),
            idempotencyKey = idemKey
        )
        val unary = unaryResult.getOrNull()

        if (unary != null) {
            trackTask(unary.id, unary.contextId, unary.status.state)
            val state = A2aEpistemicMapper.mapTaskStateToAgentState(unary.status.state)
            _activeContext.update { it.copy(agentState = state) }
            unary.status.message?.let { msg ->
                appendMessage(
                    A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                        message = msg,
                        taskState = unary.status.state,
                        senderFallback = _activeContext.value.title
                    )
                )
            }
        } else {
            _activeContext.update { it.copy(agentState = AgentState.ERROR) }
            appendMessage(
                AgentMessage(
                    id = "err-${UUID.randomUUID()}",
                    isFromUser = false,
                    senderLabel = "Kex A2A",
                    timestampLabel = "À l'instant",
                    text = "Agent A2A injoignable (" +
                        (unaryResult.exceptionOrNull()?.message ?: "erreur inconnue") +
                        "). Vérifiez kexA2aBaseUrl, la clé d'API et kex.a2a.server.enabled côté serveur.",
                    liveStatusLabel = "A2A · Hors ligne"
                )
            )
        }
    }

    private fun appendMessage(message: AgentMessage) {
        _messages.update { (it + message).takeLast(MAX_RETAINED_MESSAGES) }
    }

    private suspend fun ensureAgentCardDiscovered() {
        if (agentCardLoaded) return
        val card = a2aClient.fetchAgentCard().getOrNull() ?: return
        agentCardLoaded = true
        _activeContext.value = A2aEpistemicMapper.mapAgentCardToContextBanner(
            card = card,
            entityId = activeEntityId,
            state = _activeContext.value.agentState
        )
        val discoveredPrompts = A2aEpistemicMapper.mapAgentCardToQuickPrompts(card)
        if (discoveredPrompts.isNotEmpty()) {
            _quickPrompts.value = discoveredPrompts
        }
    }

    companion object {
        private const val MAX_RETAINED_MESSAGES = 200
        private const val DEFAULT_ENTITY_ID = "Kex-Core"
    }
}

/**
 * Enquêtes du moteur `investigation/` de Kex-anHarness (`/api/agent/investigations`), pas des
 * tâches de conversation A2A : une enquête a un cycle de vie (reçue, triée, hypothèses, diagnostic,
 * confirmation) qu'une tâche de chat n'a pas. Le moteur est optionnel côté serveur
 * (`kex.agent.investigation.enabled`) : désactivé, la liste reste vide.
 */
@Singleton
class ProdInvestigationRepository @Inject constructor(
    private val api: KexAgentApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore,
    private val runtimeContext: RuntimeNetworkContext
) : InvestigationRepository {

    override fun observeInvestigations(environment: KexEnvironment): Flow<List<Investigation>> = flow {
        val investigations = singleFlight.fetchCached<List<Investigation>>(
            cacheDao = cacheDao,
            cacheKey = "investigations_${environment.code}",
            environmentCode = environment.code,
            serverTimestamp = { list -> list.maxOfOrNull { it.serverTimestampEpochMs } ?: System.currentTimeMillis() }
        ) {
            val now = System.currentTimeMillis()
            api.getInvestigations().map { KexAgentMapper.toInvestigation(it, environment, now) }
        }
        emit(investigations.orEmpty())
    }

    override fun observeInvestigation(investigationId: String): Flow<Investigation?> = flow {
        val remote = runCatching {
            singleFlight.fetch("investigation_$investigationId") { api.getInvestigation(investigationId) }
        }.getOrNull()
        emit(remote?.let { KexAgentMapper.toInvestigation(it, runtimeContext.environment, System.currentTimeMillis()) })
    }

    /** Le serveur ne relance qu'une enquête reçue ou triée ; au-delà, il refuse et l'état reste affiché. */
    override suspend fun retryInvestigation(investigationId: String) {
        runCatching { api.runInvestigation(investigationId) }
    }

    override suspend fun requestNewInvestigation(objective: String, incidentId: String?) {
        runCatching {
            val ingestion = api.openInvestigation(
                OpenInvestigationRequestDto(
                    source = SOURCE,
                    alertName = objective,
                    scope = incidentId?.let { mapOf("incident_id" to it) }.orEmpty(),
                    alert = buildMap {
                        put("objective", objective)
                        incidentId?.let { put("incident_id", it) }
                    }
                )
            )
            // Une enquête déjà ouverte pour la même alerte est rattachée, pas relancée.
            if (!ingestion.duplicate && ingestion.correlated == null) {
                api.runInvestigation(ingestion.investigation.id)
            }
        }
    }

    companion object {
        private const val SOURCE = "kex-pocket"
    }
}
