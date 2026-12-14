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
import com.kex.pocket.core.network.a2a.A2aClient
import com.kex.pocket.core.network.a2a.A2aEpistemicMapper
import com.kex.pocket.core.network.a2a.A2aStreamEvent
import com.kex.pocket.core.security.IdempotencyKeyGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production AgentRepository backed directly by the A2A Protocol (Agent Card + JSON-RPC SSE).
 * Falls back gracefully to the local mock stream only if no A2A server is reachable.
 */
@Singleton
class ProdAgentRepository @Inject constructor(
    private val a2aClient: A2aClient,
    private val fallbackMock: MockKexBackendEngine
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
        activeEntityId = entityId
        ensureAgentCardDiscovered()
        _activeContext.update { it.copy(entityId = entityId) }
    }

    override suspend fun sendPrompt(prompt: String) {
        ensureAgentCardDiscovered()
        val userMsg = AgentMessage(
            id = "usr-${UUID.randomUUID()}",
            isFromUser = true,
            senderLabel = "@vous",
            timestampLabel = "À l'instant",
            text = prompt
        )
        _messages.update { it + userMsg }
        _activeContext.update { it.copy(agentState = AgentState.INVESTIGATING) }

        var receivedAnyEvent = false
        var streamFailed = false

        a2aClient.streamMessage(
            prompt = prompt,
            contextId = activeEntityId,
            taskId = activeTaskId
        ).collect { event ->
            when (event) {
                is A2aStreamEvent.StatusUpdate -> {
                    receivedAnyEvent = true
                    activeTaskId = event.event.taskId
                    val state = A2aEpistemicMapper.mapTaskStateToAgentState(event.event.status.state)
                    _activeContext.update { it.copy(agentState = state) }
                    event.event.status.message?.let { msg ->
                        val mapped = A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                            message = msg,
                            taskState = event.event.status.state,
                            senderFallback = _activeContext.value.title
                        )
                        _messages.update { it + mapped }
                    }
                }

                is A2aStreamEvent.ArtifactUpdate -> {
                    receivedAnyEvent = true
                    activeTaskId = event.event.taskId
                    val artifactMsg = A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                        message = com.kex.pocket.core.network.a2a.A2aMessage(
                            role = "agent",
                            parts = event.event.artifact.parts,
                            messageId = event.event.artifact.artifactId
                        ),
                        senderFallback = event.event.artifact.name ?: _activeContext.value.title
                    )
                    _messages.update { it + artifactMsg }
                }

                is A2aStreamEvent.TaskSnapshot -> {
                    receivedAnyEvent = true
                    activeTaskId = event.task.id
                    val state = A2aEpistemicMapper.mapTaskStateToAgentState(event.task.status.state)
                    _activeContext.update { it.copy(agentState = state) }
                    event.task.status.message?.let { msg ->
                        val mapped = A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                            message = msg,
                            taskState = event.task.status.state,
                            senderFallback = _activeContext.value.title
                        )
                        _messages.update { it + mapped }
                    }
                }

                is A2aStreamEvent.Error -> {
                    streamFailed = true
                }
            }
        }

        if (!receivedAnyEvent && streamFailed) {
            handleStreamFallback(prompt)
        }
    }

    private suspend fun handleStreamFallback(prompt: String) {
        val unary = a2aClient.sendMessage(
            prompt = prompt,
            contextId = activeEntityId,
            taskId = activeTaskId
        ).getOrNull()

        if (unary != null) {
            activeTaskId = unary.id
            val state = A2aEpistemicMapper.mapTaskStateToAgentState(unary.status.state)
            _activeContext.update { it.copy(agentState = state) }
            unary.status.message?.let { msg ->
                _messages.update {
                    it + A2aEpistemicMapper.mapA2aMessageToAgentMessage(
                        message = msg,
                        taskState = unary.status.state,
                        senderFallback = _activeContext.value.title
                    )
                }
            }
        } else {
            _activeContext.update { it.copy(agentState = AgentState.ERROR) }
            _messages.update {
                it + AgentMessage(
                    id = "err-${UUID.randomUUID()}",
                    isFromUser = false,
                    senderLabel = "Kex A2A",
                    timestampLabel = "À l'instant",
                    text = "Passerelle A2A injoignable. Vérifiez la connectivité ou la configuration kexA2aBaseUrl.",
                    liveStatusLabel = "A2A · Hors ligne"
                )
            }
            fallbackMock.sendPrompt(prompt)
        }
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
}

/**
 * Hybrid InvestigationRepository combining REST /mobile/v1/tasks with live A2A tasks/get & message/send.
 */
@Singleton
class ProdInvestigationRepository @Inject constructor(
    private val api: KexMobileApi,
    private val a2aClient: A2aClient,
    private val cacheDao: SnapshotCacheDao,
    private val json: Json,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator,
    private val fallbackMock: MockKexBackendEngine
) : InvestigationRepository {

    override fun observeInvestigations(environment: KexEnvironment): Flow<List<Investigation>> = flow {
        val cacheKey = "investigations_${environment.code}"
        val remote = runCatching { api.getInvestigations() }.getOrNull()
        if (remote != null) {
            cacheDao.upsert(
                CachedSnapshotEntity(
                    cacheKey = cacheKey,
                    environmentCode = environment.code,
                    payloadJson = json.encodeToString(remote),
                    serverTimestampEpochMs = remote.maxOfOrNull { it.serverTimestampEpochMs }
                        ?: System.currentTimeMillis(),
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            )
            emit(remote)
        } else {
            val cached = cacheDao.get(cacheKey)?.let {
                runCatching { json.decodeFromString<List<Investigation>>(it.payloadJson) }.getOrNull()
            }
            if (cached != null) {
                emit(cached)
            } else {
                fallbackMock.observeInvestigations(environment).collect { emit(it) }
            }
        }
    }

    override fun observeInvestigation(investigationId: String): Flow<Investigation?> = flow {
        val a2aTask = a2aClient.getTask(investigationId).getOrNull()
        if (a2aTask != null) {
            emit(
                A2aEpistemicMapper.mapA2aTaskToInvestigation(
                    task = a2aTask,
                    environment = KexEnvironment.PROD_EU_WEST,
                    nowEpochMs = System.currentTimeMillis()
                )
            )
            return@flow
        }
        val remote = runCatching { api.getInvestigationDetail(investigationId) }.getOrNull()
        if (remote != null) {
            emit(remote)
        } else {
            fallbackMock.observeInvestigation(investigationId).collect { emit(it) }
        }
    }

    override suspend fun retryInvestigation(investigationId: String) {
        val a2aResult = a2aClient.sendMessage(
            prompt = "Relancer l'investigation $investigationId",
            taskId = investigationId
        )
        if (a2aResult.isFailure) {
            fallbackMock.retryInvestigation(investigationId)
        }
    }

    override suspend fun requestNewInvestigation(objective: String, incidentId: String?) {
        val metadata = buildMap {
            put("objective", objective)
            incidentId?.let { put("incident_id", it) }
        }
        val a2aResult = a2aClient.sendMessage(prompt = objective, metadata = metadata)
        if (a2aResult.isSuccess) return

        val key = idempotencyKeyGenerator.generate("inv")
        val restResult = runCatching {
            api.requestInvestigation(
                idempotencyKey = key,
                payload = CreateInvestigationPayload(objective = objective, incidentId = incidentId)
            )
        }
        if (restResult.isFailure) {
            fallbackMock.requestNewInvestigation(objective, incidentId)
        }
    }
}
