# Intégration Argos Pocket (`kex-pocket`) ↔ Argos Supervisor (`Kex-anHarness`)

## 1. Vue d'ensemble

`kex-pocket` (`com.kex.pocket`, code suite **AS-PKT**, flavor `prod`) est le compagnon mobile Android
d'Argos Supervisor (`Kex-anHarness`). Il parle au serveur par deux plans, tous deux ceux que le serveur
expose réellement. Aucune logique d'agent n'est embarquée.

```text
Argos Pocket · AS-PKT (Android 15+, flavor prod)
 ├── REST (/api/agent/...) ──▶ whoami, supervision, alertes, décisions, propositions ARGOS, audit, enquêtes
 │   • Authorization: Bearer <clé d'API Kex-anHarness ou jeton OIDC>
 │   • GET /api/agent/whoami au chargement de session (acteur, locataire, rôles réels, capacités montées)
 │   • battement de cœur GET /api/agent/supervision/status toutes les 30 s (fraîcheur, état réseau)
 │
 └── A2A v1.0 (JSON-RPC 2.0) ──▶ dialogue avec l'agent
     • GET  /.well-known/agent-card.json      (carte : nom, compétences → QuickPrompts)
     • POST /api/agent/a2a/v1  SendStreamingMessage  (réponse en text/event-stream)
     • POST /api/agent/a2a/v1  SendMessage           (repli unaire)
     • POST /api/agent/a2a/v1  GetTask / CancelTask / SubscribeToTask
```

Le contrat REST consommé est dans [`api-contract.yaml`](api-contract.yaml) : il recopie les
contrôleurs du serveur (`WhoAmIController`, `SupervisionController`, `SupervisionProposalController`,
`InvestigationController`, `KafkaViewController`) et ne garde que ce que l'app lit.

## 2. Configuration

```bash
./gradlew :app:assembleProdDebug \
  -PkexApiBaseUrl=https://kex.example.org/ \
  -PkexA2aBaseUrl=https://kex.example.org/
```

Les deux propriétés définissent la **racine** par défaut du serveur à la compilation. L'URL d'API peut
aussi être surchargée à chaud au runtime dans `RuntimeNetworkContext` (`DynamicBaseUrlInterceptor`)
afin de basculer d'un environnement Argos à un autre sans recompiler l'APK.

L'endpoint JSON-RPC est lu dans la carte (`supportedInterfaces`, binding `JSONRPC`, version 1.x) ;
sans carte lisible, l'app prend `{racine}/api/agent/a2a/v1`. Une carte qui annonce une adresse de
bouclage (le `kex.a2a.server.public-base-url` par défaut est `http://localhost:8081`) est ramenée sur
l'origine configurée : vue du téléphone, `localhost` n'est pas le serveur.

Côté serveur, il faut :

