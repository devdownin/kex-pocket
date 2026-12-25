package com.kex.pocket.core.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.kex.pocket.core.designsystem.components.KexBackground
import com.kex.pocket.core.designsystem.theme.KexTheme
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion

/** Un téléphone de 360 dp, assez haut pour montrer un écran entier sans défiler. */
const val PHONE_QUALIFIERS = "w360dp-h1100dp-xhdpi"

/** L'instant de toutes les captures : 15 décembre 2025, 12:00 UTC. */
const val CAPTURE_NOW_MS = 1_765_800_000_000L

/**
 * Compare un écran à `src/test/screenshots/<name>.png`, dans le module du test.
 *
 * L'enregistrement ou la comparaison se choisit au lancement (`-PrecordScreenshots`), jamais ici.
 */
fun ComposeContentTestRule.captureScreen(
    name: String,
    darkTheme: Boolean = true,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    setContent {
        val density = LocalDensity.current
        KexTheme(darkTheme = darkTheme) {
            CompositionLocalProvider(
                LocalReducedMotion provides true,
                LocalDensity provides Density(density.density, fontScale)
            ) {
                KexBackground { content() }
            }
        }
    }
    onRoot().captureRoboImage(
        filePath = "src/test/screenshots/$name.png",
        roborazziOptions = RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(changeThreshold = CHANGE_THRESHOLD)
        )
    )
}

/**
 * Aucun écart admis : deux enregistrements en CI donnent les mêmes pixels, et un mot remplacé n'en
 * change que quelques centaines sur 1,6 million. Un seuil d'un pour mille l'a laissé passer.
 */
private const val CHANGE_THRESHOLD = 0f
