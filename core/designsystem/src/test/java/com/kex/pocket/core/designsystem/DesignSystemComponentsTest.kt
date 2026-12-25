package com.kex.pocket.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kex.pocket.core.designsystem.components.ApprovalPanel
import com.kex.pocket.core.designsystem.components.DecisionGauges
import com.kex.pocket.core.designsystem.components.EpistemicBadge
import com.kex.pocket.core.designsystem.components.GroupLagRow
import com.kex.pocket.core.designsystem.components.HypothesisBars
import com.kex.pocket.core.designsystem.components.InvestigationPathBar
import com.kex.pocket.core.designsystem.components.ProcessHistoryChart
import com.kex.pocket.core.designsystem.components.ProcessStateBar
import com.kex.pocket.core.designsystem.components.ProcessTileCard
import com.kex.pocket.core.designsystem.theme.KexTheme
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.GroupLag
import com.kex.pocket.core.model.HistoryPoint
import com.kex.pocket.core.model.HypothesisStatus
import com.kex.pocket.core.model.InvestigationHypothesis
import com.kex.pocket.core.model.InvestigationPhase
import com.kex.pocket.core.model.InvestigationPhaseKind
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.LagVerdict
import com.kex.pocket.core.model.ProcessCounts
import com.kex.pocket.core.model.ProcessState
import com.kex.pocket.core.model.ProcessTile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DesignSystemComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val now = 1_765_800_000_000L

    private fun render(darkTheme: Boolean = true, content: @Composable () -> Unit) {
        composeRule.setContent {
            KexTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalReducedMotion provides true) { Column { content() } }
            }
        }
    }

    @Test
    fun barreDEtats_compteAussiLesProcessusSansMesure() {
        render { ProcessStateBar(counts = ProcessCounts(error = 1, warning = 0, unknown = 2, ok = 7)) }
        composeRule.onNodeWithText("1 en erreur").assertIsDisplayed()
        composeRule.onNodeWithText("2 sans mesure").assertIsDisplayed()
        composeRule.onNodeWithText("7 OK").assertIsDisplayed()
    }

    @Test
    fun tuile_sansRetardMesure_neDitPasALHeure() {
        render(darkTheme = false) {
            ProcessTileCard(tile = ProcessTile("p", "reporting-db", ProcessState.UNKNOWN, null), onOpen = {})
        }
        composeRule.onNodeWithContentDescription("reporting-db, sans mesure, retard : —").assertIsDisplayed()
    }

    @Test
    fun tuile_ouvreSonAlerte() {
        var opened: String? = null
        render {
            ProcessTileCard(
                tile = ProcessTile("p", "payments", ProcessState.ERROR, 60_000L, alertId = "INC-1"),
                onOpen = { opened = it.alertId }
            )
        }
        composeRule.onNodeWithContentDescription("payments, en erreur, +1 min").performClick()
        assertEquals("INC-1", opened)
    }

    @Test
    fun groupe_sansMesure_neDitPasZeroMessage() {
        render { GroupLagRow(group = GroupLag("cg", LagVerdict.UNKNOWN), maxLag = 10L) }
        composeRule.onNodeWithText("lag non mesuré").assertIsDisplayed()
        composeRule.onNodeWithText("Non mesuré").assertIsDisplayed()
    }

    @Test
    fun historique_nommeLesCyclesSansReleve() {
        render {
            ProcessHistoryChart(points = listOf(HistoryPoint(0L, ProcessState.OK, 0L), HistoryPoint(1L, null)))
        }
        composeRule.onNodeWithText("1 sans relevé").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("2 derniers cycles : 1 OK, 1 sans relevé").assertIsDisplayed()
    }

    @Test
    fun decision_montreCeQueLeServeurNAPasFourni() {
        render { DecisionGauges(action = action(), nowEpochMs = now) }
        composeRule.onNodeWithText("non déclaré").assertIsDisplayed()
        composeRule.onNodeWithText("non chiffrée").assertIsDisplayed()
        composeRule.onNodeWithText("sans échéance").assertIsDisplayed()
    }

    @Test
    fun approbation_verrouillee_ditPourquoiEtDesactiveLesBoutons() {
        render {
            ApprovalPanel(
                action = action(),
                nowEpochMs = now,
                canApprove = false,
                disabledReason = "Hors ligne",
                onApproveClick = {},
                onRejectClick = {}
            )
        }
        composeRule.onNodeWithText("Hors ligne").assertExists()
        composeRule.onNodeWithText("Approuver").assertIsNotEnabled()
        composeRule.onNodeWithText("Rejeter").assertIsNotEnabled()
    }

    @Test
    fun enquete_dessineParcoursHypothesesEtAppels() {
        render(darkTheme = false) {
            InvestigationPathBar(
                phases = listOf(
                    InvestigationPhase("TRIAGED", "Triée", InvestigationPhaseKind.WORK, now - 90_000L, now - 60_000L),
                    InvestigationPhase("AWAITING_APPROVAL", "Attente d'accord", InvestigationPhaseKind.WAITING_HUMAN, now - 60_000L, null)
                ),
                nowEpochMs = now
            )
            HypothesisBars(listOf(InvestigationHypothesis("h", "Partition bloquée", HypothesisStatus.INCONCLUSIVE, null)))
        }
        composeRule.onNodeWithContentDescription("Parcours de l'enquête, état actuel Attente d'accord").assertExists()
        composeRule.onNodeWithText("Partition bloquée").assertIsDisplayed()
        composeRule.onNodeWithText("Non conclue · non chiffrée").assertIsDisplayed()
    }

    private fun action() = ActionProposal(
        id = "d1",
        code = "RESTART",
        environment = KexEnvironment.RECETTE,
        title = "Redémarrer",
        targetComponent = "orders",
        reason = "Lag",
        evidenceContext = "—",
        linkedIncidentId = null,
        diagnosticConfidence = null,
        expectedOutcome = "—",
        risk = ActionRisk.HIGH,
        riskSubtitle = "Niveau non déclaré",
        requiredRole = "ADMIN",
        lifecycle = ActionLifecycleSteps(proposedAt = "t0"),
        serverTimestampEpochMs = now,
        fetchedAtEpochMs = now
    )

    @Test
    fun epistemicBadge_rendersAllEpistemicStates() {
        composeRule.setContent {
            KexTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Column {
                        EpistemicType.entries.forEach { type ->
                            EpistemicBadge(type = type)
                        }
                    }
                }
            }
        }
        EpistemicType.entries.forEach { type ->
            composeRule.onNodeWithText(type.label, ignoreCase = true).assertIsDisplayed()
        }
    }
}
