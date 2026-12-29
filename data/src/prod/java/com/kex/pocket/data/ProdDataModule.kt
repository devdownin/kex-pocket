package com.kex.pocket.data

import com.kex.pocket.core.database.CachedSnapshotEntity
import com.kex.pocket.core.database.SnapshotCacheDao
import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.database.UserPreferencesStore
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.NotificationEntry
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.core.model.RejectionCategory
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.core.network.KexAgentApi
import com.kex.pocket.core.network.KexAgentMapper
import com.kex.pocket.core.network.RejectionRequestDto
import com.kex.pocket.core.network.RuntimeNetworkContext
import com.kex.pocket.core.network.httpStatusOrNull
import com.kex.pocket.core.security.SecureTokenStorage
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Session prod. Kex-anHarness n'expose pas de flux d'événements global : la fraîcheur et l'état de
 * connexion viennent d'un battement de cœur sur `GET /api/agent/supervision/status` toutes les 30 s.
 * 401/403 passent hors ligne (clé absente ou refusée), une erreur réseau en reconnexion.
 */
@Singleton
class ProdSessionRepository @Inject constructor(
    private val preferencesStore: UserPreferencesStore,
    private val secureTokenStorage: SecureTokenStorage,
    private val runtimeContext: RuntimeNetworkContext,
    private val api: KexAgentApi,
    private val cacheDao: SnapshotCacheDao
) : KexSessionRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val networkConnection = MutableStateFlow(ConnectionState.RECONNECTING)
    private val _lastSyncedEpochMs = MutableStateFlow(System.currentTimeMillis())
    private val _freshnessTick = MutableStateFlow(0L)
    private var foregroundSyncJob: Job? = null

    init {
        runtimeContext.accessToken = secureTokenStorage.readToken(ACCESS_TOKEN_KEY)
    }

    override val preferences: Flow<UserPreferences> = preferencesStore.preferences.onEach { prefs ->
        runtimeContext.environment = prefs.environment
        runtimeContext.accessToken = secureTokenStorage.readToken(ACCESS_TOKEN_KEY)
    }

    override val connectionState: Flow<ConnectionState> =
        combine(preferencesStore.preferences, networkConnection) { prefs, liveState ->
            if (prefs.simulatedOffline) ConnectionState.OFFLINE else liveState
        }

    override val lastSyncedEpochMs: Flow<Long> =
        combine(_lastSyncedEpochMs, _freshnessTick) { lastSync, _ -> lastSync }

    internal suspend fun heartbeat() {
        networkConnection.value = runCatching { api.getStatus() }.fold(
            onSuccess = {
                _lastSyncedEpochMs.value = System.currentTimeMillis()
                syncWhoAmI()
                ConnectionState.LIVE
            },
            onFailure = { error ->
                when (error.httpStatusOrNull()) {
                    401, 403 -> ConnectionState.OFFLINE
                    else -> ConnectionState.RECONNECTING
                }
            }
        )
    }

    /** Synchronise le locataire, les fonctions montées et le rôle effectif depuis `/api/agent/whoami`. */
    private suspend fun syncWhoAmI() {
        runCatching { api.getWhoAmI() }.onSuccess { whoami ->
            whoami.tenant?.takeIf { it.isNotBlank() }?.let { runtimeContext.tenantId = it }
            runtimeContext.mountedFeatures = whoami.features
            val resolvedRole = when {
                whoami.roles.any { it.equals("ADMIN", ignoreCase = true) } -> UserRole.SRE_ADMIN
                whoami.roles.any { it.equals("OPERATOR", ignoreCase = true) } -> UserRole.SRE_OPERATOR
                else -> UserRole.VIEWER
            }
            preferencesStore.setUserRole(resolvedRole)
        }
    }

    override fun startForegroundSync() {
        if (foregroundSyncJob?.isActive == true) return
        foregroundSyncJob = scope.launch {
            runCatching {
                cacheDao.purgeOlderThan(System.currentTimeMillis() - CACHE_TTL_MS)
            }
            while (isActive) {
                heartbeat()
                _freshnessTick.value = System.currentTimeMillis()
                delay(FRESHNESS_TICK_MS)
            }
        }
    }

    override fun stopForegroundSync() {
        foregroundSyncJob?.cancel()
        foregroundSyncJob = null
    }

    override suspend fun selectEnvironment(environment: KexEnvironment) {
        runtimeContext.environment = environment
        preferencesStore.setEnvironment(environment)
    }

    override suspend fun setDarkTheme(darkTheme: Boolean) {
        preferencesStore.setDarkTheme(darkTheme)
    }

    override suspend fun setSimulatedOffline(offline: Boolean) {
        preferencesStore.setSimulatedOffline(offline)
    }

    override suspend fun setUserRole(role: UserRole) {
        preferencesStore.setUserRole(role)
    }

    /** Clé d'API Kex-anHarness (ou jeton OIDC), chiffrée dans le Keystore, envoyée en Bearer. */
    override suspend fun setApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        secureTokenStorage.saveToken(ACCESS_TOKEN_KEY, trimmed)
        runtimeContext.accessToken = trimmed.ifBlank { null }
        heartbeat()
    }

    companion object {
        private const val ACCESS_TOKEN_KEY = "access_token"
        private const val CACHE_TTL_MS = 24L * 60L * 60L * 1_000L
        private const val FRESHNESS_TICK_MS = 30_000L
    }
}

