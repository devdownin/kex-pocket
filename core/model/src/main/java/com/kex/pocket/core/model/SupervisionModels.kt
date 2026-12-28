package com.kex.pocket.core.model

import kotlinx.serialization.Serializable

/** État d'un processus métier tel que le serveur le relève ; tout état illisible vaut [UNKNOWN], jamais [OK]. */
@Serializable
enum class ProcessState(val label: String) {
    ERROR("en erreur"),
    WARNING("en alerte"),
    UNKNOWN("sans mesure"),
    OK("OK")
}

@Serializable
data class ProcessCounts(
    val error: Int = 0,
    val warning: Int = 0,
    val unknown: Int = 0,
    val ok: Int = 0
) {
    val total: Int
        get() = error + warning + unknown + ok

    fun of(state: ProcessState): Int = when (state) {
        ProcessState.ERROR -> error
        ProcessState.WARNING -> warning
        ProcessState.UNKNOWN -> unknown
        ProcessState.OK -> ok
    }
}

/**
 * Un processus surveillé.
 *
 * @param delayMillis retard observé ; `null` quand la donnée manque, ce qui n'est pas « aucun retard »
 * @param alertId l'alerte ouverte la plus grave de ce processus, s'il y en a une
 * @param history les derniers cycles, du plus ancien au plus récent ; vide quand le serveur n'en a pas
 */
@Serializable
data class ProcessTile(
    val id: String,
    val name: String,
    val state: ProcessState,
    val delayMillis: Long? = null,
    val alertId: String? = null,
    val history: List<HistoryPoint> = emptyList()
)

/**
 * Un cycle de supervision vu d'un processus.
 *
 * @param state `null` quand le cycle n'a pas relevé ce processus : ni sain, ni même « sans mesure »
 */
@Serializable
data class HistoryPoint(
    val atEpochMs: Long,
    val state: ProcessState?,
    val delayMillis: Long? = null
)

/** Une alerte ouverte, placée entre sa première et sa dernière observation. */
@Serializable
data class AlertWindow(
    val incidentId: String,
    val severity: IncidentSeverity,
    val title: String,
    val processName: String,
    val occurrences: Int,
    val firstSeenEpochMs: Long? = null,
    val lastSeenEpochMs: Long? = null,
    val needsDecision: Boolean = false
)

@Serializable
data class AgentSummary(
    val id: String,
    val name: String,
    val domain: String,
    val state: AgentState,
    val activeSkill: String?,
    val mcpToolsCount: Int,
    val lastHeartbeatEpochMs: Long,
    val stateReason: String? = null
)

/** Dépassement de seuil prédit actif par Argos Explorer (visibilité ACTIVE uniquement). */
@Serializable
data class PredictedBreach(
    val seriesId: String,
    val metricId: String? = null,
    val environment: String? = null,
    val direction: String = "ABOVE",
    val threshold: Double,
    val windowEndEpochMs: Long = 0L
)

/** Fraîcheur documentaire Argos RAG pour un composant ; illisible vaut toujours [UNKNOWN]. */
@Serializable
enum class DocFreshnessStatus(val label: String) {
    FRESH("Doc à jour"),
    STALE("Doc périmée"),
    MISSING("Doc manquante"),
    UNKNOWN("Fraîcheur inconnue")
}

@Serializable
data class DocFreshnessBadge(
    val componentId: String?,
    val status: DocFreshnessStatus,
    val reason: String? = null
)

@Serializable
data class OverviewSnapshot(
    val environment: KexEnvironment,
    val healthStatus: HealthStatus,
    val pendingApprovalsCount: Int,
    val agents: List<AgentSummary>,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long,
    val processCounts: ProcessCounts = ProcessCounts(),
    val processes: List<ProcessTile> = emptyList(),
    val alerts: List<AlertWindow> = emptyList(),
    val nextDecisionTitle: String? = null,
    val predictedBreaches: List<PredictedBreach> = emptyList(),
    val staleDocsCount: Int = 0
)
