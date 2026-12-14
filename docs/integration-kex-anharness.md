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

## 5. Résilience, Performance & Fiabilité (Hardening)
- **Pools OkHttp séparés** : client REST (`callTimeout = 30s`, cache HTTP 10 Mo pour `ETag`/`304`, `IdempotentRetryInterceptor` sur `GET` et requêtes avec `Idempotency-Key` sur `429`/`502`/`503`/`504`, `OAuthTokenAuthenticator` synchronisé sur `401`) et client `@Named("sse")` (`readTimeout = 0`, `pingInterval = 20s`, reconnexion sur `onClosed` + jitter complet, arrêt propre sur `401`/`403`/`404`).
- **Contrat JSON aligné** : Retrofit `/mobile/v1` utilise `@Named("restJson")` (`JsonNamingStrategy.SnakeCase`) tandis que le client A2A utilise `Json` camelCase conforme JSON-RPC 2.0.
- **Anti-amplification & Single-Flight** : `SingleFlightStore` déduplique les appels HTTP simultanés entre ViewModels et déporte la sérialisation Room sur `Dispatchers.Default` ; les ViewModels ne réagissent qu'aux changements d'environnement (`.map { it.environment }.distinctUntilChanged()`).
- **Cycle de vie & Batterie** : `MainActivity` démarre/arrête le flux SSE + ticker de fraîcheur 30 s + purge Room TTL 24 h au passage foreground/background (`startForegroundSync()` / `stopForegroundSync()`).
- **Streaming A2A robuste** : fusion incrémentale des `ArtifactUpdate` (`append = true`), réconciliation `tasks/get` sur coupure de stream, `tasks/cancel` sur changement de contexte, historique mémoire borné à 200 messages et zéro fallback silencieux sur le mock en `prod`.

## 6. Checklist Sécurité Production
- Stocker le jeton OAuth2/PKCE via `SecureTokenStorage.saveToken("access_token", jwt)` (chiffré AES-256-GCM dans `AndroidKeyStore`).
- En `PROD-EU-WEST`, `BiometricPrompt` refuse toute approbation si aucun verrouillage biométrique/fort n'est enrôlé (`allowFallbackWithoutBiometrics = false`).
- Vérifier côté serveur les en-têtes `X-Environment`, `X-Tenant-Id`, `Authorization: Bearer ...` et `Idempotency-Key` sur toute mutation (`approve`, `reject`, `pause`, `resume`, `investigations`, `message/send`).
- Ne jamais exposer les agents A2A sans authentification Bearer / mTLS derrière la passerelle.
