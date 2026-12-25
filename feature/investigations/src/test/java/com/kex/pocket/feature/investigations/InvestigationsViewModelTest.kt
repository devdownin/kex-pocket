package com.kex.pocket.feature.investigations

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.data.InvestigationRepository
import com.kex.pocket.data.KexSessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InvestigationsViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `sans enquête, les compteurs valent zéro et aucun détail n'est demandé`() = runTest {
        val repository = FakeInvestigations(summaries = emptyList())
        val vm = observed(repository)

        assertEquals(0, vm.state.value.allInvestigations.size)
        assertEquals(0, vm.state.value.count(InvestigationStatus.RUNNING))
        assertNull(vm.state.value.featuredInvestigation)
        assertEquals(InvestigationDetail.None, vm.state.value.detail)
        assertEquals(emptyList<String>(), repository.requestedDetails)
    }

    @Test
    fun `le détail complète le résumé de l'enquête mise en avant`() = runTest {
        val repository = FakeInvestigations(listOf(investigation("a"), investigation("b")))
        val vm = observed(repository)
        assertEquals(DETAIL_CONCLUSION, vm.state.value.featuredInvestigation?.conclusion)

        vm.selectInvestigation("b")
        advanceUntilIdle()
        assertEquals("b", vm.state.value.featuredInvestigation?.id)
        assertEquals(DETAIL_CONCLUSION, vm.state.value.featuredInvestigation?.conclusion)
        assertEquals(listOf("a", "b"), repository.requestedDetails)
    }

    @Test
    fun `un détail illisible laisse le résumé et le dit`() = runTest {
        val vm = observed(FakeInvestigations(listOf(investigation("a")), hasDetail = false))
        assertEquals("a", vm.state.value.featuredInvestigation?.id)
        assertEquals(InvestigationDetail.Unavailable, vm.state.value.detail)
    }

    @Test
    fun `lancer une enquête relit la liste et le détail`() = runTest {
        val repository = FakeInvestigations(listOf(investigation("a")))
        val vm = observed(repository)
        vm.run("a")
        advanceUntilIdle()

        assertEquals(listOf("a"), repository.started)
        assertEquals(2, repository.listReads)
        assertEquals(listOf("a", "a"), repository.requestedDetails)
    }

    private fun TestScope.observed(repository: FakeInvestigations): InvestigationsViewModel {
        val vm = InvestigationsViewModel(FakeSession(), repository)
        backgroundScope.launch { vm.state.collect {} }
        advanceUntilIdle()
        return vm
    }

    private class FakeInvestigations(
        private val summaries: List<Investigation>,
        private val hasDetail: Boolean = true
    ) : InvestigationRepository {
        val requestedDetails = mutableListOf<String>()
        val started = mutableListOf<String>()
        var listReads = 0

        override fun observeInvestigations(environment: KexEnvironment): Flow<List<Investigation>> {
            listReads++
            return flowOf(summaries)
        }

        override fun observeInvestigation(investigationId: String): Flow<Investigation?> {
            requestedDetails += investigationId
            return flowOf(investigation(investigationId).copy(conclusion = DETAIL_CONCLUSION).takeIf { hasDetail })
        }

        override suspend fun retryInvestigation(investigationId: String) {
            started += investigationId
        }

        override suspend fun requestNewInvestigation(objective: String, incidentId: String?) = Unit
    }

    private class FakeSession : KexSessionRepository {
        override val preferences = MutableStateFlow(UserPreferences())
        override val connectionState = MutableStateFlow(ConnectionState.LIVE)
        override val lastSyncedEpochMs = MutableStateFlow(0L)
        override suspend fun selectEnvironment(environment: KexEnvironment) = Unit
        override suspend fun setDarkTheme(darkTheme: Boolean) = Unit
        override suspend fun setSimulatedOffline(offline: Boolean) = Unit
        override suspend fun setUserRole(role: UserRole) = Unit
    }

    private companion object {
        const val DETAIL_CONCLUSION = "Partition 3 bloquée"

        fun investigation(id: String) = Investigation(
            id = id,
            numericCode = id,
            environment = KexEnvironment.PROD_EU_WEST,
            title = "Lag",
            objective = "Lag",
            application = "orders",
            skillName = "Enquête Kex",
            status = InvestigationStatus.QUEUED,
            startedAtLabel = "—",
            durationLabel = "—",
            progressPercent = null,
            mcpTools = emptyList(),
            steps = emptyList(),
            conclusion = null,
            linkedIncidentId = null,
            linkedActionId = null,
            serverTimestampEpochMs = 0L,
            fetchedAtEpochMs = 0L
        )
    }
}
