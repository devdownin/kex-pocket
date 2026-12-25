package com.kex.pocket.feature.incidents

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.EvidenceItem
import com.kex.pocket.core.model.EvidenceStatus
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.TimelineEntry
import com.kex.pocket.core.screenshot.CAPTURE_NOW_MS
import com.kex.pocket.core.screenshot.PHONE_QUALIFIERS
import com.kex.pocket.core.screenshot.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Données écrites à la main et datées de [CAPTURE_NOW_MS] : une capture ne change que si l'écran change. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE_QUALIFIERS)
class IncidentsScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liste_sombre() = captureList("incidents-liste-sombre")

    @Test
    fun liste_clair() = captureList("incidents-liste-clair", darkTheme = false)

    private fun captureList(name: String, darkTheme: Boolean = true) = composeRule.captureScreen(name, darkTheme) {
        val incidents = listOf(
            incident(),
            incident().copy(id = "a2", title = "Retard de facturation", severity = IncidentSeverity.P2, linkedActionId = null),
            incident().copy(
                id = "a3",
                title = "Mesure absente",
                severity = IncidentSeverity.P3,
                firstSeenEpochMs = null,
                lastSeenEpochMs = null
            )
        )
        IncidentsListPane(
            state = IncidentsUiState(allIncidents = incidents, filteredIncidents = incidents),
            onQueryChange = {},
            onFilterSelected = {},
            onSelectIncident = {}
        )
    }

    @Test
    fun detail() = composeRule.captureScreen("incidents-detail") {
        IncidentDetailPane(
            incident = incident(),
            linkedAction = action("d1", "Redémarrer le consommateur", ActionLifecycleSteps(proposedAt = "15/12 11:50")),
            nowEpochMs = CAPTURE_NOW_MS,
            showBackButton = true,
            onBack = {},
            onOpenInvestigation = {},
            onOpenActions = {},
            onAskAgent = {}
        )
    }

    private fun incident() = Incident(
        id = "a1",
        numericCode = "#A1",
        environment = KexEnvironment.RECETTE,
        title = "Consommateur à l'arrêt",
        application = "Paiements",
        component = "consumer-lag",
        severity = IncidentSeverity.P1,
        status = IncidentStatus.INVESTIGATING,
        detectedAgoLabel = "il y a 1 h 30",
        durationLabel = "1 h 30",
        businessImpact = "Les paiements ne sont plus traités.",
        assignedAgent = "Kex-anHarness",
        diagnosticSummary = "Le groupe payments-cg n'a plus de membre assigné.",
        diagnosticConfidence = 86,
        evidences = listOf(
            EvidenceItem("e1", "kex_consumer_lag", "Lag du groupe", EvidenceStatus.ERROR, "15/12 12:00", "1 241 890 messages", "{}")
        ),
        timeline = listOf(
            TimelineEntry("t1", EpistemicType.OBSERVATION, "15/12 10:30", "Première détection", "Lag en hausse"),
            TimelineEntry("t2", EpistemicType.HYPOTHESIS, "15/12 11:45", "Analyse", "Membre perdu au dernier déploiement", 86)
        ),
        linkedInvestigationId = null,
        linkedActionId = "d1",
        serverTimestampEpochMs = CAPTURE_NOW_MS,
        fetchedAtEpochMs = CAPTURE_NOW_MS,
        firstSeenEpochMs = CAPTURE_NOW_MS - 90 * MINUTE_MS,
        lastSeenEpochMs = CAPTURE_NOW_MS,
        occurrences = 5
    )

    private fun action(id: String, title: String, lifecycle: ActionLifecycleSteps) = ActionProposal(
        id = id,
        code = "RESTART",
        environment = KexEnvironment.RECETTE,
        title = title,
        targetComponent = "payments",
        reason = "Le groupe n'a plus de membre assigné.",
        evidenceContext = "3 relevés concordants",
        linkedIncidentId = "a1",
        diagnosticConfidence = 86,
        expectedOutcome = "Le lag redescend en quelques minutes",
        risk = ActionRisk.MODERATE,
        riskSubtitle = "Niveau N2",
        requiredRole = "OPERATOR",
        lifecycle = lifecycle,
        serverTimestampEpochMs = CAPTURE_NOW_MS,
        fetchedAtEpochMs = CAPTURE_NOW_MS,
        riskLevel = 2,
        proposedAtEpochMs = CAPTURE_NOW_MS - 10 * MINUTE_MS,
        expiresAtEpochMs = CAPTURE_NOW_MS + 20 * MINUTE_MS
    )

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
