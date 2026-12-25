# Architecture — Kex-anHarness Android (`com.kex.pocket`)

## Principes directeurs
- **Client natif pur (Android 15+ / API 35+)** : Kotlin + Jetpack Compose + Material 3 + Clean Architecture multi-modules (`minSdk = 35`, `compileSdk = 35`, `targetSdk = 35`), Edge-to-Edge natif et Predictive Back activé.
- **Zéro logique d'agent embarquée** : l'application affiche les objets épistémiques (`OBSERVATION`, `HYPOTHESIS`, `DIAGNOSTIC`, `RECOMMENDATION`, `EXECUTED`, `VERIFIED`) émis par le backend Kex-anHarness.
- **Graphiques d'exploitation** : Compose Canvas, sans décor animé. Un graphique s'appuie toujours sur une donnée du serveur, un état se lit à sa forme autant qu'à sa couleur, et une mesure absente n'est ni zéro ni « à l'heure ». Double thème (sombre par défaut), contraste ≥ 4,5 vérifié par `ChartLogicTest`, mode `Reduced Motion`.
- **Build Flavors** :
  - `mock` : moteur local réactif `MockKexBackendEngine` avec simulation SSE temps réel, scénarios SRE complets et contrôles de test (offline/stale, RBAC, thème).
  - `prod` : intégration combinant l'**API REST de Kex-anHarness (`/api/agent/...`)** (Retrofit `KexAgentApi` + `KexAgentMapper` + Room) et un **client A2A v1.0** (`A2aClient`, JSON-RPC 2.0 + SSE + Agent Card) pour le dialogue avec l'agent.

## Découpage des modules (14 modules)
- `:app` — Application Hilt, `MainActivity` (`FragmentActivity`, Edge-to-Edge), Scaffold persistant, Navigation 5 onglets, Deep links `kex://`, smoke test instrumenté (`MainActivitySmokeTest`).
- `:core:model` — Modèles domaine immuables `@Serializable` partagés.
- `:core:designsystem` — Thème M3 (`KexTheme`), graphiques (`SupervisionCharts`, `HistoryCharts`, `KafkaCharts`, `PerformanceCharts`, `InvestigationCharts`, `DecisionCharts`), composants réutilisables et tests UI Compose Robolectric (API 35).
- `:core:screenshot` — Outillage de test : `captureScreen` compare un écran à sa capture de référence (Roborazzi).
- `:core:network` — Contrat Retrofit `KexMobileApi`, URLs configurables via `BuildConfig` (`-PkexApiBaseUrl`, `-PkexA2aBaseUrl`), `RuntimeNetworkContext`, intercepteurs (`X-Environment`, `X-Tenant-Id`, `Authorization`, redaction logs), `SseEventClient` résilient (backoff 1s–30s), et package `a2a` (`A2aClient`, `A2aModels`, `A2aEpistemicMapper` + tests `MockWebServer`).
- `:core:database` — Cache Room horodaté (`serverTimestamp`, `fetchedAt`) et DataStore préférences (`UserPreferencesStore`).
- `:core:security` — Android Keystore AES-256-GCM (`SecureTokenStorage`), clé d'API Kex-anHarness (pas encore de login OIDC/PKCE), wrapper `BiometricPrompt`, générateur d'idempotence UUID.
- `:domain` — Règles de fraîcheur/staleness (`FreshnessEvaluator`), déduplication SSE (`SseEventDeduplicator`), garde d'approbation (`ActionApprovalGuard`) et seuil de couverture JaCoCo (≥ 75 %).
- `:data` — Repositories Hilt : flavor `mock` (`MockDataModule`) et flavor `prod` (`ProdDataModule` : `ProdSessionRepository`, `ProdSupervisionRepository`, `ProdKafkaRepository`, `ProdIncidentRepository`, `ProdAgentRepository`, `ProdInvestigationRepository`, `ProdActionRepository`, `ProdNotificationRepository`).
- `:feature:supervision`, `:feature:incidents`, `:feature:agent`, `:feature:investigations`, `:feature:actions` — Les 5 écrans MVVM + layouts adaptatifs `WindowSizeClass`.

## Documentation associée
- [docs/integration-kex-anharness.md](integration-kex-anharness.md) — Guide d'intégration hybride REST/SSE + A2A avec `kex-anharness`.
- [docs/api-contract.yaml](api-contract.yaml) — API REST de Kex-anHarness consommée par l'app (OpenAPI 3.1.0, `/api/agent/...`).
- [docs/ci-cd.md](ci-cd.md) — Pipelines GitHub Actions, Detekt, JaCoCo, SARIF et distribution.
