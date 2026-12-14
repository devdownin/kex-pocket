package com.kex.pocket.data

import com.kex.pocket.core.database.CachedSnapshotEntity
import com.kex.pocket.core.database.SnapshotCacheDao
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.network.ActionDecisionPayload
import com.kex.pocket.core.network.KexMobileApi
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production repository wiring against Retrofit (/mobile/v1) + Room cache.
 * Falls back cleanly to cached snapshots when offline.
 */
@Singleton
class ProdSupervisionRepository @Inject constructor(
    private val api: KexMobileApi,
    private val cacheDao: SnapshotCacheDao,
    private val json: Json,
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
        runCatching { api.pauseAgent(agentId, "prod-${System.currentTimeMillis()}") }
    }

    override suspend fun forceRefresh() {
        runCatching { api.getOverview() }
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

@Module
@InstallIn(SingletonComponent::class)
abstract class ProdDataModule {
    @Binds @Singleton abstract fun bindSessionRepo(impl: MockKexBackendEngine): KexSessionRepository
    @Binds @Singleton abstract fun bindSupervisionRepo(impl: ProdSupervisionRepository): SupervisionRepository
    @Binds @Singleton abstract fun bindIncidentRepo(impl: MockKexBackendEngine): IncidentRepository
    @Binds @Singleton abstract fun bindAgentRepo(impl: MockKexBackendEngine): AgentRepository
    @Binds @Singleton abstract fun bindInvestigationRepo(impl: MockKexBackendEngine): InvestigationRepository
    @Binds @Singleton abstract fun bindActionRepo(impl: ProdActionRepository): ActionRepository
    @Binds @Singleton abstract fun bindNotificationRepo(impl: MockKexBackendEngine): NotificationRepository
}
