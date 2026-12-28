<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="site/brand/pocket-dark.svg">
  <img src="site/brand/pocket.svg" alt="Argos Pocket" width="96">
</picture>

# ARGOS Pocket (`AS-PKT`)

### Cockpit mobile SRE pour ARGOS Supervisor

**Visibilité opérationnelle native Android 15+, dialogue agent A2A v1.0 et validations sous garde biométrique — avec zéro logique d'agent embarquée.**

[![Android CI](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml)
[![Security Scan](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml)
[![GitHub Pages](https://github.com/devdownin/kex-pocket/actions/workflows/static.yml/badge.svg)](https://devdownin.github.io/kex-pocket/)
[![Android 15+](https://img.shields.io/badge/Android-15%2B_(API_35)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![A2A v1.0](https://img.shields.io/badge/A2A-v1.0_JSON--RPC_%2B_SSE-9D2466)](docs/integration-kex-anharness.md)
[![Licence : GPL v3](https://img.shields.io/badge/License-GPLv3-9D2466.svg)](LICENSE)

[Site web](https://devdownin.github.io/kex-pocket/) · [Présentation](#présentation-produit) · [Capacités clés](#capacités-clés) · [Écosystème ARGOS](#écosystème-argos) · [Captures](#captures--démonstrations) · [Démarrage rapide](#démarrage-rapide) · [Feuille de route](#feuille-de-route) · [Documentation](#documentation) · [English](README.md)

</div>

---

> **Argos Pocket** (code `AS-PKT`) est le nom produit de **Kex Pocket** au sein de la [suite ARGOS](#écosystème-argos). Le dépôt `kex-pocket` et le package Android `com.kex.pocket` conservent leurs identifiants techniques.

---

## Présentation produit

**ARGOS Pocket (`AS-PKT`)** est le **cockpit mobile SRE natif Android 15+ (API 35)** de la suite **ARGOS**. Connecté exclusivement à **Argos Supervisor (`AS-SUP`)** via REST (`/api/agent/...`) et **A2A v1.0** (JSON-RPC 2.0 + SSE), il permet aux équipes d'astreinte de suivre la santé de la production, trier les alertes dédupliquées, suivre les enquêtes en cours, dialoguer avec l'agent, consulter le lag Kafka et approuver ou refuser des actions gouvernées sur le terrain.

Conçu avec **zéro logique d'agent embarquée**, Argos Pocket n'affiche que ce qu'Argos Supervisor démontre : chaque élément conserve sa nature épistémique (`OBSERVATION`, `HYPOTHESIS`, `DIAGNOSTIC`, `RECOMMENDATION`, `EXECUTED`, `VERIFIED`), et toute valeur absente côté serveur se lit explicitement `—` (jamais `0`).

---

## Le défi

Les équipes SRE et d'astreinte sont rarement devant leur poste de travail lorsqu'un incident éclate :

- **Le triage mobile pousse souvent à décider à l'aveugle.** Les notifications d'astreinte n'offrent ni les preuves, ni le niveau de risque, ni la confiance, ni l'historique récent nécessaires pour approuver une remédiation en sécurité.
- **Embarquer de la logique métier sur mobile crée des dérives.** Ré-implémenter des seuils ou des règles d'agent sur smartphone diverge rapidement de la gouvernance serveur.
- **Valider une action en production exige une sécurité locale stricte.** Stockage matériel des jetons, requêtes idempotentes, respect des rôles et vérification biométrique sont indispensables.

---

## Vision produit

**Philosophie ARGOS : Comprendre les systèmes. Anticiper les incidents. Maîtriser la complexité.**

ARGOS Pocket étend la gouvernance ARGOS au mobile sans aucun compromis sur la rigueur :

- **Client léger et épistémiquement honnête :** tout le raisonnement, les politiques et la collecte restent dans **Argos Supervisor** ; Pocket vérifie la fraîcheur (seuil d'obsolescence `120 s`), déduplique les flux et n'invente jamais une mesure absente.
- **Défense en profondeur sur l'appareil :** les jetons Bearer sont chiffrés dans **Android Keystore (AES-256-GCM)** avec `allowBackup="false"`, le RBAC est synchronisé depuis `/api/agent/whoami`, les validations en production exigent **`BiometricPrompt`** et les écritures envoient un en-tête UUID **`Idempotency-Key`**.
- **Ergonomie Android 15+ native :** Jetpack Compose + Material 3, Edge-to-Edge, Predictive Back, mises en page adaptatives `WindowSizeClass`, thèmes sombre/clair, `Reduced Motion` et graphiques Canvas Compose vérifiés WCAG ≥ 4,5:1.

---

## Capacités clés

### Cinq onglets opérationnels + deux vues détaillées
- **Supervision :** état global (`HEALTHY`, `DEGRADED`, `CRITICAL`, `INDETERMINATE`), tuiles processus avec historique sur 20 cycles, axe d'alertes sur 24 heures, bandeau de décisions en attente et mise en pause/reprise globale.
  - **Topics & lag Kafka (sous-écran) :** consultation à la demande des topics, du lag par groupe et des tendances sur 2 points relayés par Argos Supervisor depuis Argos Explorer (verdicts `CAUGHT_UP`/`BEHIND`/`STALLED`/`PARTIAL`/`AHEAD`/`UNKNOWN` préservés).
  - **Performance de l'agent (sous-écran) :** cycles, décisions autonomes vs humaines, taux de pertinence et résultats d'exécution.
- **Incidents :** alertes dédupliquées et priorisées (`ERROR` → P1, `WARNING` → P2, `UNKNOWN` → P3) avec barres de durée 24 h, diagnostic, confiance, preuves MCP citées et liens profonds vers les enquêtes, actions et l'agent.
- **Agent IA (client A2A v1.0) :** découvre `/.well-known/agent-card.json` (QuickPrompts et réécriture des URLs loopback), diffuse en temps réel via `SendStreamingMessage` (SSE), réconcilie les coupures via `GetTask`, bascule sur `SendMessage` et supporte `CancelTask` et `SubscribeToTask`.
- **Enquêtes :** liste et détail des enquêtes à checkpoints d'Argos Supervisor, chronologie d'états, hypothèses calculées, résultats d'outils (`SUCCESS`/`ERROR`/`REFUSED`/non mesuré), ouverture et relance d'enquête.
- **Actions & Audit :** liste des décisions gouvernées avec niveaux de risque `N0`–`N3`, garde `BiometricPrompt` obligatoire en `PROD-EU-WEST` et sur actions à risque `MODERATE`/`HIGH`, envoi `Idempotency-Key` sur approbation/refus et consultation des 50 dernières entrées d'audit.

### Résilience hors ligne, sécurité & double flavor
- **Cache horodaté hors ligne :** cache Room (purge TTL `24 h` au retour au premier plan), battement de cœur `30 s` sur `supervision/status`, états explicites `LIVE` / `RECONNEXION` / `STALE` / `CACHE`, déduplication single-flight et `IdempotentRetryInterceptor`.
- **Flavors `mock` (autonome) et `prod` (live) :** explorez tous les écrans hors ligne avec `MockKexBackendEngine` (changement de rôle, SSE simulé, mode hors ligne) ou connectez-vous à un serveur Argos Supervisor réel.

---

## Cas d'usage

- **Approuver une action `N2` gouvernée en astreinte** — Vérifier les preuves d'incident et le niveau de risque, s'authentifier via `BiometricPrompt` et envoyer une approbation idempotente ou un refus motivé à Argos Supervisor.
- **Vérifier la tendance du lag Kafka sur le terrain** — Ouvrir Supervision → Topics Kafka pour vérifier si un groupe rattrape son retard (`CAUGHT_UP`) ou reste bloqué (`STALLED`) sans ouvrir d'ordinateur.
- **Dialoguer avec Argos Supervisor en A2A v1.0** — Poser des questions de suivi en streaming SSE directement ancrées dans les outils MCP connectés au serveur.
- **Démontrer le cockpit mobile SRE sans serveur** — Compiler la flavor `mock` pour évaluer les cinq écrans, les mises en page adaptatives et les rôles RBAC hors ligne.

---

## Pourquoi ARGOS

ARGOS Pocket est conçu spécifiquement comme le **compagnon mobile** d'**Argos Supervisor** — et non comme un tableau de bord générique ou un client de chat IA autonome.

### Périmètre — Ce que fait et ne fait pas ARGOS Pocket (`AS-PKT`)

| ARGOS Pocket (`AS-PKT`) **fait** | ARGOS Pocket (`AS-PKT`) **ne fait pas** |
|---|---|
| Se connecter nativement sur Android 15+ à **Argos Supervisor** en REST (`/api/agent/*`) et A2A v1.0 (JSON-RPC 2.0 + SSE) | Embarquer un LLM, des règles de décision ou une logique de supervision autonome sur le téléphone |
| Appliquer `BiometricPrompt`, le chiffrement Keystore AES-256-GCM, `Idempotency-Key` et le RBAC `/whoami` | Se connecter directement aux brokers Kafka, à Prometheus, Argos Explorer, Argos Architect ou Argos RAG |
| Mettre en cache Room des instantanés horodatés et signaler l'obsolescence au-delà de `120 s` | Recevoir des notifications push FCM, consommer un flux SSE global ou rendre des cartes A2UI pour l'instant (*Planifié / À l'étude*) |
| Accepter une clé d'API ou un jeton Bearer OIDC saisi manuellement dans les réglages | Gérer la connexion interactive OIDC/PKCE et le renouvellement automatique de jeton pour l'instant (*Planifié*) |

---

## Écosystème ARGOS

Argos Pocket est l'une des **six** applications de la [suite ARGOS](https://devdownin.github.io/Argos/), conçue pour vérifier que ce qui tourne en production correspond à ce que l'architecture avait prévu.

| Application | Code | Rôle dans la suite | Liens |
|---|---|---|---|
| **Argos Portal** | `AS-PTL` | **Point d'entrée.** Présente la suite, héberge le socle UI et les contrats canoniques, et démarre la pile Compose | [Site](https://devdownin.github.io/Argos/) · [Dépôt](https://github.com/devdownin/Argos) |
| **Argos Architect** | `AS-ARC` | **Conception.** Documente et audite l'architecture depuis le code et exporte les manifestes de supervision signés | [Site](https://devdownin.github.io/myarchitect/) · [Dépôt](https://github.com/devdownin/myarchitect) |
| **Argos Explorer** | `AS-EXP` | **Observation.** Explore Kafka en Flink SQL, trace les flux, prévoit les métriques et sert un MCP lecture seule | [Site](https://devdownin.github.io/Kafkaexplorer/) · [Dépôt](https://github.com/devdownin/Kafkaexplorer) |
| **Argos Supervisor** | `AS-SUP` | **Supervision.** Agent IA gouverné par des humains, moteur d'enquêtes, réconciliation des manifestes et intégration **AMIS** | [Site](https://devdownin.github.io/Kex-anHarness/) · [Dépôt](https://github.com/devdownin/Kex-anHarness) |
| **Argos RAG** | `AS-RAG` | **Connaissance.** RAG documentaire local cité, fine-tuning QLoRA/DPO, passerelle OpenAI gouvernée et MCP lecture seule | [Site](https://devdownin.github.io/SpectraLLM/) · [Dépôt](https://github.com/devdownin/SpectraLLM) |
| **Argos Pocket** *(ce dépôt)* | `AS-PKT` | **Cockpit mobile SRE.** Client natif Android 15+ pour Argos Supervisor (REST & A2A v1.0) | [Site](https://devdownin.github.io/kex-pocket/) · [Dépôt](https://github.com/devdownin/kex-pocket) |

---

## Vue d'architecture

### Topologie d'intégration

```mermaid
flowchart LR
    PKT["Argos Pocket (AS-PKT)<br/>Android 15+ · 14 Modules<br/>Keystore · BiometricPrompt · Room"] -- "REST /api/agent/* (Bearer + Idempotency-Key)" --> SUP["Argos Supervisor (AS-SUP)<br/>Centre d'opérations &amp; gouvernance"]
    PKT -- "A2A v1.0 JSON-RPC + SSE<br/>/.well-known/agent-card.json" --> SUP
    EXP["Argos Explorer (AS-EXP)<br/>Topics &amp; lag Kafka"] -. "relayé via MCP Supervisor" .-> SUP
    ARC["Argos Architect (AS-ARC)<br/>Manifestes &amp; propositions"] -. "ingéré par Supervisor" .-> SUP
    AMIS["Prometheus / Alertmanager /<br/>AMIS (dans AS-SUP)"] -. "alertes &amp; enquêtes" .-> SUP
```

### Architecture Clean multi-modules (14 modules)

| Module(s) | Responsabilité |
|---|---|
| `:app` | Point d'entrée Hilt, navigation Material 3, liens profonds (`kex://`), coquille adaptative, dialogue de fraîcheur & jeton |
| `:core:model` | Modèles métier immuables, types épistémiques, gravités et états de fraîcheur |
| `:core:designsystem` | `KexTheme` (sombre `#070B12` & clair), typographie, graphiques Canvas Compose WCAG ≥ 4,5:1, `Reduced Motion` |
| `:core:screenshot` | Harnais partagé de tests de régression visuelle Roborazzi |
| `:core:network` | Retrofit (`KexAgentApi`), client A2A v1.0 (`A2aClient`), `AuthTokenInterceptor`, `IdempotentRetryInterceptor`, `DynamicBaseUrlInterceptor`, logger anonymisant |
| `:core:database` | Room `KexDatabase` (`CachedSnapshotEntity` horodaté serveur & collecte, purge 24 h) |
| `:core:security` | `SecureTokenStorage` Android Keystore AES-256-GCM, `BiometricAuthenticator` |
| `:domain` | Règles déterministes pur Kotlin JVM (`FreshnessEvaluator`, `SseEventDeduplicator`, `ActionApprovalGuard`, plancher JaCoCo ≥ 75 %) |
| `:data` | Dépôts `mock` (`MockKexBackendEngine`) et `prod` (`ProdSupervision/Incident/Agent/Investigation/Action/Kafka/SessionRepository`) |
| `:feature:supervision`, `:feature:incidents`, `:feature:agent`, `:feature:investigations`, `:feature:actions` | Écrans, ViewModels, états UI et tests de capture Roborazzi |

---

## Captures & démonstrations

Les cinq écrans principaux du cockpit en thèmes clair et sombre (`site/screens/*.webp`, 720×1392) :

| Supervision | Incidents | Agent IA (A2A v1.0) | Enquêtes | Actions |
| :---: | :---: | :---: | :---: | :---: |
| <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/supervision-dark.webp"><img src="site/screens/supervision-light.webp" alt="Supervision" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/incidents-dark.webp"><img src="site/screens/incidents-light.webp" alt="Incidents" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/agent-dark.webp"><img src="site/screens/agent-light.webp" alt="Agent IA" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/investigations-dark.webp"><img src="site/screens/investigations-light.webp" alt="Enquêtes" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/actions-dark.webp"><img src="site/screens/actions-light.webp" alt="Actions" width="160"></picture> |

---

## Démarrage rapide

### Prérequis

- **JDK 17** et **Android SDK API 35** (Android 15)
- Pour la flavor `prod` : une instance **Argos Supervisor** (`Kex-anHarness`) accessible avec `kex.a2a.server.enabled=true` (et en option `kex.agent.investigation.enabled=true` et `kex.agent.kafka.connection`)

### Commandes de compilation et vérification

```bash
# APK de démonstration autonome hors ligne (sans serveur)
./gradlew :app:assembleMockDebug

# APK connecté à votre instance Argos Supervisor
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl="https://supervisor.example.com" \
  -PkexA2aBaseUrl="https://supervisor.example.com"

# Vérification locale complète (couverture :domain, tests unitaires, Roborazzi, Detekt, Lint)
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug
```

Saisissez votre clé d'API Argos Supervisor ou votre jeton Bearer OIDC dans l'application en touchant la pastille de fraîcheur en haut d'écran.

---

## Configuration & intégration

- **Contrat REST (`docs/api-contract.yaml`) :** contrat OpenAPI 3.1 validé en CI par `@redocly/cli` et `oasdiff`, décrivant 24 chemins / 25 opérations sous `/api/agent/*` (identité, supervision, alertes, décisions, audit, propositions, enquêtes, vue Kafka).
- **Contrat A2A v1.0 :** découvre `GET /.well-known/agent-card.json` et appelle `POST /api/agent/a2a/v1` avec l'en-tête `A2A-Version: 1.0`. Voir [`docs/integration-kex-anharness.md`](docs/integration-kex-anharness.md) pour la correspondance écran ↔ endpoint et les prérequis serveur.
- **Liens profonds :** `kex://incident/{incidentId}?env={env}`, `kex://agent?context={context}`, `kex://investigation/{taskId}?env={env}`, `kex://action/{actionId}?env={env}`.

---

## Socle technique

| Couche | Technologies vérifiées (`gradle/libs.versions.toml`) |
|---|---|
| **Plateforme & langage** | Android `minSdk 35` / `targetSdk 35` (Android 15+), Kotlin `2.0.21`, JDK `17`, Gradle `9.7.1`, AGP `8.5.2`, KSP `2.0.21-1.0.27` |
| **UI & architecture** | Jetpack Compose BOM `2024.12.01`, Material 3, Navigation Compose `2.8.5`, Lifecycle `2.8.7`, Hilt `2.52`, Coroutines `1.9.0` |
| **Réseau & stockage** | OkHttp `4.12.0` (`okhttp` + `okhttp-sse`), Retrofit `2.11.0`, Kotlinx Serialization `1.7.3`, Room `2.6.1`, DataStore `1.1.1`, AndroidX Biometric `1.1.0` |
| **Qualité & sécurité** | Detekt `1.23.8` + Compose Rules `0.4.23`, JaCoCo (`:domain` ≥ 75 %), Robolectric `4.14.1`, Roborazzi `1.46.1`, Redocly CLI, `oasdiff`, Trivy SARIF |

---

## Feuille de route

| Statut | Capacité |
|---|---|
| **Implémenté** | Architecture Clean 14 modules pure Android 15+ (`mock` & `prod`), cockpit 5 onglets (Supervision + historique processus + Topics/lag Kafka + Performance, Incidents, Agent IA A2A v1.0 SSE, Enquêtes, Actions + Audit), Android Keystore AES-256-GCM, `BiometricPrompt`, `Idempotency-Key`, RBAC `/whoami`, cache Room hors ligne & obsolescence 120 s |
| **En cours** | Branchement UI des capacités déjà prêtes côté réseau/OpenAPI : gouvernance des propositions ARGOS (`/supervision/proposals`), aperçu de l'appel MCP planifié (`/decisions/{id}/call`), confirmation humaine des enquêtes `CONFIRMING` (`/investigations/{id}/confirm`) et sélecteur d'URL serveur à chaud (`DynamicBaseUrlInterceptor`) |
| **Planifié** | Connexion interactive OIDC Authorization Code + PKCE & renouvellement automatique de jeton (`OAuthTokenAuthenticator` déjà présent dans `:core:network`) |
| **À l'étude** | Notifications push (FCM) & flux SSE global de supervision (dépendant du serveur) ; rendu de composants riches A2UI (`application/json+a2ui`) dans le chat Agent |

---

## Documentation

| Guide | Sujet |
|---|---|
| [`docs/architecture.md`](docs/architecture.md) | Architecture Clean 14 modules, règles épistémiques & garanties des graphiques Compose (FR) |
| [`docs/integration-kex-anharness.md`](docs/integration-kex-anharness.md) | Intégration REST & A2A v1.0 avec Argos Supervisor et périmètre explicite (FR) |
| [`docs/api-contract.yaml`](docs/api-contract.yaml) | Contrat OpenAPI 3.1 consommé depuis Argos Supervisor |
| [`docs/ci-cd.md`](docs/ci-cd.md) | Workflows GitHub Actions, label `captures` Roborazzi, Trivy & pipeline release (FR) |

---

## Contribuer

Les contributions sont bienvenues par Pull Request — voir [`CONTRIBUTING.md`](CONTRIBUTING.md). Avant de soumettre, exécutez :

```bash
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug
```

Si une modification d'interface change volontairement le rendu, mettez à jour les captures Roborazzi (`./gradlew recordRoborazziMockDebug`) ou ajoutez le label `captures` à la PR.

---

## Licence & statut du projet

- **Statut :** Développement open source actif (`1.0.0-mvp`, 20 suites de tests incluant 16 captures de référence Roborazzi et tests nocturnes sur émulateur API 35).
- **Licence :** **GNU General Public License v3.0** (`GPL-3.0`) — voir [`LICENSE`](LICENSE).
