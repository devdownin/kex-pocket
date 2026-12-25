package com.kex.pocket.feature.supervision

import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.GroupLag
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.LagVerdict
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.model.TopicSummary
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.data.KafkaRepository
import com.kex.pocket.data.KexSessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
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
class TopicsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val kafka = FakeKafkaRepo()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `aucun lag n'est lu tant qu'un topic n'est pas ouvert`() = runTest(dispatcher) {
        val viewModel = TopicsViewModel(FakeSession(), kafka)
        advanceUntilIdle()

        assertEquals(listOf("b", "a", "non-mesure"), viewModel.state.value.visibleTopics.map { it.name })
        assertEquals(emptyList<String>(), kafka.calls)

        viewModel.search("MESURE")
        assertEquals(listOf("non-mesure"), viewModel.state.value.visibleTopics.map { it.name })
    }

    @Test
    fun `ouvrir un autre topic abandonne la lecture du premier`() = runTest(dispatcher) {
        val viewModel = TopicsViewModel(FakeSession(), kafka)
        advanceUntilIdle()
        viewModel.toggleTopic("a")
        viewModel.toggleTopic("b")
        advanceUntilIdle()

        assertEquals("b", viewModel.state.value.lag?.topic)
        viewModel.toggleTopic("b")
        assertNull(viewModel.state.value.openTopic)
        assertNull(viewModel.state.value.lag)
    }

    @Test
    fun `les tendances se lisent l'une après l'autre`() = runTest(dispatcher) {
        val viewModel = TopicsViewModel(FakeSession(), kafka)
        advanceUntilIdle()
        viewModel.toggleTopic("a")
        advanceUntilIdle()
        viewModel.loadTrend("g1")
        viewModel.loadTrend("g2")
        advanceUntilIdle()

        assertEquals(setOf("g1", "g2"), viewModel.state.value.trends.filterValues { it != null }.keys)
        assertEquals(1, kafka.maxConcurrent)
    }

    @Test
    fun `une tendance en attente ne s'écrit pas sur le topic ouvert ensuite`() = runTest(dispatcher) {
        val viewModel = TopicsViewModel(FakeSession(), kafka)
        advanceUntilIdle()
        viewModel.toggleTopic("a")
        advanceUntilIdle()
        viewModel.loadTrend("g1")
        viewModel.loadTrend("g2")
        viewModel.toggleTopic("b")
        advanceUntilIdle()

        assertEquals("b", viewModel.state.value.lag?.topic)
        assertEquals(emptyMap<String, LagTrend?>(), viewModel.state.value.trends)
    }

    private class FakeKafkaRepo : KafkaRepository {
        val calls = mutableListOf<String>()
        var maxConcurrent = 0
        private var running = 0

        override suspend fun topics(environment: KexEnvironment) = TopicCatalog(
            topics = listOf(TopicSummary("a", 1, 1L), TopicSummary("non-mesure", 1), TopicSummary("b", 1, 5L)),
            readAtEpochMs = 0L
        )

        override suspend fun topicLag(topic: String): TopicLag = counted("lag $topic") {
            TopicLag(topic, listOf(GroupLag("g1", LagVerdict.BEHIND, 3L), GroupLag("g2", LagVerdict.UNKNOWN)))
        }

        override suspend fun lagTrend(topic: String, groupId: String): LagTrend =
            counted("trend $groupId") { LagTrend(lagChange = 1L) }

        private suspend fun <T> counted(call: String, result: () -> T): T {
            calls += call
            maxConcurrent = maxOf(maxConcurrent, ++running)
            try {
                delay(100)
                return result()
            } finally {
                running--
            }
        }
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
}
