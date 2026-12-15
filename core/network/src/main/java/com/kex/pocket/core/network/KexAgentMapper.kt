package com.kex.pocket.core.network

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.ActivityEvent
import com.kex.pocket.core.model.AgentFocus
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AuditEntry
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
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PriorityAlert
import com.kex.pocket.core.model.TimelineEntry
import com.kex.pocket.core.model.TopologyGraph
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Traduit les DTO de Kex-anHarness vers les modèles d'écran de l'app.
 *
 * Règle : ce que le serveur ne fournit pas reste vide ou « — », jamais inventé. Pas de série
 * Kafka/CPU/DLQ dans la vue d'ensemble, pas de topologie d'incident : les graphes affichent
 * « Données insuffisantes ». Un état illisible devient indéterminé, pas sain.
 */
object KexAgentMapper {

    const val SUPERVISOR_AGENT_ID = "kex-supervision"
    private const val SUPERVISOR_NAME = "Kex-anHarness"
    private const val NOT_PROVIDED = "—"
    private val TIME_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())

    // ── Supervision ─────────────────────────────────────────────────────────────────────────────

    fun agentState(status: AgentStatusDto): AgentState = when {
        status.paused || status.state == "PAUSED" -> AgentState.PAUSED
        status.analysing || status.state == "ANALYSING" -> AgentState.INVESTIGATING
        status.state == "OPERATIONAL" -> AgentState.ACTIVE
        else -> AgentState.ERROR // DEGRADED, ERROR, UNKNOWN : rien ne permet de dire qu'il va bien.
    }

    fun healthStatus(dto: SupervisionOverviewDto): HealthStatus {
        val measured = dto.processesMonitored - dto.processesUnknown
        return when {
            dto.processesError > 0 -> HealthStatus.CRITICAL
            dto.processesWarning > 0 -> HealthStatus.DEGRADED
            measured <= 0 -> HealthStatus.INDETERMINATE
            dto.processesUnknown > 0 -> HealthStatus.DEGRADED
            else -> HealthStatus.HEALTHY
        }
    }

    /** Part des processus mesurés qui sont OK ; sans processus mesuré, l'anneau affiche « -- ». */
    fun healthScore(dto: SupervisionOverviewDto): Int {
        val measured = dto.processesMonitored - dto.processesUnknown
        if (measured <= 0) return 0
        return (dto.processesOk * 100.0 / measured).roundToInt().coerceIn(0, 100)
    }

    fun toOverview(dto: SupervisionOverviewDto, environment: KexEnvironment, nowEpochMs: Long): OverviewSnapshot {
        val state = agentState(dto.agent)
        val lastCycleMs = epochMs(dto.agent.lastCycleAt)
        return OverviewSnapshot(
            environment = environment,
            healthScore = healthScore(dto),
            healthStatus = healthStatus(dto),
            healthyApps = dto.processesOk,
            totalApps = dto.processesMonitored,
            activeAgents = if (state == AgentState.ACTIVE || state == AgentState.INVESTIGATING) 1 else 0,
            totalAgents = 1,
            openIncidents = dto.alerts.size,
            pendingApprovalsCount = dto.pendingApprovals,
            currentAgentFocus = agentFocus(dto, state, lastCycleMs),
            priorityAlert = priorityAlert(dto.alerts),
            kafkaLagSeries = unavailableSeries("kafka-lag", "Lag Kafka"),
            cpuSeries = unavailableSeries("cpu", "CPU"),
            dlqSeries = unavailableSeries("dlq", "DLQ"),
            recentActivity = activity(dto),
            agents = listOf(
                AgentSummary(
                    id = SUPERVISOR_AGENT_ID,
                    name = SUPERVISOR_NAME,
                    domain = "Supervision",
                    state = state,
                    activeSkill = dto.agent.mode,
                    mcpToolsCount = 0,
                    lastHeartbeatEpochMs = lastCycleMs ?: 0L
                )
            ),
            serverTimestampEpochMs = lastCycleMs ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs
        )
    }

    private fun agentFocus(dto: SupervisionOverviewDto, state: AgentState, lastCycleMs: Long?): AgentFocus {
        val topAlert = dto.alerts.firstOrNull()
        val nextDecision = dto.pending.firstOrNull()
        return AgentFocus(
            agentId = SUPERVISOR_AGENT_ID,
            agentName = SUPERVISOR_NAME,
            state = state,
            title = dto.agent.stateReason?.takeIf { it.isNotBlank() } ?: "Supervision ${state.label.lowercase()}",
            objective = dto.agent.mode?.let { "Mode $it" } ?: NOT_PROVIDED,
            latestConclusion = topAlert?.let { it.probableCause ?: it.analysis ?: it.title }
                ?: "Aucune alerte ouverte",
            nextStep = nextDecision?.let { it.action ?: it.objective } ?: "Prochain cycle d'analyse",
            // Un cycle terminé vaut 100 %, un cycle en cours 0 % : le serveur ne publie pas d'avancement.
            progressPercent = if (dto.agent.analysing || lastCycleMs == null) 0 else 100,
            investigationId = null
        )
    }

    private fun priorityAlert(alerts: List<AlertDto>): PriorityAlert? =
        alerts.firstOrNull { it.severity == "ERROR" || it.severity == "WARNING" }?.let {
            PriorityAlert(
                incidentId = it.id,
                severity = severity(it.severity),
                title = it.title ?: it.processName ?: it.id,
                subtitle = listOfNotNull(it.processName, "${it.occurrences} occurrence(s)").joinToString(" · ")
            )
        }

    private fun activity(dto: SupervisionOverviewDto): List<ActivityEvent> {
        val fromAlerts = dto.alerts.take(5).map {
            ActivityEvent(
                id = "alert-${it.id}",
                timeLabel = timeLabel(it.lastSeenAt),
                epistemicType = if (it.probableCause != null) EpistemicType.DIAGNOSTIC else EpistemicType.OBSERVATION,
                message = it.title ?: it.processName ?: it.id,
                deepLink = "kex://incidents/${it.id}"
            )
        }
        val fromDecisions = dto.pending.take(5).map {
            ActivityEvent(
                id = "decision-${it.id}",
                timeLabel = timeLabel(it.decidedAt),
                epistemicType = EpistemicType.RECOMMENDATION,
                message = it.action ?: it.objective ?: it.id,
                deepLink = "kex://actions/${it.id}"
            )
        }
        return fromDecisions + fromAlerts
    }

    private fun unavailableSeries(id: String, label: String) = MetricSeries(
        id = id,
        label = label,
        unit = "",
        currentValueLabel = NOT_PROVIDED,
        points = emptyList(),
        chartKind = MetricChartKind.LINE,
        accentKind = MetricAccentKind.CYAN
    )

    // ── Alertes → incidents ─────────────────────────────────────────────────────────────────────

    fun severity(processState: String?): IncidentSeverity = when (processState) {
        "ERROR" -> IncidentSeverity.P1
        "WARNING" -> IncidentSeverity.P2
        "OK" -> IncidentSeverity.P4
        else -> IncidentSeverity.P3 // UNKNOWN : ni critique affirmé, ni bénin.
    }

    fun toIncident(alert: AlertDto, environment: KexEnvironment, nowEpochMs: Long): Incident {
        val first = epochMs(alert.firstSeenAt)
        val last = epochMs(alert.lastSeenAt)
        return Incident(
            id = alert.id,
            numericCode = "#${alert.id.takeLast(6).uppercase()}",
            environment = environment,
            title = alert.title ?: alert.processName ?: alert.id,
            application = alert.processName ?: alert.processId ?: NOT_PROVIDED,
            component = alert.capability ?: alert.processId ?: NOT_PROVIDED,
            severity = severity(alert.severity),
            status = incidentStatus(alert),
            detectedAgoLabel = agoLabel(first, nowEpochMs),
            durationLabel = durationLabel(first, last ?: nowEpochMs),
            businessImpact = "${alert.occurrences} occurrence(s) sur ${alert.processName ?: "le processus"}",
            assignedAgent = SUPERVISOR_NAME,
            diagnosticSummary = alert.probableCause ?: alert.analysis ?: "Aucun diagnostic publié",
            diagnosticConfidence = percent(alert.confidence),
            impactSeries = unavailableSeries("impact-${alert.id}", "Impact"),
            topology = TopologyGraph(nodes = emptyList(), edges = emptyList()),
            evidences = evidences(alert),
            timeline = timeline(alert),
            linkedInvestigationId = null,
            linkedActionId = alert.pendingDecisionId,
            serverTimestampEpochMs = last ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs
        )
    }

    private fun incidentStatus(alert: AlertDto): IncidentStatus = when {
        alert.pendingDecisionId != null -> IncidentStatus.INVESTIGATING
        alert.decisionIds.isNotEmpty() -> IncidentStatus.MITIGATED
        else -> IncidentStatus.OPEN
    }

    private fun evidences(alert: AlertDto): List<EvidenceItem> {
        val evidenceStatus = when (alert.severity) {
            "ERROR" -> EvidenceStatus.ERROR
            "WARNING" -> EvidenceStatus.WARNING
            else -> EvidenceStatus.OK
        }
        return alert.observations.mapIndexed { idx, obs ->
            EvidenceItem(
                id = "${alert.id}-obs-$idx",
                toolName = obs.tool ?: NOT_PROVIDED,
                label = obs.label ?: "Observation ${idx + 1}",
                status = evidenceStatus,
                timestampLabel = timeLabel(alert.lastSeenAt),
                summary = obs.value ?: NOT_PROVIDED,
                rawJson = observationJson(obs)
            )
        }
    }

    private fun timeline(alert: AlertDto): List<TimelineEntry> = buildList {
        add(
            TimelineEntry(
                id = "${alert.id}-seen",
                epistemicType = EpistemicType.OBSERVATION,
                timestampLabel = timeLabel(alert.firstSeenAt),
                title = "Première détection",
                description = alert.title ?: alert.id
            )
        )
        alert.analysis?.let {
            add(
                TimelineEntry(
                    id = "${alert.id}-analysis",
                    epistemicType = EpistemicType.HYPOTHESIS,
                    timestampLabel = timeLabel(alert.lastSeenAt),
                    title = "Analyse",
                    description = it
                )
            )
        }
        alert.probableCause?.let {
            add(
                TimelineEntry(
                    id = "${alert.id}-cause",
                    epistemicType = EpistemicType.DIAGNOSTIC,
                    timestampLabel = timeLabel(alert.lastSeenAt),
                    title = "Cause probable",
                    description = it,
                    confidencePercent = alert.confidence?.let(::percent)
                )
            )
        }
        alert.recommendation?.let {
            add(
                TimelineEntry(
                    id = "${alert.id}-reco",
                    epistemicType = EpistemicType.RECOMMENDATION,
                    timestampLabel = timeLabel(alert.lastSeenAt),
                    title = "Recommandation",
                    description = it
                )
            )
        }
    }

    // ── Décisions → actions ─────────────────────────────────────────────────────────────────────

    /** N0–N1 faible, N2 modéré, N3 élevé ; non déclaré se traite comme élevé, jamais comme faible. */
    fun risk(level: String?): ActionRisk = when (level) {
        "N0", "N1" -> ActionRisk.LOW
        "N2" -> ActionRisk.MODERATE
        else -> ActionRisk.HIGH
    }

    fun lifecycle(decision: DecisionDto): ActionLifecycleSteps {
        val proposed = decision.decidedAt ?: ""
        val resolved = decision.resolvedAt
        val base = ActionLifecycleSteps(
            proposedAt = proposed,
            actorName = decision.resolvedBy,
            idempotencyKey = decision.correlationId
        )
        return when (decision.status) {
            "PENDING_APPROVAL" -> base
            "EXECUTED", "EXECUTED_UNVERIFIED", "VERIFICATION_UNKNOWN", "SIMULATED" ->
                base.copy(approvedAt = resolved ?: proposed, executedAt = resolved ?: proposed)
            "VERIFIED" ->
                base.copy(approvedAt = resolved ?: proposed, executedAt = resolved ?: proposed, verifiedAt = resolved)
            "VERIFICATION_FAILED", "FAILED" -> base.copy(
                approvedAt = resolved ?: proposed,
                failedAt = resolved ?: proposed,
                failureReason = decision.result
            )
            // REJECTED, EXPIRED, BLOCKED, et tout statut inconnu : l'action n'est plus à décider.
            else -> base.copy(rejectedAt = resolved ?: proposed, failureReason = decision.result ?: decision.status)
        }
    }

    fun toAction(
        decision: DecisionDto,
        riskLevels: Map<String, String?>,
        linkedAlertId: String?,
        environment: KexEnvironment,
        nowEpochMs: Long
    ): ActionProposal {
        val level = decision.capability?.let { riskLevels[it] }
        val expiresAt = epochMs(decision.expiresAt)
        return ActionProposal(
            id = decision.id,
            code = decision.capability ?: "DECISION",
            environment = environment,
            title = decision.action ?: decision.objective ?: decision.id,
            targetComponent = decision.processName ?: decision.processId ?: NOT_PROVIDED,
            reason = decision.objective ?: decision.context ?: NOT_PROVIDED,
            evidenceContext = decision.observations.joinToString("\n") { obs ->
                listOfNotNull(obs.label, obs.value, obs.tool?.let { "($it)" }).joinToString(" ")
            }.ifBlank { decision.context ?: NOT_PROVIDED },
            linkedIncidentId = linkedAlertId,
            diagnosticConfidence = percent(decision.confidence),
            expectedOutcome = decision.estimatedImpact ?: NOT_PROVIDED,
            risk = risk(level),
            riskSubtitle = level?.let { "Niveau $it" } ?: "Niveau non déclaré",
            requiredRole = "OPERATOR ou ADMIN",
            expiresInSeconds = expiresAt?.let { ((it - nowEpochMs) / 1000).toInt().coerceAtLeast(0) } ?: 0,
            lifecycle = lifecycle(decision),
            postVerificationSummary = decision.result,
            serverTimestampEpochMs = epochMs(decision.resolvedAt) ?: epochMs(decision.decidedAt) ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs
        )
    }

    fun toAuditEntry(entry: AuditEntryDto, environment: KexEnvironment): AuditEntry = AuditEntry(
        id = entry.id,
        timestampLabel = timeLabel(entry.at),
        actor = entry.actor ?: NOT_PROVIDED,
        environment = environment,
        actionCode = entry.action ?: NOT_PROVIDED,
        command = entry.reason ?: entry.decisionId ?: NOT_PROVIDED,
        outcome = entry.result ?: NOT_PROVIDED,
        isSuccess = isSuccessfulResult(entry.result),
        idempotencyKey = entry.correlationId ?: entry.id
    )

    /** Le résultat d'audit est du texte libre : on ne marque en échec que ce qui le dit. */
    fun isSuccessfulResult(result: String?): Boolean {
        if (result.isNullOrBlank()) return true
        val lower = result.lowercase()
        return FAILURE_WORDS.none { lower.contains(it) }
    }

    private val FAILURE_WORDS = listOf("échec", "echec", "fail", "refus", "reject", "erreur", "error", "expir")

    // ── Enquêtes ────────────────────────────────────────────────────────────────────────────────

    fun investigationStatus(state: String): InvestigationStatus = when (state) {
        "INGESTED", "TRIAGED" -> InvestigationStatus.QUEUED
        "AWAITING_APPROVAL", "CONFIRMING" -> InvestigationStatus.WAITING_APPROVAL
        "CLOSED" -> InvestigationStatus.COMPLETED
        "VERIFICATION_FAILED", "ESCALATED" -> InvestigationStatus.FAILED
        "CANCELLED" -> InvestigationStatus.INTERRUPTED
        else -> InvestigationStatus.RUNNING
    }

    fun toInvestigation(summary: InvestigationSummaryDto, environment: KexEnvironment, nowEpochMs: Long): Investigation {
        val name = text(summary.alertName) ?: summary.id
        val status = investigationStatus(summary.state)
        return Investigation(
            id = summary.id,
            numericCode = summary.id,
            environment = environment,
            title = name,
            objective = name,
            application = text(summary.source) ?: NOT_PROVIDED,
            skillName = "Enquête Kex",
            status = status,
            startedAtLabel = timeLabel(summary.createdAt),
            durationLabel = durationLabel(epochMs(summary.createdAt), epochMs(summary.updatedAt) ?: nowEpochMs),
            progressPercent = if (status == InvestigationStatus.COMPLETED) 100 else null,
            mcpTools = emptyList(),
            steps = emptyList(),
            conclusion = summary.diagnosis,
            linkedIncidentId = null,
            linkedActionId = null,
            serverTimestampEpochMs = epochMs(summary.updatedAt) ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs
        )
    }

    fun toInvestigation(detail: InvestigationDto, environment: KexEnvironment, nowEpochMs: Long): Investigation {
        val name = text(detail.alert?.get("alert_name")) ?: detail.id
        val status = investigationStatus(detail.state)
        val steps = detail.observations.mapIndexed { idx, obs ->
            InvestigationStep(
                id = obs.evidenceId ?: "${detail.id}-obs-$idx",
                index = idx + 1,
                title = obs.tool ?: "Appel d'outil ${idx + 1}",
                state = when (obs.status) {
                    "SUCCESS" -> InvestigationStepState.DONE
                    "ERROR", "REFUSED" -> InvestigationStepState.FAILED
                    else -> InvestigationStepState.PENDING
                },
                durationLabel = null,
                progressPercent = null,
                mcpTool = obs.tool ?: NOT_PROVIDED,
                summary = listOfNotNull(obs.source, obs.stopReason, if (obs.measured) "mesuré" else null)
                    .joinToString(" · ").ifBlank { NOT_PROVIDED },
                rawOutput = obs.toString()
            )
        }
        val conclusion = detail.diagnosis
            ?: detail.hypotheses.maxByOrNull { it.confidenceScore ?: -1.0 }?.statement
        return Investigation(
            id = detail.id,
            numericCode = detail.id,
            environment = environment,
            title = name,
            objective = text(detail.alert?.get("objective")) ?: name,
            application = text(detail.alert?.get("source")) ?: NOT_PROVIDED,
            skillName = "Enquête Kex",
            status = status,
            startedAtLabel = timeLabel(detail.createdAt),
            durationLabel = durationLabel(epochMs(detail.createdAt), epochMs(detail.updatedAt) ?: nowEpochMs),
            progressPercent = if (status == InvestigationStatus.COMPLETED) 100 else null,
            mcpTools = steps.map { it.mcpTool }.filter { it != NOT_PROVIDED }.distinct(),
            steps = steps,
            conclusion = conclusion,
            linkedIncidentId = text(detail.alert?.get("incident_id")),
            linkedActionId = null,
            serverTimestampEpochMs = epochMs(detail.updatedAt) ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs
        )
    }

    // ── Utilitaires ─────────────────────────────────────────────────────────────────────────────

    fun epochMs(iso: String?): Long? = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

    private fun timeLabel(iso: String?): String =
        epochMs(iso)?.let { TIME_FORMAT.format(Instant.ofEpochMilli(it)) } ?: NOT_PROVIDED

    private fun agoLabel(fromMs: Long?, nowMs: Long): String =
        fromMs?.let { "il y a ${humanDuration(nowMs - it)}" } ?: NOT_PROVIDED

    private fun durationLabel(fromMs: Long?, toMs: Long): String =
        fromMs?.let { humanDuration(toMs - it) } ?: NOT_PROVIDED

    private fun humanDuration(ms: Long): String {
        val d = Duration.ofMillis(ms.coerceAtLeast(0))
        return when {
            d.toDays() > 0 -> "${d.toDays()} j"
            d.toHours() > 0 -> "${d.toHours()} h ${d.toMinutesPart()} min"
            d.toMinutes() > 0 -> "${d.toMinutes()} min"
            else -> "${d.seconds} s"
        }
    }

    private fun percent(confidence: Double?): Int =
        confidence?.let { (if (it <= 1.0) it * 100 else it).roundToInt().coerceIn(0, 100) } ?: 0

    private fun text(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun observationJson(obs: ObservationDto): String =
        "{\"label\":${quote(obs.label)},\"value\":${quote(obs.value)},\"tool\":${quote(obs.tool)}}"

    private fun quote(value: String?): String =
        value?.let { JsonPrimitive(it).toString() } ?: "null"
}
