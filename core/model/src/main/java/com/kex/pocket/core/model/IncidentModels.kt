package com.kex.pocket.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class IncidentSeverity(val code: String, val label: String) {
    P1("P1", "CRITIQUE"),
    P2("P2", "AVERTISSEMENT"),
    // Le serveur classe ici ce qu'il n'a pas pu mesurer : ni critique affirmé, ni bénin.
    P3("P3", "À QUALIFIER"),
    P4("P4", "INFO")
}

@Serializable
enum class IncidentStatus(val label: String) {
    OPEN("À traiter"),
    INVESTIGATING("En cours d'analyse"),
    MITIGATED("Atténué"),
    RESOLVED("Résolu")
}

@Serializable
enum class EvidenceStatus {
    OK,
    WARNING,
    ERROR
}

@Serializable
data class EvidenceItem(
    val id: String,
    val toolName: String,
    val label: String,
    val status: EvidenceStatus,
    val timestampLabel: String,
    val summary: String,
    val rawJson: String
)

@Serializable
data class TimelineEntry(
    val id: String,
    val epistemicType: EpistemicType,
    val timestampLabel: String,
    val title: String,
    val description: String,
    val confidencePercent: Int? = null
)

@Serializable
data class Incident(
    val id: String,
    val numericCode: String,
    val environment: KexEnvironment,
    val title: String,
    val application: String,
    val component: String,
    val severity: IncidentSeverity,
    val status: IncidentStatus,
    val detectedAgoLabel: String,
    val durationLabel: String,
    val businessImpact: String,
    val assignedAgent: String,
    val diagnosticSummary: String,
    /** `null` quand aucun diagnostic n'est chiffré : ce n'est pas une confiance de 0 %. */
    val diagnosticConfidence: Int?,
    val evidences: List<EvidenceItem>,
    val timeline: List<TimelineEntry>,
    val linkedInvestigationId: String?,
    val linkedActionId: String?,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long,
    val firstSeenEpochMs: Long? = null,
    val lastSeenEpochMs: Long? = null,
    val occurrences: Int = 0
)
