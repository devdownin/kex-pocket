package com.kex.pocket.data

import com.kex.pocket.core.database.CachedSnapshotEntity
import com.kex.pocket.core.database.SnapshotCacheDao
import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.QuickPrompt
import com.kex.pocket.core.network.CreateInvestigationPayload
import com.kex.pocket.core.network.KexMobileApi
import com.kex.pocket.core.network.RuntimeNetworkContext
import com.kex.pocket.core.network.a2a.A2aClient
import com.kex.pocket.core.network.a2a.A2aEpistemicMapper
import com.kex.pocket.core.network.a2a.A2aMessage
import com.kex.pocket.core.network.a2a.A2aStreamEvent
import com.kex.pocket.core.network.a2a.A2aTaskArtifactUpdateEvent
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
    private var activeEntityId: String = "Kex-Core"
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
        }
        activeEntityId = entityId
        ensureAgentCardDiscovered()
        _activeContext.update { it.copy(entityId = entityId) }
    }

    suspend fun cancelActiveTask() {
        val taskId = activeTaskId ?: return
        activeTaskId = null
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
            contextId = activeEntityId,
            taskId = activeTaskId,
            idempotencyKey = idemKey
        ).collect { event ->
            when (event) {
                is A2aStreamEvent.StatusUpdate -> {
                    receivedAnyEvent = true
                    activeTaskId = event.event.taskId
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
                    activeTaskId = event.event.taskId
                    mergeArtifactUpdate(event.event)
                }

                is A2aStreamEvent.TaskSnapshot -> {
                    receivedAnyEvent = true
                    activeTaskId = event.task.id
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

                is A2aStreamEvent.Error -> {
                    streamFailed = true
                }
            }
        }

        if (streamFailed) {
            handleStreamFailure(prompt, idemKey, receivedAnyEvent)
        }
    }

    private fun mergeArtifactUpdate(update: A2aTaskArtifactUpdateEvent) {
        val incoming = A2aEpistemicMapper.mapA2aMessageToAgentMessage(
            message = A2aMessage(
                role = "agent",
                parts = update.artifact.parts,
                messageId = update.artifact.artifactId
            ),
            senderFallback = update.artifact.name ?: _activeContext.value.title
        )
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

        val unary = a2aClient.sendMessage(
            prompt = prompt,
            contextId = activeEntityId,
            taskId = activeTaskId,
            idempotencyKey = idemKey
        ).getOrNull()

        if (unary != null) {
            activeTaskId = unary.id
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
                    text = "Passerelle A2A injoignable. Vérifiez la connectivité ou la configuration kexA2aBaseUrl.",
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
    }
}

/**
 * Hybrid InvestigationRepository combining REST /mobile/v1/tasks (single-flight + Room cache)
 * with live A2A tasks/get & message/send. Never fabricates mock data in prod.
 */
@Singleton
class ProdInvestigationRepository @Inject constructor(
    private val api: KexMobileApi,
    private val a2aClient: A2aClient,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore,
    private val runtimeContext: RuntimeNetworkContext,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator
) : InvestigationRepository {

    override fun observeInvestigations(environment: KexEnvironment): Flow<List<Investigation>> = flow {
        val cacheKey = "investigations_${environment.code}"
        val remote = runCatching {
            singleFlight.fetch(cacheKey) { api.getInvestigations() }
        }.getOrNull()

        if (remote != null) {
            cacheDao.upsert(
                CachedSnapshotEntity(
                    cacheKey = cacheKey,
                    environmentCode = environment.code,
                    payloadJson = singleFlight.encodeOffMain(remote),
                    serverTimestampEpochMs = remote.maxOfOrNull { it.serverTimestampEpochMs }
                        ?: System.currentTimeMillis(),
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            )
            emit(remote)
        } else {
            val cached = cacheDao.get(cacheKey)?.let {
                singleFlight.decodeOffMain<List<Investigation>>(it.payloadJson)
            }
            emit(cached.orEmpty())
        }
    }

    override fun observeInvestigation(investigationId: String): Flow<Investigation?> = flow {
        val a2aTask = a2aClient.getTask(investigationId).getOrNull()
        if (a2aTask != null) {
            emit(
                A2aEpistemicMapper.mapA2aTaskToInvestigation(
                    task = a2aTask,
                    environment = runtimeContext.environment,
                    nowEpochMs = System.currentTimeMillis()
                )
            )
            return@flow
        }
        val remote = runCatching {
            singleFlight.fetch("investigation_$investigationId") {
                api.getInvestigationDetail(investigationId)
            }
        }.getOrNull()
        emit(remote)
    }

    override suspend fun retryInvestigation(investigationId: String) {
        a2aClient.sendMessage(
            prompt = "Relancer l'investigation $investigationId",
            taskId = investigationId,
            idempotencyKey = idempotencyKeyGenerator.generate("retry")
        )
    }

    override suspend fun requestNewInvestigation(objective: String, incidentId: String?) {
        val key = idempotencyKeyGenerator.generate("inv")
        val metadata = buildMap {
            put("objective", objective)
            incidentId?.let { put("incident_id", it) }
        }
        val a2aResult = a2aClient.sendMessage(
            prompt = objective,
            metadata = metadata,
            idempotencyKey = key
        )
        if (a2aResult.isSuccess) return

        runCatching {
            api.requestInvestigation(
                idempotencyKey = key,
                payload = CreateInvestigationPayload(objective = objective, incidentId = incidentId)
            )
        }
    }
}
