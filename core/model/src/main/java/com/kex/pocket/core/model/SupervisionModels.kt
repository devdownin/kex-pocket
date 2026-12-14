package com.kex.pocket.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AgentFocus(
    val agentId: String,
    val agentName: String,
    val state: AgentState,
    val title: String,
    val objective: String,
    val latestConclusion: String,
    val nextStep: String,
    val progressPercent: Int,
    val investigationId: String? = null
)

@Serializable
data class AgentSummary(
    val id: String,
    val name: String,
    val domain: String,
    val state: AgentState,
    val activeSkill: String?,
    val mcpToolsCount: Int,
    val lastHeartbeatEpochMs: Long
)

@Serializable
data class PriorityAlert(
    val incidentId: String,
    val severity: IncidentSeverity,
    val title: String,
    val subtitle: String
)

@Serializable
data class MetricSeries(
    val id: String,
    val label: String,
    val unit: String,
    val currentValueLabel: String,
    val points: List<Float>,
    val chartKind: MetricChartKind,
    val accentKind: MetricAccentKind
)

@Serializable
enum class MetricChartKind {
    BARS,
    LINE
}

@Serializable
enum class MetricAccentKind {
    CYAN,
    EMERALD,
    CRIMSON
}

@Serializable
data class ActivityEvent(
    val id: String,
    val timeLabel: String,
    val epistemicType: EpistemicType,
    val message: String,
    val deepLink: String? = null
)

@Serializable
data class OverviewSnapshot(
    val environment: KexEnvironment,
    val healthScore: Int,
    val healthStatus: HealthStatus,
    val healthyApps: Int,
    val totalApps: Int,
    val activeAgents: Int,
    val totalAgents: Int,
    val openIncidents: Int,
    val pendingApprovalsCount: Int,
    val currentAgentFocus: AgentFocus,
    val priorityAlert: PriorityAlert?,
    val kafkaLagSeries: MetricSeries,
    val cpuSeries: MetricSeries,
    val dlqSeries: MetricSeries,
    val recentActivity: List<ActivityEvent>,
    val agents: List<AgentSummary>,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long
)
