package com.kex.pocket.data

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.NotificationEntry
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.core.model.QuickPrompt
import com.kex.pocket.core.model.RejectionCategory
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.model.UserRole
import kotlinx.coroutines.flow.Flow

interface KexSessionRepository {
    val preferences: Flow<UserPreferences>
    val connectionState: Flow<ConnectionState>
    val lastSyncedEpochMs: Flow<Long>
    suspend fun selectEnvironment(environment: KexEnvironment)
    suspend fun setDarkTheme(darkTheme: Boolean)
    suspend fun setSimulatedOffline(offline: Boolean)
    suspend fun setUserRole(role: UserRole)
    /** Jeton Bearer du backend (clé d'API Kex-anHarness ou jeton OIDC) ; sans objet en mock. */
    suspend fun setApiKey(apiKey: String) {}
    fun startForegroundSync() {}
    fun stopForegroundSync() {}
}

interface SupervisionRepository {
    fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot>
    suspend fun agentPerformance(environment: KexEnvironment): PerformanceReading
    suspend fun toggleAgentPause(agentId: String)
    suspend fun forceRefresh()
}

/**
 * Lectures Kafka à la demande, sans cache : un lag d'hier affiché comme celui d'aujourd'hui serait
 * pire que rien. Un échec revient dans `unavailable`, jamais en liste vide.
 */
interface KafkaRepository {
    suspend fun topics(environment: KexEnvironment): TopicCatalog
    suspend fun topicLag(topic: String): TopicLag
    suspend fun lagTrend(topic: String, groupId: String): LagTrend
}

interface IncidentRepository {
    fun observeIncidents(environment: KexEnvironment): Flow<List<Incident>>
    fun observeIncident(incidentId: String): Flow<Incident?>
}

interface AgentRepository {
    val activeContext: Flow<AgentContextBanner>
    val messages: Flow<List<AgentMessage>>
    val quickPrompts: Flow<List<QuickPrompt>>
    suspend fun focusOnEntity(entityId: String)
    suspend fun sendPrompt(prompt: String)
}

interface InvestigationRepository {
    fun observeInvestigations(environment: KexEnvironment): Flow<List<Investigation>>
    fun observeInvestigation(investigationId: String): Flow<Investigation?>
    suspend fun retryInvestigation(investigationId: String)
    suspend fun requestNewInvestigation(objective: String, incidentId: String? = null)
}

interface ActionRepository {
    fun observeActions(environment: KexEnvironment): Flow<List<ActionProposal>>
    fun observeAuditLog(): Flow<List<AuditEntry>>
    suspend fun approveAction(actionId: String, idempotencyKey: String, biometricVerified: Boolean): Result<Unit>
    suspend fun rejectAction(
        actionId: String,
        idempotencyKey: String,
        reason: String?,
        category: RejectionCategory? = null
    ): Result<Unit>
}

interface NotificationRepository {
    val notifications: Flow<List<NotificationEntry>>
    suspend fun markAsRead(notificationId: String)
    suspend fun markAllRead()
}
