package com.kex.pocket.core.model

/**
 * Ce que l'agent a fait sur la fenêtre que le serveur garde en mémoire, pas depuis le premier jour.
 *
 * @param relevanceRate part des recommandations approuvées parmi celles qu'un humain a tranchées, de
 *   0 à 1 ; `null` tant que personne n'a tranché, ce qui n'est pas « toujours faux »
 */
data class AgentPerformance(
    val cycles: Int,
    val cyclesFailed: Int,
    val averageCycleMillis: Long? = null,
    val decisionsTaken: Int,
    val autonomousDecisions: Int,
    val humanApprovals: Int,
    val humanRejections: Int,
    val relevanceRate: Double? = null,
    val averageResolutionMillis: Long? = null,
    val actionsExecuted: Int,
    val actionsFailed: Int,
    val actionsBlocked: Int,
    val approvalsExpired: Int,
    val actionsSimulated: Int
) {
    /** Ni l'agent ni un humain ne les a tranchées : en attente, expirées ou closes par le système. */
    val otherDecisions: Int
        get() = (decisionsTaken - autonomousDecisions - humanApprovals - humanRejections).coerceAtLeast(0)
}

/** Le relevé, ou la raison de son absence : jamais des compteurs à zéro à la place. */
data class PerformanceReading(
    val readAtEpochMs: Long,
    val performance: AgentPerformance? = null,
    val unavailable: String? = null
)
