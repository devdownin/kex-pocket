package com.kex.pocket.feature.supervision

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.core.model.UiState
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.data.KexSessionRepository
import com.kex.pocket.data.SupervisionRepository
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SupervisionViewModelTest {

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
    fun `emits stale state when connection goes offline`() = runTest {
        val fakeSession = FakeSessionRepo()
        val fakeSupervision = FakeSupervisionRepo()
        val vm = SupervisionViewModel(fakeSession, fakeSupervision)

        val job = backgroundScope.launch { vm.state.collect() }
        advanceUntilIdle()
        assertTrue(vm.state.value.uiState is UiState.Content)

        fakeSession.connectionState.value = ConnectionState.OFFLINE
        advanceUntilIdle()
        assertTrue(vm.state.value.uiState is UiState.Stale)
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

    private class FakeSupervisionRepo : SupervisionRepository {
        private val now = System.currentTimeMillis()
        private val snap = OverviewSnapshot(
            environment = KexEnvironment.PROD_EU_WEST,
            healthStatus = HealthStatus.DEGRADED,
            pendingApprovalsCount = 1,
            agents = listOf(AgentSummary("a1", "Kex-Core", "Kafka", AgentState.ACTIVE, null, 3, now)),
            serverTimestampEpochMs = now,
            fetchedAtEpochMs = now
        )

        override fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot> = MutableStateFlow(snap)
        override suspend fun agentPerformance(environment: KexEnvironment) = PerformanceReading(now, unavailable = "—")
        override suspend fun toggleAgentPause(agentId: String) {}
        override suspend fun forceRefresh() {}
    }
}
