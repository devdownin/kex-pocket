# Intégration Kex Pocket ↔ Kex-anHarness (Architecture Hybride REST/SSE + A2A)

## 1. Vue d'ensemble (Variante 2 — Hybride)

`kex-pocket` (`com.kex.pocket`) s'intègre avec `kex-anharness` via deux plans complémentaires tout en conservant le principe **zéro logique d'agent embarquée** :

```text
Kex Pocket (Android 15+, flavor prod)
 ├── REST + SSE (/mobile/v1) ──▶ Supervision, Incidents, Actions/Gouvernance, Audit, Push FCM
 │   • AuthTokenInterceptor (Bearer JWT depuis Android Keystore AES-GCM)
 │   • EnvironmentHeaderInterceptor (X-Environment, X-Tenant-Id)
 │   • SseEventClient (Last-Event-ID + reconnexion exponentielle 1s..30s + SseEventDeduplicator)
 │
 └── A2A Client (JSON-RPC 2.0 + SSE) ──▶ Agent IA & Investigations
     • GET /.well-known/agent.json  (Agent Card → QuickPrompts & ContextBanner)
     • POST /  method="message/stream" (dialogue streaming SSE → AgentMessage)
     • POST /  method="message/send"   (repli unaire / déclenchement d'investigation)
     • POST /  method="tasks/get" & "tasks/cancel" (suivi temps réel des investigations)
```

## 2. Configuration des URLs backend (Gradle)

Les URLs sont injectées dans `BuildConfig` du module `:core:network` via propriétés Gradle (surchargeables en CI ou localement dans `gradle.properties`) :

```bash
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl=https://api.votre-domaine.tld/ \
  -PkexA2aBaseUrl=https://a2a.votre-domaine.tld/
```

Valeurs par défaut :
- `kexApiBaseUrl` : `https://api.kex-anharness.internal/`
- `kexA2aBaseUrl` : `https://a2a.kex-anharness.internal/`

## 3. Contrat A2A attendu côté `kex-anharness`

### Découverte (`GET /.well-known/agent.json`)
`ProdAgentRepository` interroge l'Agent Card pour alimenter la bannière de contexte (`AgentContextBanner`) et les suggestions rapides (`QuickPrompt`) à partir des `skills`.

### Dialogue & Investigations (`POST /` JSON-RPC 2.0)
- `message/stream` (`Accept: text/event-stream`) : émet des événements SSE contenant des `TaskStatusUpdateEvent` (`status`, `taskId`, `final`) et `TaskArtifactUpdateEvent` (`artifact`, `taskId`).
- `message/send`, `tasks/get`, `tasks/cancel` (`Accept: application/json`) : retournent un objet `A2aTask` dans `result`.

### Convention `DataPart` épistémique Kex
Pour que le mobile affiche automatiquement les blocs épistémiques typés et le CTA d'approbation biométrique, un `part` de type `"data"` peut exposer :

```json
{
  "kind": "data",
  "data": {
    "epistemic_type": "RECOMMENDATION",
    "source": "mcp-kafka",
    "content": "Basculer la partition leader hors de broker-3.",
    "action_id": "ACT-901",
    "action_title": "Bascule Broker #3",
    "button_label": "Ouvrir la validation"
  }
}
```

## 4. Mapping d'états A2A ↔ Domaine Kex Pocket

| État A2A (`A2aTaskState`) | `AgentState` | `InvestigationStatus` | Comportement UI |
| :--- | :--- | :--- | :--- |
| `submitted` | `INVESTIGATING` | `QUEUED` | Badge `A2A · Soumis` |
| `working` | `INVESTIGATING` | `RUNNING` | Streaming temps réel des artefacts |
| `input-required` | `WAITING_APPROVAL` | `WAITING_APPROVAL` | Affiche le CTA vers `:feature:actions` (`BiometricPrompt` + `Idempotency-Key` en PROD) |
| `completed` | `ACTIVE` | `COMPLETED` | Progression 100 % et conclusion |
| `failed` | `ERROR` | `FAILED` | Jamais confondu avec `VERIFIED` |
| `canceled` | `PAUSED` | `INTERRUPTED` | Badge `A2A · Interrompu` |

## 5. Checklist Sécurité Production
- Stocker le jeton OAuth2/PKCE via `SecureTokenStorage.saveToken("access_token", jwt)` (chiffré AES-256-GCM dans `AndroidKeyStore`).
- Vérifier côté serveur les en-têtes `X-Environment`, `X-Tenant-Id`, `Authorization: Bearer ...` et `Idempotency-Key` sur toute mutation (`approve`, `reject`, `pause`, `resume`, `investigations`).
- Ne jamais exposer les agents A2A sans authentification Bearer / mTLS derrière la passerelle.
