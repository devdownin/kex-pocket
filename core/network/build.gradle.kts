import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.plugin)
}

android {
    namespace = "com.kex.pocket.core.network"
    compileSdk = 35
    defaultConfig {
        minSdk = 35
        val apiBaseUrl = (project.findProperty("kexApiBaseUrl") as String?)
            ?: "https://api.kex-anharness.internal/"
        val a2aBaseUrl = (project.findProperty("kexA2aBaseUrl") as String?)
            ?: "https://a2a.kex-anharness.internal/"
        buildConfigField("String", "KEX_API_BASE_URL", "\"$apiBaseUrl\"")
        buildConfigField("String", "KEX_A2A_BASE_URL", "\"$a2aBaseUrl\"")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
