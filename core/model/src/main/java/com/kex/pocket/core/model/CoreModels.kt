package com.kex.pocket.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class KexEnvironment(
    val code: String,
    val displayName: String,
    val isProduction: Boolean
) {
    PROD_EU_WEST(code = "PROD-EU-WEST", displayName = "PROD-EU-WEST", isProduction = true),
    RECETTE(code = "RECETTE", displayName = "RECETTE", isProduction = false),
    DEV(code = "DEV", displayName = "DEV", isProduction = false)
}

@Serializable
enum class ConnectionState {
    LIVE,
    RECONNECTING,
    OFFLINE
}

@Serializable
enum class EpistemicType(val label: String) {
    OBSERVATION("OBSERVATION"),
    HYPOTHESIS("HYPOTHÈSE"),
    DIAGNOSTIC("DIAGNOSTIC"),
    RECOMMENDATION("RECOMMANDATION"),
    EXECUTED("EXÉCUTÉE"),
    VERIFIED("VÉRIFIÉ")
}

@Serializable
enum class AgentState(val label: String) {
    ACTIVE("Actif"),
    INVESTIGATING("En investigation"),
    WAITING_APPROVAL("En attente de validation"),
    PAUSED("Suspendu"),
    ERROR("Erreur")
}

@Serializable
enum class HealthStatus(val label: String) {
    HEALTHY("SYSTÈME SAIN"),
    DEGRADED("ÉTAT DÉGRADÉ"),
    CRITICAL("ÉTAT CRITIQUE"),
    INDETERMINATE("INDÉTERMINÉ")
}

@Serializable
enum class UserRole(val displayName: String, val canApproveActions: Boolean, val canManageAgents: Boolean) {
    SRE_ADMIN("SRE Admin", canApproveActions = true, canManageAgents = true),
    SRE_OPERATOR("SRE Operator", canApproveActions = true, canManageAgents = true),
    VIEWER("Viewer (Lecture seule)", canApproveActions = false, canManageAgents = false)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Content<T>(val data: T) : UiState<T>
    data class Stale<T>(val data: T, val ageMinutes: Long, val reason: String) : UiState<T>
    data class Empty(val title: String, val message: String) : UiState<Nothing>
    data class Error(val message: String, val cause: String? = null) : UiState<Nothing>
    data class Unavailable(val message: String) : UiState<Nothing>
}
