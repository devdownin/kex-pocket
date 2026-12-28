package com.kex.pocket.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * L'API REST d'Argos Supervisor (`Kex-anHarness`), telle qu'elle existe (`/api/agent/...`). Les DTO
 * reprennent les records Java du serveur, champ pour champ, en ne gardant que ce que l'app lit : la
 * supervision est en camelCase, les investigations en snake_case là où le serveur pose un
 * `@JsonProperty`.
 *
 * Elle remplace un contrat `/mobile/v1` que le serveur n'a jamais exposé.
 */
interface KexAgentApi {
    /** Identité résolue par le serveur (acteur, locataire, rôles réels, fonctions montées). */
    @GET("api/agent/whoami")
    suspend fun getWhoAmI(): WhoAmIDto

    @GET("api/agent/supervision/overview")
    suspend fun getOverview(): SupervisionOverviewDto

    /** Les derniers cycles, gardés dans la mémoire du serveur ; 404 sur un serveur plus ancien. */
    @GET("api/agent/supervision/history")
    suspend fun getHistory(@Query("limit") limit: Int): SupervisionHistoryDto

    @GET("api/agent/supervision/performance")
    suspend fun getPerformance(): AgentPerformanceDto

    /** Léger : sert de battement de cœur à la place du flux SSE qui n'existe pas côté serveur. */
    @GET("api/agent/supervision/status")
    suspend fun getStatus(): AgentStatusDto

    /** Niveau N0–N3 déclaré par capacité ; une valeur nulle veut dire « non déclaré ». */
    @GET("api/agent/supervision/risks")
    suspend fun getRisks(): Map<String, String?>

    @POST("api/agent/supervision/pause")
    suspend fun pauseSupervision(): AgentStatusDto

    @POST("api/agent/supervision/resume")
    suspend fun resumeSupervision(): AgentStatusDto

    /** Dédupliquées et priorisées côté serveur : c'est ce que l'app présente comme incidents. */
    @GET("api/agent/supervision/alerts")
    suspend fun getAlerts(): List<AlertDto>

    /** Toutes les décisions (en attente et résolues) : le cycle de vie d'une action s'y lit. */
    @GET("api/agent/supervision/decisions")
    suspend fun getDecisions(): List<DecisionDto>

    /** Appel MCP exact qui sera exécuté à l'approbation d'une décision gouvernée. */
    @GET("api/agent/supervision/decisions/{id}/call")
    suspend fun getDecisionCall(@Path("id") decisionId: String): PlannedCallDto

    @POST("api/agent/supervision/decisions/{id}/approve")
    suspend fun approveDecision(
        @Path("id") decisionId: String,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): DecisionDto

    @POST("api/agent/supervision/decisions/{id}/reject")
    suspend fun rejectDecision(
        @Path("id") decisionId: String,
        @Body payload: RejectionRequestDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): DecisionDto

    /** Propositions de supervision ARGOS issues des manifestes de conception. */
    @GET("api/agent/supervision/proposals")
    suspend fun getProposals(): List<SupervisionProposalDto>

    @POST("api/agent/supervision/proposals/{id}/approve")
    suspend fun approveProposal(
        @Path("id") proposalId: String,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): SupervisionProposalDto

    @POST("api/agent/supervision/proposals/{id}/reject")
    suspend fun rejectProposal(
        @Path("id") proposalId: String,
        @Body payload: RejectionRequestDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): SupervisionProposalDto

    @GET("api/agent/supervision/audit")
    suspend fun getAudit(): List<AuditEntryDto>

    /** Moteur d'enquête (`kex.agent.investigation.enabled`) : 404 quand il est désactivé. */
    @GET("api/agent/investigations")
    suspend fun getInvestigations(): List<InvestigationSummaryDto>

    @GET("api/agent/investigations/{id}")
    suspend fun getInvestigation(@Path("id") investigationId: String): InvestigationDto

    @POST("api/agent/investigations")
    suspend fun openInvestigation(@Body payload: OpenInvestigationRequestDto): InvestigationIngestionDto

    /** 202 : la boucle part en arrière-plan ; seule une enquête reçue ou triée peut être lancée. */
    @POST("api/agent/investigations/{id}/run")
    suspend fun runInvestigation(@Path("id") investigationId: String): InvestigationDto

    /** Verdict humain sur une enquête en phase CONFIRMING. */
    @POST("api/agent/investigations/{id}/confirm")
    suspend fun confirmInvestigation(
        @Path("id") investigationId: String,
        @Body payload: InvestigationConfirmRequestDto
    ): InvestigationDto

