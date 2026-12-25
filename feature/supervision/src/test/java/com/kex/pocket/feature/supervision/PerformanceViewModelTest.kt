package com.kex.pocket.feature.supervision

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.data.KexSessionRepository
import com.kex.pocket.data.SupervisionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PerformanceViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val session = FakeSession()
    private val supervision = FakeSupervision()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `changer d'environnement efface l'ancien relevé pendant la lecture`() = runTest(dispatcher) {
        val viewModel = PerformanceViewModel(session, supervision)
        backgroundScope.launch { viewModel.state.collect {} }
        advanceUntilIdle()
        assertEquals("PROD_EU_WEST", viewModel.state.value?.unavailable)

        session.preferences.value = UserPreferences(environment = KexEnvironment.RECETTE)
        runCurrent()
        assertNull(viewModel.state.value)
        advanceUntilIdle()
        assertEquals("RECETTE", viewModel.state.value?.unavailable)
    }

    @Test
    fun `relire refait un appel et un seul`() = runTest(dispatcher) {
        val viewModel = PerformanceViewModel(session, supervision)
        backgroundScope.launch { viewModel.state.collect {} }
        advanceUntilIdle()
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, supervision.reads)
    }

    private class FakeSupervision : SupervisionRepository {
        var reads = 0
        override fun observeOverview(environment: KexEnvironment): Flow<OverviewSnapshot> = emptyFlow()
        override suspend fun agentPerformance(environment: KexEnvironment): PerformanceReading {
            reads++
            delay(100)
            return PerformanceReading(readAtEpochMs = 0L, unavailable = environment.name)
        }

        override suspend fun toggleAgentPause(agentId: String) = Unit
        override suspend fun forceRefresh() = Unit
    }

    private class FakeSession : KexSessionRepository {
        override val preferences = MutableStateFlow(UserPreferences(environment = KexEnvironment.PROD_EU_WEST))
        override val connectionState = MutableStateFlow(ConnectionState.LIVE)
        override val lastSyncedEpochMs = MutableStateFlow(0L)
        override suspend fun selectEnvironment(environment: KexEnvironment) = Unit
        override suspend fun setDarkTheme(darkTheme: Boolean) = Unit
        override suspend fun setSimulatedOffline(offline: Boolean) = Unit
        override suspend fun setUserRole(role: UserRole) = Unit
    }
}
