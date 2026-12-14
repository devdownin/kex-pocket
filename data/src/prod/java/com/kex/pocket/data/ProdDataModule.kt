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
import com.kex.pocket.core.model.SseEvent
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.core.network.ActionDecisionPayload
import com.kex.pocket.core.network.KexBackendConfig
import com.kex.pocket.core.network.KexMobileApi
import com.kex.pocket.core.network.PushTokenPayload
import com.kex.pocket.core.network.RuntimeNetworkContext
import com.kex.pocket.core.network.SseEventClient
import com.kex.pocket.core.security.IdempotencyKeyGenerator
import com.kex.pocket.core.security.SecureTokenStorage
import com.kex.pocket.domain.SseEventDeduplicator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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

@Singleton
class ProdSessionRepository @Inject constructor(
    private val preferencesStore: UserPreferencesStore,
    private val secureTokenStorage: SecureTokenStorage,
    private val runtimeContext: RuntimeNetworkContext,
    private val sseEventClient: SseEventClient,
    private val cacheDao: SnapshotCacheDao,
    private val config: KexBackendConfig
) : KexSessionRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val deduplicator = SseEventDeduplicator()
    private val networkConnection = MutableStateFlow(ConnectionState.RECONNECTING)
    private val _lastSyncedEpochMs = MutableStateFlow(System.currentTimeMillis())
    private val _freshnessTick = MutableStateFlow(0L)
    private var foregroundSyncJob: Job? = null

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

    fun observeServerEvents(): Flow<SseEvent> =
        sseEventClient.streamEvents(
            url = "${config.apiBaseUrl.trimEnd('/')}/mobile/v1/events",
            initialLastEventId = deduplicator.lastEventId,
            onConnectionStateChanged = { state -> networkConnection.value = state }
        ).onEach { event ->
            if (deduplicator.accept(event)) {
                _lastSyncedEpochMs.value = event.timestampEpochMs
            }
        }

    override fun startForegroundSync() {
        if (foregroundSyncJob?.isActive == true) return
        foregroundSyncJob = scope.launch {
            runCatching {
                cacheDao.purgeOlderThan(System.currentTimeMillis() - CACHE_TTL_MS)
            }
            launch {
                while (isActive) {
                    delay(FRESHNESS_TICK_MS)
                    _freshnessTick.value = System.currentTimeMillis()
                }
            }
            observeServerEvents().collect { /* updates connectionState & lastSyncedEpochMs */ }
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

    companion object {
        private const val ACCESS_TOKEN_KEY = "access_token"
        private const val CACHE_TTL_MS = 24L * 60L * 60L * 1_000L
        private const val FRESHNESS_TICK_MS = 30_000L
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProdSupervisionRepository @Inject constructor(
    private val api: KexMobileApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator
) : SupervisionRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    @Volatile
    private var lastOverview: OverviewSnapshot? = null

    override fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot> =
        refreshTrigger.onStart { emit(Unit) }.flatMapLatest {
            flow {
                val cacheKey = "overview_${environment.code}"
                val remote = runCatching {
                    singleFlight.fetch(cacheKey) { api.getOverview() }
                }.getOrNull()

                if (remote != null) {
                    lastOverview = remote
                    cacheDao.upsert(
                        CachedSnapshotEntity(
                            cacheKey = cacheKey,
                            environmentCode = environment.code,
                            payloadJson = singleFlight.encodeOffMain(remote),
                            serverTimestampEpochMs = remote.serverTimestampEpochMs,
                            fetchedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                    emit(remote)
                } else {
                    val cached = cacheDao.get(cacheKey)?.let {
                        singleFlight.decodeOffMain<OverviewSnapshot>(it.payloadJson)
                    }
                    if (cached != null) {
                        lastOverview = cached
                        emit(cached)
                    }
                }
            }
        }

    override suspend fun toggleAgentPause(agentId: String) {
        val isPaused = lastOverview?.agents?.firstOrNull { it.id == agentId }?.state == AgentState.PAUSED
        runCatching {
            if (isPaused) {
                api.resumeAgent(agentId, idempotencyKeyGenerator.generate("resume"))
            } else {
                api.pauseAgent(agentId, idempotencyKeyGenerator.generate("pause"))
            }
        }.onSuccess {
            refreshTrigger.tryEmit(Unit)
        }
    }

    override suspend fun forceRefresh() {
        refreshTrigger.tryEmit(Unit)
    }
}

@Singleton
class ProdIncidentRepository @Inject constructor(
    private val api: KexMobileApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore
) : IncidentRepository {

    override fun observeIncidents(environment: KexEnvironment): Flow<List<Incident>> = flow {
        val cacheKey = "incidents_${environment.code}"
        val remote = runCatching {
            singleFlight.fetch(cacheKey) { api.getIncidents() }
        }.getOrNull()

        if (remote != null) {
            cacheDao.upsert(
                CachedSnapshotEntity(
                    cacheKey = cacheKey,
                    environmentCode = environment.code,
                    payloadJson = singleFlight.encodeOffMain(remote),
                    serverTimestampEpochMs = remote.maxOfOrNull { it.serverTimestampEpochMs }
                        ?: System.currentTimeMillis(),
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            )
            emit(remote)
        } else {
            val cached = cacheDao.get(cacheKey)?.let {
                singleFlight.decodeOffMain<List<Incident>>(it.payloadJson)
            }
            emit(cached.orEmpty())
        }
    }

    override fun observeIncident(incidentId: String): Flow<Incident?> = flow {
        val remote = runCatching {
            singleFlight.fetch("incident_$incidentId") { api.getIncidentDetail(incidentId) }
        }.getOrNull()
        emit(remote)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ProdActionRepository @Inject constructor(
    private val api: KexMobileApi,
    private val cacheDao: SnapshotCacheDao,
    private val singleFlight: SingleFlightStore
) : ActionRepository {

    private val refreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun observeActions(environment: KexEnvironment): Flow<List<ActionProposal>> =
        refreshTrigger.onStart { emit(Unit) }.flatMapLatest {
            flow {
                val cacheKey = "actions_${environment.code}"
                val remote = runCatching {
                    singleFlight.fetch(cacheKey) { api.getActions() }
                }.getOrNull()

                if (remote != null) {
                    cacheDao.upsert(
                        CachedSnapshotEntity(
                            cacheKey = cacheKey,
                            environmentCode = environment.code,
                            payloadJson = singleFlight.encodeOffMain(remote),
                            serverTimestampEpochMs = remote.maxOfOrNull { it.serverTimestampEpochMs }
                                ?: System.currentTimeMillis(),
                            fetchedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                    emit(remote)
                } else {
                    val cached = cacheDao.get(cacheKey)?.let {
                        singleFlight.decodeOffMain<List<ActionProposal>>(it.payloadJson)
                    }
                    emit(cached.orEmpty())
                }
            }
        }

    override fun observeAuditLog(): Flow<List<AuditEntry>> =
        refreshTrigger.onStart { emit(Unit) }.flatMapLatest {
            flow {
                val cacheKey = "audit_log"
                val remote = runCatching {
                    singleFlight.fetch(cacheKey) { api.getAuditLog(limit = DEFAULT_AUDIT_LIMIT) }
                }.getOrNull()

                if (remote != null) {
                    cacheDao.upsert(
                        CachedSnapshotEntity(
                            cacheKey = cacheKey,
                            environmentCode = "GLOBAL",
                            payloadJson = singleFlight.encodeOffMain(remote),
                            serverTimestampEpochMs = System.currentTimeMillis(),
                            fetchedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                    emit(remote)
                } else {
                    val cached = cacheDao.get(cacheKey)?.let {
                        singleFlight.decodeOffMain<List<AuditEntry>>(it.payloadJson)
                    }
                    emit(cached.orEmpty())
                }
            }
        }

    override suspend fun approveAction(
        actionId: String,
        idempotencyKey: String,
        biometricVerified: Boolean
    ): Result<Unit> = runCatching {
        api.approveAction(
            actionId = actionId,
            idempotencyKey = idempotencyKey,
            payload = ActionDecisionPayload(biometricVerified = biometricVerified)
        )
        refreshTrigger.tryEmit(Unit)
    }

    override suspend fun rejectAction(
        actionId: String,
        idempotencyKey: String,
        reason: String?
    ): Result<Unit> = runCatching {
        api.rejectAction(
            actionId = actionId,
            idempotencyKey = idempotencyKey,
            payload = ActionDecisionPayload(reason = reason)
        )
        refreshTrigger.tryEmit(Unit)
    }

    companion object {
        private const val DEFAULT_AUDIT_LIMIT = 50
    }
}

@Singleton
class ProdNotificationRepository @Inject constructor(
    private val api: KexMobileApi
) : NotificationRepository {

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

    suspend fun registerPushToken(deviceId: String, fcmToken: String): Result<Unit> = runCatching {
        api.registerPushToken(deviceId, PushTokenPayload(fcmToken = fcmToken))
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ProdDataModule {
    @Binds @Singleton abstract fun bindSessionRepo(impl: ProdSessionRepository): KexSessionRepository
    @Binds @Singleton abstract fun bindSupervisionRepo(impl: ProdSupervisionRepository): SupervisionRepository
    @Binds @Singleton abstract fun bindIncidentRepo(impl: ProdIncidentRepository): IncidentRepository
    @Binds @Singleton abstract fun bindAgentRepo(impl: ProdAgentRepository): AgentRepository
    @Binds @Singleton abstract fun bindInvestigationRepo(impl: ProdInvestigationRepository): InvestigationRepository
    @Binds @Singleton abstract fun bindActionRepo(impl: ProdActionRepository): ActionRepository
    @Binds @Singleton abstract fun bindNotificationRepo(impl: ProdNotificationRepository): NotificationRepository
}
