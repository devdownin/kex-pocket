package com.kex.pocket.feature.incidents

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.MetricAccentKind
import com.kex.pocket.core.model.MetricChartKind
import com.kex.pocket.core.model.MetricSeries
import com.kex.pocket.core.model.TopologyGraph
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
        expiresInSeconds = 0,
        lifecycle = lifecycle,
        serverTimestampEpochMs = 0L,
        fetchedAtEpochMs = 0L
    )

    private fun incident(linkedActionId: String?) = Incident(
        id = "INC-1",
        numericCode = "#INC-1",
        environment = KexEnvironment.PROD_EU_WEST,
        title = "Lag",
        application = "payments",
        component = "payments-v2",
        severity = IncidentSeverity.P1,
        status = IncidentStatus.OPEN,
        detectedAgoLabel = "2 min",
        durationLabel = "2 min",
        businessImpact = "—",
        assignedAgent = "kex-supervision",
        diagnosticSummary = "—",
        diagnosticConfidence = 0,
        impactSeries = MetricSeries(
            id = "impact",
            label = "Impact",
            unit = "",
            currentValueLabel = "—",
            points = emptyList(),
            chartKind = MetricChartKind.entries.first(),
            accentKind = MetricAccentKind.CYAN
        ),
        topology = TopologyGraph(nodes = emptyList(), edges = emptyList()),
        evidences = emptyList(),
        timeline = emptyList(),
        linkedInvestigationId = null,
        linkedActionId = linkedActionId,
        serverTimestampEpochMs = 0L,
        fetchedAtEpochMs = 0L
    )
}
