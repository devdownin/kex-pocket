(() => {
  'use strict';

  // ---------- Theme Toggle (shared argos_theme cookie + DarkKexColors / LightKexColors) ----------
  const root = document.documentElement;
  const themeBtn = document.getElementById('theme-toggle');
  const sharedTheme = window.argosTheme ? window.argosTheme.get() : null;
  const savedTheme = (sharedTheme === 'light' || sharedTheme === 'dark')
    ? sharedTheme
    : (localStorage.getItem('kex-theme') || 'dark');

  function applyTheme(theme) {
    if (window.argosTheme) {
      window.argosTheme.set(theme);
    }
    if (theme === 'light') {
      root.setAttribute('data-theme', 'light');
      themeBtn.setAttribute('aria-pressed', 'true');
      themeBtn.textContent = 'Mode Sombre';
    } else {
      root.setAttribute('data-theme', 'dark');
      themeBtn.setAttribute('aria-pressed', 'false');
      themeBtn.textContent = 'Mode Clair';
    }
    try { localStorage.setItem('kex-theme', theme); } catch {}
  }

  applyTheme(savedTheme);
  themeBtn.addEventListener('click', () => {
    const next = root.getAttribute('data-theme') === 'light' ? 'dark' : 'light';
    applyTheme(next);
  });

  // ---------- Écrans de l'app (captures par onglet et par thème) ----------
  const SCREENS = {
    supervision: 'Supervision',
    incidents: 'Incidents',
    agent: 'Agent IA',
    investigations: 'Enquêtes',
    actions: 'Actions'
  };
  const phoneShot = document.getElementById('phone-shot');
  const phoneTabs = document.querySelectorAll('.phone-tab');
  let activeTab = 'supervision';

  function renderScreen() {
    const theme = root.getAttribute('data-theme') === 'light' ? 'light' : 'dark';
    phoneShot.src = `screens/${activeTab}-${theme}.webp`;
    phoneShot.alt = `Écran ${SCREENS[activeTab]}, données de démonstration`;
    phoneTabs.forEach((btn) => {
      btn.setAttribute('aria-selected', String(btn.dataset.tab === activeTab));
    });
  }

  phoneTabs.forEach((btn) => {
    btn.addEventListener('click', () => {
      activeTab = btn.dataset.tab;
      renderScreen();
    });
  });
  themeBtn.addEventListener('click', renderScreen);
  renderScreen();

  // ---------- Epistemic Pipeline Selector ----------
  const EPISTEMIC = {
    OBSERVATION: {
      title: 'OBSERVATION — Signal factuel brut',
      desc: 'Métrique, alerte ou événement collecté par le backend (ex. lag consumer Kafka, hausse d’erreurs 5xx). Horodaté côté serveur (`server_timestamp`).',
      sample: `{\n  "type": "OBSERVATION",\n  "source": "kafka-broker-3",\n  "signal": "consumer_lag=18420 msgs",\n  "server_timestamp": "2026-12-14T17:40:12Z"\n}`
    },
    HYPOTHESIS: {
      title: 'HYPOTHESIS — Piste corrélée par l’agent',
      desc: 'Hypothèse de cause racine formulée côté serveur par Kex-anHarness et affichée en lecture seule avec son niveau de confiance.',
      sample: `{\n  "type": "HYPOTHESIS",\n  "agent_id": "Kex-Core",\n  "summary": "Saturation I/O sur partition #3",\n  "confidence": 0.78\n}`
    },
    DIAGNOSTIC: {
      title: 'DIAGNOSTIC — Preuves MCP vérifiées',
      desc: 'Conclusion consolidée par les outils MCP serveur, accompagnée du score de confiance final.',
      sample: `{\n  "type": "DIAGNOSTIC",\n  "incident_id": "INC-204",\n  "evidence_count": 3,\n  "confidence": 0.94\n}`
    },
    RECOMMENDATION: {
      title: 'RECOMMENDATION — Action proposée sous gouvernance',
      desc: 'Proposition d’action soumise au garde-fou `ActionApprovalGuard` : RBAC, fraîcheur réseau, TTL, `Idempotency-Key` UUID et `BiometricPrompt` en PROD.',
      sample: `{\n  "type": "RECOMMENDATION",\n  "action_id": "ACT-901",\n  "risk": "MODERATE",\n  "required_role": "SRE_ADMIN",\n  "biometric_required": true\n}`
    },
    EXECUTED: {
      title: 'EXECUTED — Exécution journalisée côté serveur',
      desc: 'L’action approuvée a été exécutée par le backend avec traçabilité complète (`actor_name`, `idempotency_key`, `executed_at`).',
      sample: `{\n  "type": "EXECUTED",\n  "action_id": "ACT-901",\n  "idempotency_key": "550e8400-e29b-41d4-a716-446655440000",\n  "executed_at": "2026-12-14T17:44:08Z"\n}`
    },
    VERIFIED: {
      title: 'VERIFIED — Post-vérification réussie',
      desc: 'Un échec (`failed_at`) n’est jamais confondu avec `VERIFIED` (`DomainRulesTest`). L’état vérifié confirme le retour à la normale des SLA.',
      sample: `{\n  "type": "VERIFIED",\n  "action_id": "ACT-901",\n  "outcome": "consumer_lag < 3m",\n  "verified_at": "2026-12-14T17:46:30Z"\n}`
    }
  };

  const epTitle = document.getElementById('ep-title');
  const epDesc = document.getElementById('ep-desc');
  const epCode = document.getElementById('ep-code');
  const epBtns = document.querySelectorAll('.ep-btn');

  function selectEpistemic(key) {
    const item = EPISTEMIC[key];
    epTitle.textContent = item.title;
    epDesc.textContent = item.desc;
    epCode.textContent = item.sample;
    epBtns.forEach((b) => b.classList.toggle('active', b.dataset.ep === key));
  }

  epBtns.forEach((b) => b.addEventListener('click', () => selectEpistemic(b.dataset.ep)));
  selectEpistemic('OBSERVATION');

  // ---------- Interactive Architecture Explorer ----------
  const MODULES = {
    ':app': {
      layer: 'Application Shell',
      role: 'Point d’entrée Hilt (`KexPocketApplication`), `MainActivity` (`FragmentActivity`, Edge-to-Edge, Predictive Back), Scaffold persistant 5 onglets et deep links `kex://`.',
      deps: ':core:*, :domain, :data, :feature:*'
    },
    ':feature:supervision': {
      layer: 'Feature MVVM',
      role: 'Supervision temps réel : barre des états, tuiles des processus, alertes sur 24 heures et état de fraîcheur.',
      deps: ':core:model, :core:database, :core:designsystem, :domain, :data'
    },
    ':feature:incidents': {
      layer: 'Feature MVVM',
      role: 'Liste filtrable (sévérité P1–P4, statut), détail incident, durée sur 24 heures, preuves MCP et chronologie épistémique.',
      deps: ':core:model, :core:database, :core:designsystem, :data'
    },
    ':feature:agent': {
      layer: 'Feature MVVM',
      role: 'Dialogue structuré avec les agents Kex-anHarness, statut temps réel et commandes de pause/reprise.',
      deps: ':core:model, :core:designsystem, :data'
    },
    ':feature:investigations': {
      layer: 'Feature MVVM',
      role: 'Parcours des enquêtes du serveur, hypothèses et appels d’outils, et déclenchement de nouvelles investigations.',
      deps: ':core:model, :core:database, :core:designsystem, :data'
    },
    ':feature:actions': {
      layer: 'Feature MVVM',
      role: 'Gouvernance des recommandations : risque, confiance et échéance, confirmation biométrique PROD, `Idempotency-Key` et journal d’audit.',
      deps: ':core:model, :core:database, :core:designsystem, :core:security, :domain, :data'
    },
    ':domain': {
      layer: 'Pure Kotlin JVM (JDK 17 · JaCoCo ≥ 75%)',
      role: 'Règles métier pures testées unitairement avec seuil JaCoCo : `FreshnessEvaluator` (seuil 120s), `SseEventDeduplicator` (`Last-Event-ID`), `ActionApprovalGuard` (RBAC, offline, biométrie, idempotence).',
      deps: ':core:model, kotlinx-coroutines-core'
    },
    ':data': {
      layer: 'Data & Flavors (mock / prod hybride)',
      role: 'Repositories Hilt : flavor `mock` (`MockKexBackendEngine`) et flavor `prod` hybride (`ProdSession/Supervision/Incident/Action/NotificationRepository` sur `/api/agent` + Room, `ProdInvestigationRepository` sur `/api/agent/investigations`, `ProdAgentRepository` sur A2A v1.0).',
      deps: ':core:model, :core:network, :core:database, :core:security, :domain'
    },
    ':core:model': {
      layer: 'Pure Kotlin JVM (JDK 17)',
      role: 'Modèles domaine immuables `@Serializable` partagés entre tous les modules (supervision, incidents, agents, actions, états épistémiques).',
      deps: 'kotlinx-serialization-json, kotlinx-coroutines-core'
    },
    ':core:designsystem': {
      layer: 'UI & Robolectric API 35',
      role: '`KexTheme` (Dark/Light + `ReducedMotion`), graphiques Compose Canvas (états, axe 24 heures, parcours, décision), composants M3 et tests UI Compose Robolectric (API 35).',
      deps: ':core:model, Compose BOM, Material 3, Robolectric'
    },
    ':core:screenshot': {
      layer: 'Visual Regression (Roborazzi)',
      role: 'Harnais partagé de tests de régression visuelle Roborazzi pour capturer et comparer automatiquement les écrans Compose.',
      deps: ':core:designsystem, Roborazzi, Robolectric'
    },
    ':core:network': {
      layer: 'Networking (REST + A2A v1.0)',
      role: 'Contrat Retrofit `KexAgentApi`, URLs `BuildConfig` (`-PkexApiBaseUrl`, `-PkexA2aBaseUrl`), `RuntimeNetworkContext`, `AuthTokenInterceptor`, `IdempotentRetryInterceptor`, `DynamicBaseUrlInterceptor` et client A2A v1.0 natif (`A2aClient`, `A2aEpistemicMapper`, tests `MockWebServer`).',
      deps: ':core:model, OkHttp, OkHttp-SSE, Retrofit, MockWebServer'
    },
    ':core:database': {
      layer: 'Persistence',
      role: 'Base Room `KexDatabase` (snapshots horodatés `serverTimestamp` / `fetchedAt`) et préférences DataStore (environnement, thème, rôle).',
      deps: ':core:model, Room, DataStore'
    },
    ':core:security': {
      layer: 'Security',
      role: 'Stockage chiffré Android Keystore AES-GCM, clé d’API de session, wrapper `BiometricPrompt` et générateur UUID d’idempotence.',
      deps: ':core:model, androidx.biometric, fragment-ktx'
    }
  };

  const modNameEl = document.getElementById('mod-name');
  const modLayerEl = document.getElementById('mod-layer');
  const modRoleEl = document.getElementById('mod-role');
  const modDepsEl = document.getElementById('mod-deps');
  const modBtns = document.querySelectorAll('.mod-btn');

  function selectModule(mod) {
    const info = MODULES[mod];
    modNameEl.textContent = mod;
    modLayerEl.textContent = info.layer;
    modRoleEl.textContent = info.role;
    modDepsEl.textContent = info.deps;
    modBtns.forEach((b) => b.classList.toggle('active', b.dataset.mod === mod));
  }

  modBtns.forEach((b) => b.addEventListener('click', () => selectModule(b.dataset.mod)));
  selectModule(':domain');

  // ---------- API Contract Filter ----------
  const filterBtns = document.querySelectorAll('.filter-btn');
  const apiRows = document.querySelectorAll('#api-tbody tr');

  filterBtns.forEach((btn) => {
    btn.addEventListener('click', () => {
      const target = btn.dataset.filter;
      filterBtns.forEach((b) => b.classList.toggle('active', b === btn));
      apiRows.forEach((row) => {
        const kind = row.dataset.kind;
        row.style.display = target === 'all' || kind === target ? '' : 'none';
      });
    });
  });

  // ---------- Copy Buttons ----------
  document.querySelectorAll('.copy-btn').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const targetId = btn.dataset.copy;
      const code = document.getElementById(targetId).textContent;
      try {
        await navigator.clipboard.writeText(code);
        const orig = btn.textContent;
        btn.textContent = 'Copié !';
        setTimeout(() => { btn.textContent = orig; }, 1600);
      } catch {
        btn.textContent = 'Erreur';
      }
    });
  });
})();
