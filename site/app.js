(() => {
  'use strict';

  const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  // ---------- Theme Toggle (DarkKexColors / LightKexColors) ----------
  const root = document.documentElement;
  const themeBtn = document.getElementById('theme-toggle');
  const savedTheme = localStorage.getItem('kex-theme') || 'dark';

  function applyTheme(theme) {
    if (theme === 'light') {
      root.setAttribute('data-theme', 'light');
      themeBtn.setAttribute('aria-pressed', 'true');
      themeBtn.textContent = 'Mode Sombre';
    } else {
      root.removeAttribute('data-theme');
      themeBtn.setAttribute('aria-pressed', 'false');
      themeBtn.textContent = 'Mode Clair';
    }
    localStorage.setItem('kex-theme', theme);
  }

  applyTheme(savedTheme);
  themeBtn.addEventListener('click', () => {
    const next = root.getAttribute('data-theme') === 'light' ? 'dark' : 'light';
    applyTheme(next);
  });

  // ---------- Interactive Phone Cockpit Simulator ----------
  const ENVIRONMENTS = ['PROD-EU-WEST', 'RECETTE', 'DEV'];
  let envIndex = 0;
  let isOffline = false;
  let activeTab = 'supervision';

  const TABS = {
    supervision: {
      topTitle: 'SUPERVISION',
      badge: 'SystemHealthRing3D',
      cardTitle: 'Santé globale · 86% DEGRADED',
      cardMeta: '24/25 apps saines · 4/4 agents actifs · Kex-Core investigue un lag Kafka.',
      metrics: [
        { value: '86%', label: 'Health Score' },
        { value: '1', label: 'Incident P1' },
        { value: '1', label: 'Approbation' }
      ]
    },
    incidents: {
      topTitle: 'INCIDENTS',
      badge: 'IncidentTopology3DCanvas',
      cardTitle: '#INC-204 · Lag Kafka Broker #3',
      cardMeta: 'Topologie isométrique : payments-v2 → kafka-broker-3 → dlq-router · 3 preuves MCP.',
      metrics: [
        { value: 'P1', label: 'Sévérité' },
        { value: '94%', label: 'Confiance' },
        { value: '3', label: 'Outils MCP' }
      ]
    },
    agent: {
      topTitle: 'AGENT IA',
      badge: 'HolographicAiCube3D',
      cardTitle: 'Kex-Core · INVESTIGATING',
      cardMeta: 'Dialogue structuré typé (OBSERVATION → DIAGNOSTIC). Zéro logique agent embarquée.',
      metrics: [
        { value: '72%', label: 'Progression' },
        { value: '4/4', label: 'Agents' },
        { value: 'A2A', label: 'Streaming' }
      ]
    },
    investigations: {
      topTitle: 'INVESTIGATIONS',
      badge: 'InvestigationPipeline3DCanvas',
      cardTitle: '#INV-88 · Diagnostic payments-v2',
      cardMeta: 'Pipeline épistémique étape par étape avec corrélation métriques, logs et DLQ.',
      metrics: [
        { value: '4/5', label: 'Étapes' },
        { value: '18s', label: 'Durée' },
        { value: '202', label: 'Async API' }
      ]
    },
    actions: {
      topTitle: 'ACTIONS',
      badge: 'RiskGauge3DCanvas',
      cardTitle: '#ACT-901 · Bascule Broker #3',
      cardMeta: 'Risque MODERATE (latence ~15s) · Rôle requis : SRE Admin · Idempotency-Key UUID.',
      metrics: [
        { value: '94%', label: 'Diag. Conf.' },
        { value: '300s', label: 'TTL' },
        { value: 'RBAC', label: 'Gouvernance' }
      ]
    }
  };

  const phoneTitle = document.getElementById('phone-title');
  const envBtn = document.getElementById('env-toggle');
  const netBtn = document.getElementById('net-toggle');
  const canvasBadge = document.getElementById('canvas-badge');
  const cockpitTitle = document.getElementById('cockpit-title');
  const cockpitMeta = document.getElementById('cockpit-meta');
  const cockpitMetrics = document.getElementById('cockpit-metrics');
  const guardBanner = document.getElementById('guard-banner');
  const phoneTabs = document.querySelectorAll('.phone-tab');

  function renderCockpitState() {
    const tab = TABS[activeTab];
    const env = ENVIRONMENTS[envIndex];

    phoneTitle.textContent = tab.topTitle;
    canvasBadge.textContent = tab.badge;
    cockpitTitle.textContent = tab.cardTitle;
    cockpitMeta.textContent = tab.cardMeta;

    cockpitMetrics.innerHTML = tab.metrics
      .map((m) => `<div class="metric-mini"><strong>${m.value}</strong><span>${m.label}</span></div>`)
      .join('');

    envBtn.textContent = env;
    envBtn.className = 'chip-btn ' + (
      env === 'PROD-EU-WEST' ? 'env-prod' : env === 'RECETTE' ? 'env-recette' : 'env-dev'
    );

    netBtn.textContent = isOffline ? 'CACHE · Offline' : 'LIVE';
    netBtn.className = 'chip-btn ' + (isOffline ? 'offline' : 'live');

    if (isOffline) {
      guardBanner.className = 'guard-banner warn';
      guardBanner.textContent = 'STALE / OFFLINE — Lecture cache Room uniquement · Approbations bloquées par ActionApprovalGuard';
    } else if (env === 'PROD-EU-WEST') {
      guardBanner.className = 'guard-banner ok';
      guardBanner.textContent = 'PROD-EU-WEST · BiometricPrompt obligatoire + Idempotency-Key sur approbation';
    } else {
      guardBanner.className = 'guard-banner ok';
      guardBanner.textContent = `${env} · Serveur joignable · Approbation SRE autorisée sans biométrie`;
    }

    phoneTabs.forEach((btn) => {
      btn.setAttribute('aria-selected', String(btn.dataset.tab === activeTab));
    });
  }

  phoneTabs.forEach((btn) => {
    btn.addEventListener('click', () => {
      activeTab = btn.dataset.tab;
      renderCockpitState();
    });
  });

  envBtn.addEventListener('click', () => {
    envIndex = (envIndex + 1) % ENVIRONMENTS.length;
    renderCockpitState();
  });

  netBtn.addEventListener('click', () => {
    isOffline = !isOffline;
    renderCockpitState();
  });

  renderCockpitState();

  // ---------- 3D/Glow HTML5 Canvas Visualizations ----------
  const canvas = document.getElementById('cockpit-canvas');
  const ctx = canvas.getContext('2d');
  let phase = 0;

  function resizeCanvas() {
    const rect = canvas.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(1, Math.floor(rect.width * dpr));
    canvas.height = Math.max(1, Math.floor(rect.height * dpr));
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  resizeCanvas();
  window.addEventListener('resize', resizeCanvas);

  function drawScene(t) {
    const w = canvas.clientWidth;
    const h = canvas.clientHeight;
    const cx = w / 2;
    const cy = h / 2 + 6;
    ctx.clearRect(0, 0, w, h);

    // Subtle horizon grid
    ctx.strokeStyle = 'rgba(56, 189, 248, 0.08)';
    ctx.lineWidth = 1;
    for (let x = 20; x < w; x += 28) {
      ctx.beginPath();
      ctx.moveTo(x, 0);
      ctx.lineTo(x, h);
      ctx.stroke();
    }
    for (let y = 20; y < h; y += 28) {
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
    }

    if (activeTab === 'supervision') {
      const r = 52;
      // Outer orbit
      ctx.strokeStyle = 'rgba(38, 53, 77, 0.9)';
      ctx.lineWidth = 8;
      ctx.beginPath();
      ctx.arc(cx, cy, r, 0, Math.PI * 2);
      ctx.stroke();

      // Active 86% arc
      const grad = ctx.createLinearGradient(cx - r, cy - r, cx + r, cy + r);
      grad.addColorStop(0, '#22D3EE');
      grad.addColorStop(0.6, '#3B82F6');
      grad.addColorStop(1, isOffline ? '#F59E0B' : '#10B981');
      ctx.strokeStyle = grad;
      ctx.lineCap = 'round';
      ctx.lineWidth = 8;
      ctx.beginPath();
      ctx.arc(cx, cy, r, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * 0.86);
      ctx.stroke();

      // Orbiting particles
      for (let i = 0; i < 3; i++) {
        const angle = t * 1.1 + (i * Math.PI * 2) / 3;
        const px = cx + Math.cos(angle) * (r + 14);
        const py = cy + Math.sin(angle) * (r * 0.42);
        ctx.fillStyle = i === 0 ? '#22D3EE' : i === 1 ? '#6366F1' : '#10B981';
        ctx.beginPath();
        ctx.arc(px, py, 3.2, 0, Math.PI * 2);
        ctx.fill();
      }

      ctx.fillStyle = '#F1F5F9';
      ctx.font = '700 22px "JetBrains Mono", monospace';
      ctx.textAlign = 'center';
      ctx.fillText('86%', cx, cy + 5);
      ctx.fillStyle = isOffline ? '#F59E0B' : '#22D3EE';
      ctx.font = '600 10px "JetBrains Mono", monospace';
      ctx.fillText(isOffline ? 'STALE CACHE' : 'DEGRADED', cx, cy + 20);
    } else if (activeTab === 'incidents') {
      const nodes = [
        { x: cx - 92, y: cy + 8, label: 'payments-v2', color: '#22D3EE' },
        { x: cx, y: cy - 18, label: 'kafka-broker-3', color: '#EF4444' },
        { x: cx + 92, y: cy + 12, label: 'dlq-router', color: '#F59E0B' }
      ];
      ctx.strokeStyle = 'rgba(56, 189, 248, 0.45)';
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.moveTo(nodes[0].x, nodes[0].y);
      ctx.lineTo(nodes[1].x, nodes[1].y);
      ctx.lineTo(nodes[2].x, nodes[2].y);
      ctx.stroke();

      // Animated packet along edges
      const p = (t * 0.45) % 1;
      const sx = p < 0.5
        ? nodes[0].x + (nodes[1].x - nodes[0].x) * (p * 2)
        : nodes[1].x + (nodes[2].x - nodes[1].x) * ((p - 0.5) * 2);
      const sy = p < 0.5
        ? nodes[0].y + (nodes[1].y - nodes[0].y) * (p * 2)
        : nodes[1].y + (nodes[2].y - nodes[1].y) * ((p - 0.5) * 2);
      ctx.fillStyle = '#22D3EE';
      ctx.beginPath();
      ctx.arc(sx, sy, 4, 0, Math.PI * 2);
      ctx.fill();

      nodes.forEach((n) => {
        ctx.fillStyle = '#0F1624';
        ctx.strokeStyle = n.color;
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.moveTo(n.x, n.y - 16);
        ctx.lineTo(n.x + 22, n.y);
        ctx.lineTo(n.x, n.y + 16);
        ctx.lineTo(n.x - 22, n.y);
        ctx.closePath();
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = '#F1F5F9';
        ctx.font = '600 9.5px "JetBrains Mono", monospace';
        ctx.textAlign = 'center';
        ctx.fillText(n.label, n.x, n.y + 30);
      });
    } else if (activeTab === 'agent') {
      // Rotating 3D wireframe cube
      const size = 34;
      const pts = [
        [-1, -1, -1], [1, -1, -1], [1, 1, -1], [-1, 1, -1],
        [-1, -1, 1], [1, -1, 1], [1, 1, 1], [-1, 1, 1]
      ];
      const edges = [
        [0, 1], [1, 2], [2, 3], [3, 0],
        [4, 5], [5, 6], [6, 7], [7, 4],
        [0, 4], [1, 5], [2, 6], [3, 7]
      ];
      const ay = t * 0.9;
      const ax = 0.55;
      const proj = pts.map(([x, y, z]) => {
        const x1 = x * Math.cos(ay) - z * Math.sin(ay);
        const z1 = x * Math.sin(ay) + z * Math.cos(ay);
        const y2 = y * Math.cos(ax) - z1 * Math.sin(ax);
        const z2 = y * Math.sin(ax) + z1 * Math.cos(ax);
        const s = 180 / (180 + z2 * 45);
        return [cx + x1 * size * s, cy + y2 * size * s];
      });
      ctx.strokeStyle = '#22D3EE';
      ctx.lineWidth = 1.8;
      edges.forEach(([a, b]) => {
        ctx.beginPath();
        ctx.moveTo(proj[a][0], proj[a][1]);
        ctx.lineTo(proj[b][0], proj[b][1]);
        ctx.stroke();
      });
      proj.forEach(([px, py]) => {
        ctx.fillStyle = '#8B5CF6';
        ctx.beginPath();
        ctx.arc(px, py, 3, 0, Math.PI * 2);
        ctx.fill();
      });
    } else if (activeTab === 'investigations') {
      const stages = ['OBS', 'HYP', 'DIAG', 'REC', 'VER'];
      const gap = Math.min(60, (w - 60) / (stages.length - 1));
      const startX = cx - (gap * (stages.length - 1)) / 2;
      ctx.strokeStyle = '#26354D';
      ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.moveTo(startX, cy);
      ctx.lineTo(startX + gap * (stages.length - 1), cy);
      ctx.stroke();

      ctx.strokeStyle = '#22D3EE';
      ctx.beginPath();
      ctx.moveTo(startX, cy);
      ctx.lineTo(startX + gap * 3, cy);
      ctx.stroke();

      stages.forEach((label, i) => {
        const x = startX + i * gap;
        const active = i <= 3;
        ctx.fillStyle = active ? '#0F1624' : '#070B12';
        ctx.strokeStyle = i === 3 ? '#F59E0B' : active ? '#22D3EE' : '#26354D';
        ctx.lineWidth = 2.2;
        ctx.beginPath();
        ctx.arc(x, cy, 14, 0, Math.PI * 2);
        ctx.fill();
        ctx.stroke();
        ctx.fillStyle = active ? '#F1F5F9' : '#64748B';
        ctx.font = '700 8.5px "JetBrains Mono", monospace';
        ctx.textAlign = 'center';
        ctx.fillText(label, x, cy + 3);
      });
    } else {
      // RiskGauge3DCanvas
      const r = 56;
      ctx.lineWidth = 10;
      ctx.lineCap = 'round';
      ctx.strokeStyle = '#26354D';
      ctx.beginPath();
      ctx.arc(cx, cy + 20, r, Math.PI, Math.PI * 2);
      ctx.stroke();

      const grad = ctx.createLinearGradient(cx - r, cy, cx + r, cy);
      grad.addColorStop(0, '#10B981');
      grad.addColorStop(0.55, '#F59E0B');
      grad.addColorStop(1, '#EF4444');
      ctx.strokeStyle = grad;
      ctx.beginPath();
      ctx.arc(cx, cy + 20, r, Math.PI, Math.PI * 1.62);
      ctx.stroke();

      ctx.fillStyle = '#F59E0B';
      ctx.font = '700 14px "JetBrains Mono", monospace';
      ctx.textAlign = 'center';
      ctx.fillText('MODERATE', cx, cy + 12);
      ctx.fillStyle = '#94A3B8';
      ctx.font = '600 10px "JetBrains Mono", monospace';
      ctx.fillText('94% CONFIDENCE', cx, cy + 28);
    }
  }

  function tick() {
    if (!prefersReducedMotion) {
      phase += 0.025;
      drawScene(phase);
      requestAnimationFrame(tick);
    } else {
      drawScene(0.8);
    }
  }

  tick();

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
      desc: 'Conclusion consolidée par les outils MCP serveur, accompagnée de la topologie impactée et du score de confiance final.',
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
      role: 'Cockpit de supervision temps réel : `SystemHealthRing3D`, focus agent courant, métriques Kafka/CPU/DLQ et état de fraîcheur.',
      deps: ':core:model, :core:database, :core:designsystem, :domain, :data'
    },
    ':feature:incidents': {
      layer: 'Feature MVVM',
      role: 'Liste filtrable (sévérité P1–P4, statut), détail incident, `IncidentTopology3DCanvas`, preuves MCP et chronologie épistémique.',
      deps: ':core:model, :core:database, :core:designsystem, :data'
    },
    ':feature:agent': {
      layer: 'Feature MVVM',
      role: 'Dialogue structuré avec les agents Kex-anHarness, `HolographicAiCube3D`, statut temps réel et commandes de pause/reprise.',
      deps: ':core:model, :core:designsystem, :data'
    },
    ':feature:investigations': {
      layer: 'Feature MVVM',
      role: 'Suivi étape par étape des investigations serveur (`InvestigationPipeline3DCanvas`) et déclenchement de nouvelles investigations.',
      deps: ':core:model, :core:database, :core:designsystem, :data'
    },
    ':feature:actions': {
      layer: 'Feature MVVM',
      role: 'Gouvernance des recommandations : `RiskGauge3DCanvas`, confirmation biométrique PROD, `Idempotency-Key` et journal d’audit.',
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
      layer: 'UI, Cosmic 3D & Robolectric API 35',
      role: '`KexTheme` (Dark/Light + `ReducedMotion`), shader GPU AGSL `RuntimeShader`, 5 composants Canvas 3D signature, 14 composants M3 et tests UI Compose Robolectric (API 35).',
      deps: ':core:model, Compose BOM, Material 3, Robolectric'
    },
    ':core:network': {
      layer: 'Networking (REST + A2A v1.0)',
      role: 'Contrat Retrofit `KexMobileApi`, URLs `BuildConfig` (`-PkexApiBaseUrl`, `-PkexA2aBaseUrl`), `RuntimeNetworkContext`, `AuthTokenInterceptor`, `SseEventClient` (backoff 1s–30s) et client A2A natif (`A2aClient`, `A2aEpistemicMapper`, tests `MockWebServer`).',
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
