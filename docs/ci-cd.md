# CI/CD & Qualité — Argos Pocket (`AS-PKT`, `com.kex.pocket`)

> Fait partie de la [suite ARGOS](https://devdownin.github.io/Argos/) : [Argos Portal](https://github.com/devdownin/Argos) · [Argos Architect](https://github.com/devdownin/myarchitect) · [Argos Explorer](https://github.com/devdownin/Kafkaexplorer) · [Argos Supervisor](https://github.com/devdownin/Kex-anHarness) · [Argos RAG](https://github.com/devdownin/SpectraLLM) · **Argos Pocket**

## Vue d'ensemble des workflows GitHub Actions

| Workflow | Fichier | Déclencheurs | Rôle |
| :--- | :--- | :--- | :--- |
| **Android CI** | `.github/workflows/ci.yml` | `push` / `pull_request` (`main`, `develop`, `release/**`, hors `site/**`, `**.md`, `LICENSE`), manuel | Wrapper validation, YAML + OpenAPI 3.1 (`@redocly/cli` + `oasdiff` sur PR), Detekt + Compose rules (SARIF), tests unitaires + Robolectric UI + JaCoCo (`:domain`), Android Lint (SARIF), builds APK `mock` & `prod` (Debug + Release), `CI Gate` |
| **Android Release** | `.github/workflows/release.yml` | Tags `v*.*.*`, manuel (`build_flavor`) | Tests + JaCoCo + Lint, APKs & AAB `prod`, signature optionnelle, `SHA256SUMS.txt`, GitHub Release, distribution optionnelle Firebase App Distribution & Google Play Internal |
| **Security Scan** | `.github/workflows/security.yml` | `push` / `pull_request` (`main`), hebdo (lundi 06:00 UTC), manuel | Scan de secrets bloquant (Trivy), soumission du graphe Gradle (`dependency-submission`), scan vulnérabilités/misconfig (table + SARIF) |
| **Nightly Instrumented** | `.github/workflows/nightly-instrumented.yml` | Quotidien 03:00 UTC, manuel | Tests instrumentés Compose sur émulateur Android 15 (API 35) |
| **GitHub Pages** | `.github/workflows/static.yml` | `push` sur `main` (`site/**`, `static.yml`), manuel | Déploiement du site de présentation `site/` sur `https://devdownin.github.io/kex-pocket/` |
| **Dependabot** | `.github/dependabot.yml` | Hebdo (lundi 07:00 Europe/Paris) | PRs de mise à jour `gradle` (groupes AndroidX & Kotlin) et `github-actions` |

## Captures de référence

Les tests `*ScreenshotTest` des modules d'écran rendent le contenu de chaque écran avec Robolectric et le
comparent à `feature/<module>/src/test/screenshots/*.png` ; au moindre écart, `testDebugUnitTest`
échoue et la CI joint les images de comparaison (artefact `screenshot-differences`).

Quand un écran change volontairement, poser le label **`captures`** sur la PR :
`record-screenshots.yml` réenregistre les images sur la machine de référence (Linux de la CI) et les pousse sur
la branche. Ce commit ne relance pas la CI : regarder les images, puis pousser le commit suivant. Pour les
regarder en local : `./gradlew testDebugUnitTest -PrecordScreenshots` (les polices d'un autre système peuvent
différer, ne pas committer ces images).

## Branch Protection recommandée sur `main`

Dans **Settings → Branches → Branch protection rules (`main`)**, exiger :
- **`CI Gate`** (agrégateur de tous les jobs CI)
- **`Secret Scan (Trivy)`**

## Secrets optionnels pour `release.yml`

| Secret | Usage |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` | Signature automatique des APKs Release (`apksigner`) et de l'AAB (`jarsigner`) |
| `FIREBASE_APP_ID`, `FIREBASE_CREDENTIAL_FILE_CONTENT` | Envoi automatique de l'APK `mock` QA vers Firebase App Distribution (`qa-testers`) |
| `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` | Upload automatique de l'AAB `prod` signé sur la piste `internal` (`draft`) de Google Play |

Sans ces secrets, `release.yml` continue de fonctionner proprement et publie les artefacts non signés avec `SHA256SUMS.txt`.

## Commandes de vérification locales (JDK 17)

```bash
# Tests unitaires (domaine + JaCoCo, A2A MockWebServer, Robolectric Compose UI, ViewModels)
./gradlew :domain:check :domain:jacocoTestReport \
  :core:network:testDebugUnitTest \
  :core:designsystem:testDebugUnitTest \
  :feature:actions:testDebugUnitTest \
  :feature:supervision:testDebugUnitTest

# Android Lint (HTML, XML, TXT et SARIF)
./gradlew :app:lintMockDebug :app:lintProdDebug

# Validation stricte OpenAPI 3.1
npx --yes @redocly/cli@1.34.5 lint docs/api-contract.yaml
```

Pour la configuration des URLs backend (`-PkexApiBaseUrl`, `-PkexA2aBaseUrl`) et du protocole A2A, voir [docs/integration-kex-anharness.md](integration-kex-anharness.md).

## Alertes Dependabot

Consulter l'onglet **Security → Dependabot alerts** du dépôt pour traiter les alertes transitives (le job `dependency-submission` maintient le graphe Gradle à jour automatiquement).
