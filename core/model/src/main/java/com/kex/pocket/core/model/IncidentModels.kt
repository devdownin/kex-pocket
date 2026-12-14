package com.kex.pocket.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class IncidentSeverity(val code: String, val label: String) {
    P1("P1", "CRITIQUE"),
    P2("P2", "AVERTISSEMENT"),
    P3("P3", "MINEUR"),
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
enum class TopologyNodeState {
    HEALTHY,
    WARNING,
    CRITICAL
}

@Serializable
data class TopologyNode(
    val id: String,
    val label: String,
    val sublabel: String,
    val state: TopologyNodeState,
    val badgeText: String? = null,
    val normalizedX: Float,
    val normalizedY: Float
)

@Serializable
data class TopologyEdge(
    val fromNodeId: String,
    val toNodeId: String,
    val state: TopologyNodeState
)

@Serializable
data class TopologyGraph(
    val nodes: List<TopologyNode>,
    val edges: List<TopologyEdge>
)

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
    val diagnosticConfidence: Int,
    val impactSeries: MetricSeries,
    val topology: TopologyGraph,
    val evidences: List<EvidenceItem>,
    val timeline: List<TimelineEntry>,
    val linkedInvestigationId: String?,
    val linkedActionId: String?,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long
)
