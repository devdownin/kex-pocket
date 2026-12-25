package com.kex.pocket.domain

import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.SseEvent
import com.kex.pocket.core.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainRulesTest {

    @Test
    fun `freshness marks live when under 120 seconds and online`() {
        val evaluator = FreshnessEvaluator(staleThresholdSeconds = 120L)
        val now = 1_000_000L
        val result = evaluator.evaluate(
            lastSyncedEpochMs = now - 30_000L,
            nowEpochMs = now,
            connectionState = ConnectionState.LIVE
        )
        assertFalse(result.isStale)
        assertEquals("LIVE", result.displayLabel)
    }

    @Test
    fun `freshness says reconnecting without naming a transport the app no longer uses`() {
        val evaluator = FreshnessEvaluator(staleThresholdSeconds = 120L)
        val now = 1_000_000L
        val result = evaluator.evaluate(
            lastSyncedEpochMs = now - 30_000L,
            nowEpochMs = now,
            connectionState = ConnectionState.RECONNECTING
        )
        assertEquals("RECONNEXION", result.displayLabel)
    }

    @Test
    fun `freshness marks stale when older than 2 minutes`() {
        val evaluator = FreshnessEvaluator(staleThresholdSeconds = 120L)
        val now = 1_000_000L
        val result = evaluator.evaluate(
            lastSyncedEpochMs = now - 180_000L,
            nowEpochMs = now,
            connectionState = ConnectionState.LIVE
        )
        assertTrue(result.isStale)
        assertTrue(result.displayLabel.startsWith("STALE"))
    }

    @Test
    fun `freshness marks stale cache when offline`() {
        val evaluator = FreshnessEvaluator()
        val now = 1_000_000L
        val result = evaluator.evaluate(
            lastSyncedEpochMs = now - 10_000L,
            nowEpochMs = now,
            connectionState = ConnectionState.OFFLINE
        )
        assertTrue(result.isStale)
        assertTrue(result.displayLabel.startsWith("CACHE"))
    }

    @Test
    fun `sse deduplicator rejects duplicate event ids and tracks cursor`() {
        val dedup = SseEventDeduplicator(maxTrackedIds = 3)
        val e1 = SseEvent("evt-1", "tick", "{}", 100L)
        val e2 = SseEvent("evt-2", "tick", "{}", 200L)
        assertTrue(dedup.accept(e1))
        assertFalse(dedup.accept(e1))
        assertTrue(dedup.accept(e2))
        assertEquals("evt-2", dedup.lastEventId)
    }

    @Test
    fun `approval guard blocks offline execution`() {
        val guard = ActionApprovalGuard()
        val res = guard.evaluate(sampleAction(), ConnectionState.OFFLINE, UserRole.SRE_ADMIN)
        assertTrue(res is ApprovalGuardResult.Blocked)
    }

    @Test
    fun `approval guard blocks viewer without RBAC permission`() {
        val guard = ActionApprovalGuard()
        val res = guard.evaluate(sampleAction(), ConnectionState.LIVE, UserRole.VIEWER)
        assertTrue(res is ApprovalGuardResult.Blocked)
    }

    @Test
    fun `approval guard requires biometric in PROD and blocks duplicate idempotency key`() {
        val guard = ActionApprovalGuard()
        val key = "idem-901"
        val res1 = guard.evaluate(sampleAction(), ConnectionState.LIVE, UserRole.SRE_ADMIN, key)
        assertTrue(res1 is ApprovalGuardResult.Allowed && res1.requiresBiometric)
        assertTrue(guard.markSubmitted(key))

        val res2 = guard.evaluate(sampleAction(), ConnectionState.LIVE, UserRole.SRE_ADMIN, key)
        assertTrue(res2 is ApprovalGuardResult.Blocked)
    }

    @Test
    fun `failed lifecycle is never treated as verified`() {
        val failedLifecycle = ActionLifecycleSteps(
            proposedAt = "07:55",
            approvedAt = "07:57",
            failedAt = "07:58",
            failureReason = "IAM denied"
        )
        assertTrue(failedLifecycle.isFailed)
        assertFalse(failedLifecycle.isVerified)
        assertFalse(failedLifecycle.isPendingDecision)
    }

    private fun sampleAction() = ActionProposal(
        id = "ACT-901",
        code = "#ACT-901",
        environment = KexEnvironment.PROD_EU_WEST,
        title = "Bascule Broker #3",
        targetComponent = "payments-v2",
        reason = "Lag",
        evidenceContext = "3 outils MCP",
        linkedIncidentId = "INC-204",
        diagnosticConfidence = 94,
        expectedOutcome = "Lag < 3m",
        risk = ActionRisk.MODERATE,
        riskSubtitle = "15s latency",
        requiredRole = "SRE Admin",
        expiresInSeconds = 300,
        lifecycle = ActionLifecycleSteps(proposedAt = "08:40"),
        serverTimestampEpochMs = 0L,
        fetchedAtEpochMs = 0L
    )
}
