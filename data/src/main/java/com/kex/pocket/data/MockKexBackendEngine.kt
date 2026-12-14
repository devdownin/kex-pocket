package com.kex.pocket.data

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.database.UserPreferencesStore
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.ActivityEvent
import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentFocus
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AgentRecommendationCta
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ComparisonRow
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.EpistemicBlockData
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.EvidenceItem
import com.kex.pocket.core.model.EvidenceStatus
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.MetricAccentKind
import com.kex.pocket.core.model.MetricChartKind
import com.kex.pocket.core.model.MetricSeries
import com.kex.pocket.core.model.NotificationEntry
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PriorityAlert
import com.kex.pocket.core.model.QuickPrompt
import com.kex.pocket.core.model.SseEvent
import com.kex.pocket.core.model.TimelineEntry
import com.kex.pocket.core.model.TopologyEdge
import com.kex.pocket.core.model.TopologyGraph
import com.kex.pocket.core.model.TopologyNode
import com.kex.pocket.core.model.TopologyNodeState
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
import kotlin.math.sin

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

                // Live telemetry micro-updates for sparklines & active investigation progress
                _overviews.update { map ->
                    map.mapValues { (env, snap) ->
                        val wave = sin(tick * 0.7).toFloat()
                        val nextProgress = if (snap.currentAgentFocus.state == AgentState.INVESTIGATING) {
                            val base = snap.currentAgentFocus.progressPercent
                            if (base >= 94) 72 else base + 2
                        } else {
                            snap.currentAgentFocus.progressPercent
                        }
                        val nextLag = (snap.kafkaLagSeries.points.drop(1) +
                            (snap.kafkaLagSeries.points.last() + wave * 0.6f).coerceIn(2f, 16f))
                        val nextCpu = (snap.cpuSeries.points.drop(1) +
                            (snap.cpuSeries.points.last() + wave * 3.5f).coerceIn(25f, 88f))
                        val nextDlq = (snap.dlqSeries.points.drop(1) +
                            (snap.dlqSeries.points.last() + wave * 0.4f).coerceIn(1f, 12f))

                        snap.copy(
                            currentAgentFocus = snap.currentAgentFocus.copy(progressPercent = nextProgress),
                            kafkaLagSeries = snap.kafkaLagSeries.copy(points = nextLag),
                            cpuSeries = snap.cpuSeries.copy(points = nextCpu),
                            dlqSeries = snap.dlqSeries.copy(points = nextDlq),
                            serverTimestampEpochMs = now,
                            fetchedAtEpochMs = now
                        )
                    }
                }

                // Update live step 4 progress on Investigation #1042
                _investigations.update { list ->
                    list.map { inv ->
                        if (inv.id == "INV-1042" && inv.status == InvestigationStatus.RUNNING) {
                            val updatedSteps = inv.steps.map { step ->
                                if (step.state == InvestigationStepState.RUNNING) {
                                    val next = ((step.progressPercent ?: 78) + 2).let { if (it > 96) 76 else it }
                                    step.copy(progressPercent = next)
                                } else {
                                    step
                                }
                            }
                            val activePct = updatedSteps.firstOrNull { it.state == InvestigationStepState.RUNNING }?.progressPercent
                            inv.copy(steps = updatedSteps, progressPercent = activePct ?: inv.progressPercent)
                        } else {
                            inv
                        }
                    }
                }

                // Decrement pending action countdowns
                _actions.update { list ->
                    list.map { act ->
                        if (act.lifecycle.isPendingDecision && act.expiresInSeconds > 10) {
                            act.copy(expiresInSeconds = act.expiresInSeconds - 3)
                        } else {
                            act
                        }
                    }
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
                val activeCount = updatedAgents.count { it.state != AgentState.PAUSED && it.state != AgentState.ERROR }
                snap.copy(agents = updatedAgents, activeAgents = activeCount)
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
                InvestigationStep("s1", 1, "Collecte métriques", InvestigationStepState.DONE, "0.6s", 100, "prometheus-prod", "Métriques collectées", """{"status":"ok"}"""),
                InvestigationStep("s2", 2, "Corrélation logs & traces", InvestigationStepState.RUNNING, null, 20, "k8s-logs", "Analyse en cours", """{"running":true}"""),
                InvestigationStep("s3", 3, "Formulation recommandation", InvestigationStepState.PENDING, null, null, "harness-planner", "En attente", "{}")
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

            // Improve system health score in Overview after successful verified action
            _overviews.update { map ->
                val snap = map[target.environment] ?: return@update map
                map + (target.environment to snap.copy(
                    healthScore = (snap.healthScore + 11).coerceAtMost(99),
                    healthStatus = HealthStatus.HEALTHY,
                    pendingApprovalsCount = (snap.pendingApprovalsCount - 1).coerceAtLeast(0),
                    recentActivity = listOf(
                        ActivityEvent(
                            id = "act-evt-${System.currentTimeMillis()}",
                            timeLabel = verifyTime,
                            epistemicType = EpistemicType.VERIFIED,
                            message = "${target.title} vérifiée avec succès",
                            deepLink = "kex://action/${target.id}?env=${target.environment.code}"
                        )
                    ) + snap.recentActivity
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
        reason: String?
    ): Result<Unit> {
        val prefs = preferencesStore.preferences.first()
        val target = _actions.value.firstOrNull { it.id == actionId }
            ?: return Result.failure(IllegalArgumentException("Action introuvable : $actionId"))

        if (_connectionState.value == ConnectionState.OFFLINE) {
            return Result.failure(IllegalStateException("Mode hors ligne actif."))
        }
        val nowLabel = currentTimeLabel()
        _actions.update { list ->
            list.map { act ->
                if (act.id == actionId) {
                    act.copy(
                        lifecycle = act.lifecycle.copy(
                            rejectedAt = nowLabel,
                            failureReason = reason ?: "Refusée par l'opérateur @vous",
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

        private fun seedOverviews(): Map<KexEnvironment, OverviewSnapshot> {
            val now = System.currentTimeMillis()
            val prod = OverviewSnapshot(
                environment = KexEnvironment.PROD_EU_WEST,
                healthScore = 86,
                healthStatus = HealthStatus.DEGRADED,
                healthyApps = 24,
                totalApps = 25,
                activeAgents = 4,
                totalAgents = 4,
                openIncidents = 4,
                pendingApprovalsCount = 1,
                currentAgentFocus = AgentFocus(
                    agentId = "kex-core-01",
                    agentName = "Kex-Core",
                    state = AgentState.INVESTIGATING,
                    title = "Kafka Lag Investigation",
                    objective = "Identifier la cause du lag Kafka sur le flux payments-v2.",
                    latestConclusion = "Saturation consumer group-3 liée à un lock PostgreSQL",
                    nextStep = "Isolation partition 3 & validation bascule Broker #3",
                    progressPercent = 72,
                    investigationId = "INV-1042"
                ),
                priorityAlert = PriorityAlert(
                    incidentId = "INC-204",
                    severity = IncidentSeverity.P1,
                    title = "ALERTE PRIORITAIRE",
                    subtitle = "Kafka lag spike on payments-v2 (12.4M lag)"
                ),
                kafkaLagSeries = MetricSeries(
                    id = "kafka_lag",
                    label = "Kafka lag",
                    unit = "M",
                    currentValueLabel = "12.4M",
                    points = listOf(4.2f, 5.1f, 6.8f, 9.4f, 8.2f, 11.1f, 12.4f, 11.9f),
                    chartKind = MetricChartKind.BARS,
                    accentKind = MetricAccentKind.CYAN
                ),
                cpuSeries = MetricSeries(
                    id = "cpu",
                    label = "CPU",
                    unit = "%",
                    currentValueLabel = "64%",
                    points = listOf(41f, 44f, 52f, 49f, 58f, 61f, 64f),
                    chartKind = MetricChartKind.LINE,
                    accentKind = MetricAccentKind.EMERALD
                ),
                dlqSeries = MetricSeries(
                    id = "dlq",
                    label = "DLQ",
                    unit = "k",
                    currentValueLabel = "3.2k",
                    points = listOf(0.8f, 1.1f, 0.9f, 2.4f, 1.7f, 2.9f, 3.2f),
                    chartKind = MetricChartKind.BARS,
                    accentKind = MetricAccentKind.CRIMSON
                ),
                recentActivity = listOf(
                    ActivityEvent("ev-1", "08:42", EpistemicType.VERIFIED, "Purge DLQ notif-retry réussie (lag 0)", "kex://action/ACT-892?env=PROD-EU-WEST"),
                    ActivityEvent("ev-2", "08:36", EpistemicType.DIAGNOSTIC, "Lock exclusif identifié sur payments-db-01", "kex://incident/INC-204?env=PROD-EU-WEST"),
                    ActivityEvent("ev-3", "08:20", EpistemicType.OBSERVATION, "Déploiement core-api v4.2 détecté", null)
                ),
                agents = listOf(
                    AgentSummary("kex-core-01", "Kex-Core", "Kafka & Payments", AgentState.INVESTIGATING, "KafkaDiagnosisSkill", 6, now),
                    AgentSummary("kex-db-02", "Kex-DB", "PostgreSQL Guard", AgentState.ACTIVE, "LockWatcherSkill", 4, now),
                    AgentSummary("kex-net-03", "Kex-Edge", "API Gateway", AgentState.ACTIVE, "LatencyProbeSkill", 5, now),
                    AgentSummary("kex-sec-04", "Kex-Audit", "Governance & RBAC", AgentState.ACTIVE, "AuditVerifierSkill", 3, now)
                ),
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now
            )

            val recette = prod.copy(
                environment = KexEnvironment.RECETTE,
                healthScore = 94,
                healthStatus = HealthStatus.HEALTHY,
                healthyApps = 18,
                totalApps = 18,
                openIncidents = 1,
                pendingApprovalsCount = 0,
                priorityAlert = null,
                currentAgentFocus = prod.currentAgentFocus.copy(
                    state = AgentState.ACTIVE,
                    title = "Veille continue Recette",
                    progressPercent = 100
                )
            )

            val dev = prod.copy(
                environment = KexEnvironment.DEV,
                healthScore = 98,
                healthStatus = HealthStatus.HEALTHY,
                healthyApps = 12,
                totalApps = 12,
                openIncidents = 0,
                pendingApprovalsCount = 0,
                priorityAlert = null,
                currentAgentFocus = prod.currentAgentFocus.copy(
                    state = AgentState.ACTIVE,
                    title = "Veille nominale Dev",
                    progressPercent = 100
                )
            )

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
                numericCode = "INCIDENT #204",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Kafka lag spike on payments-v2",
                application = "payments-v2",
                component = "Partition 3 · payments-db-01",
                severity = IncidentSeverity.P1,
                status = IncidentStatus.INVESTIGATING,
                detectedAgoLabel = "Détecté il y a 14m",
                durationLabel = "Durée: 11m",
                businessImpact = "12.4M messages en attente (Risque DLQ) · 18% des paiements ralentis",
                assignedAgent = "Kex-Core · Diagnostic prêt",
                diagnosticSummary = "Partition 3 bloquée suite à un verrou exclusif long sur payments-db-01 empêchant le commit d'offset du consumer group.",
                diagnosticConfidence = 94,
                impactSeries = MetricSeries(
                    id = "inc204_lag",
                    label = "Lag payments-v2",
                    unit = "M",
                    currentValueLabel = "12.4M msg",
                    points = listOf(1.2f, 2.8f, 5.4f, 8.9f, 11.2f, 12.4f),
                    chartKind = MetricChartKind.LINE,
                    accentKind = MetricAccentKind.CRIMSON
                ),
                topology = TopologyGraph(
                    nodes = listOf(
                        TopologyNode("n1", "Kafka P3", "12.4M lag", TopologyNodeState.WARNING, "3", 0.18f, 0.72f),
                        TopologyNode("n2", "Consumer #3", "Rebalance stalled", TopologyNodeState.WARNING, "CG-3", 0.45f, 0.54f),
                        TopologyNode("n3", "payments-api", "Nominal 99.8%", TopologyNodeState.HEALTHY, "OK", 0.78f, 0.28f),
                        TopologyNode("n4", "payments-db-01", "Lock exclusif PID 44812", TopologyNodeState.CRITICAL, "LOCK", 0.78f, 0.76f)
                    ),
                    edges = listOf(
                        TopologyEdge("n1", "n2", TopologyNodeState.WARNING),
                        TopologyEdge("n2", "n3", TopologyNodeState.HEALTHY),
                        TopologyEdge("n2", "n4", TopologyNodeState.CRITICAL)
                    )
                ),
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
                fetchedAtEpochMs = now
            )

            val inc205 = inc204.copy(
                id = "INC-205",
                numericCode = "INCIDENT #205",
                title = "Latence élevée sur billing-worker",
                application = "billing-worker",
                component = "Pool HTTP",
                severity = IncidentSeverity.P2,
                status = IncidentStatus.OPEN,
                detectedAgoLabel = "Détecté il y a 28m",
                durationLabel = "Durée: 28m",
                businessImpact = "Délai d'émission des factures PDF passé de 2s à 9s",
                assignedAgent = "Kex-Edge · En veille",
                linkedInvestigationId = "INV-1041",
                linkedActionId = null
            )

            val inc206 = inc204.copy(
                id = "INC-206",
                numericCode = "INCIDENT #206",
                title = "Saturation cache Redis sessions",
                application = "auth-gateway",
                component = "redis-eu-02",
                severity = IncidentSeverity.P2,
                status = IncidentStatus.OPEN,
                detectedAgoLabel = "Détecté il y a 42m",
                durationLabel = "Durée: 42m",
                businessImpact = "Taux d'éviction LRU à 14% (aucune coupure utilisateur)",
                assignedAgent = "Kex-DB · Observation",
                linkedInvestigationId = null,
                linkedActionId = null
            )

            val inc207 = inc204.copy(
                id = "INC-207",
                numericCode = "INCIDENT #207",
                title = "Pic de retry webhook partenaires",
                application = "webhook-dispatcher",
                component = "partner-egress",
                severity = IncidentSeverity.P2,
                status = IncidentStatus.MITIGATED,
                detectedAgoLabel = "Détecté il y a 1h",
                durationLabel = "Durée: 18m",
                businessImpact = "Backoff exponentiel actif ; file résorbée à 92%",
                assignedAgent = "Kex-Edge · Atténué",
                linkedInvestigationId = null,
                linkedActionId = null
            )

            val inc200 = inc204.copy(
                id = "INC-200",
                numericCode = "INCIDENT #200",
                title = "Engorgement DLQ notif-retry",
                application = "notification-svc",
                component = "notif-retry",
                severity = IncidentSeverity.P3,
                status = IncidentStatus.RESOLVED,
                detectedAgoLabel = "Résolu il y a 25m",
                durationLabel = "Durée: 9m",
                businessImpact = "Retard temporaire des emails de confirmation (résolu via ACT-892)",
                assignedAgent = "Kex-Core · Vérifié",
                linkedInvestigationId = "INV-1039",
                linkedActionId = "ACT-892"
            )

            val incRecette = inc205.copy(
                id = "INC-301",
                numericCode = "INCIDENT #301",
                environment = KexEnvironment.RECETTE,
                title = "Timeout sandbox PSP Recette",
                application = "payments-sandbox",
                businessImpact = "Tests de charge recette ralentis (+400ms)"
            )

            return listOf(inc204, inc205, inc206, inc207, inc200, incRecette)
        }

        private fun seedAgentMessages(): List<AgentMessage> {
            val evidences = seedIncidents().first().evidences
            return listOf(
                AgentMessage(
                    id = "msg-hero-1",
                    isFromUser = false,
                    senderLabel = "Rich structured response",
                    timestampLabel = "08:42",
                    showHeroAiCube = true,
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

        private fun seedInvestigations(): List<Investigation> {
            val now = System.currentTimeMillis()
            val inv1042 = Investigation(
                id = "INV-1042",
                numericCode = "#1042",
                environment = KexEnvironment.PROD_EU_WEST,
                title = "Investigation #1042 — Kafka Lag",
                objective = "Identifier la cause racine du lag Kafka sur payments-v2 et préparer une remédiation réversible.",
                application = "payments-v2",
                skillName = "KafkaDiagnosisSkill",
                status = InvestigationStatus.RUNNING,
                startedAtLabel = "08:34",
                durationLabel = "8m 12s",
                progressPercent = 78,
                mcpTools = listOf("kafka-explorer", "prometheus-prod", "postgres-mcp"),
                steps = listOf(
                    InvestigationStep("s1", 1, "Collecte métriques Kafka", InvestigationStepState.DONE, "1.2s", 100, "kafka-explorer", "Lag de 12.4M isolé sur Partition 3.", """{"partition":3,"lag":12418902}"""),
                    InvestigationStep("s2", 2, "Analyse lag consommateur", InvestigationStepState.DONE, "0.8s", 100, "prometheus-prod", "Consumer group-3 bloqué en boucle de rebalance.", """{"consumer_group":"payments-v2-cg","state":"PreparingRebalance"}"""),
                    InvestigationStep("s3", 3, "Requêtes MCP Base de données", InvestigationStepState.DONE, "2.4s", 100, "postgres-mcp", "Lock exclusif PID 44812 identifié sur payments-db-01.", """{"pid":44812,"lock":"AccessExclusiveLock","table":"settlements"}"""),
                    InvestigationStep("s4", 4, "Isolation partition bloquée", InvestigationStepState.RUNNING, null, 78, "kafka-explorer", "Validation du plan de bascule sur Broker #3 sans perte.", """{"target_broker":3,"dry_run":"in_progress","progress":78}"""),
                    InvestigationStep("s5", 5, "Formulation action corrective", InvestigationStepState.PENDING, null, null, "harness-planner", "En attente de la fin de l'isolation.", """{"status":"pending"}""")
                ),
                conclusion = null,
                linkedIncidentId = "INC-204",
                linkedActionId = "ACT-901",
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now
            )

            val inv1041 = inv1042.copy(
                id = "INV-1041",
                numericCode = "#1041",
                title = "Investigation #1041 — Validation bascule",
                objective = "Attente d'approbation humaine pour la bascule Broker #3.",
                status = InvestigationStatus.WAITING_APPROVAL,
                durationLabel = "6m 04s",
                progressPercent = 90,
                conclusion = "Action ACT-901 prête pour validation SRE Admin."
            )

            val inv1040 = inv1042.copy(
                id = "INV-1040",
                numericCode = "#1040",
                title = "Investigation #1040 — Latence Redis",
                objective = "Vérifier l'éviction mémoire sur redis-eu-02.",
                application = "auth-gateway",
                skillName = "CacheHealthSkill",
                status = InvestigationStatus.QUEUED,
                durationLabel = "En file",
                progressPercent = null,
                conclusion = null
            )

            val inv1039 = inv1042.copy(
                id = "INV-1039",
                numericCode = "#1039",
                title = "Investigation #1039 — Purge DLQ notif-retry",
                objective = "Analyser les messages bloqués en DLQ et valider la purge.",
                application = "notification-svc",
                skillName = "DlqRecoverySkill",
                status = InvestigationStatus.COMPLETED,
                durationLabel = "4m 18s",
                progressPercent = 100,
                steps = inv1042.steps.map { it.copy(state = InvestigationStepState.DONE, durationLabel = "1.1s", progressPercent = 100) },
                conclusion = "DLQ purgée après replay sécurisé ; 0 message perdu."
            )

            val inv1038 = inv1042.copy(
                id = "INV-1038",
                numericCode = "#1038",
                title = "Investigation #1038 — Audit Read-Replica",
                objective = "Diagnostic du refus IAM sur aws-rds Read-Replica.",
                application = "reporting-db",
                skillName = "RdsFailoverSkill",
                status = InvestigationStatus.FAILED,
                durationLabel = "1m 42s",
                progressPercent = 40,
                steps = inv1042.steps.mapIndexed { i, step ->
                    when (i) {
                        0 -> step.copy(state = InvestigationStepState.DONE)
                        1 -> step.copy(state = InvestigationStepState.FAILED, summary = "Timeout serveur MCP aws-rds (HTTP 504)")
                        else -> step.copy(state = InvestigationStepState.PENDING)
                    }
                },
                conclusion = "Échec d'accès au serveur MCP aws-rds. Vous pouvez relancer l'investigation."
            )

            val inv1037 = inv1042.copy(
                id = "INV-1037",
                numericCode = "#1037",
                title = "Investigation #1037 — Fenêtre maintenance",
                objective = "Analyse trafic ingress interrompue par l'opérateur.",
                application = "edge-proxy",
                skillName = "IngressProbeSkill",
                status = InvestigationStatus.INTERRUPTED,
                durationLabel = "2m 05s",
                progressPercent = 55,
                conclusion = "Interrompue manuellement par @vous."
            )

            val invRecette = inv1039.copy(
                id = "INV-2010",
                numericCode = "#2010",
                environment = KexEnvironment.RECETTE,
                title = "Investigation #2010 — Sandbox Recette"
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
                expiresInSeconds = 435,
                lifecycle = ActionLifecycleSteps(proposedAt = "08:40"),
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now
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
                expiresInSeconds = 0,
                lifecycle = ActionLifecycleSteps(
                    proposedAt = "08:18",
                    approvedAt = "08:20",
                    executedAt = "08:21",
                    verifiedAt = "08:24",
                    actorName = "@vous",
                    idempotencyKey = "kex-892-done"
                ),
                postVerificationSummary = "Lag retombé à 0 msg à 08:24 · Validé par @vous",
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now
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
                expiresInSeconds = 0,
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
                serverTimestampEpochMs = now,
                fetchedAtEpochMs = now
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
                title = "P1 · Kafka lag spike on payments-v2",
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