- `kex.a2a.server.enabled=true` pour le dialogue (désactivé par défaut) ;
- `kex.agent.kafka.connection` vers **Argos Explorer** pour les topics et le lag (sinon l'écran dit pourquoi il est vide) ;
- `kex.agent.investigation.enabled=true` pour l'onglet Enquêtes (sinon la liste reste vide) ;
- une clé d'API (`KEX_AGENT_API_KEY` ou `kex.agent.api-keys`) ou OIDC. Approuver, rejeter,
  suspendre ou reprendre exige le rôle `OPERATOR` ou `ADMIN` ; le dialogue et `whoami`, `CHAT`.

La clé se saisit dans l'app (pastille d'état en haut → « Clé d'API Kex-anHarness »). Elle est
chiffrée par le Keystore (AES-256-GCM) et envoyée en `Authorization: Bearer`. Dès que la clé est
renseignée, l'app interroge `GET /api/agent/whoami` pour déduire automatiquement l'acteur, le locataire
et le rôle RBAC effectif (`ADMIN`, `OPERATOR`, `VIEWER`). Il n'y a pas encore de connexion OIDC
interactive (Authorization Code + PKCE) dans l'app.

## 3. Correspondance des écrans

| Écran | Appel | Traduction |
| :--- | :--- | :--- |
| Session & RBAC | `GET /api/agent/whoami` | identité, locataire, rôles réels (`ADMIN`/`OPERATOR`/`CHAT`) et capacités actives |
| Supervision | `GET supervision/overview` | santé = part des processus mesurés à l'état OK ; aucun processus mesuré → `INDÉTERMINÉ` |
| Historique d'un processus | `GET supervision/history?limit=20` | un cycle qui n'a pas relevé le processus reste un trou ; serveur sans historique → pas de bande |
| Topics Kafka | `GET kafka/topics`, puis `{topic}/lag` et `{topic}/groups/{groupe}/trend` à la demande | verdict repris tel quel ; mesure absente ≠ 0 ; `unavailable` affiché |
| Performance de l'agent | `GET supervision/performance` | fenêtre récente du serveur ; aucun verdict humain → pas de taux, plutôt que 0 % |
| Pause / reprise | `POST supervision/pause` / `resume` | le serveur n'a qu'un superviseur : la pause est globale |
| Incidents | `GET supervision/alerts` | une alerte dédupliquée = un incident ; `ERROR`→P1, `WARNING`→P2, `UNKNOWN`→P3 |
| Actions | `GET supervision/decisions`, `GET supervision/risks`, `GET supervision/decisions/{id}/call` | une décision = une action ; N0–N1 faible, N2 modéré, N3 ou non déclaré élevé ; appel MCP exact inspectable |
| Approuver / rejeter | `POST supervision/decisions/{id}/approve` / `reject` | acteur issu du jeton ; en-tête `Idempotency-Key` transmis |
| Propositions ARGOS | `GET supervision/proposals`, `POST supervision/proposals/{id}/approve` / `reject` | propositions issues des manifestes d'architecture (`myarchitect`), avec en-tête `Idempotency-Key` |
| Audit | `GET supervision/audit` | 50 dernières entrées, plus récentes d'abord |
| Enquêtes | `GET/POST investigations`, `GET investigations/{id}`, `POST investigations/{id}/run`, `POST investigations/{id}/confirm` | une étape = un appel d'outil observé ; confirmation humaine en phase `CONFIRMING` |
| Agent | A2A v1.0 | voir §4 |

Ce que le serveur ne fournit pas n'a pas d'écran : ni séries CPU/DLQ, ni topologie d'incident. Le lag n'a que
deux points (relevé courant et précédent), donc une variation et des débits, pas de courbe. Un
champ absent reste vide ou « — » : confiance, échéance, retard, niveau de risque, date d'une alerte. Le
push FCM et le flux d'événements temps réel ne sont pas branchés.

La vérification biométrique avant approbation reste un garde **local** : le serveur ne la reçoit
pas. `Idempotency-Key` est envoyé sur les approbations/rejets de décisions et de propositions ;
`X-Environment` et `X-Tenant-Id` restent des métadonnées de contexte ignorées par Kex-anHarness
lorsque le jeton fait autorité sur le locataire.

## 4. A2A v1.0

- Méthodes : `SendMessage`, `SendStreamingMessage`, `GetTask`, `CancelTask`, `SubscribeToTask`,
  avec l'en-tête `A2A-Version: 1.0`.
- Message envoyé : `role: "ROLE_USER"`, `messageId`, `parts: [{ "text": …, "mediaType": "text/plain" }]`,
  `configuration.acceptedOutputModes: ["text/markdown"]`. Le `contextId` est celui que le serveur a
  attribué à la conversation ; un `taskId` n'est renvoyé que si la tâche attend l'utilisateur.
- `SendMessage` renvoie `result.task` (ou `result.message`). `SendStreamingMessage` émet des
  `StreamResponse` à un seul champ : `task`, puis `artifactUpdate` (fragments de texte, `append`),
  puis `statusUpdate` dont l'état terminal clôt le flux.
- États : `TASK_STATE_SUBMITTED`, `WORKING`, `INPUT_REQUIRED`, `AUTH_REQUIRED`, `COMPLETED`,
  `FAILED`, `CANCELED`, `REJECTED`. Un état inconnu se lit `UNSPECIFIED` au lieu de faire échouer
  le décodage.

| État A2A | `AgentState` | Libellé |
| :--- | :--- | :--- |
| `SUBMITTED`, `WORKING` | `INVESTIGATING` | `A2A · Soumis` / `En cours` |
| `INPUT_REQUIRED`, `AUTH_REQUIRED` | `WAITING_APPROVAL` | `A2A · Approbation requise` / `Authentification requise` |
| `COMPLETED` | `ACTIVE` | `A2A · Terminé` |
| `FAILED`, `REJECTED` | `ERROR` | `A2A · Échec` / `Refusé` |
| `CANCELED` | `PAUSED` | `A2A · Interrompu` |

Les vues A2UI (`DataPart` en liste, `application/json+a2ui`) ne sont pas rendues par l'app. Une
`DataPart` objet portant `epistemic_type` (et `action_id`) reste lue comme bloc épistémique, mais
Kex-anHarness n'en émet pas aujourd'hui : les approbations passent par `supervision/decisions`.

## 5. Tests

Les fixtures de `A2aClientTest`, `KexAgentMapperTest` et `DynamicBaseUrlInterceptorTest` reprennent
la forme exacte des réponses du serveur (records Java sérialisés par Jackson, `A2aServerController`).
Les fixtures précédentes suivaient les hypothèses du client : la CI restait verte alors que rien ne
passait contre le serveur réel.

