# Kex-anHarness Pocket (`com.kex.pocket`)

[![Android CI](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml)
[![Security Scan](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml)
[![GitHub Pages](https://github.com/devdownin/kex-pocket/actions/workflows/static.yml/badge.svg)](https://devdownin.github.io/kex-pocket/)

Client mobile natif **Android 15+ (API 35)** pour superviser les agents SRE **Kex-anHarness**, analyser les incidents, suivre les investigations et gouverner les actions critiques avec **zéro logique d'agent embarquée**.

- **Page de présentation (GitHub Pages)** : https://devdownin.github.io/kex-pocket/
- **Architecture** : [docs/architecture.md](docs/architecture.md)
- **Intégration Kex-anHarness (REST/SSE + A2A)** : [docs/integration-kex-anharness.md](docs/integration-kex-anharness.md)
- **Contrat OpenAPI 3.1 (`/mobile/v1`)** : [docs/api-contract.yaml](docs/api-contract.yaml)
- **CI/CD & Qualité** : [docs/ci-cd.md](docs/ci-cd.md)

---

## Points clés

- **Android 15+ pur** : Kotlin `2.0.21`, Jetpack Compose (BOM `2024.12.01`), Material 3, Edge-to-Edge, Predictive Back, `WindowSizeClass`, double thème Sombre/Clair et mode `Reduced Motion`.
- **Identité « Cosmic 3D SRE »** : shader GPU AGSL `RuntimeShader` + 5 composants Canvas 3D (`SystemHealthRing3D`, `IncidentTopology3DCanvas`, `HolographicAiCube3D`, `InvestigationPipeline3DCanvas`, `RiskGauge3DCanvas`).
- **Intégration hybride Kex-anHarness** :
  - **REST + SSE (`/mobile/v1`)** : supervision, incidents, gouvernance des actions, audit et push FCM, avec reconnexion SSE exponentielle (`Last-Event-ID` + `SseEventDeduplicator`) et cache Room horodaté.
  - **Client A2A natif (JSON-RPC 2.0 + SSE)** : découverte via `/.well-known/agent.json`, dialogue streaming `message/stream`, suivi d'investigations `tasks/get` et mapping direct vers les objets épistémiques (`OBSERVATION` → `VERIFIED`) et les CTA d'approbation (`input-required`).
- **Sécurité & Gouvernance** : Android Keystore AES-256-GCM, OAuth2/PKCE (`AuthTokenInterceptor`), `BiometricPrompt` obligatoire en `PROD-EU-WEST`, `Idempotency-Key` UUID, RBAC et redaction automatique des secrets dans les logs.

---

## Architecture Clean Multi-Modules (13 modules)

| Couche | Modules | Rôle |
| :--- | :--- | :--- |
| **Application** | `:app` | Hilt, `MainActivity`, navigation 5 onglets, deep links `kex://`, smoke test instrumenté |
| **Features (MVVM)** | `:feature:supervision`, `:feature:incidents`, `:feature:agent`, `:feature:investigations`, `:feature:actions` | Les 5 écrans du cockpit SRE |
| **Domaine & Données** | `:domain`, `:data` | Règles métier pures (JaCoCo ≥ 75 %), repositories `mock` et `prod` (REST/SSE + A2A + Room) |
| **Core** | `:core:model`, `:core:designsystem`, `:core:network`, `:core:database`, `:core:security` | Modèles, Cosmic 3D UI (+ tests Robolectric API 35), Retrofit/SSE/A2A (+ tests `MockWebServer`), Room/DataStore, Keystore/Biométrie |

---

## Démarrage rapide (JDK 17 + Android SDK 35)

```bash
# 1. Compiler l'APK Mock autonome (sans serveur requis)
./gradlew :app:assembleMockDebug

# 2. Compiler l'APK Prod pointant vers votre passerelle Kex-anHarness (REST + A2A)
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl=https://api.votre-domaine.tld/ \
  -PkexA2aBaseUrl=https://a2a.votre-domaine.tld/

# 3. Lancer tous les tests (domaine + JaCoCo, A2A MockWebServer, Robolectric UI, ViewModels)
./gradlew :domain:check :domain:jacocoTestReport \
  :core:network:testDebugUnitTest \
  :core:designsystem:testDebugUnitTest \
  :feature:actions:testDebugUnitTest \
  :feature:supervision:testDebugUnitTest

# 4. Android Lint (HTML, XML, TXT et SARIF)
./gradlew :app:lintMockDebug :app:lintProdDebug
```

---

## CI/CD & Sécurité

Le dépôt inclut une suite GitHub Actions complète documentée dans [docs/ci-cd.md](docs/ci-cd.md) :
- **`ci.yml`** : validation Wrapper, OpenAPI 3.1 (`@redocly/cli` + `oasdiff` sur PR), Detekt + Compose Rules (SARIF), tests unitaires + Robolectric + JaCoCo, Android Lint (SARIF), builds APK `mock`/`prod` et `CI Gate`.
- **`release.yml`** : packaging tagué `v*.*.*` (APKs + AAB `prod`, signature optionnelle, `SHA256SUMS.txt`, GitHub Release, Firebase App Distribution & Google Play Internal optionnels).
- **`security.yml`** : scan secrets Trivy, soumission du graphe Gradle (`dependency-submission`) et scan vulnérabilités/misconfig (SARIF).
- **`nightly-instrumented.yml`** : tests instrumentés Compose sur émulateur Android 15 (API 35).
- **`static.yml`** : déploiement automatique de `site/` sur GitHub Pages.

## Licence

Distribué sous la licence définie dans [LICENSE](LICENSE).
