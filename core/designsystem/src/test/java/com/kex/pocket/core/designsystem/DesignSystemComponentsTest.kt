package com.kex.pocket.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kex.pocket.core.designsystem.components.EpistemicBadge
import com.kex.pocket.core.designsystem.components.HolographicAiCube3D
import com.kex.pocket.core.designsystem.components.RiskGauge3DCanvas
import com.kex.pocket.core.designsystem.components.SystemHealthRing3D
import com.kex.pocket.core.designsystem.theme.KexTheme
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.HealthStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DesignSystemComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun systemHealthRing3D_rendersScoreInDarkAndLightThemes() {
        composeRule.setContent {
            KexTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    SystemHealthRing3D(
                        healthScore = 86,
                        healthStatus = HealthStatus.DEGRADED
                    )
                }
            }
        }
        composeRule.onNodeWithText("86%").assertIsDisplayed()
    }

    @Test
    fun systemHealthRing3D_rendersLightThemeCleanly() {
        composeRule.setContent {
            KexTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    SystemHealthRing3D(
                        healthScore = 99,
                        healthStatus = HealthStatus.HEALTHY
                    )
                }
            }
        }
        composeRule.onNodeWithText("99%").assertIsDisplayed()
    }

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

    @Test
    fun holographicCubeAndRiskGauge_renderWithoutError() {
        composeRule.setContent {
            KexTheme(darkTheme = true) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Column {
                        HolographicAiCube3D()
                        RiskGauge3DCanvas(
                            risk = ActionRisk.MODERATE,
                            riskSubtitle = "15s latency"
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("15s latency").assertIsDisplayed()
    }
}