/** Lecture réseau puis cache Room ; hors réseau, le dernier instantané en cache. */
internal suspend inline fun <reified T> SingleFlightStore.fetchCached(
    cacheDao: SnapshotCacheDao,
    cacheKey: String,
    environmentCode: String,
    noinline serverTimestamp: (T) -> Long,
    noinline block: suspend () -> T
): T? {
    val remote = runCatching { fetch(cacheKey, block) }.getOrNull()
    if (remote != null) {
        cacheDao.upsert(
            CachedSnapshotEntity(
                cacheKey = cacheKey,
                environmentCode = environmentCode,
                payloadJson = encodeOffMain(remote),
                serverTimestampEpochMs = serverTimestamp(remote),
                fetchedAtEpochMs = System.currentTimeMillis()
            )
        )
        return remote
    }
    return cacheDao.get(cacheKey)?.let { decodeOffMain<T>(it.payloadJson) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProdSupervisionRepository @Inject constructor(
    private val api: KexAgentApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore
) : SupervisionRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    @Volatile
    private var lastOverview: OverviewSnapshot? = null

    override fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot> =
        refreshTrigger.onStart { emit(Unit) }.flatMapLatest {
            flow {
                val snapshot = singleFlight.fetchCached<OverviewSnapshot>(
                    cacheDao = cacheDao,
                    cacheKey = "overview_${environment.code}",
                    environmentCode = environment.code,
                    serverTimestamp = { it.serverTimestampEpochMs }
                ) {
                    // L'historique, les prévisions et la fraîcheur RAG sont des plus : leur absence ne retire pas la vue.
                    val history = runCatching { api.getHistory(HISTORY_CYCLES) }.getOrNull()
                    val breaches = runCatching { api.getForecastBreaches() }.getOrNull()
                    val docFreshness = runCatching { api.getDocFreshness() }.getOrNull()
                    KexAgentMapper.toOverview(
                        dto = api.getOverview(),
                        environment = environment,
                        nowEpochMs = System.currentTimeMillis(),
                        history = history,
                        breaches = breaches,
                        docFreshness = docFreshness
                    )
                }
                if (snapshot != null) {
                    lastOverview = snapshot
                    emit(snapshot)
                }
            }
        }

    override suspend fun agentPerformance(environment: KexEnvironment): PerformanceReading {
        val reading = runCatching { KexAgentMapper.toPerformance(api.getPerformance()) }
        val error = reading.exceptionOrNull()
        if (error is CancellationException) throw error
        return PerformanceReading(
            readAtEpochMs = System.currentTimeMillis(),
            performance = reading.getOrNull(),
            unavailable = error?.unavailableReason(missing = "Ce serveur ne mesure pas l'agent.")
        )
    }

    /** Kex-anHarness n'a qu'un superviseur : la pause est globale, quel que soit l'agent touché. */
    override suspend fun toggleAgentPause(agentId: String) {
        val isPaused = lastOverview?.agents?.firstOrNull { it.id == agentId }?.state == AgentState.PAUSED
        runCatching {
            if (isPaused) api.resumeSupervision() else api.pauseSupervision()
        }.onSuccess {
            refreshTrigger.tryEmit(Unit)
        }
    }

    override suspend fun forceRefresh() {
        refreshTrigger.tryEmit(Unit)
    }

    companion object {
        private const val HISTORY_CYCLES = 20
    }
}

/** Les incidents de l'app sont les alertes de la supervision : dédupliquées et priorisées par le serveur. */
@Singleton
class ProdIncidentRepository @Inject constructor(
    private val api: KexAgentApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore,
    private val runtimeContext: RuntimeNetworkContext
) : IncidentRepository {

    override fun observeIncidents(environment: KexEnvironment): Flow<List<Incident>> = flow {
        val incidents = singleFlight.fetchCached<List<Incident>>(
            cacheDao = cacheDao,
            cacheKey = "incidents_${environment.code}",
            environmentCode = environment.code,
            serverTimestamp = { list -> list.maxOfOrNull { it.serverTimestampEpochMs } ?: System.currentTimeMillis() }
        ) {
            val now = System.currentTimeMillis()
            api.getAlerts().map { KexAgentMapper.toIncident(it, environment, now) }
        }
        emit(incidents.orEmpty())
    }

    override fun observeIncident(incidentId: String): Flow<Incident?> = flow {
        val now = System.currentTimeMillis()
        val remote = runCatching {
            singleFlight.fetch("alerts") { api.getAlerts() }
        }.getOrNull()
        emit(
            remote?.firstOrNull { it.id == incidentId }
                ?.let { KexAgentMapper.toIncident(it, runtimeContext.environment, now) }
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProdActionRepository @Inject constructor(
    private val api: KexAgentApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore,
    private val runtimeContext: RuntimeNetworkContext
) : ActionRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun observeActions(environment: KexEnvironment): Flow<List<ActionProposal>> =
        refreshTrigger.onStart { emit(Unit) }.flatMapLatest {
            flow {
                val actions = singleFlight.fetchCached<List<ActionProposal>>(
                    cacheDao = cacheDao,
                    cacheKey = "actions_${environment.code}",
                    environmentCode = environment.code,
                    serverTimestamp = { list -> list.maxOfOrNull { it.serverTimestampEpochMs } ?: System.currentTimeMillis() }
                ) {
                    val now = System.currentTimeMillis()
                    val decisions = api.getDecisions()
                    // Le risque est déclaré par capacité ; une liste illisible laisse « non déclaré ».
                    val risks = runCatching { api.getRisks() }.getOrDefault(emptyMap())
                    val alertsByDecision = runCatching { api.getAlerts() }.getOrDefault(emptyList())
                        .flatMap { alert -> (alert.decisionIds + listOfNotNull(alert.pendingDecisionId)).map { it to alert.id } }
                        .toMap()
                    decisions.map { KexAgentMapper.toAction(it, risks, alertsByDecision[it.id], environment, now) }
                }
                emit(actions.orEmpty())
            }
        }

    override fun observeAuditLog(): Flow<List<AuditEntry>> =
        refreshTrigger.onStart { emit(Unit) }.flatMapLatest {
            flow {
                val environment = runtimeContext.environment
                val entries = singleFlight.fetchCached<List<AuditEntry>>(
                    cacheDao = cacheDao,
                    cacheKey = "audit_log",
                    environmentCode = "GLOBAL",
                    serverTimestamp = { System.currentTimeMillis() }
                ) {
                    api.getAudit().takeLast(DEFAULT_AUDIT_LIMIT).reversed()
                        .map { KexAgentMapper.toAuditEntry(it, environment) }
                }
                emit(entries.orEmpty())
            }
        }

    /**
     * L'approbation est celle d'un humain authentifié : le serveur inscrit l'acteur du jeton. La
     * vérification biométrique reste un garde local, que le serveur ne reçoit ni ne vérifie.
     */
    override suspend fun approveAction(
        actionId: String,
        idempotencyKey: String,
        biometricVerified: Boolean
    ): Result<Unit> = runCatching {
        api.approveDecision(actionId, idempotencyKey = idempotencyKey)
        refreshTrigger.tryEmit(Unit)
    }

    override suspend fun rejectAction(
        actionId: String,
        idempotencyKey: String,
        reason: String?,
        category: RejectionCategory?
    ): Result<Unit> = runCatching {
        api.rejectDecision(
            decisionId = actionId,
            payload = RejectionRequestDto(reason = reason, category = category?.name),
            idempotencyKey = idempotencyKey
        )
        refreshTrigger.tryEmit(Unit)
    }

    companion object {
        private const val DEFAULT_AUDIT_LIMIT = 50
    }
}

/** Kex-anHarness ne pousse pas de notification mobile : la liste reste locale. */
@Singleton
class ProdNotificationRepository @Inject constructor() : NotificationRepository {

    private val _notifications = MutableStateFlow<List<NotificationEntry>>(emptyList())
    override val notifications: Flow<List<NotificationEntry>> = _notifications.asStateFlow()

    override suspend fun markAsRead(notificationId: String) {
        _notifications.value = _notifications.value.map { item ->
            if (item.id == notificationId) item.copy(isRead = true) else item
        }
    }

    override suspend fun markAllRead() {
        _notifications.value = _notifications.value.map { it.copy(isRead = true) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ProdDataModule {
    @Binds @Singleton abstract fun bindSessionRepo(impl: ProdSessionRepository): KexSessionRepository
    @Binds @Singleton abstract fun bindSupervisionRepo(impl: ProdSupervisionRepository): SupervisionRepository
    @Binds @Singleton abstract fun bindKafkaRepo(impl: ProdKafkaRepository): KafkaRepository
    @Binds @Singleton abstract fun bindIncidentRepo(impl: ProdIncidentRepository): IncidentRepository
    @Binds @Singleton abstract fun bindAgentRepo(impl: ProdAgentRepository): AgentRepository
    @Binds @Singleton abstract fun bindInvestigationRepo(impl: ProdInvestigationRepository): InvestigationRepository
    @Binds @Singleton abstract fun bindActionRepo(impl: ProdActionRepository): ActionRepository
    @Binds @Singleton abstract fun bindNotificationRepo(impl: ProdNotificationRepository): NotificationRepository
}
