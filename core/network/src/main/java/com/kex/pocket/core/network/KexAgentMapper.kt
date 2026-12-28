package com.kex.pocket.core.network

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.AgentPerformance
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AlertWindow
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.DocFreshnessBadge
import com.kex.pocket.core.model.DocFreshnessStatus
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
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PredictedBreach
import com.kex.pocket.core.model.ProcessCounts
import com.kex.pocket.core.model.ProcessState
import com.kex.pocket.core.model.ProcessTile
import com.kex.pocket.core.model.TimelineEntry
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
 * Règle : ce que le serveur ne fournit pas reste nul, vide ou « — », jamais inventé ni ramené à
 * zéro. Un état illisible devient indéterminé, pas sain.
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

    fun processState(state: String?): ProcessState = when (state) {
        "OK" -> ProcessState.OK
        "WARNING" -> ProcessState.WARNING
        "ERROR" -> ProcessState.ERROR
        else -> ProcessState.UNKNOWN
    }

    fun toOverview(
        dto: SupervisionOverviewDto,
        environment: KexEnvironment,
        nowEpochMs: Long,
        history: SupervisionHistoryDto? = null,
        breaches: ForecastBreachesDto? = null,
        docFreshness: List<DocFreshnessReadingDto>? = null
    ): OverviewSnapshot {
        val state = agentState(dto.agent)
        val lastCycleMs = epochMs(dto.agent.lastCycleAt)
        return OverviewSnapshot(
            environment = environment,
            healthStatus = healthStatus(dto),
            pendingApprovalsCount = dto.pendingApprovals,
            agents = listOf(
                AgentSummary(
                    id = SUPERVISOR_AGENT_ID,
                    name = SUPERVISOR_NAME,
                    domain = "Supervision",
                    state = state,
                    activeSkill = dto.agent.mode,
                    mcpToolsCount = 0,
                    lastHeartbeatEpochMs = lastCycleMs ?: 0L,
                    stateReason = dto.agent.stateReason?.takeIf { it.isNotBlank() }
                )
            ),
            serverTimestampEpochMs = lastCycleMs ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs,
            processCounts = ProcessCounts(
                error = dto.processesError,
                warning = dto.processesWarning,
                unknown = dto.processesUnknown,
                ok = dto.processesOk
            ),
            processes = processTiles(dto, history),
            alerts = dto.alerts.map(::alertWindow).sortedWith(ALERT_ORDER),
            nextDecisionTitle = dto.pending.firstOrNull()?.let { it.action ?: it.objective },
            predictedBreaches = predictedBreaches(breaches),
            staleDocsCount = staleDocsCount(docFreshness)
        )
    }

    /** Ne retient que les dépassements prédits ACTIVE sur un relevé complet et non tronqué. */
    fun predictedBreaches(dto: ForecastBreachesDto?): List<PredictedBreach> =
        if (dto == null || dto.unavailable != null || dto.truncated || dto.coverage?.complete != true) {
            emptyList()
        } else {
            dto.data.orEmpty().mapNotNull { row ->
                val threshold = row.threshold
                val seriesId = threshold?.seriesId?.takeIf { it.isNotBlank() }
                val limit = threshold?.threshold?.takeIf { it.isFinite() }
                if (threshold != null && threshold.breached && threshold.visibility == "ACTIVE" &&
                    seriesId != null && limit != null
                ) {
                    PredictedBreach(
                        seriesId = seriesId,
                        metricId = row.metricId?.takeIf { it.isNotBlank() },
                        environment = row.environment?.takeIf { it.isNotBlank() },
                        direction = threshold.direction ?: "ABOVE",
                        threshold = limit,
                        windowEndEpochMs = row.windowEndAt
                    )
                } else {
                    null
                }
            }
        }

    fun docFreshnessStatus(raw: String?): DocFreshnessStatus = when (raw) {
        "FRESH" -> DocFreshnessStatus.FRESH
        "STALE" -> DocFreshnessStatus.STALE
        "MISSING" -> DocFreshnessStatus.MISSING
        else -> DocFreshnessStatus.UNKNOWN
    }

    fun docFreshnessBadge(dto: DocFreshnessHintDto?): DocFreshnessBadge? = dto?.let {
        DocFreshnessBadge(
            componentId = it.componentId?.takeIf { id -> id.isNotBlank() },
            status = docFreshnessStatus(it.status),
            reason = it.reason?.takeIf { r -> r.isNotBlank() }
        )
    }

    fun staleDocsCount(readings: List<DocFreshnessReadingDto>?): Int =
        readings.orEmpty().count {
            val status = docFreshnessStatus(it.status)
            status == DocFreshnessStatus.STALE || status == DocFreshnessStatus.MISSING
        }

    /** Les plus graves d'abord, puis l'ordre alphabétique : une tuile ne change pas de place sans raison. */
    private fun processTiles(dto: SupervisionOverviewDto, history: SupervisionHistoryDto?): List<ProcessTile> {
        val worstAlert = dto.alerts.groupBy { it.processId }.mapValues { (_, alerts) -> alerts.minBy { severity(it.severity) } }
        return dto.processes.map { process ->
            ProcessTile(
                id = process.processId,
                name = process.name ?: process.processId,
                state = processState(process.state),
                delayMillis = process.delayMillis,
                alertId = worstAlert[process.processId]?.id,
                history = historyOf(process.processId, history)
            )
        }.sortedWith(compareBy({ it.state }, { it.name.lowercase() }))
    }

    fun toPerformance(dto: AgentPerformanceDto) = AgentPerformance(
        cycles = dto.cycles,
        cyclesFailed = dto.cyclesFailed,
        averageCycleMillis = dto.averageCycleMillis,
        decisionsTaken = dto.decisionsTaken,
        autonomousDecisions = dto.autonomousDecisions,
        humanApprovals = dto.humanApprovals,
        humanRejections = dto.humanRejections,
        relevanceRate = dto.relevanceRate,
        averageResolutionMillis = dto.averageResolutionMillis,
        actionsExecuted = dto.actionsExecuted,
        actionsFailed = dto.actionsFailed,
        actionsBlocked = dto.actionsBlocked,
        approvalsExpired = dto.approvalsExpired,
        actionsSimulated = dto.actionsSimulated
    )

    /** Toutes les séries partagent les colonnes des cycles : un cycle manquant garde sa place, vide. */
    private fun historyOf(processId: String, history: SupervisionHistoryDto?): List<HistoryPoint> {
        val points = history?.processes?.firstOrNull { it.processId == processId }?.points.orEmpty().associateBy { it.cycleId }
        if (points.isEmpty()) return emptyList()
        return history?.cycles.orEmpty().mapNotNull { cycle ->
            val point = points[cycle.id]
            epochMs(cycle.at)?.let { at ->
                HistoryPoint(atEpochMs = at, state = point?.let { processState(it.state) }, delayMillis = point?.delayMillis)
            }
        }
    }

    private fun alertWindow(alert: AlertDto) = AlertWindow(
        incidentId = alert.id,
        severity = severity(alert.severity),
        title = alert.title ?: alert.processName ?: alert.id,
        processName = alert.processName ?: alert.processId ?: NOT_PROVIDED,
        occurrences = alert.occurrences,
        firstSeenEpochMs = epochMs(alert.firstSeenAt),
        lastSeenEpochMs = epochMs(alert.lastSeenAt),
        needsDecision = alert.pendingDecisionId != null
    )

    private val ALERT_ORDER: Comparator<AlertWindow> =
        compareBy<AlertWindow> { it.severity }.thenByDescending { it.lastSeenEpochMs ?: 0L }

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
            businessImpact = alert.analysis?.takeIf { alert.probableCause != null } ?: NOT_PROVIDED,
            assignedAgent = SUPERVISOR_NAME,
            diagnosticSummary = alert.probableCause ?: alert.analysis ?: "Aucun diagnostic publié",
            diagnosticConfidence = percent(alert.confidence),
            evidences = evidences(alert),
            timeline = timeline(alert),
            linkedInvestigationId = null,
            linkedActionId = alert.pendingDecisionId,
            serverTimestampEpochMs = last ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs,
            firstSeenEpochMs = first,
            lastSeenEpochMs = last,
            occurrences = alert.occurrences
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
                    confidencePercent = percent(alert.confidence)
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

    fun riskLevel(level: String?): Int? = RISK_LEVELS.indexOf(level).takeIf { it >= 0 }

    private val RISK_LEVELS = listOf("N0", "N1", "N2", "N3")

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
            else -> base.copy(rejectedAt = resolved ?: proposed, failureReason = decision.result ?: refusalLabel(decision.status))
        }
    }

    private fun refusalLabel(status: String): String = when (status) {
        "REJECTED" -> "Rejetée"
        "EXPIRED" -> "Expirée sans décision"
        "BLOCKED" -> "Bloquée par la politique"
        else -> status
    }

    fun toAction(
        decision: DecisionDto,
        riskLevels: Map<String, String?>,
        linkedAlertId: String?,
        environment: KexEnvironment,
        nowEpochMs: Long
    ): ActionProposal {
        val level = decision.capability?.let { riskLevels[it] }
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
            lifecycle = lifecycle(decision),
            postVerificationSummary = decision.result,
            serverTimestampEpochMs = epochMs(decision.resolvedAt) ?: epochMs(decision.decidedAt) ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs,
            riskLevel = riskLevel(level),
            proposedAtEpochMs = epochMs(decision.decidedAt),
            expiresAtEpochMs = epochMs(decision.expiresAt)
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
            fetchedAtEpochMs = nowEpochMs,
            toolCallCount = summary.toolCalls,
            docFreshness = docFreshnessBadge(summary.docFreshness)
        )
    }

    fun toInvestigation(
        detail: InvestigationDto,
        environment: KexEnvironment,
        nowEpochMs: Long,
        docFreshness: DocFreshnessHintDto? = null
    ): Investigation {
        val name = text(detail.alert?.get("alert_name")) ?: detail.id
        val status = investigationStatus(detail.state)
        val steps = detail.observations.mapIndexed { idx, obs ->
            InvestigationStep(
                id = obs.evidenceId ?: "${detail.id}-obs-$idx",
                index = idx + 1,
                title = obs.tool ?: "Appel d'outil ${idx + 1}",
                state = when (obs.status) {
                    "SUCCESS" -> InvestigationStepState.DONE
                    "ERROR" -> InvestigationStepState.FAILED
                    "REFUSED" -> InvestigationStepState.REFUSED
                    else -> InvestigationStepState.UNKNOWN
                },
                durationLabel = null,
                progressPercent = null,
                mcpTool = obs.tool ?: NOT_PROVIDED,
                summary = listOfNotNull(obs.source, obs.stopReason).joinToString(" · ").ifBlank { NOT_PROVIDED },
                rawOutput = obs.toString(),
                executedAtEpochMs = epochMs(obs.executedAt),
                measured = obs.measured
            )
        }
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
            // Les hypothèses ont leur propre graphique : une hypothèse n'est pas une conclusion.
            conclusion = detail.diagnosis,
            linkedIncidentId = text(detail.alert?.get("incident_id")),
            linkedActionId = null,
            serverTimestampEpochMs = epochMs(detail.updatedAt) ?: nowEpochMs,
            fetchedAtEpochMs = nowEpochMs,
            phases = phases(detail),
            hypotheses = detail.hypotheses.mapIndexed { idx, hypothesis ->
                InvestigationHypothesis(
                    id = hypothesis.hypothesisId ?: "${detail.id}-hyp-$idx",
                    statement = hypothesis.statement ?: NOT_PROVIDED,
                    status = hypothesisStatus(hypothesis.status),
                    confidencePercent = percent(hypothesis.confidenceScore)
                )
            }.sortedWith(compareBy({ it.status }, { -(it.confidencePercent ?: -1) })),
            toolCallCount = detail.toolCalls,
            docFreshness = docFreshnessBadge(docFreshness)
        )
    }

    fun hypothesisStatus(status: String?): HypothesisStatus =
        HypothesisStatus.entries.firstOrNull { it.name == status } ?: HypothesisStatus.UNKNOWN

    /**
     * Le parcours de l'enquête, un segment par passage dans un état. Une seule date illisible et le
     * parcours reste vide : un segment manquant allongerait son voisin sans que rien ne le dise.
     */
    fun phases(detail: InvestigationDto): List<InvestigationPhase> {
        val created = epochMs(detail.createdAt) ?: return emptyList()
        val moves = detail.events.map { event -> (event.to ?: return emptyList()) to (epochMs(event.at) ?: return emptyList()) }
        val entries = (listOf((detail.events.firstOrNull()?.from ?: "INGESTED") to created) + moves)
            .sortedBy { it.second }
            .fold(emptyList<Pair<String, Long>>()) { kept, entry -> if (kept.lastOrNull()?.first == entry.first) kept else kept + entry }
        return entries.mapIndexed { idx, (state, startedAt) ->
            InvestigationPhase(
                state = state,
                label = PHASE_LABELS[state] ?: state,
                kind = phaseKind(state),
                startedAtEpochMs = startedAt,
                endedAtEpochMs = entries.getOrNull(idx + 1)?.second ?: startedAt.takeIf { state in TERMINAL_STATES }
            )
        }
    }

    private fun phaseKind(state: String): InvestigationPhaseKind = when (state) {
        "AWAITING_APPROVAL", "CONFIRMING" -> InvestigationPhaseKind.WAITING_HUMAN
        "VERIFICATION_FAILED", "ESCALATED", "CANCELLED" -> InvestigationPhaseKind.FAILED
        "CLOSED" -> InvestigationPhaseKind.CLOSED
        else -> InvestigationPhaseKind.WORK
    }

    private val TERMINAL_STATES = setOf("CLOSED", "ESCALATED", "CANCELLED")

    private val PHASE_LABELS = mapOf(
        "INGESTED" to "Reçue",
        "TRIAGED" to "Triée",
        "HYPOTHESIZING" to "Hypothèses",
        "INVESTIGATING" to "Investigation",
        "EVALUATING" to "Évaluation",
        "DIAGNOSED" to "Diagnostiquée",
        "AWAITING_APPROVAL" to "Attente d'accord",
        "REMEDIATING" to "Remédiation",
        "VERIFYING" to "Vérification",
        "VERIFICATION_FAILED" to "Vérification échouée",
        "CONFIRMING" to "Confirmation",
        "CLOSED" to "Close",
        "ESCALATED" to "Escaladée",
        "CANCELLED" to "Annulée"
    )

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

    /** Une confiance absente reste absente : 0 % serait une affirmation que personne n'a faite. */
    private fun percent(confidence: Double?): Int? =
        confidence?.takeIf { it.isFinite() }?.let { (if (it <= 1.0) it * 100 else it).roundToInt().coerceIn(0, 100) }

    private fun text(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun observationJson(obs: ObservationDto): String =
        "{\"label\":${quote(obs.label)},\"value\":${quote(obs.value)},\"tool\":${quote(obs.tool)}}"

    private fun quote(value: String?): String =
        value?.let { JsonPrimitive(it).toString() } ?: "null"
}