    /** Chaque lecture Kafka est un appel d'outil MCP côté serveur : à la demande, jamais en boucle. */
    @GET("api/agent/kafka/topics")
    suspend fun getTopics(): KafkaTopicsDto

    @GET("api/agent/kafka/topics/{topic}/lag")
    suspend fun getTopicLag(@Path("topic") topic: String): KafkaTopicLagDto

    @GET("api/agent/kafka/topics/{topic}/groups/{group}/trend")
    suspend fun getLagTrend(@Path("topic") topic: String, @Path("group") groupId: String): KafkaLagTrendDto

    /** Dépassements de seuils prédits par Argos Explorer (lecture bornée, sans SQL ni inférence). */
    @GET("api/agent/forecasts/breaches")
    suspend fun getForecastBreaches(): ForecastBreachesDto

    /** Fraîcheur documentaire Argos RAG par composant (404 quand le suivi est désactivé). */
    @GET("api/agent/supervision/sync/doc-freshness")
    suspend fun getDocFreshness(): List<DocFreshnessReadingDto>

    /** Fraîcheur documentaire Argos RAG pour le composant explicite d'une investigation. */
    @GET("api/agent/investigations/{id}/doc-freshness")
    suspend fun getInvestigationDocFreshness(@Path("id") investigationId: String): DocFreshnessHintDto

    /** Synthèse canonique (`argos-rejection-feedback/v1`) des motifs de refus opérateur. */
    @GET("api/agent/supervision/feedback/summary")
    suspend fun getFeedbackSummary(): FeedbackSummaryDto
}

@Serializable
data class SupervisionOverviewDto(
    val agent: AgentStatusDto,
    val processesMonitored: Int = 0,
    val processesOk: Int = 0,
    val processesWarning: Int = 0,
    val processesError: Int = 0,
    val processesUnknown: Int = 0,
    val anomaliesDetected: Int = 0,
    val pendingApprovals: Int = 0,
    val processes: List<ProcessSnapshotDto> = emptyList(),
    val alerts: List<AlertDto> = emptyList(),
    val pending: List<DecisionDto> = emptyList(),
    val incidents: List<CorrelatedIncidentDto> = emptyList()
)

@Serializable
data class AgentStatusDto(
    val state: String = "UNKNOWN",
    val mode: String? = null,
    val paused: Boolean = false,
    val analysing: Boolean = false,
    val lastCycleAt: String? = null,
    val lastCycleId: String? = null,
    val staleSince: String? = null,
    val stateReason: String? = null
)

@Serializable
data class ProcessSnapshotDto(
    val processId: String,
    val name: String? = null,
    val state: String = "UNKNOWN",
    val lastRun: String? = null,
    val durationMillis: Long? = null,
    val delayMillis: Long? = null,
    val note: String? = null
)

@Serializable
data class ObservationDto(
    val label: String? = null,
    val value: String? = null,
    val tool: String? = null
)

@Serializable
data class AlertDto(
    val id: String,
    val processId: String? = null,
    val processName: String? = null,
    val title: String? = null,
    val severity: String = "UNKNOWN",
    val occurrences: Int = 0,
    val firstSeenAt: String? = null,
    val lastSeenAt: String? = null,
    val observations: List<ObservationDto> = emptyList(),
    val analysis: String? = null,
    val probableCause: String? = null,
    val confidence: Double? = null,
    val recommendation: String? = null,
    val capability: String? = null,
    val pendingDecisionId: String? = null,
    val decisionIds: List<String> = emptyList()
)

@Serializable
data class DecisionDto(
    val id: String,
    val cycleId: String? = null,
    val anomalyId: String? = null,
    val processId: String? = null,
    val processName: String? = null,
    val capability: String? = null,
    val objective: String? = null,
    val context: String? = null,
    val action: String? = null,
    val observations: List<ObservationDto> = emptyList(),
    val estimatedImpact: String? = null,
    val confidence: Double? = null,
    val status: String = "PENDING_APPROVAL",
    val result: String? = null,
    val correlationId: String? = null,
    val resolvedBy: String? = null,
    val decidedAt: String? = null,
    val resolvedAt: String? = null,
    val expiresAt: String? = null
)

