<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="site/brand/pocket-dark.svg">
  <img src="site/brand/pocket.svg" alt="Argos Pocket" width="96">
</picture>

# Argos Pocket

### Le cockpit mobile d'astreinte

**Voyez l'incident. Vérifiez les preuves. Décidez depuis votre téléphone.**

[![Android CI](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml)
[![Security Scan](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml)
[![GitHub Pages](https://github.com/devdownin/kex-pocket/actions/workflows/static.yml/badge.svg)](https://devdownin.github.io/kex-pocket/)
[![Android 15+](https://img.shields.io/badge/Android-15%2B_(API_35)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![A2A v1.0](https://img.shields.io/badge/A2A-v1.0_JSON--RPC_%2B_SSE-9D2466)](docs/integration-kex-anharness.md)
[![Licence : GPL v3](https://img.shields.io/badge/License-GPLv3-9D2466.svg)](LICENSE)

[Site web](https://devdownin.github.io/kex-pocket/) · [Cinq écrans](#cinq-écrans) · [Décider sans risque](#décider-sans-risque-depuis-un-téléphone) · [Démarrage rapide](#démarrage-rapide) · [Sous le capot](#sous-le-capot) · [Documentation](#documentation) · [English](README.md)

</div>

---

Vous êtes d'astreinte, loin de votre bureau. Quelque chose ne va pas dans les paiements, et une action attend votre accord. Est-elle sûre ? Qui a mesuré quoi ? Que se passe-t-il si vous refusez ?

Argos Pocket est l'application Android de ce moment-là. Elle montre l'état de vos processus, les preuves derrière chaque incident et l'action proposée, puis vous laisse l'approuver ou la rejeter. Le travail lui-même est fait par [Argos Supervisor](https://github.com/devdownin/Kex-anHarness), le serveur auquel elle se connecte.

| Supervision | Incidents | Agent IA (A2A v1.0) | Enquêtes | Actions |
| :---: | :---: | :---: | :---: | :---: |
| <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/supervision-dark.webp"><img src="site/screens/supervision-light.webp" alt="Supervision" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/incidents-dark.webp"><img src="site/screens/incidents-light.webp" alt="Incidents" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/agent-dark.webp"><img src="site/screens/agent-light.webp" alt="Agent IA" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/investigations-dark.webp"><img src="site/screens/investigations-light.webp" alt="Enquêtes" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/actions-dark.webp"><img src="site/screens/actions-light.webp" alt="Actions" width="160"></picture> |

*Les cinq écrans, avec des données de démonstration.*

## Cinq écrans

| Votre question | Écran | Ce que vous voyez |
|---|---|---|
| Tout va bien ? | **Supervision** | Une tuile par processus, les alertes ouvertes sur 24 heures et la décision qui vous attend |
| Qu'est-ce qui est en panne, et depuis quand ? | **Incidents** | Les alertes sans doublons, avec leur durée, leur diagnostic et leurs preuves |
| Peux-tu m'expliquer ? | **Agent IA** | Une conversation avec l'agent de supervision, dont la réponse s'affiche au fil de l'écriture |
| Qu'a-t-on déjà vérifié ? | **Enquêtes** | Chaque hypothèse avec sa confiance, et chaque outil appelé : réussi, en échec ou refusé |
| Dois-je approuver ? | **Actions** | Le risque, l'effet attendu et le temps restant, puis approuver ou rejeter ; les décisions passées restent listées |

Depuis Supervision, vous ouvrez aussi les topics Kafka et leur retard de consommation, ainsi que le bilan de l'agent lui-même.

## Décider sans risque depuis un téléphone

Un téléphone se perd, n'a plus de réseau et s'utilise dans l'urgence. Argos Pocket est conçu pour cela :

- **Votre empreinte, votre visage ou le code du téléphone confirme.** La vérification est demandée pour toute action en production, et partout dès le risque modéré.
- **Pas de réseau, pas d'approbation.** Hors ligne, vous lisez le dernier état connu, sans pouvoir décider dessus.
- **Une donnée ancienne le dit.** Après deux minutes sans nouvelles, l'écran est signalé comme périmé.
- **Une valeur absente reste absente.** Elle s'affiche `—`, jamais zéro.
- **Un appui compte une fois.** Une demande répétée ne peut pas approuver deux fois la même action depuis l'application.
- **Votre clé reste sur le téléphone.** Elle est chiffrée par le Keystore d'Android et exclue des sauvegardes.

Le serveur garde le dernier mot : il vérifie votre rôle à chaque décision.

## Quand elle aide

- **Approuver une action pendant l'astreinte**, après lecture des preuves, ou la rejeter avec un motif.
- **Vérifier si un retard se résorbe** avant d'ouvrir l'ordinateur.
- **Suivre une enquête** pendant qu'un collègue corrige.
- **Montrer l'expérience à une équipe** avec la version de démonstration, qui se passe de serveur.

## Démarrage rapide

**L'essayer sans serveur.** Sur un téléphone ou un émulateur sous Android 15 ou plus récent, installez `app-mock-debug` depuis la [page des versions](https://github.com/devdownin/kex-pocket/releases). La version `v0.0.1` est un aperçu, antérieur aux écrans ci-dessus. Pour la version actuelle, compilez-la avec le JDK 17 et le SDK Android (API 35) :

```bash
git clone https://github.com/devdownin/kex-pocket.git && cd kex-pocket
./gradlew :app:assembleMockDebug
```

**La relier à votre Argos Supervisor.** Compilez la version connectée avec l'adresse de votre serveur :

```bash
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl="https://supervisor.example.com/" \
  -PkexA2aBaseUrl="https://supervisor.example.com/"
```

Touchez ensuite la pastille d'état en haut de l'écran et saisissez votre clé d'API ou votre jeton d'accès.

| Pour utiliser | À activer dans Argos Supervisor |
|---|---|
| La conversation | `kex.a2a.server.enabled=true` |
| Les enquêtes | `kex.agent.investigation.enabled=true` |
| Les topics Kafka et leur retard | `kex.agent.kafka.connection`, vers une connexion Argos Explorer |

## Sous le capot

```mermaid
flowchart LR
    subgraph APP["Argos Pocket · Android 15+"]
        UI["Cinq écrans<br/>Jetpack Compose"] --- RULES["Règles locales<br/>fraîcheur, approbation"]
        RULES --- CACHE["Cache daté<br/>Room"]
        KEY["Clé dans le<br/>Keystore Android"]
    end
    APP -- "REST" --> SUP["Argos Supervisor"]
    APP -- "A2A v1.0" --> SUP
```

| Couche | Technologies |
|---|---|
| **Application** | Kotlin 2.0, Jetpack Compose, Material 3, Hilt, en 14 modules Gradle |
| **Réseau** | Retrofit, OkHttp, server-sent events, A2A v1.0 |
| **Téléphone** | Room, Android Keystore (AES-256-GCM), BiometricPrompt |
| **Contrôles** | Detekt, JaCoCo, Robolectric, captures Roborazzi, Trivy |

**Ce qu'elle laisse au serveur.** L'application ne contient ni modèle d'IA, ni règle de supervision. Elle ne se connecte jamais elle-même à Kafka ou à Prometheus.

## Feuille de route

| Statut | Capacité |
|---|---|
| **Implémenté** | Tout ce qui est décrit ci-dessus |
| **En cours** | Écrans pour les propositions de supervision, l'appel exact derrière une décision, la confirmation d'une enquête et le changement de serveur sans recompiler |
| **Planifié** | Connexion par votre fournisseur d'identité, avec renouvellement automatique |
| **À l'étude** | Notifications push et événements en direct, qui dépendent du serveur ; cartes enrichies dans la conversation |

Il n'y a pas encore de notifications push : l'application ne remplace pas votre outil d'alerte d'astreinte.

## Documentation

| Je veux… | Lire |
|---|---|
| Relier l'application à un serveur | [`docs/integration-kex-anharness.md`](docs/integration-kex-anharness.md) |
| Comprendre les modules et les règles | [`docs/architecture.md`](docs/architecture.md) |
| Voir l'API utilisée | [`docs/api-contract.yaml`](docs/api-contract.yaml) |
| Compiler, tester et publier | [`docs/ci-cd.md`](docs/ci-cd.md) |

## Contribuer

Lisez [`CONTRIBUTING.md`](CONTRIBUTING.md), puis vérifiez votre changement :

```bash
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug
```

Si un écran change volontairement, réenregistrez son image de référence avec `./gradlew recordRoborazziMockDebug`, ou ajoutez le label `captures` à la pull request.

## Licence et statut

En développement actif, version `1.0.0-mvp`. [GNU General Public License v3.0](LICENSE). Argos Pocket s'appelait Kex Pocket : le dépôt `kex-pocket` et le paquet `com.kex.pocket` gardent ce nom.

---

Argos Pocket est le compagnon mobile d'Argos Supervisor, dans la [suite ARGOS](https://github.com/devdownin/Argos).
