# Contributing to Argos Pocket (`AS-PKT`)

Thank you for contributing to **Argos Pocket** (`com.kex.pocket`), the native Android 15+ mobile SRE cockpit of the [ARGOS suite](https://devdownin.github.io/Argos/).

## Design Principles

- **Zero embedded agent logic:** Argos Pocket renders server-emitted epistemic states (`OBSERVATION`, `HYPOTHESIS`, `DIAGNOSTIC`, `RECOMMENDATION`, `EXECUTED`, `VERIFIED`) and never fabricates missing metrics (absent values render as `—`, never `0`).
- **Pure Android 15+ (API 35):** Kotlin, Jetpack Compose, Material 3, Edge-to-Edge, Predictive Back, `WindowSizeClass`, dark/light themes, and `Reduced Motion`.
- **Clean Architecture (14 modules):** keep `:domain` pure Kotlin JVM with ≥ 75% JaCoCo instruction coverage.

## Local Verification Before Opening a PR

Requires **JDK 17** and **Android SDK API 35**:

```bash
# Unit tests, pure-JVM domain coverage, Roborazzi screenshots, Detekt, Android Lint
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug

# Validate OpenAPI 3.1 contract
npx --yes @redocly/cli@1.34.5 lint docs/api-contract.yaml
```

## Screenshot Baselines (Roborazzi)

If a UI change intentionally alters rendered output:

1. Inspect local changes with `./gradlew testDebugUnitTest -PrecordScreenshots` (do not commit screenshots recorded on non-Linux hosts due to font differences).
2. Add the **`captures`** label to your Pull Request so `.github/workflows/record-screenshots.yml` records canonical Linux baselines automatically.

## OpenAPI Breaking Changes

Pull Requests are checked by `oasdiff` against `main`. Intentional breaking contract changes require the **`api-breaking`** label and an explicit note in the PR description.