@Serializable
data class CorrelatedIncidentDto(
    val cycleId: String? = null,
    val detectedAt: String? = null,
    val processCount: Int = 0,
    val processNames: List<String> = emptyList(),
    val severity: String = "UNKNOWN",
    val titles: List<String> = emptyList(),
    val alertIds: List<String> = emptyList()
)

@Serializable
data class RejectionRequestDto(
    val reason: String? = null,
    val category: String? = null
)

@Serializable
data class AuditEntryDto(
    val id: String,
    val at: String? = null,
    val actor: String? = null,
    val action: String? = null,
    val processId: String? = null,
    val decisionId: String? = null,
    val reason: String? = null,
    val result: String? = null,
    val correlationId: String? = null
)

@Serializable
data class InvestigationSummaryDto(
    val id: String,
    val state: String = "INGESTED",
    // Le serveur publie ces deux champs tels que l'alerte les portait : texte le plus souvent.
    @SerialName("alert_name") val alertName: JsonElement? = null,
    val source: JsonElement? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("tool_calls") val toolCalls: Int = 0,
    val tokens: Long = 0,
    val hypotheses: Int = 0,
    val diagnosis: String? = null,
    @SerialName("doc_freshness") val docFreshness: DocFreshnessHintDto? = null
)

@Serializable
data class InvestigationDto(
    val id: String,
    val state: String = "INGESTED",
    val alert: JsonObject? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("tool_calls") val toolCalls: Int = 0,
    val tokens: Long = 0,
    val hypotheses: List<HypothesisDto> = emptyList(),
    val observations: List<ToolObservationDto> = emptyList(),
    val events: List<InvestigationEventDto> = emptyList(),
    val diagnosis: String? = null
)

@Serializable
data class HypothesisDto(
    @SerialName("hypothesis_id") val hypothesisId: String? = null,
    val statement: String? = null,
    val status: String? = null,
    @SerialName("confidence_score") val confidenceScore: Double? = null
)

@Serializable
data class ToolObservationDto(
    @SerialName("evidence_id") val evidenceId: String? = null,
    val tool: String? = null,
    val source: String? = null,
    val status: String? = null,
    @SerialName("executed_at") val executedAt: String? = null,
    val measured: Boolean = false,
    @SerialName("stop_reason") val stopReason: String? = null
)

@Serializable
data class InvestigationEventDto(
    val from: String? = null,
    val to: String? = null,
    val at: String? = null,
    val reason: String? = null
)

@Serializable
data class OpenInvestigationRequestDto(
    val source: String,
    @SerialName("alert_name") val alertName: String,
    val scope: Map<String, String> = emptyMap(),
    val alert: Map<String, String> = emptyMap()
)

@Serializable
data class InvestigationIngestionDto(
    val investigation: InvestigationDto,
    val duplicate: Boolean = false,
    val correlated: String? = null
)

/** Le code HTTP d'un échec Retrofit, sans exposer Retrofit aux modules qui appellent l'API. */
fun Throwable.httpStatusOrNull(): Int? = (this as? retrofit2.HttpException)?.code()

/** Compteurs sans valeur par défaut : une réponse incomplète doit échouer, pas se lire comme des zéros. */
@Serializable
data class AgentPerformanceDto(
    val cycles: Int,
    val cyclesFailed: Int,
    val averageCycleMillis: Long? = null,
    val decisionsTaken: Int,
    val autonomousDecisions: Int,
    val humanApprovals: Int,
    val humanRejections: Int,
    val relevanceRate: Double? = null,
    val actionsExecuted: Int,
    val actionsFailed: Int,
    val actionsBlocked: Int,
    val approvalsExpired: Int,
    val actionsSimulated: Int,
    val averageResolutionMillis: Long? = null
)

@Serializable
data class SupervisionHistoryDto(
    val cycles: List<CyclePointDto> = emptyList(),
    val processes: List<ProcessSeriesDto> = emptyList()
)

@Serializable
data class CyclePointDto(
    val id: String,
    val at: String? = null
)

@Serializable
data class ProcessSeriesDto(
    val processId: String,
    val points: List<ProcessHistoryPointDto> = emptyList()
)

@Serializable
data class ProcessHistoryPointDto(
    val cycleId: String,
    val state: String = "UNKNOWN",
    val delayMillis: Long? = null
)

/** `measured = false` : la valeur manque, et ce n'est pas zéro. */
@Serializable
data class MeasuredDto(
    val value: JsonElement? = null,
    val measured: Boolean = false,
    val reason: String? = null
)

