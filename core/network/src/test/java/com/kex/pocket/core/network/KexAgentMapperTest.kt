package com.kex.pocket.core.network

import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.KexEnvironment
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
        // 2 OK sur 3 processus mesurés : l'inconnu n'entre ni au numérateur ni au dénominateur.
        assertEquals(67, overview.healthScore)
        assertEquals(4, overview.totalApps)
        assertEquals(1, overview.pendingApprovalsCount)
        assertEquals(AgentState.ACTIVE, overview.currentAgentFocus.state)
        assertEquals("alr-1", overview.priorityAlert?.incidentId)
        assertEquals(IncidentSeverity.P2, overview.priorityAlert?.severity)
        assertTrue(overview.kafkaLagSeries.points.isEmpty())
        assertEquals(KexAgentMapper.SUPERVISOR_AGENT_ID, overview.agents.single().id)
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
        assertTrue(incident.topology.nodes.isEmpty())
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
    }

    @Test
    fun `undeclared risk is treated as high`() {
        val decision = DecisionDto(id = "d1", capability = "RESTART_CONSUMER", decidedAt = "2026-12-15T10:00:00Z",
            expiresAt = "2026-12-15T10:30:00Z")
        val undeclared = KexAgentMapper.toAction(decision, emptyMap(), null, env, KexAgentMapper.epochMs("2026-12-15T10:00:00Z")!!)
        assertEquals(ActionRisk.HIGH, undeclared.risk)
        assertEquals(1800, undeclared.expiresInSeconds)

        val declared = KexAgentMapper.toAction(decision, mapOf("RESTART_CONSUMER" to "N1"), "alr-1", env, now)
        assertEquals(ActionRisk.LOW, declared.risk)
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
        assertEquals(InvestigationStepState.FAILED, full.steps[1].state)
        assertEquals("alr-1", full.linkedIncidentId)
        assertEquals("Partition 3 bloquée", full.conclusion)
    }
}
