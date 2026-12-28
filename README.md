<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="site/brand/pocket-dark.svg">
  <img src="site/brand/pocket.svg" alt="Argos Pocket" width="96">
</picture>

# ARGOS Pocket (`AS-PKT`)

### Mobile SRE Cockpit for ARGOS Supervisor

**Native Android 15+ operational visibility, A2A v1.0 agent dialogue, and biometrically guarded approvals — with zero embedded agent logic.**

[![Android CI](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/ci.yml)
[![Security Scan](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml/badge.svg)](https://github.com/devdownin/kex-pocket/actions/workflows/security.yml)
[![GitHub Pages](https://github.com/devdownin/kex-pocket/actions/workflows/static.yml/badge.svg)](https://devdownin.github.io/kex-pocket/)
[![Android 15+](https://img.shields.io/badge/Android-15%2B_(API_35)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin 2.0](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![A2A v1.0](https://img.shields.io/badge/A2A-v1.0_JSON--RPC_%2B_SSE-9D2466)](docs/integration-kex-anharness.md)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-9D2466.svg)](LICENSE)

[Website](https://devdownin.github.io/kex-pocket/) · [Product Overview](#product-overview) · [Key Capabilities](#key-capabilities) · [ARGOS Ecosystem](#argos-ecosystem) · [Screenshots](#screenshots--demonstrations) · [Quick Start](#quick-start) · [Roadmap](#roadmap) · [Documentation](#documentation) · [Français](README.fr.md)

</div>

---

> **Argos Pocket** (code `AS-PKT`) is the product name of **Kex Pocket** within the [ARGOS suite](#argos-ecosystem). The `kex-pocket` repository and the Android package `com.kex.pocket` keep their technical identifiers.

---

## Product Overview

**ARGOS Pocket (`AS-PKT`)** is the **native Android 15+ (API 35) mobile SRE cockpit** of the **ARGOS** suite. Connected exclusively to **Argos Supervisor (`AS-SUP`)** over REST (`/api/agent/...`) and **A2A v1.0** (JSON-RPC 2.0 + SSE), it lets on-call engineers monitor production health, triage deduplicated alerts, follow live investigations, converse with the supervision agent, inspect Kafka lag, and approve or reject governed actions from the field.

Built with **zero embedded agent logic**, Argos Pocket renders strictly what Argos Supervisor proves: every state preserves its epistemic nature (`OBSERVATION`, `HYPOTHESIS`, `DIAGNOSTIC`, `RECOMMENDATION`, `EXECUTED`, `VERIFIED`), and any missing server value displays explicitly as `—` (never `0`).

---

## The Challenge

On-call SRE and operations teams rarely sit in front of a workstation when incidents unfold:

- **Mobile triage often forces blind decisions.** Pager notifications lack the evidence, risk tier, confidence score, and recent process history needed to approve or reject a remediation safely.
- **Mobile apps that embed business logic drift from the backend.** Re-implementing thresholds or agent state on a handset creates dangerous discrepancies with server-side governance.
- **Production approvals demand strong local security.** Approving an action in production from a mobile device requires hardware-backed token storage, idempotent retries, role enforcement, and biometric verification.

---

## Product Vision

**ARGOS Philosophy: Understand systems. Anticipate incidents. Master complexity.**

ARGOS Pocket extends ARGOS governance to mobile without compromising rigor:

- **Thin, epistemically honest client:** all reasoning, policy checks, and data collection stay on **Argos Supervisor**; Pocket verifies freshness (`120 s` staleness threshold), deduplicates streams, and never fabricates missing numbers.
- **Defense in depth on device:** bearer credentials live in **Android Keystore (AES-256-GCM)** with `allowBackup="false"`, RBAC capabilities synchronize from `/api/agent/whoami`, production approvals require **`BiometricPrompt`**, and write calls carry UUID **`Idempotency-Key`** headers.
- **Modern Android 15+ ergonomics:** Jetpack Compose + Material 3, Edge-to-Edge, Predictive Back, `WindowSizeClass` adaptive split layouts, dark/light themes, `Reduced Motion`, and WCAG ≥ 4.5:1 verified Compose Canvas charts.

---

## Key Capabilities

### Five Operational Cockpit Tabs + Two Deep-Dive Views
- **Supervision:** global health state (`HEALTHY`, `DEGRADED`, `CRITICAL`, `INDETERMINATE`), process tiles with 20-cycle history dialog, 24-hour alerts timeline, pending decision banner, and global pause/resume controls.
  - **Kafka Topics & Lag (sub-screen):** on-demand inspection of topics, consumer-group lag, and 2-point lag trends relayed through Argos Supervisor from Argos Explorer (preserving server verdicts `CAUGHT_UP`/`BEHIND`/`STALLED`/`PARTIAL`/`AHEAD`/`UNKNOWN`).
  - **Agent Performance (sub-screen):** supervision cycles, autonomous vs human decisions, relevance rate, and execution outcomes.
- **Incidents:** deduplicated, prioritized alerts (`ERROR` → P1, `WARNING` → P2, `UNKNOWN` → P3) with 24-hour duration bars, diagnostic confidence, cited MCP evidence, and deep links to investigations, actions, and Agent chat.
- **Agent IA (A2A v1.0 Client):** discovers `/.well-known/agent-card.json` (with QuickPrompts & loopback URL rebasing), streams live answers over `SendStreamingMessage` (SSE), reconciles dropped streams via `GetTask`, falls back to unary `SendMessage`, and supports `CancelTask` and `SubscribeToTask`.
- **Investigations:** lists and details Argos Supervisor's checkpointed investigations, state timelines, computed hypotheses, tool observation outcomes (`SUCCESS`/`ERROR`/`REFUSED`/unmeasured), plus opening or re-running investigations.
- **Actions & Audit:** lists pending governed decisions with `N0`–`N3` risk levels, enforces `BiometricPrompt` in `PROD-EU-WEST` and on `MODERATE`/`HIGH` risk actions, sends UUID `Idempotency-Key` on approve/reject, and surfaces the latest 50 audit trail entries.

### Offline Resilience, Security & Dual Flavors
- **Timestamped Offline Cache:** Room cache (`24 h` TTL purge on foreground start), `30 s` heartbeat on `supervision/status`, explicit `LIVE` / `RECONNEXION` / `STALE` / `CACHE` freshness states, single-flight deduplication, and `IdempotentRetryInterceptor`.
- **Standalone `mock` vs Live `prod` Flavors:** explore every screen offline with `MockKexBackendEngine` (role switching, simulated SSE, offline toggle) or connect to a live Argos Supervisor instance.

---

## Use Cases

- **Approving a governed `N2` action while on call** — Review the incident evidence and risk tier, authenticate via `BiometricPrompt`, and submit an idempotent approval or reasoned rejection directly to Argos Supervisor.
- **Checking Kafka consumer lag trends from a phone** — Open the Supervision → Kafka Topics view to verify whether a lagging consumer group is catching up (`CAUGHT_UP`) or stalled (`STALLED`) without opening a laptop.
- **Conversing with Argos Supervisor over A2A v1.0** — Ask follow-up questions with streaming SSE responses directly grounded in Supervisor's connected MCP tools.
- **Demonstrating the mobile SRE experience offline** — Build the `mock` flavor to evaluate all five screens, adaptive layouts, and RBAC states without a running backend.

---

## Why ARGOS

ARGOS Pocket is purpose-built as the **mobile companion** to **Argos Supervisor** — not a generic monitoring dashboard or standalone AI chat app.

### Scope Boundaries — What ARGOS Pocket (`AS-PKT`) Does and Does Not Do

| ARGOS Pocket (`AS-PKT`) **does** | ARGOS Pocket (`AS-PKT`) **does not** |
|---|---|
| Connect natively on Android 15+ to **Argos Supervisor** over REST (`/api/agent/*`) and A2A v1.0 (JSON-RPC 2.0 + SSE) | Embed any LLM, decision logic, or autonomous supervision rules on the device |
| Enforce local `BiometricPrompt` guards, Keystore AES-256-GCM token storage, `Idempotency-Key`, and `/whoami` RBAC | Connect directly to Kafka brokers, Prometheus, Argos Explorer, Argos Architect, or Argos RAG |
| Cache timestamped server snapshots in Room and flag stale data after `120 s` | Receive FCM push notifications, consume a global supervision SSE stream, or render A2UI cards yet (*Planned / Under Consideration*) |
| Accept manually pasted API keys or OIDC Bearer tokens in the settings dialog | Perform interactive OIDC/PKCE browser login & automatic token refresh yet (*Planned*) |

---

## ARGOS Ecosystem

Argos Pocket is one of the **six** applications in the [ARGOS suite](https://devdownin.github.io/Argos/), designed to verify that what runs in production matches what the architecture intended.

| Application | Code | Role in the Suite | Links |
|---|---|---|---|
| **Argos Portal** | `AS-PTL` | **Entry point.** Showcases the suite, hosts shared UI & canonical contracts, and starts the Compose stack | [Site](https://devdownin.github.io/Argos/) · [Repo](https://github.com/devdownin/Argos) |
| **Argos Architect** | `AS-ARC` | **Design.** Documents and audits architecture from code and exports signed supervision manifests | [Site](https://devdownin.github.io/myarchitect/) · [Repo](https://github.com/devdownin/myarchitect) |
| **Argos Explorer** | `AS-EXP` | **Observation.** Explores Kafka in Flink SQL, traces flows, forecasts metrics, and serves read-only MCP | [Site](https://devdownin.github.io/Kafkaexplorer/) · [Repo](https://github.com/devdownin/Kafkaexplorer) |
| **Argos Supervisor** | `AS-SUP` | **Supervision.** Human-governed AI supervision agent, investigation engine, manifest reconciliation, and **AMIS** integration | [Site](https://devdownin.github.io/Kex-anHarness/) · [Repo](https://github.com/devdownin/Kex-anHarness) |
| **Argos RAG** | `AS-RAG` | **Knowledge.** 100% local cited document RAG, QLoRA/DPO fine-tuning, governed OpenAI gateway, and read-only MCP | [Site](https://devdownin.github.io/SpectraLLM/) · [Repo](https://github.com/devdownin/SpectraLLM) |
| **Argos Pocket** *(this repo)* | `AS-PKT` | **Mobile SRE cockpit.** Native Android 15+ client for Argos Supervisor (REST & A2A v1.0) | [Site](https://devdownin.github.io/kex-pocket/) · [Repo](https://github.com/devdownin/kex-pocket) |

---

## Architecture Overview

### Integration Topology

```mermaid
flowchart LR
    PKT["Argos Pocket (AS-PKT)<br/>Android 15+ · 14 Modules<br/>Keystore · BiometricPrompt · Room"] -- "REST /api/agent/* (Bearer + Idempotency-Key)" --> SUP["Argos Supervisor (AS-SUP)<br/>Control Center &amp; Governance Engine"]
    PKT -- "A2A v1.0 JSON-RPC + SSE<br/>/.well-known/agent-card.json" --> SUP
    EXP["Argos Explorer (AS-EXP)<br/>Kafka Topics &amp; Lag"] -. "relayed via Supervisor MCP" .-> SUP
    ARC["Argos Architect (AS-ARC)<br/>Manifests &amp; Proposals"] -. "ingested by Supervisor" .-> SUP
    AMIS["Prometheus / Alertmanager /<br/>AMIS (inside AS-SUP)"] -. "alerts &amp; investigations" .-> SUP
```

### 14-Module Clean Architecture

| Module(s) | Responsibility |
|---|---|
| `:app` | Hilt root, Material 3 bottom navigation, deep links (`kex://`), adaptive shell, freshness & token dialog |
| `:core:model` | Immutable domain models, epistemic types, severity & freshness states |
| `:core:designsystem` | `KexTheme` (dark `#070B12` & light), typography, WCAG ≥ 4.5:1 Compose Canvas charts, `Reduced Motion` |
| `:core:screenshot` | Shared Roborazzi visual regression harness |
| `:core:network` | Retrofit (`KexAgentApi`), A2A v1.0 client (`A2aClient`), `AuthTokenInterceptor`, `IdempotentRetryInterceptor`, `DynamicBaseUrlInterceptor`, redacting logger |
| `:core:database` | Room `KexDatabase` (`CachedSnapshotEntity` with server & fetch timestamps, 24 h purge) |
| `:core:security` | Android Keystore AES-256-GCM `SecureTokenStorage`, `BiometricAuthenticator` |
| `:domain` | Pure Kotlin JVM deterministic rules (`FreshnessEvaluator`, `SseEventDeduplicator`, `ActionApprovalGuard`, ≥ 75% JaCoCo floor) |
| `:data` | `mock` (`MockKexBackendEngine`) and `prod` repositories (`ProdSupervision/Incident/Agent/Investigation/Action/Kafka/SessionRepository`) |
| `:feature:supervision`, `:feature:incidents`, `:feature:agent`, `:feature:investigations`, `:feature:actions` | Feature screens, ViewModels, state holders, and Roborazzi screenshot tests |

---

## Screenshots & Demonstrations

All five primary cockpit screens in light and dark themes (`site/screens/*.webp`, 720×1392):

| Supervision | Incidents | Agent IA (A2A v1.0) | Investigations | Actions |
| :---: | :---: | :---: | :---: | :---: |
| <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/supervision-dark.webp"><img src="site/screens/supervision-light.webp" alt="Supervision" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/incidents-dark.webp"><img src="site/screens/incidents-light.webp" alt="Incidents" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/agent-dark.webp"><img src="site/screens/agent-light.webp" alt="Agent IA" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/investigations-dark.webp"><img src="site/screens/investigations-light.webp" alt="Investigations" width="160"></picture> | <picture><source media="(prefers-color-scheme: dark)" srcset="site/screens/actions-dark.webp"><img src="site/screens/actions-light.webp" alt="Actions" width="160"></picture> |

---

## Quick Start

### Prerequisites

- **JDK 17** and **Android SDK API 35** (Android 15)
- For the `prod` flavor: a reachable **Argos Supervisor** (`Kex-anHarness`) instance with `kex.a2a.server.enabled=true` (and optionally `kex.agent.investigation.enabled=true` and `kex.agent.kafka.connection`)

### Build & Test Commands

```bash
# Offline standalone demo APK (no server required)
./gradlew :app:assembleMockDebug

# Live Argos Supervisor APK pointing at your instance
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl="https://supervisor.example.com" \
  -PkexA2aBaseUrl="https://supervisor.example.com"

# Full local verification (pure-JVM domain coverage, unit tests, Roborazzi screenshots, Detekt, Lint)
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug
```

Enter your Argos Supervisor API key or OIDC Bearer token inside the app by tapping the top-bar freshness badge.

---

## Configuration & Integration

- **REST Contract (`docs/api-contract.yaml`):** OpenAPI 3.1 contract validated in CI by `@redocly/cli` and `oasdiff`, declaring 24 paths / 25 operations under `/api/agent/*` (identity, supervision, alerts, decisions, audit, proposals, investigations, Kafka view).
- **A2A v1.0 Contract:** discovers `GET /.well-known/agent-card.json` and calls `POST /api/agent/a2a/v1` with header `A2A-Version: 1.0`. See [`docs/integration-kex-anharness.md`](docs/integration-kex-anharness.md) for the exact endpoint-to-screen mapping and server prerequisites.
- **Deep Links:** `kex://incident/{incidentId}?env={env}`, `kex://agent?context={context}`, `kex://investigation/{taskId}?env={env}`, `kex://action/{actionId}?env={env}`.

---

## Technology Stack

| Layer | Verified Technologies (`gradle/libs.versions.toml`) |
|---|---|
| **Platform & Language** | Android `minSdk 35` / `targetSdk 35` (Android 15+), Kotlin `2.0.21`, JDK `17`, Gradle `9.7.1`, AGP `8.5.2`, KSP `2.0.21-1.0.27` |
| **UI & Architecture** | Jetpack Compose BOM `2024.12.01`, Material 3, Navigation Compose `2.8.5`, Lifecycle `2.8.7`, Hilt `2.52`, Coroutines `1.9.0` |
| **Networking & Storage** | OkHttp `4.12.0` (`okhttp` + `okhttp-sse`), Retrofit `2.11.0`, Kotlinx Serialization `1.7.3`, Room `2.6.1`, DataStore `1.1.1`, AndroidX Biometric `1.1.0` |
| **Quality & Security** | Detekt `1.23.8` + Compose Rules `0.4.23`, JaCoCo (`:domain` ≥ 75%), Robolectric `4.14.1`, Roborazzi `1.46.1`, Redocly CLI, `oasdiff`, Trivy SARIF |

---

## Roadmap

| Status | Capability |
|---|---|
| **Implemented** | Pure Android 15+ 14-module Clean Architecture (`mock` & `prod` flavors), 5-tab cockpit (Supervision + Process History + Kafka Topics/Lag + Performance, Incidents, Agent IA via A2A v1.0 SSE, Investigations, Actions + Audit), Android Keystore AES-256-GCM, `BiometricPrompt` guard, `Idempotency-Key`, `/whoami` RBAC sync, Room offline cache & 120 s staleness detection |
| **In Progress** | UI wiring for network/OpenAPI-ready capabilities: ARGOS Supervision Proposals governance (`/supervision/proposals`), planned MCP call preview (`/decisions/{id}/call`), human confirmation verdict UI for `CONFIRMING` investigations (`/investigations/{id}/confirm`), and runtime server URL switcher UI (`DynamicBaseUrlInterceptor`) |
| **Planned** | Interactive OIDC Authorization Code + PKCE login & automatic token refresh (`OAuthTokenAuthenticator` scaffold already present in `:core:network`) |
| **Under Consideration** | Push notifications (FCM) & global supervision event streaming (depends on server-side support); A2UI (`application/json+a2ui`) rich component rendering inside Agent chat |

---

## Documentation

| Guide | Topic |
|---|---|
| [`docs/architecture.md`](docs/architecture.md) | 14-module Clean Architecture, epistemic rules & Compose chart guarantees (FR) |
| [`docs/integration-kex-anharness.md`](docs/integration-kex-anharness.md) | REST & A2A v1.0 integration with Argos Supervisor and explicit scope boundaries (FR) |
| [`docs/api-contract.yaml`](docs/api-contract.yaml) | OpenAPI 3.1 contract consumed from Argos Supervisor |
| [`docs/ci-cd.md`](docs/ci-cd.md) | GitHub Actions workflows, Roborazzi `captures` label, Trivy & release pipeline (FR) |

---

## Contributing

Contributions are welcome via Pull Request — see [`CONTRIBUTING.md`](CONTRIBUTING.md). Before submitting, run:

```bash
./gradlew testMockDebugUnitTest :domain:jacocoTestCoverageVerification detekt lintMockDebug
```

If a UI change intentionally alters visual output, re-record Roborazzi baselines (`./gradlew recordRoborazziMockDebug`) or apply the `captures` PR label.

---

## License & Project Status

- **Status:** Active open-source development (`1.0.0-mvp`, 20 test suites including 16 Roborazzi screenshot baselines and nightly API 35 emulator smoke tests).
- **License:** **GNU General Public License v3.0** (`GPL-3.0`) — see [`LICENSE`](LICENSE).
