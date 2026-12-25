package com.kex.pocket

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesAndNavigatesBetweenCockpitTabs() {
        assertScreenTitle("Supervision")

        openTab("Incidents")
        assertScreenTitle("Incidents")

        openTab("Actions")
        assertScreenTitle("Actions")
    }

    // Le titre et l'onglet portent le même mot : c'est leur rôle qui les distingue.
    private fun assertScreenTitle(title: String) {
        composeRule.onNode(hasText(title) and isHeading()).assertIsDisplayed()
    }

    private fun openTab(label: String) {
        composeRule.onNode(hasText(label) and isSelectable()).performClick()
    }
}
