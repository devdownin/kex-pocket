package com.kex.pocket.data

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.database.UserPreferencesStore
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AgentPerformance
import com.kex.pocket.core.model.AgentRecommendationCta
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AlertWindow
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ComparisonRow
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.EpistemicBlockData
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.EvidenceItem
import com.kex.pocket.core.model.EvidenceStatus
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.HistoryPoint
import com.kex.pocket.core.model.HypothesisStatus
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationHypothesis
import com.kex.pocket.core.model.InvestigationPhase
import com.kex.pocket.core.model.InvestigationPhaseKind
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.NotificationEntry
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.core.model.ProcessCounts
import com.kex.pocket.core.model.ProcessState
import com.kex.pocket.core.model.ProcessTile
import com.kex.pocket.core.model.QuickPrompt
import com.kex.pocket.core.model.SseEvent
import com.kex.pocket.core.model.TimelineEntry
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.domain.ActionApprovalGuard
import com.kex.pocket.domain.ApprovalGuardResult
import com.kex.pocket.domain.SseEventDeduplicator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reactive in-memory SRE Backend Engine powering the `mock` flavor.
 * Simulates live SSE telemetry ticks, investigation progression, 4-stage action lifecycle,
 * RBAC/offline guards, and rich structured Agent IA responses.
 */
