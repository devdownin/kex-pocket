# Argos Pocket (`AS-PKT`, dépôt `kex-pocket`, paquet `com.kex.pocket`)

> Fait partie de la [suite Argos](https://devdownin.github.io/Argos/) : [Argos Portal](https://github.com/devdownin/Argos) · [Argos Explorer](https://github.com/devdownin/Kafkaexplorer) · [Argos Supervisor](https://github.com/devdownin/Kex-anHarness) · [Argos Architect](https://github.com/devdownin/myarchitect) · [Argos RAG](https://github.com/devdownin/SpectraLLM) · **Argos Pocket**

[![Android CI](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml)
[![Security Scan](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml)
[![GitHub Pages](https://github.com/devdownin/kex-pocket/actions/workflows/static.yml/badge.svg)](https://devdownin.github.io/kex-pocket/)

Client mobile natif **Android 15+ (API 35)** pour superviser **Argos Supervisor** (`Kex-anHarness`), analyser les incidents, suivre les investigations et gouverner les décisions et propositions ARGOS avec **zéro logique d'agent embarquée**.

- **Page de présentation (GitHub Pages)** : https://devdownin.github.io/kex-pocket/
- **Architecture** : [docs/architecture.md](docs/architecture.md)
- **Intégration Argos Supervisor (REST + A2A v1.0)** : [docs/integration-kex-anharness.md](docs/integration-kex-anharness.md)
- **API REST consommée (OpenAPI 3.1, `/api/agent/...`)** : [docs/api-contract.yaml](docs/api-contract.yaml)
- **CI/CD & Qualité** : [docs/ci-cd.md](docs/ci-cd.md)

---

## Points clés

- **Android 15+ pur** : Kotlin `2.0.21`, Jetpack Compose (BOM `2024.12.01`), Material 3, Edge-to-Edge, Predictive Back, `WindowSizeClass`, double thème Sombre/Clair et mode `Reduced Motion`.
- **Écrans denses et graphiques** : barre des états, tuiles des processus, alertes sur un axe de 24 heures, parcours d'enquête, risque, confiance et échéance. Un graphique ne montre que ce que le serveur fournit ; une valeur absente se lit « — ».
- **Intégration Argos Supervisor (`Kex-anHarness`)** :
  - **REST (`/api/agent/...`)** : identité & capacités (`/whoami`), vue d'ensemble de la supervision, alertes (incidents), décisions gouvernées + appel MCP planifié (`/decisions/{id}/call`) + `Idempotency-Key`, propositions ARGOS (`/supervision/proposals`), audit, enquêtes + confirmation humaine (`/investigations/{id}/confirm`), historique des processus, performance de l'agent, topics Kafka et lag ; battement de cœur sur `supervision/status` et cache Room horodaté.
  - **Client A2A v1.0 (JSON-RPC 2.0 + SSE)** : carte `/.well-known/agent-card.json`, dialogue `SendStreamingMessage` sur l'endpoint déclaré par la carte, repli `SendMessage`, états `TASK_STATE_*`.
- **Sécurité & Gouvernance** : Android Keystore AES-256-GCM, clé d'API ou jeton OIDC en Bearer (`AuthTokenInterceptor`), surcharge d'URL serveur à l'exécution (`DynamicBaseUrlInterceptor`), `BiometricPrompt` obligatoire en `PROD-EU-WEST`, `Idempotency-Key` UUID envoyé sur les approbations/refus, RBAC synchronisé depuis `/api/agent/whoami`.

---

## Architecture Clean Multi-Modules (14 modules)

| Couche | Modules | Rôle |
| :--- | :--- | :--- |
| **Application** | `:app` | Hilt, `MainActivity`, navigation 5 onglets, deep links `kex://`, smoke test instrumenté |
| **Features (MVVM)** | `:feature:supervision`, `:feature:incidents`, `:feature:agent`, `:feature:investigations`, `:feature:actions` | Les 5 écrans du cockpit SRE |
| **Domaine & Données** | `:domain`, `:data` | Règles métier pures (JaCoCo ≥ 75 %), repositories `mock` et `prod` (REST/SSE + A2A + Room) |
| **Core** | `:core:model`, `:core:designsystem`, `:core:screenshot`, `:core:network`, `:core:database`, `:core:security` | Modèles, graphiques Compose (+ tests Robolectric/Roborazzi API 35), Retrofit/SSE/A2A (+ tests `MockWebServer`), Room/DataStore, Keystore/Biométrie |

---

## Démarrage rapide (JDK 17 + Android SDK 35)

```bash
# 1. Compiler l'APK Mock autonome (sans serveur requis)
./gradlew :app:assembleMockDebug

# 2. Compiler l'APK Prod pointant vers votre passerelle Kex-anHarness (REST + A2A)
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl=https://kex.votre-domaine.tld/ \
  -PkexA2aBaseUrl=https://kex.votre-domaine.tld/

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
- **`record-screenshots.yml`** : réenregistre les captures de référence des écrans quand une PR porte le label `captures`.
- **`static.yml`** : déploiement automatique de `site/` sur GitHub Pages.

## Licence

Distribué sous la licence définie dans [LICENSE](LICENSE).
