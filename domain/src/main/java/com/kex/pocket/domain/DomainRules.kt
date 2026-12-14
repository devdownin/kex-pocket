package com.kex.pocket.domain

import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.SseEvent
import com.kex.pocket.core.model.UserRole

data class FreshnessResult(
    val isStale: Boolean,
    val ageSeconds: Long,
    val displayLabel: String
)

class FreshnessEvaluator(
    private val staleThresholdSeconds: Long = 120L
) {
    fun evaluate(
        lastSyncedEpochMs: Long,
        nowEpochMs: Long,
        connectionState: ConnectionState
    ): FreshnessResult {
        val ageSeconds = ((nowEpochMs - lastSyncedEpochMs) / 1000L).coerceAtLeast(0L)
        val isOffline = connectionState == ConnectionState.OFFLINE
        val isStale = isOffline || ageSeconds > staleThresholdSeconds
        val label = when {
            isOffline -> {
                val mins = (ageSeconds / 60L).coerceAtLeast(1L)
                "CACHE · ${mins}m"
            }

            isStale -> {
                val mins = (ageSeconds / 60L).coerceAtLeast(2L)
                "STALE · ${mins}m"
            }

            connectionState == ConnectionState.RECONNECTING -> "SSE · Reconnexion"
            else -> "SSE · Live"
        }
        return FreshnessResult(
            isStale = isStale,
            ageSeconds = ageSeconds,
            displayLabel = label
        )
    }
}

class SseEventDeduplicator(
    private val maxTrackedIds: Int = 256
) {
    private val seenIds = LinkedHashSet<String>()
    var lastEventId: String? = null
        private set

    @Synchronized
    fun accept(event: SseEvent): Boolean {
        if (event.id in seenIds) {
            return false
        }
        seenIds.add(event.id)
        if (seenIds.size > maxTrackedIds) {
            val iterator = seenIds.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        lastEventId = event.id
        return true
    }

    @Synchronized
    fun reset() {
        seenIds.clear()
        lastEventId = null
    }
}

sealed interface ApprovalGuardResult {
    data class Allowed(val requiresBiometric: Boolean) : ApprovalGuardResult
    data class Blocked(val reason: String) : ApprovalGuardResult
}

class ActionApprovalGuard {
    private val submittedKeys = mutableSetOf<String>()

    fun evaluate(
        action: ActionProposal,
        connectionState: ConnectionState,
        userRole: UserRole,
        idempotencyKey: String? = null
    ): ApprovalGuardResult {
        if (connectionState == ConnectionState.OFFLINE) {
            return ApprovalGuardResult.Blocked("Mode hors ligne actif : aucune exécution aveugle autorisée.")
        }
        if (!userRole.canApproveActions) {
            return ApprovalGuardResult.Blocked("Permission insuffisante : rôle ${action.requiredRole} requis.")
        }
        if (!action.lifecycle.isPendingDecision) {
            return ApprovalGuardResult.Blocked("Cette action a déjà été traitée.")
        }
        if (!idempotencyKey.isNullOrBlank() && idempotencyKey in submittedKeys) {
            return ApprovalGuardResult.Blocked("Soumission en double détectée (Idempotency-Key déjà utilisée).")
        }
        val requiresBiometric = action.environment.isProduction ||
            action.risk == ActionRisk.MODERATE ||
            action.risk == ActionRisk.HIGH
        return ApprovalGuardResult.Allowed(requiresBiometric = requiresBiometric)
    }

    @Synchronized
    fun markSubmitted(idempotencyKey: String): Boolean = submittedKeys.add(idempotencyKey)
}
