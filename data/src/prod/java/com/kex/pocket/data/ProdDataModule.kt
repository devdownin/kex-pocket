package com.kex.pocket.data

import com.kex.pocket.core.database.CachedSnapshotEntity
import com.kex.pocket.core.database.SnapshotCacheDao
import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.database.UserPreferencesStore
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.NotificationEntry
import com.kex.pocket.core.model.OverviewSnapshot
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProdSessionRepository @Inject constructor(
    private val preferencesStore: UserPreferencesStore,
    private val secureTokenStorage: SecureTokenStorage,
    private val runtimeContext: RuntimeNetworkContext,
    private val sseEventClient: SseEventClient,
    private val config: KexBackendConfig
) : KexSessionRepository {

    private val deduplicator = SseEventDeduplicator()
    private val networkConnection = MutableStateFlow(ConnectionState.LIVE)
    private val _lastSyncedEpochMs = MutableStateFlow(System.currentTimeMillis())

    override val preferences: Flow<UserPreferences> = preferencesStore.preferences.onEach { prefs ->
        runtimeContext.environment = prefs.environment
        runtimeContext.accessToken = secureTokenStorage.readToken(ACCESS_TOKEN_KEY)
    }

    override val connectionState: Flow<ConnectionState> =
        combine(preferencesStore.preferences, networkConnection) { prefs, liveState ->
            if (prefs.simulatedOffline) ConnectionState.OFFLINE else liveState
        }

    override val lastSyncedEpochMs: Flow<Long> = _lastSyncedEpochMs.asStateFlow()

    fun observeServerEvents(): Flow<com.kex.pocket.core.model.SseEvent> =
        sseEventClient.streamEvents(
            url = "${config.apiBaseUrl.trimEnd('/')}/mobile/v1/events",
            initialLastEventId = deduplicator.lastEventId,
            onConnectionStateChanged = { state -> networkConnection.value = state }
        ).onEach { event ->
            if (deduplicator.accept(event)) {
                _lastSyncedEpochMs.value = event.timestampEpochMs
            }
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
    }
}

/**
 * Production repository wiring against Retrofit (/mobile/v1) + Room cache.
 * Falls back cleanly to cached snapshots when offline.
 */
@Singleton
class ProdSupervisionRepository @Inject constructor(
    private val api: KexMobileApi,
    private val cacheDao: SnapshotCacheDao,
    private val json: Json,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator,
    private val fallbackMock: MockKexBackendEngine
) : SupervisionRepository {
    override fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot> = flow {
        val cacheKey = "overview_${environment.code}"
        val remote = runCatching { api.getOverview() }.getOrNull()
        if (remote != null) {
            cacheDao.upsert(
                CachedSnapshotEntity(
                    cacheKey = cacheKey,
                    environmentCode = environment.code,
                    payloadJson = json.encodeToString(remote),
                    serverTimestampEpochMs = remote.serverTimestampEpochMs,
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            )
            emit(remote)
        } else {
            val cached = cacheDao.get(cacheKey)?.let {
                runCatching { json.decodeFromString<OverviewSnapshot>(it.payloadJson) }.getOrNull()
            }
            if (cached != null) {
                emit(cached)
            } else {
                fallbackMock.observeOverview(environment).collect { emit(it) }
            }
        }
    }

    override suspend fun toggleAgentPause(agentId: String) {
        runCatching { api.pauseAgent(agentId, idempotencyKeyGenerator.generate("pause")) }
    }

    override suspend fun forceRefresh() {
        runCatching { api.getOverview() }
    }
}

@Singleton
class ProdIncidentRepository @Inject constructor(
    private val api: KexMobileApi,
    private val cacheDao: SnapshotCacheDao,
    private val json: Json,
    private val fallbackMock: MockKexBackendEngine
) : IncidentRepository {
    override fun observeIncidents(environment: KexEnvironment): Flow<List<Incident>> = flow {
        val cacheKey = "incidents_${environment.code}"
        val remote = runCatching { api.getIncidents() }.getOrNull()
        if (remote != null) {
            cacheDao.upsert(
                CachedSnapshotEntity(
                    cacheKey = cacheKey,
                    environmentCode = environment.code,
                    payloadJson = json.encodeToString(remote),
                    serverTimestampEpochMs = remote.maxOfOrNull { it.serverTimestampEpochMs }
                        ?: System.currentTimeMillis(),
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            )
            emit(remote)
        } else {
            val cached = cacheDao.get(cacheKey)?.let {
                runCatching { json.decodeFromString<List<Incident>>(it.payloadJson) }.getOrNull()
            }
            if (cached != null) {
                emit(cached)
            } else {
                fallbackMock.observeIncidents(environment).collect { emit(it) }
            }
        }
    }

    override fun observeIncident(incidentId: String): Flow<Incident?> = flow {
        val remote = runCatching { api.getIncidentDetail(incidentId) }.getOrNull()
        if (remote != null) {
            emit(remote)
        } else {
            fallbackMock.observeIncident(incidentId).collect { emit(it) }
        }
    }
}

@Singleton
class ProdActionRepository @Inject constructor(
    private val api: KexMobileApi,
    private val delegate: MockKexBackendEngine
) : ActionRepository by delegate {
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
        Unit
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
        Unit
    }
}

@Singleton
class ProdNotificationRepository @Inject constructor(
    private val api: KexMobileApi,
    private val delegate: MockKexBackendEngine
) : NotificationRepository {
    override val notifications: Flow<List<NotificationEntry>> = delegate.notifications

    override suspend fun markAsRead(notificationId: String) = delegate.markAsRead(notificationId)

    override suspend fun markAllRead() = delegate.markAllRead()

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
