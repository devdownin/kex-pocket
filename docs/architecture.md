# Architecture — Kex-anHarness Android (`com.kex.pocket`)

## Principes directeurs
- **Client natif pur (Android 15+ / API 35+)** : Kotlin + Jetpack Compose + Material 3 + Clean Architecture multi-modules (`minSdk = 35`, `compileSdk = 35`, `targetSdk = 35`), Edge-to-Edge natif et Predictive Back activé.
- **Zéro logique d'agent embarquée** : l'application affiche les objets épistémiques (`OBSERVATION`, `HYPOTHESIS`, `DIAGNOSTIC`, `RECOMMENDATION`, `EXECUTED`, `VERIFIED`) émis par le backend Kex-anHarness.
- **Identité visuelle "Cosmic 3D SRE"** : shader GPU AGSL `RuntimeShader` natif Android 15+ et rendus Canvas 3D/glow animés (anneau de santé, cube neural 3D, topologie isométrique, pipeline isométrique, jauge de risque) avec support du double thème (Sombre par défaut, Clair haute lisibilité) et mode `Reduced Motion` (`ANIMATOR_DURATION_SCALE == 0`).
- **Build Flavors** :
  - `mock` : moteur local réactif `MockKexBackendEngine` avec simulation SSE temps réel, scénarios SRE complets et contrôles de test (offline/stale, RBAC, thème).
  - `prod` : implémentation Retrofit + Room + OkHttp SSE branchée sur `/mobile/v1`.

## Découpage des modules
- `:app` — Application Hilt, `MainActivity` (`FragmentActivity`, Edge-to-Edge), Scaffold persistant, Navigation 5 onglets, Deep links `kex://`.
- `:core:model` — Modèles domaine immuables partagés.
- `:core:designsystem` — Thème M3, 5 composants Canvas 3D signature et 14 composants UX réutilisables.
- `:core:network` — Contrat Retrofit, intercepteurs (`X-Environment`, Auth, `Idempotency-Key`, redaction logs), client SSE résilient.
- `:core:database` — Cache Room horodaté (`serverTimestamp`, `fetchedAt`) et DataStore préférences.
- `:core:security` — Android Keystore AES-GCM, session OAuth2/PKCE, wrapper `BiometricPrompt`, générateur d'idempotence.
- `:domain` — Règles de fraîcheur/staleness, déduplication SSE et garde d'approbation d'actions.
- `:data` — Repositories Hilt (`mock` et `prod`).
- `:feature:supervision`, `:feature:incidents`, `:feature:agent`, `:feature:investigations`, `:feature:actions` — Les 5 écrans MVVM + layouts adaptatifs `WindowSizeClass`.
