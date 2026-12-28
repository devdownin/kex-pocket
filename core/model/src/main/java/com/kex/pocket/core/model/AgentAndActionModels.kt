package com.kex.pocket.core.model

import kotlinx.serialization.Serializable

@Serializable
data class ComparisonRow(
    val period: String,
    val latencyP95: String,
    val errorRate: String
)

@Serializable
data class EpistemicBlockData(
    val type: EpistemicType,
    val source: String?,
    val content: String
)

@Serializable
data class AgentRecommendationCta(
    val actionId: String,
    val title: String,
    val buttonLabel: String
)

@Serializable
data class AgentMessage(
    val id: String,
    val isFromUser: Boolean,
    val senderLabel: String,
    val timestampLabel: String,
    val text: String? = null,
    val bulletFindings: List<String> = emptyList(),
    val comparisonTable: List<ComparisonRow> = emptyList(),
    val epistemicBlocks: List<EpistemicBlockData> = emptyList(),
    val evidences: List<EvidenceItem> = emptyList(),
    val recommendationCta: AgentRecommendationCta? = null,
    val liveStatusLabel: String? = null
)

@Serializable
data class AgentContextBanner(
    val entityId: String,
    val title: String,
    val agentState: AgentState,
    val activeSkill: String,
    val mcpTools: List<String>
)

@Serializable
data class QuickPrompt(
    val id: String,
    val label: String,
    val promptText: String
)

@Serializable
enum class InvestigationStatus(val label: String) {
    QUEUED("En attente"),
    RUNNING("En cours"),
    WAITING_APPROVAL("En attente de validation"),
    COMPLETED("Terminée"),
    FAILED("Échec"),
    INTERRUPTED("Interrompue")
}

@Serializable
enum class InvestigationStepState(val label: String) {
    DONE("Terminé"),
    RUNNING("En cours"),
    PENDING("En attente"),
    FAILED("Échec"),
    REFUSED("Refusé"),
    UNKNOWN("Indéterminé")
}

/** Ce que le temps passé dans un état dit de l'enquête : c'est lui qui donne la couleur du parcours. */
@Serializable
enum class InvestigationPhaseKind {
    WORK,
    WAITING_HUMAN,
    FAILED,
    CLOSED
}

/** Un passage dans un état du serveur ; [endedAtEpochMs] est nul tant que l'enquête y est encore. */
@Serializable
data class InvestigationPhase(
    val state: String,
    val label: String,
    val kind: InvestigationPhaseKind,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long? = null
)

@Serializable
enum class HypothesisStatus(val label: String) {
    CONFIRMED("Confirmée"),
    SUPPORTED("Soutenue"),
    PROPOSED("Proposée"),
    INCONCLUSIVE("Non conclue"),
    REFUTED("Réfutée"),
    UNKNOWN("Statut illisible")
}

@Serializable
data class InvestigationHypothesis(
    val id: String,
    val statement: String,
    val status: HypothesisStatus,
    val confidencePercent: Int? = null
)

@Serializable
data class InvestigationStep(
    val id: String,
    val index: Int,
    val title: String,
    val state: InvestigationStepState,
    val durationLabel: String?,
    val progressPercent: Int?,
    val mcpTool: String,
    val summary: String,
    val rawOutput: String,
    val executedAtEpochMs: Long? = null,
    /** Un appel réussi peut ne rien avoir mesuré ; `null` quand le serveur ne le dit pas. */
    val measured: Boolean? = null
)

@Serializable
data class Investigation(
    val id: String,
    val numericCode: String,
    val environment: KexEnvironment,
    val title: String,
    val objective: String,
    val application: String,
    val skillName: String,
    val status: InvestigationStatus,
    val startedAtLabel: String,
    val durationLabel: String,
    val progressPercent: Int?,
    val mcpTools: List<String>,
    val steps: List<InvestigationStep>,
    val conclusion: String?,
    val linkedIncidentId: String?,
    val linkedActionId: String?,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long,
    val phases: List<InvestigationPhase> = emptyList(),
    val hypotheses: List<InvestigationHypothesis> = emptyList(),
    val toolCallCount: Int? = null,
    val docFreshness: DocFreshnessBadge? = null
)

/** Taxonomie fermée des motifs de refus opérateur (`argos-rejection-feedback/v1`). */
@Serializable
enum class RejectionCategory(val label: String) {
    FALSE_POSITIVE("Faux positif"),
    THRESHOLD_MISCALIBRATED("Seuil mal calibré"),
    PLANNED_MAINTENANCE("Maintenance planifiée"),
    WRONG_ROOT_CAUSE("Mauvaise cause racine"),
    OTHER("Autre motif")
}

@Serializable
enum class ActionRisk(val label: String) {
    LOW("Faible"),
    MODERATE("Modéré"),
    HIGH("Élevé")
}

@Serializable
data class ActionLifecycleSteps(
    val proposedAt: String,
    val approvedAt: String? = null,
    val executedAt: String? = null,
    val verifiedAt: String? = null,
    val failedAt: String? = null,
    val failureReason: String? = null,
    val rejectedAt: String? = null,
    val actorName: String? = null,
    val idempotencyKey: String? = null
) {
    val isPendingDecision: Boolean
        get() = approvedAt == null && rejectedAt == null && failedAt == null

    val isFailed: Boolean
        get() = failedAt != null

    val isVerified: Boolean
        get() = verifiedAt != null && failedAt == null
}

@Serializable
data class ActionProposal(
    val id: String,
    val code: String,
    val environment: KexEnvironment,
    val title: String,
    val targetComponent: String,
    val reason: String,
    val evidenceContext: String,
    val linkedIncidentId: String?,
    val diagnosticConfidence: Int?,
    val expectedOutcome: String,
    val risk: ActionRisk,
    val riskSubtitle: String,
    val requiredRole: String,
    val lifecycle: ActionLifecycleSteps,
    val postVerificationSummary: String? = null,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long,
    /** Niveau N0 à N3 déclaré par le serveur ; `null` quand la capacité n'en déclare pas. */
    val riskLevel: Int? = null,
    val proposedAtEpochMs: Long? = null,
    /** `null` : le serveur n'a pas fixé d'échéance. */
    val expiresAtEpochMs: Long? = null
)

@Serializable
data class AuditEntry(
    val id: String,
    val timestampLabel: String,
    val actor: String,
    val environment: KexEnvironment,
    val actionCode: String,
    val command: String,
    val outcome: String,
    val isSuccess: Boolean,
    val idempotencyKey: String
)

@Serializable
data class NotificationEntry(
    val id: String,
    val title: String,
    val body: String,
    val severity: IncidentSeverity,
    val environment: KexEnvironment,
    val timestampLabel: String,
    val isRead: Boolean,
    val deepLink: String
)

@Serializable
data class SseEvent(
    val id: String,
    val type: String,
    val payload: String,
    val timestampEpochMs: Long
)
