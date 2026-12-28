package com.kex.pocket.feature.actions

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.core.security.IdempotencyKeyGenerator
import com.kex.pocket.data.ActionRepository
import com.kex.pocket.data.KexSessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActionsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `requestApprove creates confirmation with idempotency key and biometric flag in PROD`() = runTest {
        val session = FakeSessionRepo()
        val repo = FakeActionRepo()
        val vm = ActionsViewModel(session, repo, IdempotencyKeyGenerator())

        val job = backgroundScope.launch { vm.state.collect() }
        advanceUntilIdle()

        val pendingAction = vm.state.value.pendingActions.first()
        vm.requestApprove(pendingAction)
        advanceUntilIdle()

        val confirm = vm.state.value.pendingConfirmation
        assertNotNull(confirm)
        assertTrue(confirm!!.requiresBiometric)
        assertTrue(confirm.idempotencyKey.isNotBlank())

        vm.confirmApproved(biometricVerified = true)
        advanceUntilIdle()
        assertTrue(repo.approvedIds.contains(pendingAction.id))
        job.cancel()
    }

    @Test
    fun `evaluateCanApprove returns false when user is viewer`() = runTest {
        val session = FakeSessionRepo()
        session.preferences.value = UserPreferences(userRole = UserRole.VIEWER)
        val repo = FakeActionRepo()
        val vm = ActionsViewModel(session, repo, IdempotencyKeyGenerator())

        val job = backgroundScope.launch { vm.state.collect() }
        advanceUntilIdle()

        val (allowed, reason) = vm.evaluateCanApprove(vm.state.value.pendingActions.first())
        assertFalse(allowed)
        assertNotNull(reason)
        job.cancel()
    }

    @Test
    fun `confirmApproved blocks submission when biometric required but not verified`() = runTest {
        val session = FakeSessionRepo()
        val repo = FakeActionRepo()
        val vm = ActionsViewModel(session, repo, IdempotencyKeyGenerator())

        val job = backgroundScope.launch { vm.state.collect() }
        advanceUntilIdle()

        vm.requestApprove(vm.state.value.pendingActions.first())
        advanceUntilIdle()
        vm.confirmApproved(biometricVerified = false)
        advanceUntilIdle()

        assertTrue(repo.approvedIds.isEmpty())
        assertNotNull(vm.state.value.feedbackBanner)
        job.cancel()
    }

    @Test
    fun `confirmReject forwards structured RejectionCategory and reason`() = runTest {
        val session = FakeSessionRepo()
        val repo = FakeActionRepo()
        val vm = ActionsViewModel(session, repo, IdempotencyKeyGenerator())

        val job = backgroundScope.launch { vm.state.collect() }
        advanceUntilIdle()

        val pendingAction = vm.state.value.pendingActions.first()
        vm.requestReject(pendingAction)
        advanceUntilIdle()
        assertNotNull(vm.state.value.pendingRejection)

        vm.confirmReject(
            category = com.kex.pocket.core.model.RejectionCategory.THRESHOLD_MISCALIBRATED,
            note = "Seuil trop bas en batch"
        )
        advanceUntilIdle()

        assertTrue(repo.rejectedCategories.contains(com.kex.pocket.core.model.RejectionCategory.THRESHOLD_MISCALIBRATED))
        assertTrue(repo.rejectedReasons.contains("Seuil trop bas en batch"))
        job.cancel()
    }

    private class FakeSessionRepo : KexSessionRepository {
        override val preferences = MutableStateFlow(UserPreferences())
        override val connectionState = MutableStateFlow(ConnectionState.LIVE)
        override val lastSyncedEpochMs = MutableStateFlow(System.currentTimeMillis())
        override suspend fun selectEnvironment(environment: KexEnvironment) {}
        override suspend fun setDarkTheme(darkTheme: Boolean) {}
        override suspend fun setSimulatedOffline(offline: Boolean) {}
        override suspend fun setUserRole(role: UserRole) {}
    }

    private class FakeActionRepo : ActionRepository {
        val approvedIds = mutableListOf<String>()
        val rejectedCategories = mutableListOf<com.kex.pocket.core.model.RejectionCategory?>()
        val rejectedReasons = mutableListOf<String?>()
        private val act = ActionProposal(
            id = "ACT-901",
            code = "#ACT-901",
            environment = KexEnvironment.PROD_EU_WEST,
            title = "Bascule Broker #3",
            targetComponent = "payments-v2",
            reason = "Lag",
            evidenceContext = "MCP",
            linkedIncidentId = "INC-204",
            diagnosticConfidence = 94,
            expectedOutcome = "OK",
            risk = ActionRisk.MODERATE,
            riskSubtitle = "15s",
            requiredRole = "SRE Admin",
            lifecycle = ActionLifecycleSteps(proposedAt = "08:40"),
            serverTimestampEpochMs = 0L,
            fetchedAtEpochMs = 0L
        )
        override fun observeActions(environment: KexEnvironment): Flow<List<ActionProposal>> = MutableStateFlow(listOf(act))
        override fun observeAuditLog(): Flow<List<AuditEntry>> = MutableStateFlow(emptyList())
        override suspend fun approveAction(actionId: String, idempotencyKey: String, biometricVerified: Boolean): Result<Unit> {
            approvedIds.add(actionId)
            return Result.success(Unit)
        }
        override suspend fun rejectAction(
            actionId: String,
            idempotencyKey: String,
            reason: String?,
            category: com.kex.pocket.core.model.RejectionCategory?
        ): Result<Unit> {
            rejectedCategories.add(category)
            rejectedReasons.add(reason)
            return Result.success(Unit)
        }
    }
}
