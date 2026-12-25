package com.kex.pocket.feature.investigations

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kex.pocket.core.model.HypothesisStatus
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationHypothesis
import com.kex.pocket.core.model.InvestigationPhase
import com.kex.pocket.core.model.InvestigationPhaseKind
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState
import com.kex.pocket.core.model.KexEnvironment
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
class InvestigationsScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun enquetes_sombre() = capture("enquetes-sombre")

    @Test
    fun enquetes_clair() = capture("enquetes-clair", darkTheme = false)

    private fun capture(name: String, darkTheme: Boolean = true) = composeRule.captureScreen(name, darkTheme) {
        val all = listOf(
            investigation(),
            investigation().copy(id = "i2", title = "Hausse des rejets", status = InvestigationStatus.COMPLETED),
            investigation().copy(id = "i3", title = "Retard de facturation", status = InvestigationStatus.QUEUED, toolCallCount = null)
        )
        InvestigationsFeed(
            state = InvestigationsUiState(
                allInvestigations = all,
                filteredInvestigations = all,
                selectedInvestigationId = "i1",
                detail = InvestigationDetail.Loaded(all.first())
            ),
            showFeatured = true,
            onSelectFilter = {},
            onSelectInvestigation = {},
            onRun = {},
            onOpenAction = {}
        )
    }

    private fun investigation() = Investigation(
        id = "i1",
        numericCode = "#I1",
        environment = KexEnvironment.RECETTE,
        title = "Consommateur payments-cg à l'arrêt",
        objective = "Trouver pourquoi le groupe ne lit plus",
        application = "Paiements",
        skillName = "Kafka",
        status = InvestigationStatus.RUNNING,
        startedAtLabel = "15/12 11:40",
        durationLabel = "20 min",
        progressPercent = null,
        mcpTools = listOf("kex_consumer_lag"),
        steps = listOf(
            step(1, "kex_consumer_lag", InvestigationStepState.DONE, minutesAgo = 15, measured = true),
            step(2, "kex_topic_activity", InvestigationStepState.DONE, minutesAgo = 9, measured = false),
            step(3, "kex_recent_changes", InvestigationStepState.FAILED, minutesAgo = 2, measured = null)
        ),
        conclusion = null,
        linkedIncidentId = null,
        linkedActionId = "d1",
        serverTimestampEpochMs = CAPTURE_NOW_MS,
        fetchedAtEpochMs = CAPTURE_NOW_MS,
        phases = listOf(
            phase("TRIAGED", "Triée", InvestigationPhaseKind.WORK, from = 20, to = 16),
            phase("INVESTIGATING", "En cours", InvestigationPhaseKind.WORK, from = 16, to = 4),
            phase("AWAITING_APPROVAL", "Validation", InvestigationPhaseKind.WAITING_HUMAN, from = 4, to = null)
        ),
        hypotheses = listOf(
            InvestigationHypothesis("h1", "Un membre a quitté le groupe", HypothesisStatus.SUPPORTED, 78),
            InvestigationHypothesis("h2", "Le broker est saturé", HypothesisStatus.REFUTED, 5),
            InvestigationHypothesis("h3", "Le schéma a changé", HypothesisStatus.PROPOSED)
        ),
        toolCallCount = 3
    )

    private fun step(index: Int, tool: String, state: InvestigationStepState, minutesAgo: Long, measured: Boolean?) =
        InvestigationStep(
            id = "s$index",
            index = index,
            title = tool,
            state = state,
            durationLabel = "2 s",
            progressPercent = null,
            mcpTool = tool,
            summary = "Relevé $index",
            rawOutput = "{}",
            executedAtEpochMs = CAPTURE_NOW_MS - minutesAgo * MINUTE_MS,
            measured = measured
        )

    private fun phase(state: String, label: String, kind: InvestigationPhaseKind, from: Long, to: Long?) = InvestigationPhase(
        state = state,
        label = label,
        kind = kind,
        startedAtEpochMs = CAPTURE_NOW_MS - from * MINUTE_MS,
        endedAtEpochMs = to?.let { CAPTURE_NOW_MS - it * MINUTE_MS }
    )

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