@Serializable
data class KafkaCoverageDto(
    val complete: Boolean = false,
    val stopReason: String? = null,
    val notReached: List<String> = emptyList(),
    val detail: String? = null
)

@Serializable
data class KafkaTopicDto(
    val name: String,
    val partitions: Int = 0,
    val records: MeasuredDto? = null,
    val lastActivityMs: MeasuredDto? = null,
    val deadLetter: Boolean = false
)

@Serializable
data class KafkaTopicsDto(
    val topics: List<KafkaTopicDto> = emptyList(),
    val coverage: KafkaCoverageDto? = null,
    val truncated: Boolean = false,
    val unavailable: String? = null
)

@Serializable
data class KafkaGroupLagDto(
    val groupId: String? = null,
    val recordLag: MeasuredDto? = null,
    val lagMillis: MeasuredDto? = null,
    val verdict: String? = null,
    val explanation: String? = null,
    val error: String? = null
)

@Serializable
data class KafkaTopicLagDto(
    val topic: String,
    val groups: List<KafkaGroupLagDto> = emptyList(),
    val groupsExamined: Int = 0,
    val groupsInCluster: Int = 0,
    val coverage: KafkaCoverageDto? = null,
    val truncated: Boolean = false,
    val unavailable: String? = null
)

@Serializable
data class KafkaLagTrendDto(
    val data: LagTrendDataDto? = null,
    val unavailable: String? = null
)

@Serializable
data class LagTrendDataDto(
    val lagChange: MeasuredDto? = null,
    val producerRecordsPerSecond: MeasuredDto? = null,
    val consumerRecordsPerSecond: MeasuredDto? = null,
    val previousAtMs: MeasuredDto? = null
)

@Serializable
data class WhoAmIDto(
    val name: String,
    val tenant: String? = null,
    val roles: List<String> = emptyList(),
    val features: Map<String, Boolean> = emptyMap()
)

@Serializable
data class PlannedCallDto(
    val tool: String? = null,
    val connection: String? = null,
    val arguments: JsonObject? = null,
    val dryRun: Boolean = false
)

@Serializable
data class SupervisionProposalDto(
    val id: String,
    val componentId: String,
    val commit: String? = null,
    val state: String,
    val revision: Long = 0,
    val owner: String? = null,
    val proposedAt: String? = null,
    val decidedBy: String? = null,
    val decidedAt: String? = null,
    val rejectionReason: String? = null
)

@Serializable
data class InvestigationConfirmRequestDto(
    val confirmed: Boolean,
    val reason: String,
    @SerialName("runbook_id") val runbookId: String? = null
)

@Serializable
data class ForecastThresholdDto(
    val seriesId: String? = null,
    val breached: Boolean = false,
    val direction: String? = null,
    val threshold: Double? = null,
    val visibility: String? = null
)

@Serializable
data class ForecastBreachRowDto(
    val environment: String? = null,
    val metricId: String? = null,
    val windowEndAt: Long = 0L,
    val generatedAt: Long = 0L,
    val threshold: ForecastThresholdDto? = null
)

@Serializable
data class ForecastBreachesDto(
    val data: List<ForecastBreachRowDto>? = null,
    val coverage: KafkaCoverageDto? = null,
    val truncated: Boolean = false,
    val unavailable: String? = null
)

@Serializable
data class DocFreshnessReadingDto(
    val componentId: String,
    val expectedCommit: String? = null,
    val indexedCommit: String? = null,
    val docTypes: List<String> = emptyList(),
    val documentCount: Int = 0,
    val status: String = "UNKNOWN",
    val checkedAt: String? = null,
    val reason: String? = null
)

@Serializable
data class DocFreshnessHintDto(
    @SerialName("component_id") val componentId: String? = null,
    val status: String = "UNKNOWN",
    val reason: String? = null,
    @SerialName("checked_at") val checkedAt: String? = null
)

@Serializable
data class RecalibrationCandidateDto(
    val processId: String? = null,
    val capability: String? = null,
    val count: Int = 0,
    val lastReason: String? = null,
    val lastAt: String? = null
)

@Serializable
data class FeedbackSummaryDto(
    val schema: String = "argos-rejection-feedback/v1",
    val totalRejections: Int = 0,
    val byCategory: Map<String, Int> = emptyMap(),
    val byCapability: Map<String, Int> = emptyMap(),
    val recalibrationCandidates: List<RecalibrationCandidateDto> = emptyList()
)
