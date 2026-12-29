<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="site/brand/pocket-dark.svg">
  <img src="site/brand/pocket.svg" alt="Argos Pocket" width="96">
</picture>

# Argos Pocket

### Mobile SRE Cockpit

**See the incident. Check the evidence. Decide from your phone.**

[![Android CI](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml)
[![Security Scan](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml)
[![GitHub Pages](https://github.com/devdownin/kex-pocket/actions/workflows/static.yml/badge.svg)](https://devdownin.github.io/kex-pocket/)
[![Android 15+](https://img.shields.io/badge/Android-15%2B_(API_35)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![A2A v1.0](https://img.shields.io/badge/A2A-v1.0_JSON--RPC_%2B_SSE-9D2466)](docs/integration-kex-anharness.md)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-9D2466.svg)](LICENSE)

[Website](https://devdownin.github.io/kex-pocket/) · [Five screens](#five-screens) · [Deciding safely](#deciding-safely-from-a-phone) · [Quick start](#quick-start) · [Under the hood](#under-the-hood) · [Documentation](#documentation) · [Français](README.fr.md)

</div>

---

You are on call, and not at your desk. Something is wrong with payments, and an action is waiting for your approval. Is it safe? Who measured what? What happens if you say no?

Argos Pocket is the Android app for that moment. It shows the state of your processes, the evidence behind each incident and the action being proposed, then lets you approve or reject it. The work itself is done by [Argos Supervisor](https://github.com/devdownin/Kex-anHarness), the server it connects to.

| Supervision | Incidents | Agent IA (A2A v1.0) | Investigations | Actions |
| :---: | :---: | :---: | :---: | :---: |
| <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/supervision-dark.webp"><img src="site/screens/supervision-light.webp" alt="Supervision" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/incidents-dark.webp"><img src="site/screens/incidents-light.webp" alt="Incidents" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/agent-dark.webp"><img src="site/screens/agent-light.webp" alt="Agent IA" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/investigations-dark.webp"><img src="site/screens/investigations-light.webp" alt="Investigations" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/actions-dark.webp"><img src="site/screens/actions-light.webp" alt="Actions" width="160"></picture> |

*The five screens, with demonstration data. The app is in French.*

## Five screens

| Your question | Screen | What you see |
|---|---|---|
| Is everything all right? | **Supervision** | One tile per process, open alerts over 24 hours, and any decision waiting for you |
| What is broken, and since when? | **Incidents** | Alerts without duplicates, with their duration, diagnosis and evidence |
| Can you explain that? | **Agent IA** | A conversation with the supervision agent, answered as it writes |
| What has already been checked? | **Enquêtes** (investigations) | Each hypothesis with its confidence, and every tool called: succeeded, failed or refused |
| Should I approve this? | **Actions** | The risk, the expected effect and the time left, then approve or reject; past decisions stay listed |

From Supervision, you can also open the Kafka topics and their consumer lag, and the track record of the agent itself.

## Deciding safely from a phone

A phone gets lost, loses its signal and is used in a hurry. Argos Pocket is built around that:

- **Your fingerprint, face or screen lock confirms.** It is asked for every production action, and everywhere from moderate risk upwards.
- **No signal, no approval.** Offline, you can read the last known state, but not decide on it.
- **Old data says so.** After two minutes without news, the screen is marked as out of date.
- **A missing value stays missing.** It is shown as `—`, never as zero.
- **One tap counts once.** A repeated request cannot approve the same action twice from the app.
- **Your key stays on the phone.** It is encrypted by the Android Keystore and left out of backups.

The server still has the last word: it checks your role on every decision.

## When it helps

- **Approving an action during on-call duty**, after reading the evidence, or rejecting it with a reason.
- **Checking whether a delay is shrinking** before you open your laptop.
- **Following an investigation** while a colleague works on the fix.
- **Showing the experience to a team** with the demonstration version, which needs no server.

## Quick start

**Try it without a server.** On a phone or emulator with Android 15 or later, install `app-mock-debug` from the [releases page](https://github.com/devdownin/kex-pocket/releases). Release `v0.0.1` is a preview, older than the screens above. For the current version, build it with JDK 17 and the Android SDK (API 35):

```bash
git clone https://github.com/devdownin/kex-pocket.git && cd kex-pocket
./gradlew :app:assembleMockDebug
```

**Connect it to your Argos Supervisor.** Build the live version with the address of your server:

```bash
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl="https://supervisor.example.com/" \
  -PkexA2aBaseUrl="https://supervisor.example.com/"
```

Then tap the status badge at the top of the screen and enter your API key or access token.

| To use | Switch on in Argos Supervisor |
|---|---|
| The conversation | `kex.a2a.server.enabled=true` |
| Investigations | `kex.agent.investigation.enabled=true` |
| Kafka topics and lag | `kex.agent.kafka.connection`, set to an Argos Explorer connection |

## Under the hood

```mermaid
flowchart LR
    subgraph APP["Argos Pocket · Android 15+"]
        UI["Five screens<br/>Jetpack Compose"] --- RULES["Local rules<br/>freshness, approval"]
        RULES --- CACHE["Dated cache<br/>Room"]
        KEY["Key in the<br/>Android Keystore"]
    end
    APP -- "REST" --> SUP["Argos Supervisor"]
    APP -- "A2A v1.0" --> SUP
```

| Layer | Technologies |
|---|---|
| **App** | Kotlin 2.0, Jetpack Compose, Material 3, Hilt, in 14 Gradle modules |
| **Network** | Retrofit, OkHttp, server-sent events, A2A v1.0 |
| **Phone** | Room, Android Keystore (AES-256-GCM), BiometricPrompt |
| **Checks** | Detekt, JaCoCo, Robolectric, Roborazzi screenshots, Trivy |

**What it leaves to the server.** The app contains no AI model and no supervision rule. It never connects to Kafka or Prometheus itself.

## Roadmap

| Status | Capability |
|---|---|
| **Implemented** | Everything described above |
| **In Progress** | Screens for monitoring proposals, the exact call behind a decision, confirming an investigation, and changing server without rebuilding |
| **Planned** | Signing in through your identity provider, with automatic renewal |
| **Under Consideration** | Push notifications and live events, which need server support; rich cards in the conversation |

There are no push notifications yet: the app does not replace your paging tool.

## Documentation

These guides are in French.

| I want to… | Read |
|---|---|
| Connect the app to a server | [`docs/integration-kex-anharness.md`](docs/integration-kex-anharness.md) |
| Understand the modules and rules | [`docs/architecture.md`](docs/architecture.md) |
| See the API it uses | [`docs/api-contract.yaml`](docs/api-contract.yaml) |
| Build, test and release | [`docs/ci-cd.md`](docs/ci-cd.md) |

## Contributing

Read [`CONTRIBUTING.md`](CONTRIBUTING.md), then check your change:

```bash
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug
```

If a screen changes on purpose, record its reference image again with `./gradlew recordRoborazziMockDebug`, or add the `captures` label to the pull request.

## License and status

In active development, version `1.0.0-mvp`. [GNU General Public License v3.0](LICENSE). Argos Pocket was formerly named Kex Pocket: the `kex-pocket` repository and the `com.kex.pocket` package keep that name.

---

Argos Pocket is the mobile companion of Argos Supervisor, in the [ARGOS suite](https://github.com/devdownin/Argos).
