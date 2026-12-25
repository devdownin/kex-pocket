package com.kex.pocket.feature.actions

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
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
class ActionsScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun decisions_sombre() = capture("actions-sombre")

    @Test
    fun decisions_clair() = capture("actions-clair", darkTheme = false)

    @Test
    fun decisions_verrouillees() = capture("actions-verrouillees", blocked = "Rôle OPERATOR requis.")

    private fun capture(name: String, darkTheme: Boolean = true, blocked: String? = null) =
        composeRule.captureScreen(name, darkTheme) {
            ActionsContent(
                state = ActionsUiState(
                    pendingActions = listOf(action("d1", "Redémarrer le consommateur", ActionLifecycleSteps("15/12 11:50"))),
                    recentActions = listOf(
                        action("d2", "Rejouer la file d'erreurs", ActionLifecycleSteps("t0", "t1", "t2", "t3")),
                        action("d3", "Augmenter les partitions", ActionLifecycleSteps("t0", rejectedAt = "t1"))
                    )
                ),
                nowEpochMs = CAPTURE_NOW_MS,
                evaluateCanApprove = { (blocked == null) to blocked },
                onApprove = {},
                onReject = {},
                onClearFeedback = {},
                onOpenAudit = {}
            )
        }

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
