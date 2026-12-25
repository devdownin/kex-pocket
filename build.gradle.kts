plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt.plugin) apply false
}

/*
 * Captures de référence : `testDebugUnitTest` les compare par défaut, `-PrecordScreenshots` les
 * réécrit. Le fuseau est fixé, les écrans affichant des heures.
 */
val recordScreenshots = providers.gradleProperty("recordScreenshots").isPresent
subprojects {
    tasks.withType<Test>().configureEach {
        val references = fileTree("src/test/screenshots") { include("*.png") }
        if (!recordScreenshots) inputs.files(references).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.doNotCacheIf("les références écrites ne sont pas une sortie déclarée") { recordScreenshots }
        outputs.upToDateWhen { !recordScreenshots }
        systemProperty("user.timezone", "UTC")
        systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        systemProperty(if (recordScreenshots) "roborazzi.test.record" else "roborazzi.test.verify", "true")
    }
}
