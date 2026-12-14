package com.kex.pocket.core.network

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.OverviewSnapshot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class ActionDecisionPayload(
    val reason: String? = null,
    @SerialName("biometric_verified") val biometricVerified: Boolean = false
)

@Serializable
data class CreateInvestigationPayload(
    val objective: String,
    @SerialName("incident_id") val incidentId: String? = null,
    @SerialName("skill_hint") val skillHint: String? = null
)

@Serializable
data class PushTokenPayload(
    @SerialName("fcm_token") val fcmToken: String,
    val platform: String = "ANDROID"
)

interface KexMobileApi {
    @GET("mobile/v1/overview")
    suspend fun getOverview(): OverviewSnapshot

    @GET("mobile/v1/agents")
    suspend fun getAgents(): List<AgentSummary>

    @POST("mobile/v1/agents/{id}/pause")
    suspend fun pauseAgent(
        @Path("id") agentId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): AgentSummary

    @POST("mobile/v1/agents/{id}/resume")
    suspend fun resumeAgent(
        @Path("id") agentId: String,
        @Header("Idempotency-Key") idempotencyKey: String
    ): AgentSummary

    @GET("mobile/v1/incidents")
    suspend fun getIncidents(
        @Query("severity") severity: String? = null,
        @Query("status") status: String? = null,
        @Query("q") query: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): List<Incident>

    @GET("mobile/v1/incidents/{id}")
    suspend fun getIncidentDetail(@Path("id") incidentId: String): Incident

    @GET("mobile/v1/tasks")
    suspend fun getInvestigations(
        @Query("status") status: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): List<Investigation>

    @GET("mobile/v1/tasks/{id}")
    suspend fun getInvestigationDetail(@Path("id") taskId: String): Investigation

    @POST("mobile/v1/investigations")
    suspend fun requestInvestigation(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body payload: CreateInvestigationPayload
    ): Investigation

    @GET("mobile/v1/actions")
    suspend fun getActions(): List<ActionProposal>

    @GET("mobile/v1/audit")
    suspend fun getAuditLog(@Query("limit") limit: Int? = null): List<AuditEntry>

    @POST("mobile/v1/actions/{id}/approve")
    suspend fun approveAction(
        @Path("id") actionId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body payload: ActionDecisionPayload
    ): ActionLifecycleSteps

    @POST("mobile/v1/actions/{id}/reject")
    suspend fun rejectAction(
        @Path("id") actionId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body payload: ActionDecisionPayload
    ): ActionLifecycleSteps

    @POST("mobile/v1/devices/{id}/push-token")
    suspend fun registerPushToken(
        @Path("id") deviceId: String,
        @Body payload: PushTokenPayload
    )
}