@Singleton
class MockKexBackendEngine @Inject constructor(
    private val preferencesStore: UserPreferencesStore
) : KexSessionRepository,
    SupervisionRepository,
    IncidentRepository,
    AgentRepository,
    InvestigationRepository,
    ActionRepository,
    NotificationRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val deduplicator = SseEventDeduplicator()
    private val approvalGuard = ActionApprovalGuard()

    private val _connectionState = MutableStateFlow(ConnectionState.LIVE)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _lastSyncedEpochMs = MutableStateFlow(System.currentTimeMillis())
    override val lastSyncedEpochMs: StateFlow<Long> = _lastSyncedEpochMs.asStateFlow()

    override val preferences: Flow<UserPreferences> = preferencesStore.preferences

    private val _overviews = MutableStateFlow(seedOverviews())
    private val _incidents = MutableStateFlow(seedIncidents())
    private val _investigations = MutableStateFlow(seedInvestigations())
    private val _actions = MutableStateFlow(seedActions())
    private val _auditLog = MutableStateFlow(seedAuditEntries())
    private val _notifications = MutableStateFlow(seedNotifications())
    private val _agentContext = MutableStateFlow(
        AgentContextBanner(
            entityId = "INC-204",
            title = "Agent Kex-anHarness — Investigation #204",
            agentState = AgentState.INVESTIGATING,
            activeSkill = "KafkaDiagnosisSkill",
            mcpTools = listOf("kafka-explorer", "postgres-mcp", "prometheus-prod")
        )
    )
    private val _agentMessages = MutableStateFlow(seedAgentMessages())
    private val _quickPrompts = MutableStateFlow(
        listOf(
            QuickPrompt("qp-1", "Rechercher cause probable", "Analyse la cause racine du lag sur payments-v2"),
            QuickPrompt("qp-2", "Comparer avec J-1", "Compare la latence actuelle avec hier à la même heure"),
            QuickPrompt("qp-3", "Vérifier recommandation", "Évalue le risque de la bascule Broker #3")
        )
    )

    override val activeContext: Flow<AgentContextBanner> = _agentContext.asStateFlow()
    override val messages: Flow<List<AgentMessage>> = _agentMessages.asStateFlow()
    override val quickPrompts: Flow<List<QuickPrompt>> = _quickPrompts.asStateFlow()
    override val notifications: Flow<List<NotificationEntry>> = _notifications.asStateFlow()

    init {
        startSseSimulation()
    }

    private fun startSseSimulation() {
        scope.launch {
            preferencesStore.preferences.collect { prefs ->
                _connectionState.value = if (prefs.simulatedOffline) {
                    ConnectionState.OFFLINE
                } else {
                    ConnectionState.LIVE
                }
            }
        }

        scope.launch {
            var tick = 0
            while (true) {
                delay(3_000L)
                if (_connectionState.value == ConnectionState.OFFLINE) continue
                tick++
                val now = System.currentTimeMillis()
                val event = SseEvent(
                    id = "sse-tick-$tick",
                    type = "telemetry.heartbeat",
                    payload = """{"tick":$tick}""",
                    timestampEpochMs = now
                )
                if (!deduplicator.accept(event)) continue
                _lastSyncedEpochMs.value = now

                // Chaque relevé avance l'horloge des graphiques : axe des alertes, enquête en cours.
                _overviews.update { map ->
                    map.mapValues { (_, snap) -> snap.copy(serverTimestampEpochMs = now, fetchedAtEpochMs = now) }
                }
                _incidents.update { list ->
                    list.map { incident ->
                        val isOpen = incident.status == IncidentStatus.OPEN || incident.status == IncidentStatus.INVESTIGATING
                        incident.copy(
                            fetchedAtEpochMs = now,
                            lastSeenEpochMs = if (isOpen) now else incident.lastSeenEpochMs
                        )
                    }
                }
                _investigations.update { list ->
                    list.map { inv -> if (inv.status == InvestigationStatus.RUNNING) inv.copy(fetchedAtEpochMs = now) else inv }
                }
            }
        }
    }

    override suspend fun selectEnvironment(environment: KexEnvironment) {
        preferencesStore.setEnvironment(environment)
    }

    override suspend fun setDarkTheme(darkTheme: Boolean) {
        preferencesStore.setDarkTheme(darkTheme)
    }

    override suspend fun setSimulatedOffline(offline: Boolean) {
        preferencesStore.setSimulatedOffline(offline)
        _connectionState.value = if (offline) ConnectionState.OFFLINE else ConnectionState.LIVE
        if (!offline) {
            _lastSyncedEpochMs.value = System.currentTimeMillis()
        }
    }

    override suspend fun setUserRole(role: UserRole) {
        preferencesStore.setUserRole(role)
    }

    override fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot> =
        _overviews.map { it[environment] ?: it.getValue(KexEnvironment.PROD_EU_WEST) }

    override suspend fun agentPerformance(environment: KexEnvironment) = PerformanceReading(
        readAtEpochMs = System.currentTimeMillis(),
        performance = AgentPerformance(
            cycles = 96,
            cyclesFailed = 4,
            averageCycleMillis = 18 * SECOND_MS,
            decisionsTaken = 23,
            autonomousDecisions = 9,
            humanApprovals = 8,
            humanRejections = 2,
            relevanceRate = 0.8,
            averageResolutionMillis = 7 * MINUTE_MS,
            actionsExecuted = 14,
            actionsFailed = 1,
            actionsBlocked = 3,
            approvalsExpired = 2,
            actionsSimulated = 1
        )
    )

    override suspend fun toggleAgentPause(agentId: String) {
        _overviews.update { map ->
            map.mapValues { (_, snap) ->
                val updatedAgents = snap.agents.map { agent ->
                    if (agent.id == agentId) {
                        val nextState = if (agent.state == AgentState.PAUSED) AgentState.ACTIVE else AgentState.PAUSED
                        agent.copy(state = nextState)
                    } else {
                        agent
                    }
                }
                snap.copy(agents = updatedAgents)
            }
        }
    }

    override suspend fun forceRefresh() {
        if (_connectionState.value != ConnectionState.OFFLINE) {
            _lastSyncedEpochMs.value = System.currentTimeMillis()
        }
    }

    override fun observeIncidents(environment: KexEnvironment): Flow<List<Incident>> =
        _incidents.map { list -> list.filter { it.environment == environment } }

    override fun observeIncident(incidentId: String): Flow<Incident?> =
        _incidents.map { list -> list.firstOrNull { it.id == incidentId || it.numericCode == incidentId } }

    override suspend fun focusOnEntity(entityId: String) {
        val incident = _incidents.value.firstOrNull { it.id == entityId || it.numericCode == entityId }
        if (incident != null) {
            _agentContext.value = AgentContextBanner(
                entityId = incident.id,
                title = "Agent Kex-anHarness — ${incident.numericCode}",
                agentState = AgentState.INVESTIGATING,
                activeSkill = "RootCauseAnalysisSkill",
                mcpTools = incident.evidences.map { it.toolName }.distinct()
            )
        }
    }

    override suspend fun sendPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        val nowLabel = currentTimeLabel()

        _agentMessages.update { list ->
            list + AgentMessage(
                id = "msg-user-${System.currentTimeMillis()}",
                isFromUser = true,
                senderLabel = "Vous",
                timestampLabel = nowLabel,
                text = clean
            )
        }

        delay(450L)

        val lower = clean.lowercase(Locale.ROOT)
        val reply = when {
            "hier" in lower || "j-1" in lower || "latence" in lower -> AgentMessage(
                id = "msg-ai-${System.currentTimeMillis()}",
                isFromUser = false,
                senderLabel = "Kex-anHarness",
                timestampLabel = currentTimeLabel(),
                epistemicBlocks = listOf(
                    EpistemicBlockData(
                        type = EpistemicType.OBSERVATION,
                        source = "prometheus-prod",
                        content = "Comparaison P95 et taux d'erreur sur payments-v2 :"
                    ),
                    EpistemicBlockData(
                        type = EpistemicType.DIAGNOSTIC,
                        source = "postgres-mcp",
                        content = "Dégradation de +1200% corrélée à la saturation du pool de connexions PostgreSQL sur payments-db-01."
                    )
                ),
                comparisonTable = listOf(
                    ComparisonRow("Aujourd'hui", "2 410 ms", "18.4 %"),
                    ComparisonRow("Hier (J-1)", "185 ms", "0.02 %")
                ),
                evidences = seedIncidents().first().evidences.take(2)
            )

            "risque" in lower || "bascule" in lower || "recommandation" in lower -> AgentMessage(
                id = "msg-ai-${System.currentTimeMillis()}",
                isFromUser = false,
                senderLabel = "Kex-anHarness",
                timestampLabel = currentTimeLabel(),
                epistemicBlocks = listOf(
                    EpistemicBlockData(
                        type = EpistemicType.RECOMMENDATION,
                        source = "KafkaDiagnosisSkill",
                        content = "Bascule Broker #3 + scaling consumers (x3). Risque MODÉRÉ (pic latence ~15s, totalement réversible)."
                    )
                ),
                recommendationCta = AgentRecommendationCta(
                    actionId = "ACT-901",
                    title = "Bascule Broker #3 & Scaling consommateurs (x3)",
                    buttonLabel = "Ouvrir l'approbation sécurisée"
                )
            )

            else -> AgentMessage(
                id = "msg-ai-${System.currentTimeMillis()}",
                isFromUser = false,
                senderLabel = "Kex-anHarness",
                timestampLabel = currentTimeLabel(),
                bulletFindings = listOf(
                    "1) Partition 3 bloquée sur payments-v2 (12.4M messages en attente)",
                    "2) Lock exclusif confirmé sur payments-db-01 (PID 44812)",
                    "3) 24 appels d'outils MCP corrélés sans perte de messages"
                ),
                epistemicBlocks = listOf(
                    EpistemicBlockData(
                        type = EpistemicType.DIAGNOSTIC,
                        source = "kafka-explorer + postgres-mcp",
                        content = "Cause racine confirmée à 94%. L'action ACT-901 permet de résorber le lag en moins de 3 minutes."
                    )
                ),
                evidences = seedIncidents().first().evidences,
                recommendationCta = AgentRecommendationCta(
                    actionId = "ACT-901",
                    title = "Bascule Broker #3 & Scaling consommateurs (x3)",
                    buttonLabel = "Valider la recommandation"
                )
            )
        }

        _agentMessages.update { it + reply }
    }

    override fun observeInvestigations(environment: KexEnvironment): Flow<List<Investigation>> =
        _investigations.map { list -> list.filter { it.environment == environment } }

    override fun observeInvestigation(investigationId: String): Flow<Investigation?> =
        _investigations.map { list -> list.firstOrNull { it.id == investigationId || it.numericCode == investigationId } }

    override suspend fun retryInvestigation(investigationId: String) {
        _investigations.update { list ->
            list.map { inv ->
                if (inv.id == investigationId) {
                    inv.copy(
                        status = InvestigationStatus.RUNNING,
                        progressPercent = 25,
                        durationLabel = "0m 12s",
                        steps = inv.steps.mapIndexed { idx, step ->
                            when (idx) {
                                0 -> step.copy(state = InvestigationStepState.DONE, durationLabel = "0.9s")
                                1 -> step.copy(state = InvestigationStepState.RUNNING, progressPercent = 25)
                                else -> step.copy(state = InvestigationStepState.PENDING, progressPercent = null)
                            }
                        }
                    )
                } else {
                    inv
                }
            }
        }
    }

    override suspend fun requestNewInvestigation(objective: String, incidentId: String?) {
        val prefs = preferencesStore.preferences.first()
        val now = System.currentTimeMillis()
        val id = "INV-${1045 + _investigations.value.size}"
        val newInv = Investigation(
            id = id,
            numericCode = "#${1045 + _investigations.value.size}",
            environment = prefs.environment,
            title = "Investigation $id — Diagnostic ciblé",
            objective = objective,
            application = "payments-v2",
            skillName = "RootCauseSkill",
            status = InvestigationStatus.RUNNING,
            startedAtLabel = currentTimeLabel(),
            durationLabel = "0m 05s",
            progressPercent = 20,
            mcpTools = listOf("prometheus-prod", "kafka-explorer"),
            steps = listOf(
                InvestigationStep(
                    "s1", 1, "Collecte métriques", InvestigationStepState.DONE, "0.6s", 100,
                    "prometheus-prod", "Métriques collectées",
                    """{"status":"ok"}"""
                ),
                InvestigationStep(
                    "s2", 2, "Corrélation logs & traces", InvestigationStepState.RUNNING, null, 20,
                    "k8s-logs", "Analyse en cours",
                    """{"running":true}"""
                )
            ),
            conclusion = null,
            linkedIncidentId = incidentId,
            linkedActionId = null,
            serverTimestampEpochMs = now,
            fetchedAtEpochMs = now
        )
        _investigations.update { listOf(newInv) + it }
    }

    override fun observeActions(environment: KexEnvironment): Flow<List<ActionProposal>> =
        _actions.map { list -> list.filter { it.environment == environment } }

    override fun observeAuditLog(): Flow<List<AuditEntry>> = _auditLog.asStateFlow()

    override suspend fun approveAction(
        actionId: String,
        idempotencyKey: String,
        biometricVerified: Boolean
    ): Result<Unit> {
        val prefs = preferencesStore.preferences.first()
        val target = _actions.value.firstOrNull { it.id == actionId }
            ?: return Result.failure(IllegalArgumentException("Action introuvable : $actionId"))

        when (val check = approvalGuard.evaluate(target, _connectionState.value, prefs.userRole, idempotencyKey)) {
            is ApprovalGuardResult.Blocked -> return Result.failure(IllegalStateException(check.reason))
            is ApprovalGuardResult.Allowed -> {
                if (check.requiresBiometric && !biometricVerified) {
                    return Result.failure(SecurityException("Validation biométrique requise pour cette action."))
                }
            }
        }

        if (!approvalGuard.markSubmitted(idempotencyKey)) {
            return Result.failure(IllegalStateException("Double soumission bloquée (Idempotency-Key)."))
        }

        val approvedTime = currentTimeLabel()
        _actions.update { list ->
            list.map { act ->
                if (act.id == actionId) {
                    act.copy(
                        lifecycle = act.lifecycle.copy(
                            approvedAt = approvedTime,
                            actorName = "@vous (${prefs.userRole.displayName})",
                            idempotencyKey = idempotencyKey
                        )
                    )
                } else act
            }
        }

        // Simulate real server-side execution -> verification stages
        scope.launch {
            delay(900L)
            val execTime = currentTimeLabel()
            _actions.update { list ->
                list.map { act ->
                    if (act.id == actionId) {
                        act.copy(lifecycle = act.lifecycle.copy(executedAt = execTime))
                    } else act
                }
            }

            delay(1_100L)
            val verifyTime = currentTimeLabel()
            _actions.update { list ->
                list.map { act ->
                    if (act.id == actionId) {
                        act.copy(
                            lifecycle = act.lifecycle.copy(verifiedAt = verifyTime),
                            postVerificationSummary = "Lag Kafka redescendu de 12.4M à 140k msg à $verifyTime · Validé par @vous"
                        )
                    } else act
                }
            }

            // Une action vérifiée referme l'incident qui l'avait motivée, et lui seul.
            _incidents.update { list ->
                list.map { if (it.id == target.linkedIncidentId) it.copy(status = IncidentStatus.RESOLVED) else it }
            }
            _overviews.update { map ->
                val snap = map[target.environment] ?: return@update map
                val processes = snap.processes.map { tile ->
                    if (tile.alertId == target.linkedIncidentId) {
                        tile.copy(state = ProcessState.OK, delayMillis = 0L, alertId = null)
                    } else {
                        tile
                    }
                }
                map + (target.environment to snap.withProcesses(processes).copy(
                    pendingApprovalsCount = (snap.pendingApprovalsCount - 1).coerceAtLeast(0),
                    nextDecisionTitle = null,
                    alerts = snap.alerts.filterNot { it.incidentId == target.linkedIncidentId }
                ))
            }

            _auditLog.update { log ->
                listOf(
                    AuditEntry(
                        id = "AUD-${System.currentTimeMillis()}",
                        timestampLabel = verifyTime,
                        actor = "@vous (${prefs.userRole.displayName})",
                        environment = target.environment,
                        actionCode = target.code,
                        command = target.title,
                        outcome = "APPROUVÉE → EXÉCUTÉE → VÉRIFIÉE",
                        isSuccess = true,
                        idempotencyKey = idempotencyKey
                    )
                ) + log
            }
        }

        return Result.success(Unit)
    }

    override suspend fun rejectAction(
        actionId: String,
        idempotencyKey: String,
        reason: String?,
        category: com.kex.pocket.core.model.RejectionCategory?
    ): Result<Unit> {
        val prefs = preferencesStore.preferences.first()
        val target = _actions.value.firstOrNull { it.id == actionId }
            ?: return Result.failure(IllegalArgumentException("Action introuvable : $actionId"))

        if (_connectionState.value == ConnectionState.OFFLINE) {
            return Result.failure(IllegalStateException("Mode hors ligne actif."))
        }
        val formattedReason = when {
            category != null && !reason.isNullOrBlank() -> "[${category.name}] ${reason.trim()}"
            category != null -> "[${category.name}] ${category.label}"
            !reason.isNullOrBlank() -> reason.trim()
            else -> "Refusée par l'opérateur @vous"
        }
        val nowLabel = currentTimeLabel()
        _actions.update { list ->
            list.map { act ->
                if (act.id == actionId) {
                    act.copy(
                        lifecycle = act.lifecycle.copy(
                            rejectedAt = nowLabel,
                            failureReason = formattedReason,
                            actorName = "@vous",
                            idempotencyKey = idempotencyKey
                        )
                    )
                } else act
            }
        }
        _auditLog.update { log ->
            listOf(
                AuditEntry(
                    id = "AUD-${System.currentTimeMillis()}",
                    timestampLabel = nowLabel,
                    actor = "@vous (${prefs.userRole.displayName})",
                    environment = target.environment,
                    actionCode = target.code,
                    command = target.title,
                    outcome = "REJETÉE (${reason ?: "Décision opérateur"})",
                    isSuccess = false,
                    idempotencyKey = idempotencyKey
                )
            ) + log
        }
        return Result.success(Unit)
    }

    override suspend fun markAsRead(notificationId: String) {
        _notifications.update { list ->
            list.map { if (it.id == notificationId) it.copy(isRead = true) else it }
        }
    }

    override suspend fun markAllRead() {
        _notifications.update { list -> list.map { it.copy(isRead = true) } }
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date())

    companion object {
        private const val SECOND_MS = 1_000L
        private const val MINUTE_MS = 60 * SECOND_MS

        private fun buildLargeMcpJson(): String {
            val base = StringBuilder("{\n  \"tool\": \"kafka_broker_logs\",\n  \"broker\": \"broker-eu-west-3\",\n  \"partition\": 3,\n  \"lag_messages\": 12418902,\n  \"entries\": [\n")
            repeat(180) { i ->
                base.append("    {\"seq\":$i,\"ts\":\"2026-12-14T08:40:${"%02d".format(i % 60)}Z\",\"level\":\"WARN\",\"msg\":\"Consumer group payments-v2-cg rebalance stalled waiting on commit lock payments-db-01\"}")
                if (i < 179) base.append(",")
                base.append("\n")
            }
            base.append("  ]\n}")
            return base.toString()
        }

        private fun OverviewSnapshot.withProcesses(processes: List<ProcessTile>): OverviewSnapshot {
            fun count(state: ProcessState) = processes.count { it.state == state }
            val counts = ProcessCounts(
                error = count(ProcessState.ERROR),
                warning = count(ProcessState.WARNING),
                unknown = count(ProcessState.UNKNOWN),
                ok = count(ProcessState.OK)
            )
            return copy(
                processes = processes.sortedWith(compareBy({ it.state }, { it.name })).map { it.withHistory(fetchedAtEpochMs) },
                processCounts = counts,
                healthStatus = when {
                    counts.error > 0 -> HealthStatus.CRITICAL
                    counts.warning + counts.unknown > 0 -> HealthStatus.DEGRADED
                    else -> HealthStatus.HEALTHY
                }
            )
        }

        private fun nominal(vararg names: String): List<ProcessTile> =
            names.map { ProcessTile(id = it, name = it, state = ProcessState.OK, delayMillis = 0L) }

        private const val HISTORY_CYCLES = 20
        private const val DEGRADED_CYCLES = 7
        private const val MISSED_CYCLE = 5

        /** Une dégradation progressive jusqu'à l'état courant, avec un cycle qui n'a rien relevé. */
        private fun ProcessTile.withHistory(now: Long): ProcessTile = copy(
            history = List(HISTORY_CYCLES) { index ->
                val at = now - (HISTORY_CYCLES - 1 - index) * 5 * MINUTE_MS
                val step = index - (HISTORY_CYCLES - 1 - DEGRADED_CYCLES)
                when {
                    index == MISSED_CYCLE -> HistoryPoint(at, null)
                    step <= 0 -> HistoryPoint(at, ProcessState.OK, 0L)
                    state == ProcessState.ERROR && step < DEGRADED_CYCLES / 2 ->
                        HistoryPoint(at, ProcessState.WARNING, delayMillis?.let { it * step / DEGRADED_CYCLES })
                    else -> HistoryPoint(at, state, delayMillis?.let { it * step / DEGRADED_CYCLES })
                }
            }
        )

        private fun seedOverviews(): Map<KexEnvironment, OverviewSnapshot> {
            val now = System.currentTimeMillis()
            val incidents = seedIncidents().filter { it.status != IncidentStatus.RESOLVED }
            fun alertsOf(environment: KexEnvironment) = incidents.filter { it.environment == environment }.map {
                AlertWindow(
                    incidentId = it.id,
                    severity = it.severity,
                    title = it.title,
                    processName = it.application,
                    occurrences = it.occurrences,
                    firstSeenEpochMs = it.firstSeenEpochMs,
                    lastSeenEpochMs = it.lastSeenEpochMs,
                    needsDecision = it.linkedActionId != null
                )
            }
            val prod = OverviewSnapshot(
                environment = KexEnvironment.PROD_EU_WEST,
                healthStatus = HealthStatus.INDETERMINATE,
                pendingApprovalsCount = 1,
                agents = listOf(
                    AgentSummary("kex-core-01", "Kex-Core", "Kafka", AgentState.INVESTIGATING, "KafkaDiagnosisSkill", 6, now),
                    AgentSummary("kex-db-02", "Kex-DB", "PostgreSQL", AgentState.ACTIVE, "LockWatcherSkill", 4, now)
                ),
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now,
                alerts = alertsOf(KexEnvironment.PROD_EU_WEST),
                nextDecisionTitle = "Bascule Broker #3 & Scaling des consommateurs"
            ).withProcesses(
                listOf(
                    ProcessTile("payments-v2", "payments-v2", ProcessState.ERROR, 14 * MINUTE_MS, "INC-204"),
                    ProcessTile("billing-worker", "billing-worker", ProcessState.WARNING, 6 * MINUTE_MS, "INC-205"),
                    ProcessTile("auth-gateway", "auth-gateway", ProcessState.WARNING, 2 * MINUTE_MS, "INC-206"),
                    ProcessTile("webhook-dispatcher", "webhook-dispatcher", ProcessState.WARNING, 1 * MINUTE_MS, "INC-207"),
                    ProcessTile("reporting-db", "reporting-db", ProcessState.UNKNOWN, null)
                ) + nominal("catalog", "checkout", "edge-proxy", "notification-svc", "orders", "search", "stock-sync")
            )
            val recette = prod.copy(
                environment = KexEnvironment.RECETTE,
                pendingApprovalsCount = 0,
                nextDecisionTitle = null,
                alerts = alertsOf(KexEnvironment.RECETTE)
            ).withProcesses(
                listOf(ProcessTile("payments-sandbox", "payments-sandbox", ProcessState.WARNING, 3 * MINUTE_MS, "INC-301")) +
                    nominal("catalog", "checkout", "orders", "search")
            )
            val dev = recette.copy(environment = KexEnvironment.DEV, alerts = emptyList())
                .withProcesses(nominal("catalog", "checkout", "orders"))

            return mapOf(
                KexEnvironment.PROD_EU_WEST to prod,
                KexEnvironment.RECETTE to recette,
                KexEnvironment.DEV to dev
            )
        }

        private fun seedIncidents(): List<Incident> {
            val now = System.currentTimeMillis()
            val inc204 = Incident(
                id = "INC-204",
                numericCode = "#204",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Pic de lag Kafka sur payments-v2",
                application = "payments-v2",
                component = "Partition 3 · payments-db-01",
                severity = IncidentSeverity.P1,
                status = IncidentStatus.INVESTIGATING,
                detectedAgoLabel = "Détecté il y a 14m",
                durationLabel = "14 min",
                businessImpact = "12.4M messages en attente (Risque DLQ) · 18% des paiements ralentis",
                assignedAgent = "Kex-Core · Diagnostic prêt",
                diagnosticSummary = "Partition 3 bloquée suite à un verrou exclusif long sur payments-db-01 empêchant le commit d'offset du consumer group.",
                diagnosticConfidence = 94,
                evidences = listOf(
                    EvidenceItem(
                        id = "ev-broker",
                        toolName = "kafka_broker_logs",
                        label = "Broker Logs",
                        status = EvidenceStatus.OK,
                        timestampLabel = "08:41:12",
                        summary = "180 entrées de rebalance stalled sur Partition 3 (sortie > 10 Ko)",
                        rawJson = buildLargeMcpJson()
                    ),
                    EvidenceItem(
                        id = "ev-db",
                        toolName = "postgres_locks_mcp",
                        label = "DB Locks (1)",
                        status = EvidenceStatus.WARNING,
                        timestampLabel = "08:41:45",
                        summary = "1 verrou exclusif actif depuis 680s sur table settlements",
                        rawJson = """{"host":"payments-db-01","pid":44812,"mode":"AccessExclusiveLock","table":"settlements","duration_sec":680,"waiting_queries":39}"""
                    ),
                    EvidenceItem(
                        id = "ev-dlq",
                        toolName = "kafka_dlq_check",
                        label = "DLQ Check",
                        status = EvidenceStatus.OK,
                        timestampLabel = "08:42:01",
                        summary = "Aucune perte de message confirmée ; 3.2k messages en retry",
                        rawJson = """{"topic":"payments-v2-dlq","messages":3214,"corrupted":0,"retention_hours":72}"""
                    )
                ),
                timeline = listOf(
                    TimelineEntry("t1", EpistemicType.OBSERVATION, "08:30", "Alerte Kafka lag > 5M", "Seuil P1 franchi sur consumer group payments-v2-cg."),
                    TimelineEntry("t2", EpistemicType.HYPOTHESIS, "08:33", "Hypothèse saturation CPU broker", "Écartée après vérification Prometheus (CPU brokers à 48%).", 22),
                    TimelineEntry("t3", EpistemicType.OBSERVATION, "08:36", "Lock PostgreSQL détecté", "Requête MCP postgres_locks_mcp : PID 44812 bloque 39 workers."),
                    TimelineEntry("t4", EpistemicType.DIAGNOSTIC, "08:39", "Cause racine confirmée", "Partition 3 figée par le verrou DB sur payments-db-01.", 94),
                    TimelineEntry("t5", EpistemicType.RECOMMENDATION, "08:40", "Action ACT-901 préparée", "Bascule Broker #3 & scaling consommateurs x3 en attente de validation.")
                ),
                linkedInvestigationId = "INV-1042",
                linkedActionId = "ACT-901",
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now,
                firstSeenEpochMs = now - 14 * MINUTE_MS,
                lastSeenEpochMs = now,
                occurrences = 5
            )

            val inc205 = inc204.copy(
                id = "INC-205",
                numericCode = "#205",
                title = "Latence élevée sur billing-worker",
                application = "billing-worker",
                component = "Pool HTTP",
                severity = IncidentSeverity.P2,
                status = IncidentStatus.OPEN,
                detectedAgoLabel = "Détecté il y a 28m",
                durationLabel = "6 h 18",
                businessImpact = "Délai d'émission des factures PDF passé de 2s à 9s",
                assignedAgent = "Kex-Edge · En veille",
                linkedInvestigationId = "INV-1041",
                linkedActionId = null,
                diagnosticConfidence = 61,
                firstSeenEpochMs = now - 380 * MINUTE_MS,
                lastSeenEpochMs = now - 2 * MINUTE_MS,
                occurrences = 41
            )

            val inc206 = inc204.copy(
                id = "INC-206",
                numericCode = "#206",
                title = "Saturation cache Redis sessions",
                application = "auth-gateway",
                component = "redis-eu-02",
                severity = IncidentSeverity.P2,
                status = IncidentStatus.OPEN,
                detectedAgoLabel = "Détecté il y a 42m",
                durationLabel = "1 h 27",
                businessImpact = "Taux d'éviction LRU à 14% (aucune coupure utilisateur)",
                assignedAgent = "Kex-DB · Observation",
                linkedInvestigationId = null,
                linkedActionId = null,
                diagnosticConfidence = null,
                evidences = emptyList(),
                timeline = emptyList(),
                firstSeenEpochMs = now - 95 * MINUTE_MS,
                lastSeenEpochMs = now - 8 * MINUTE_MS,
                occurrences = 12
            )

            val inc207 = inc204.copy(
                id = "INC-207",
                numericCode = "#207",
                title = "Pic de retry webhook partenaires",
                application = "webhook-dispatcher",
                component = "partner-egress",
                severity = IncidentSeverity.P2,
                status = IncidentStatus.MITIGATED,
                detectedAgoLabel = "Détecté il y a 1h",
                durationLabel = "4 h 20",
                businessImpact = "Backoff exponentiel actif ; file résorbée à 92%",
                assignedAgent = "Kex-Edge · Atténué",
                linkedInvestigationId = null,
                linkedActionId = null,
                firstSeenEpochMs = now - 900 * MINUTE_MS,
                lastSeenEpochMs = now - 640 * MINUTE_MS,
                occurrences = 23
            )

            val inc200 = inc204.copy(
                id = "INC-200",
                numericCode = "#200",
                title = "Engorgement DLQ notif-retry",
                application = "notification-svc",
                component = "notif-retry",
                severity = IncidentSeverity.P3,
                status = IncidentStatus.RESOLVED,
                detectedAgoLabel = "Résolu il y a 25m",
                durationLabel = "1 h 30",
                businessImpact = "Retard temporaire des emails de confirmation (résolu via ACT-892)",
                assignedAgent = "Kex-Core · Vérifié",
                linkedInvestigationId = "INV-1039",
                linkedActionId = "ACT-892",
                firstSeenEpochMs = now - 1300 * MINUTE_MS,
                lastSeenEpochMs = now - 1210 * MINUTE_MS,
                occurrences = 7
            )

            val incRecette = inc205.copy(
                id = "INC-301",
                numericCode = "#301",
                environment = KexEnvironment.RECETTE,
                title = "Timeout sandbox PSP Recette",
                application = "payments-sandbox",
                businessImpact = "Tests de charge recette ralentis (+400ms)",
                firstSeenEpochMs = now - 210 * MINUTE_MS,
                lastSeenEpochMs = now - 15 * MINUTE_MS,
                occurrences = 9
            )

            return listOf(inc204, inc205, inc206, inc207, inc200, incRecette)
        }

        private fun seedAgentMessages(): List<AgentMessage> {
            val evidences = seedIncidents().first().evidences
            return listOf(
                AgentMessage(
                    id = "msg-hero-1",
                    isFromUser = false,
                    senderLabel = "Kex-Core",
                    timestampLabel = "08:42",
                    liveStatusLabel = "Diagnostic en cours",
                    text = "J'analyse l'incident Kafka lag sur payments-v2.",
                    bulletFindings = listOf(
                        "1) Partition 3 bloquée,",
                        "2) Lock identifié sur payments-db-01,",
                        "3) 24 appels d'outils MCP effectués."
                    ),
                    epistemicBlocks = listOf(
                        EpistemicBlockData(
                            type = EpistemicType.DIAGNOSTIC,
                            source = "KafkaDiagnosisSkill",
                            content = "Corrélation confirmée entre le lock PostgreSQL (PID 44812) et le gel du consumer group-3."
                        )
                    ),
                    evidences = evidences,
                    recommendationCta = AgentRecommendationCta(
                        actionId = "ACT-901",
                        title = "Bascule Broker #3 & Scaling consommateurs (x3)",
                        buttonLabel = "Valider la recommandation"
                    )
                )
            )
        }

        private fun seedSteps(start: Long): List<InvestigationStep> = listOf(
            InvestigationStep(
                "s1", 1, "Collecte métriques Kafka", InvestigationStepState.DONE, "1.2s", 100,
                "kafka-explorer", "Lag de 12.4M isolé sur Partition 3.",
                """{"partition":3,"lag":12418902}""", start + 60 * SECOND_MS, true
            ),
            InvestigationStep(
                "s2", 2, "Analyse lag consommateur", InvestigationStepState.DONE, "0.8s", 100,
                "prometheus-prod", "Consumer group-3 bloqué en boucle de rebalance.",
                """{"consumer_group":"payments-v2-cg","state":"PreparingRebalance"}""", start + 115 * SECOND_MS, true
            ),
            InvestigationStep(
                "s3", 3, "Requêtes MCP Base de données", InvestigationStepState.DONE, "2.4s", 100,
                "postgres-mcp", "Lock exclusif PID 44812 identifié sur payments-db-01.",
                """{"pid":44812,"lock":"AccessExclusiveLock","table":"settlements"}""", start + 200 * SECOND_MS, true
            ),
            InvestigationStep(
                "s4", 4, "Isolation partition bloquée", InvestigationStepState.RUNNING, null, 78,
                "kafka-explorer", "Validation du plan de bascule sur Broker #3 sans perte.",
                """{"target_broker":3,"dry_run":"in_progress"}""", start + 330 * SECOND_MS
            )
        )

        private fun seedInvestigations(): List<Investigation> {
            val now = System.currentTimeMillis()
            val start = now - 8 * MINUTE_MS
            fun phase(state: String, label: String, from: Long, to: Long?, kind: InvestigationPhaseKind = InvestigationPhaseKind.WORK) =
                InvestigationPhase(state, label, kind, start + from * SECOND_MS, to?.let { start + it * SECOND_MS })
            val inv1042 = Investigation(
                id = "INV-1042",
                numericCode = "#1042",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Kafka Lag",
                objective = "Identifier la cause racine du lag Kafka sur payments-v2 et préparer une remédiation réversible.",
                application = "payments-v2",
                skillName = "KafkaDiagnosisSkill",
                status = InvestigationStatus.RUNNING,
                startedAtLabel = "08:34",
                durationLabel = "8m 12s",
                progressPercent = 78,
                mcpTools = listOf("kafka-explorer", "prometheus-prod", "postgres-mcp"),
                steps = seedSteps(start),
                conclusion = null,
                linkedIncidentId = "INC-204",
                linkedActionId = "ACT-901",
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now,
                phases = listOf(
                    phase("INGESTED", "Reçue", 0, 8),
                    phase("TRIAGED", "Triée", 8, 20),
                    phase("HYPOTHESIZING", "Hypothèses", 20, 55),
                    phase("INVESTIGATING", "Investigation", 55, 210),
                    phase("EVALUATING", "Évaluation", 210, 250),
                    phase("INVESTIGATING", "Investigation", 250, 400),
                    phase("EVALUATING", "Évaluation", 400, null)
                ),
                hypotheses = listOf(
                    InvestigationHypothesis(
                        "h1", "Verrou PostgreSQL sur payments-db-01 bloquant la partition 3",
                        HypothesisStatus.SUPPORTED, 78
                    ),
                    InvestigationHypothesis("h2", "Déploiement récent du consommateur", HypothesisStatus.INCONCLUSIVE, null),
                    InvestigationHypothesis("h3", "Saturation CPU des brokers", HypothesisStatus.REFUTED, 12)
                ),
                toolCallCount = 4
            )

            val inv1041 = inv1042.copy(
                id = "INV-1041",
                numericCode = "#1041",
                title = "Validation bascule",
                objective = "Attente d'approbation humaine pour la bascule Broker #3.",
                status = InvestigationStatus.WAITING_APPROVAL,
                durationLabel = "6m 04s",
                progressPercent = 90,
                conclusion = "Action ACT-901 prête pour validation SRE Admin.",
                phases = inv1042.phases.dropLast(1) + listOf(
                    phase("DIAGNOSED", "Diagnostiquée", 400, 420),
                    phase("AWAITING_APPROVAL", "Attente d'accord", 420, null, InvestigationPhaseKind.WAITING_HUMAN)
                )
            )

            val inv1040 = inv1042.copy(
                id = "INV-1040",
                numericCode = "#1040",
                title = "Latence Redis",
                objective = "Vérifier l'éviction mémoire sur redis-eu-02.",
                application = "auth-gateway",
                skillName = "CacheHealthSkill",
                status = InvestigationStatus.QUEUED,
                durationLabel = "En file",
                progressPercent = null,
                conclusion = null,
                steps = emptyList(),
                linkedIncidentId = "INC-206",
                linkedActionId = null,
                phases = listOf(phase("TRIAGED", "Triée", 0, null)),
                hypotheses = emptyList(),
                toolCallCount = 0
            )

            val inv1039 = inv1042.copy(
                id = "INV-1039",
                numericCode = "#1039",
                title = "Purge DLQ notif-retry",
                objective = "Analyser les messages bloqués en DLQ et valider la purge.",
                application = "notification-svc",
                skillName = "DlqRecoverySkill",
                status = InvestigationStatus.COMPLETED,
                durationLabel = "4m 18s",
                progressPercent = 100,
                steps = inv1042.steps.map { it.copy(state = InvestigationStepState.DONE, durationLabel = "1.1s", progressPercent = 100) },
                conclusion = "DLQ purgée après replay sécurisé ; 0 message perdu.",
                linkedIncidentId = "INC-200",
                linkedActionId = "ACT-892",
                phases = inv1042.phases.dropLast(1) + phase("CLOSED", "Close", 400, 400, InvestigationPhaseKind.CLOSED)
            )

            val inv1038 = inv1042.copy(
                id = "INV-1038",
                numericCode = "#1038",
                title = "Audit Read-Replica",
                objective = "Diagnostic du refus IAM sur aws-rds Read-Replica.",
                application = "reporting-db",
                skillName = "RdsFailoverSkill",
                status = InvestigationStatus.FAILED,
                durationLabel = "1m 42s",
                progressPercent = 40,
                steps = inv1042.steps.mapIndexed { i, step ->
                    when (i) {
                        0 -> step
                        1 -> step.copy(state = InvestigationStepState.FAILED, summary = "Timeout serveur MCP aws-rds (HTTP 504)")
                        else -> null
                    }
                }.filterNotNull(),
                conclusion = "Échec d'accès au serveur MCP aws-rds.",
                linkedActionId = null,
                phases = inv1042.phases.take(4) + phase("ESCALATED", "Escaladée", 210, 210, InvestigationPhaseKind.FAILED),
                hypotheses = emptyList(),
                toolCallCount = 2
            )

            val inv1037 = inv1042.copy(
                id = "INV-1037",
                numericCode = "#1037",
                title = "Fenêtre maintenance",
                objective = "Analyse trafic ingress interrompue par l'opérateur.",
                application = "edge-proxy",
                skillName = "IngressProbeSkill",
                status = InvestigationStatus.INTERRUPTED,
                durationLabel = "2m 05s",
                progressPercent = 55,
                conclusion = "Interrompue manuellement par @vous.",
                linkedActionId = null,
                phases = inv1042.phases.take(3) + phase("CANCELLED", "Annulée", 55, 55, InvestigationPhaseKind.FAILED),
                hypotheses = emptyList()
            )

            val invRecette = inv1039.copy(
                id = "INV-2010",
                numericCode = "#2010",
                environment = KexEnvironment.RECETTE,
                title = "Sandbox Recette"
            )

            return listOf(inv1042, inv1041, inv1040, inv1039, inv1038, inv1037, invRecette)
        }

        private fun seedActions(): List<ActionProposal> {
            val now = System.currentTimeMillis()
            val act901 = ActionProposal(
                id = "ACT-901",
                code = "#ACT-901",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Bascule Broker #3 & Scaling des consommateurs",
                targetComponent = "payments-v2 · Broker #3 (x3 consumers)",
                reason = "Déblocage de la Partition 3 figée suite au lock sur payments-db-01",
                evidenceContext = "Vérifié via 3 outils MCP. Blocage DB identifié sur payments-db-01.",
                linkedIncidentId = "INC-204",
                diagnosticConfidence = 94,
                expectedOutcome = "Résorption du lag de 12.4M messages en < 3 min sans coupure.",
                risk = ActionRisk.MODERATE,
                riskSubtitle = "(Bascule 15s latency)",
                requiredRole = "SRE Admin",
                lifecycle = ActionLifecycleSteps(proposedAt = "08:40"),
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now,
                riskLevel = 2,
                proposedAtEpochMs = now - 8 * MINUTE_MS,
                expiresAtEpochMs = now + 22 * MINUTE_MS
            )

            val act892 = ActionProposal(
                id = "ACT-892",
                code = "#ACT-892",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Purge DLQ notif-retry",
                targetComponent = "notification-svc · notif-retry",
                reason = "Évacuation des messages expirés après replay",
                evidenceContext = "Vérifié via kafka_dlq_check (0 message non rejoué).",
                linkedIncidentId = "INC-200",
                diagnosticConfidence = 99,
                expectedOutcome = "Lag retombé à 0 message",
                risk = ActionRisk.LOW,
                riskSubtitle = "(Opération sans impact)",
                requiredRole = "SRE Operator",
                lifecycle = ActionLifecycleSteps(
                    proposedAt = "08:18",
                    approvedAt = "08:20",
                    executedAt = "08:21",
                    verifiedAt = "08:24",
                    actorName = "@vous",
                    idempotencyKey = "kex-892-done"
                ),
                postVerificationSummary = "Lag retombé à 0 message",
                serverTimestampEpochMs = now - 206 * MINUTE_MS,
                fetchedAtEpochMs = now,
                riskLevel = 1
            )

            val act891 = ActionProposal(
                id = "ACT-891",
                code = "#ACT-891",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Bascule traffic Read-Replica",
                targetComponent = "reporting-db · aws-rds",
                reason = "Délester la charge de lecture sur le primaire",
                evidenceContext = "Vérifié via postgres_locks_mcp et aws-rds.",
                linkedIncidentId = null,
                diagnosticConfidence = 88,
                expectedOutcome = "Réduction CPU primaire de 35%",
                risk = ActionRisk.HIGH,
                riskSubtitle = "(Changement routage DB)",
                requiredRole = "SRE Admin",
                lifecycle = ActionLifecycleSteps(
                    proposedAt = "07:55",
                    approvedAt = "07:57",
                    executedAt = null,
                    verifiedAt = null,
                    failedAt = "07:58",
                    failureReason = "Erreur MCP aws-rds : Permission IAM refusée",
                    actorName = "@vous",
                    idempotencyKey = "kex-891-fail"
                ),
                serverTimestampEpochMs = now - 1050 * MINUTE_MS,
                fetchedAtEpochMs = now,
                riskLevel = 3
            )

            return listOf(act901, act892, act891)
        }

        private fun seedAuditEntries(): List<AuditEntry> = listOf(
            AuditEntry(
                id = "AUD-892",
                timestampLabel = "08:24",
                actor = "@vous (SRE Admin)",
                environment = KexEnvironment.PROD_EU_WEST,
                actionCode = "#ACT-892",
                command = "Purge DLQ notif-retry",
                outcome = "APPROUVÉE → EXÉCUTÉE → VÉRIFIÉE",
                isSuccess = true,
                idempotencyKey = "kex-892-done"
            ),
            AuditEntry(
                id = "AUD-891",
                timestampLabel = "07:58",
                actor = "@vous (SRE Admin)",
                environment = KexEnvironment.PROD_EU_WEST,
                actionCode = "#ACT-891",
                command = "Bascule traffic Read-Replica",
                outcome = "ÉCHEC EXÉCUTION (Permission IAM refusée)",
                isSuccess = false,
                idempotencyKey = "kex-891-fail"
            )
        )

        private fun seedNotifications(): List<NotificationEntry> = listOf(
            NotificationEntry(
                id = "notif-1",
                title = "P1 · Pic de lag Kafka sur payments-v2",
                body = "12.4M messages en attente sur Partition 3. Diagnostic prêt.",
                severity = IncidentSeverity.P1,
                environment = KexEnvironment.PROD_EU_WEST,
                timestampLabel = "Il y a 14m",
                isRead = false,
                deepLink = "kex://incident/INC-204?env=PROD-EU-WEST"
            ),
            NotificationEntry(
                id = "notif-2",
                title = "Validation requise · #ACT-901",
                body = "Bascule Broker #3 & Scaling des consommateurs (Risque MODÉRÉ).",
                severity = IncidentSeverity.P2,
                environment = KexEnvironment.PROD_EU_WEST,
                timestampLabel = "Il y a 4m",
                isRead = false,
                deepLink = "kex://action/ACT-901?env=PROD-EU-WEST"
            ),
            NotificationEntry(
                id = "notif-3",
                title = "Investigation #1042 en cours (78%)",
                body = "Isolation partition bloquée sur payments-v2.",
                severity = IncidentSeverity.P3,
                environment = KexEnvironment.PROD_EU_WEST,
                timestampLabel = "Il y a 2m",
                isRead = true,
                deepLink = "kex://investigation/INV-1042?env=PROD-EU-WEST"
            )
        )
    }
}
