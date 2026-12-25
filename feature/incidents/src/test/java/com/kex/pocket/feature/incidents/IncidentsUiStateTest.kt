package com.kex.pocket.feature.incidents

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.KexEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncidentsUiStateTest {

    @Test
    fun `la recommandation reprend l'action liée telle que le serveur la décrit`() {
        val action = action(lifecycle = ActionLifecycleSteps(proposedAt = "08:40"))
        val state = IncidentsUiState(actionsById = mapOf(action.id to action))

        assertEquals(action, state.pendingActionFor(incident(linkedActionId = "ACT-7")))
    }

    @Test
    fun `aucune recommandation quand l'action liée est inconnue`() {
        val state = IncidentsUiState(actionsById = emptyMap())

        assertNull(state.pendingActionFor(incident(linkedActionId = "ACT-7")))
    }

    @Test
    fun `aucune recommandation quand l'action liée est déjà tranchée`() {
        val decided = action(lifecycle = ActionLifecycleSteps(proposedAt = "08:40", approvedAt = "08:42"))
        val state = IncidentsUiState(actionsById = mapOf(decided.id to decided))

        assertNull(state.pendingActionFor(incident(linkedActionId = "ACT-7")))
    }

    @Test
    fun `aucune recommandation sans action liée`() {
        val action = action(lifecycle = ActionLifecycleSteps(proposedAt = "08:40"))
        val state = IncidentsUiState(actionsById = mapOf(action.id to action))

        assertNull(state.pendingActionFor(incident(linkedActionId = null)))
    }

    @Test
    fun `l'écran s'ouvre sur tous les incidents, un avertissement ne doit pas rester caché`() {
        assertEquals(IncidentFilter.ALL, IncidentsUiState().activeFilter)
    }

    @Test
    fun `chaque filtre compte ce qu'il affiche, sans les incidents résolus`() {
        val state = IncidentsUiState(
            allIncidents = listOf(
                incident(id = "a", severity = IncidentSeverity.P1),
                incident(id = "b", severity = IncidentSeverity.P2),
                incident(id = "c", severity = IncidentSeverity.P2, status = IncidentStatus.RESOLVED),
                incident(id = "d", severity = IncidentSeverity.P3)
            )
        )

        assertEquals(listOf(4, 1, 1, 1), IncidentFilter.entries.map(state::count))
    }

    @Test
    fun `les incidents ouverts passent avant les résolus, puis le plus grave, puis le plus récent`() {
        val sorted = listOf(
            incident(id = "résolu", severity = IncidentSeverity.P1, status = IncidentStatus.RESOLVED),
            incident(id = "ancien", severity = IncidentSeverity.P2, lastSeenEpochMs = 10),
            incident(id = "sans date", severity = IncidentSeverity.P2),
            incident(id = "récent", severity = IncidentSeverity.P2, lastSeenEpochMs = 20),
            incident(id = "critique", severity = IncidentSeverity.P1)
        ).sortedWith(INCIDENT_ORDER)

        assertEquals(listOf("critique", "récent", "ancien", "sans date", "résolu"), sorted.map { it.id })
    }

    private fun action(lifecycle: ActionLifecycleSteps) = ActionProposal(
        id = "ACT-7",
        code = "#ACT-7",
        environment = KexEnvironment.PROD_EU_WEST,
        title = "Redémarrer le consommateur",
        targetComponent = "payments-v2",
        reason = "Lag",
        evidenceContext = "MCP",
        linkedIncidentId = "INC-1",
        diagnosticConfidence = 80,
        expectedOutcome = "Lag résorbé",
        risk = ActionRisk.LOW,
        riskSubtitle = "N1",
        requiredRole = "OPERATOR ou ADMIN",
        lifecycle = lifecycle,
        serverTimestampEpochMs = 0L,
        fetchedAtEpochMs = 0L
    )

    private fun incident(
        linkedActionId: String? = null,
        id: String = "INC-1",
        severity: IncidentSeverity = IncidentSeverity.P1,
        status: IncidentStatus = IncidentStatus.OPEN,
        lastSeenEpochMs: Long? = null
    ) = Incident(
        id = id,
        numericCode = "#INC-1",
        environment = KexEnvironment.PROD_EU_WEST,
        title = "Lag",
        application = "payments",
        component = "payments-v2",
        severity = severity,
        status = status,
        detectedAgoLabel = "2 min",
        durationLabel = "2 min",
        businessImpact = "—",
        assignedAgent = "kex-supervision",
        diagnosticSummary = "—",
        diagnosticConfidence = null,
        evidences = emptyList(),
        timeline = emptyList(),
        linkedInvestigationId = null,
        linkedActionId = linkedActionId,
        serverTimestampEpochMs = 0L,
        fetchedAtEpochMs = 0L,
        lastSeenEpochMs = lastSeenEpochMs
    )
}
