package com.kex.pocket.core.network

import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.HypothesisStatus
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.InvestigationPhaseKind
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.ProcessCounts
import com.kex.pocket.core.model.ProcessState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixtures écrites d'après les records Java de Kex-anHarness (`Overview`, `Alert`, `Decision`,
 * `AuditEntry`, `InvestigationController.Summary`, `Investigation`), sérialisés par Jackson :
 * camelCase pour la supervision, snake_case là où le serveur pose un `@JsonProperty`.
 */
class KexAgentMapperTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val now = 1_765_800_000_000L
    private val env = KexEnvironment.RECETTE

    private val overviewJson = """
        {
          "agent": {"state":"OPERATIONAL","mode":"SUPERVISED","paused":false,"analysing":false,
            "lastCycleAt":"2026-12-15T10:00:00Z","lastCycleId":"cyc-1","staleSince":null,
            "policyVersion":"v3","confidenceThreshold":0.8,"stateReason":null,"circuitBreakers":[]},
          "processesMonitored": 4, "processesOk": 2, "processesWarning": 1, "processesError": 0,
          "processesUnknown": 1, "anomaliesDetected": 1, "pendingApprovals": 1,
          "processes": [{"processId":"orders","name":"Commandes","state":"WARNING","lastRun":"2026-12-15T10:00:00Z",
            "durationMillis":1200,"delayMillis":null,"note":null,"coverage":null}],
          "alerts": [{"id":"alr-1","processId":"orders","processName":"Commandes","title":"Lag en hausse",
            "severity":"WARNING","occurrences":3,"firstSeenAt":"2026-12-15T09:30:00Z","lastSeenAt":"2026-12-15T10:00:00Z",
            "observations":[{"label":"lag","value":"18420","tool":"kex_consumer_lag"}],
            "analysis":"Consommateur lent","probableCause":"Partition 3 bloquée","confidence":0.82,
            "recommendation":"Redémarrer le consommateur","capability":"RESTART_CONSUMER",
            "pendingDecisionId":"dec-1","decisionIds":["dec-1"],"knowledgeReference":null}],
          "pending": [{"id":"dec-1","action":"Redémarrer orders-consumer","objective":"Résorber le lag",
            "status":"PENDING_APPROVAL","decidedAt":"2026-12-15T10:00:00Z","expiresAt":"2026-12-15T10:30:00Z"}],
          "lastCycle": null, "maintenance": [], "incidents": [], "business": []
        }
    """.trimIndent()

    @Test
    fun `overview keeps the server counts and never invents series`() {
        val dto = json.decodeFromString<SupervisionOverviewDto>(overviewJson)
        val overview = KexAgentMapper.toOverview(dto, env, now)

        assertEquals(HealthStatus.DEGRADED, overview.healthStatus)
        assertEquals(ProcessCounts(error = 0, warning = 1, unknown = 1, ok = 2), overview.processCounts)
        assertEquals(4, overview.processCounts.total)
        assertEquals(1, overview.pendingApprovalsCount)
        assertEquals("Redémarrer orders-consumer", overview.nextDecisionTitle)
        assertEquals(AgentState.ACTIVE, overview.agents.single().state)
        assertEquals(KexAgentMapper.SUPERVISOR_AGENT_ID, overview.agents.single().id)
    }

    @Test
    fun `a process tile keeps its missing delay and points to its worst alert`() {
        val dto = SupervisionOverviewDto(
            agent = AgentStatusDto(),
            processes = listOf(
                ProcessSnapshotDto(processId = "p-ok", name = "Zoé", state = "OK", delayMillis = 0),
                ProcessSnapshotDto(processId = "p-new", name = "Stock", state = "PAUSED"),
                ProcessSnapshotDto(processId = "p-err", name = "Commandes", state = "ERROR", delayMillis = 90_000)
            ),
            alerts = listOf(
                AlertDto(id = "warn", processId = "p-err", severity = "WARNING"),
                AlertDto(id = "crit", processId = "p-err", severity = "ERROR")
            )
        )
        val tiles = KexAgentMapper.toOverview(dto, env, now).processes

        assertEquals(listOf("p-err", "p-new", "p-ok"), tiles.map { it.id })
        assertEquals("crit", tiles[0].alertId)
        // Un état inconnu du mobile n'est pas sain, et un retard absent n'est pas nul.
        assertEquals(ProcessState.UNKNOWN, tiles[1].state)
        assertNull(tiles[1].delayMillis)
        assertEquals(0L, tiles[2].delayMillis)
    }

    @Test
    fun `an alert window keeps the dates of the server and never a made up one`() {
        val dto = json.decodeFromString<SupervisionOverviewDto>(overviewJson)
        val window = KexAgentMapper.toOverview(dto, env, now).alerts.single()
        assertEquals(KexAgentMapper.epochMs("2026-12-15T09:30:00Z"), window.firstSeenEpochMs)
        assertEquals(KexAgentMapper.epochMs("2026-12-15T10:00:00Z"), window.lastSeenEpochMs)
        assertEquals(3, window.occurrences)
        assertTrue(window.needsDecision)

        val undated = SupervisionOverviewDto(agent = AgentStatusDto(), alerts = listOf(AlertDto(id = "a", firstSeenAt = "hier")))
        assertNull(KexAgentMapper.toOverview(undated, env, now).alerts.single().firstSeenEpochMs)
    }

    @Test
    fun `an absent confidence stays absent instead of reading zero percent`() {
        assertNull(KexAgentMapper.toIncident(AlertDto(id = "a"), env, now).diagnosticConfidence)
        assertNull(KexAgentMapper.toAction(DecisionDto(id = "d"), emptyMap(), null, env, now).diagnosticConfidence)
        assertEquals(0, KexAgentMapper.toIncident(AlertDto(id = "a", confidence = 0.0), env, now).diagnosticConfidence)
    }

    @Test
    fun `no measured process is indeterminate, not healthy`() {
        val dto = SupervisionOverviewDto(agent = AgentStatusDto(state = "UNKNOWN"), processesMonitored = 2, processesUnknown = 2)
        assertEquals(HealthStatus.INDETERMINATE, KexAgentMapper.healthStatus(dto))
        assertEquals(AgentState.ERROR, KexAgentMapper.agentState(dto.agent))
    }

    @Test
    fun `alert becomes an incident linked to its pending decision`() {
        val dto = json.decodeFromString<SupervisionOverviewDto>(overviewJson)
        val incident = KexAgentMapper.toIncident(dto.alerts.single(), env, now)

        assertEquals("Lag en hausse", incident.title)
        assertEquals(IncidentStatus.INVESTIGATING, incident.status)
        assertEquals(82, incident.diagnosticConfidence)
        assertEquals("dec-1", incident.linkedActionId)
        assertEquals("kex_consumer_lag", incident.evidences.single().toolName)
        assertEquals("Consommateur lent", incident.businessImpact)
        assertEquals("Partition 3 bloquée", incident.diagnosticSummary)
    }

    @Test
    fun `decision lifecycle follows the server status`() {
        val pending = DecisionDto(id = "d1", status = "PENDING_APPROVAL", decidedAt = "2026-12-15T10:00:00Z")
        assertTrue(KexAgentMapper.lifecycle(pending).isPendingDecision)

        val verified = pending.copy(status = "VERIFIED", resolvedAt = "2026-12-15T10:05:00Z", resolvedBy = "alice")
        val steps = KexAgentMapper.lifecycle(verified)
        assertTrue(steps.isVerified)
        assertEquals("alice", steps.actorName)

        val failed = pending.copy(status = "VERIFICATION_FAILED", resolvedAt = "2026-12-15T10:05:00Z", result = "lag inchangé")
        assertTrue(KexAgentMapper.lifecycle(failed).isFailed)

        val expired = pending.copy(status = "EXPIRED", resolvedAt = "2026-12-15T10:30:00Z")
        assertFalse(KexAgentMapper.lifecycle(expired).isPendingDecision)
        assertEquals("Expirée sans décision", KexAgentMapper.lifecycle(expired).failureReason)
    }

    @Test
    fun `undeclared risk is treated as high`() {
        val decision = DecisionDto(id = "d1", capability = "RESTART_CONSUMER", decidedAt = "2026-12-15T10:00:00Z",
            expiresAt = "2026-12-15T10:30:00Z")
        val undeclared = KexAgentMapper.toAction(decision, emptyMap(), null, env, KexAgentMapper.epochMs("2026-12-15T10:00:00Z")!!)
        assertEquals(ActionRisk.HIGH, undeclared.risk)
        assertNull(undeclared.riskLevel)
        assertEquals(KexAgentMapper.epochMs("2026-12-15T10:00:00Z"), undeclared.proposedAtEpochMs)
        assertEquals(KexAgentMapper.epochMs("2026-12-15T10:30:00Z"), undeclared.expiresAtEpochMs)

        val declared = KexAgentMapper.toAction(decision, mapOf("RESTART_CONSUMER" to "N1"), "alr-1", env, now)
        assertEquals(ActionRisk.LOW, declared.risk)
        assertEquals(1, declared.riskLevel)
        assertEquals("alr-1", declared.linkedIncidentId)
    }

    @Test
    fun `audit result is a failure only when it says so`() {
        val entries = json.decodeFromString<List<AuditEntryDto>>(
            """[{"id":"a1","at":"2026-12-15T10:00:00Z","actor":"alice","action":"APPROVE","processId":"orders",
               "decisionId":"dec-1","reason":null,"policyVersion":"v3","result":"Exécutée","correlationId":"c-1","traceId":null},
               {"id":"a2","at":"2026-12-15T10:01:00Z","actor":"kex","action":"EXECUTE","result":"Échec de vérification"}]"""
        )
        assertTrue(KexAgentMapper.toAuditEntry(entries[0], env).isSuccess)
        assertFalse(KexAgentMapper.toAuditEntry(entries[1], env).isSuccess)
        assertEquals("c-1", KexAgentMapper.toAuditEntry(entries[0], env).idempotencyKey)
    }

    @Test
    fun `investigation summary and detail read the snake_case fields`() {
        val summary = json.decodeFromString<InvestigationSummaryDto>(
            """{"id":"INV-20261215-abc123","state":"CONFIRMING","alert_name":"KafkaLagHigh","source":"alertmanager",
               "created_at":"2026-12-15T09:00:00Z","updated_at":"2026-12-15T09:10:00Z","tool_calls":4,"tokens":1200,
               "budget":{},"hypotheses":2,"diagnosis":null}"""
        )
        val inv = KexAgentMapper.toInvestigation(summary, env, now)
        assertEquals("KafkaLagHigh", inv.title)
        assertEquals(InvestigationStatus.WAITING_APPROVAL, inv.status)
        assertNull(inv.progressPercent)
        assertEquals(4, inv.toolCallCount)

        val detail = json.decodeFromString<InvestigationDto>(
            """{"id":"INV-1","tenant":"t","dedup_key":"k","state":"CLOSED",
               "alert":{"alert_name":"KafkaLagHigh","source":"kex-pocket","incident_id":"alr-1"},
               "budget":{},"created_at":"2026-12-15T09:00:00Z","triaged_at":null,"updated_at":"2026-12-15T09:10:00Z",
               "tool_calls":2,"tokens":10,
               "hypotheses":[{"hypothesis_id":"h1","statement":"Partition bloquée","status":"CONFIRMED","confidence_score":0.9}],
               "observations":[{"evidence_id":"e1","tool":"kex_consumer_lag","source":"explorer","status":"SUCCESS",
                 "executed_at":"2026-12-15T09:05:00Z","measured":true,"documentary":false,"stop_reason":null},
                 {"evidence_id":"e2","tool":"kex_topic_offsets","status":"REFUSED","measured":false}],
               "events":[],"diagnosis":"Partition 3 bloquée","version":3,"signals":[]}"""
        )
        val full = KexAgentMapper.toInvestigation(detail, env, now)
        assertEquals(InvestigationStatus.COMPLETED, full.status)
        assertEquals(2, full.steps.size)
        assertEquals(InvestigationStepState.DONE, full.steps[0].state)
        assertEquals(KexAgentMapper.epochMs("2026-12-15T09:05:00Z"), full.steps[0].executedAtEpochMs)
        // Un refus de la politique n'est pas une panne de l'outil.
        assertEquals(InvestigationStepState.REFUSED, full.steps[1].state)
        assertFalse(full.steps[1].measured!!)
        val hypothesis = full.hypotheses.single()
        assertEquals(90, hypothesis.confidencePercent)
        assertEquals("alr-1", full.linkedIncidentId)
        assertEquals("Partition 3 bloquée", full.conclusion)
    }

    @Test
    fun `an open hypothesis is never shown as a conclusion`() {
        val detail = InvestigationDto(
            id = "INV-1",
            hypotheses = listOf(HypothesisDto(hypothesisId = "h1", statement = "Partition bloquée", status = "SUPPORTED"))
        )
        val inv = KexAgentMapper.toInvestigation(detail, env, now)
        assertNull(inv.conclusion)
        assertEquals(HypothesisStatus.SUPPORTED, inv.hypotheses.single().status)
        assertNull(inv.hypotheses.single().confidencePercent)
        assertEquals(HypothesisStatus.UNKNOWN, KexAgentMapper.hypothesisStatus("À_VENIR"))
    }

    @Test
    fun `the path keeps every visit of a state and stays open while the investigation runs`() {
        val phases = KexAgentMapper.phases(
            investigation("INGESTED" to "INVESTIGATING", "INVESTIGATING" to "EVALUATING", "EVALUATING" to "INVESTIGATING")
        )
        assertEquals(listOf("INGESTED", "INVESTIGATING", "EVALUATING", "INVESTIGATING"), phases.map { it.state })
        assertEquals(phases[1].startedAtEpochMs, phases[0].endedAtEpochMs)
        assertNull(phases.last().endedAtEpochMs)

        val closed = KexAgentMapper.phases(investigation("INGESTED" to "CLOSED"))
        assertEquals(InvestigationPhaseKind.CLOSED, closed.last().kind)
        assertEquals(closed.last().startedAtEpochMs, closed.last().endedAtEpochMs)
    }

    @Test
    fun `an unreadable date empties the path instead of stretching a neighbour`() {
        val detail = investigation("INGESTED" to "TRIAGED", "TRIAGED" to "INVESTIGATING")
        val broken = detail.copy(events = detail.events.mapIndexed { i, e -> if (i == 0) e.copy(at = "bientôt") else e })
        assertTrue(KexAgentMapper.phases(broken).isEmpty())
        assertTrue(KexAgentMapper.phases(detail.copy(createdAt = null)).isEmpty())
    }

    private fun investigation(vararg moves: Pair<String, String>) = InvestigationDto(
        id = "INV-1",
        createdAt = "2026-12-15T09:00:00Z",
        events = moves.mapIndexed { i, (from, to) ->
            InvestigationEventDto(from = from, to = to, at = "2026-12-15T09:0${i + 1}:00Z")
        }
    )

    @Test
    fun `un cycle qui n'a pas relevé le processus garde sa place sans état`() {
        val history = json.decodeFromString<SupervisionHistoryDto>(
            """
            {"cycles":[{"id":"c1","at":"2026-12-15T09:50:00Z","durationMillis":10,"measured":true,"anomaliesDetected":0,"failure":null},
                       {"id":"c2","at":"2026-12-15T09:55:00Z","durationMillis":10,"measured":false,"anomaliesDetected":null,"failure":"budget"},
                       {"id":"c3","at":"2026-12-15T10:00:00Z","durationMillis":10,"measured":true,"anomaliesDetected":1,"failure":null}],
             "processes":[{"processId":"orders","points":[
                {"cycleId":"c1","at":"2026-12-15T09:50:00Z","state":"OK","delayMillis":0},
                {"cycleId":"c3","at":"2026-12-15T10:00:00Z","state":"WARNING","delayMillis":null}]}]}
            """
        )
        val overview = KexAgentMapper.toOverview(json.decodeFromString(overviewJson), env, now, history)

        val points = overview.processes.first { it.id == "orders" }.history
        assertEquals(listOf(ProcessState.OK, null, ProcessState.WARNING), points.map { it.state })
        assertEquals(listOf(0L, null, null), points.map { it.delayMillis })
        assertTrue(overview.processes.filter { it.id != "orders" }.all { it.history.isEmpty() })
    }

    @Test
    fun `sans historique la vue d'ensemble reste complète`() {
        val overview = KexAgentMapper.toOverview(json.decodeFromString(overviewJson), env, now)
        assertTrue(overview.processes.isNotEmpty())
        assertTrue(overview.processes.all { it.history.isEmpty() })
    }

    @Test
    fun `sans verdict humain il n'y a pas de taux et une mesure incomplète échoue`() {
        val body = """
            {"cycles":3,"cyclesFailed":1,"averageCycleMillis":null,"anomaliesDetected":0,"activeAlerts":0,"decisionsTaken":5,
             "autonomousDecisions":2,"humanApprovals":0,"humanRejections":0,"relevanceRate":null,"actionsExecuted":2,
             "actionsFailed":0,"actionsBlocked":0,"approvalsExpired":1,"actionsSimulated":0,"averageResolutionMillis":900}
        """
        val performance = KexAgentMapper.toPerformance(json.decodeFromString(body))

        assertNull(performance.relevanceRate)
        assertNull(performance.averageCycleMillis)
        assertEquals(3, performance.otherDecisions)
        assertTrue(runCatching { json.decodeFromString<AgentPerformanceDto>("{}") }.isFailure)
    }

    @Test
    fun `predictedBreaches ne retient que ACTIVE sur un relevé complet et non tronqué`() {
        val dto = ForecastBreachesDto(
            data = listOf(
                ForecastBreachRowDto(
                    environment = "prod",
                    metricId = "orders-lag",
                    windowEndAt = 1_766_872_800_000L,
                    threshold = ForecastThresholdDto(
                        seriesId = "prod:orders-lag",
                        breached = true,
                        direction = "ABOVE",
                        threshold = 5000.0,
                        visibility = "ACTIVE"
                    )
                ),
                ForecastBreachRowDto(
                    environment = "prod",
                    metricId = "shadow-lag",
                    threshold = ForecastThresholdDto(
                        seriesId = "prod:shadow-lag",
                        breached = true,
                        direction = "ABOVE",
                        threshold = 100.0,
                        visibility = "SHADOW"
                    )
                )
            ),
            coverage = KafkaCoverageDto(complete = true, stopReason = "COMPLETE"),
            truncated = false,
            unavailable = null
        )
        val breaches = KexAgentMapper.predictedBreaches(dto)
        assertEquals(1, breaches.size)
        assertEquals("prod:orders-lag", breaches.single().seriesId)

        assertTrue(KexAgentMapper.predictedBreaches(dto.copy(truncated = true)).isEmpty())
        assertTrue(KexAgentMapper.predictedBreaches(dto.copy(unavailable = "Explorer KO")).isEmpty())
        assertTrue(KexAgentMapper.predictedBreaches(dto.copy(coverage = KafkaCoverageDto(complete = false))).isEmpty())
    }

    @Test
    fun `docFreshness compte STALE et MISSING et mappe les badges épistémiques`() {
        val readings = listOf(
            DocFreshnessReadingDto(componentId = "orders", status = "FRESH"),
            DocFreshnessReadingDto(componentId = "billing", status = "STALE", reason = "Commit différent"),
            DocFreshnessReadingDto(componentId = "shipping", status = "MISSING"),
            DocFreshnessReadingDto(componentId = "broken", status = "UNREADABLE")
        )
        assertEquals(2, KexAgentMapper.staleDocsCount(readings))

        val summary = InvestigationSummaryDto(
            id = "inv-1",
            state = "CONFIRMING",
            docFreshness = DocFreshnessHintDto(componentId = "billing", status = "STALE", reason = "Commit différent")
        )
        val mapped = KexAgentMapper.toInvestigation(summary, env, now)
        assertEquals(com.kex.pocket.core.model.DocFreshnessStatus.STALE, mapped.docFreshness?.status)
        assertEquals("billing", mapped.docFreshness?.componentId)
    }
}
