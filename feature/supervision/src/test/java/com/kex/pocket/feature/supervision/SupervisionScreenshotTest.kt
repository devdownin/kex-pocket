package com.kex.pocket.feature.supervision

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kex.pocket.core.model.AgentPerformance
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AlertWindow
import com.kex.pocket.core.model.GroupLag
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.HistoryPoint
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.LagVerdict
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.core.model.ProcessCounts
import com.kex.pocket.core.model.ProcessState
import com.kex.pocket.core.model.ProcessTile
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.model.TopicSummary
import com.kex.pocket.core.screenshot.CAPTURE_NOW_MS
import com.kex.pocket.core.screenshot.PHONE_QUALIFIERS
import com.kex.pocket.core.screenshot.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Données écrites à la main et datées de [CAPTURE_NOW_MS] : une capture ne change que si l'écran change. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE_QUALIFIERS)
class SupervisionScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun supervision_sombre() = capture("supervision-sombre")

    @Test
    fun supervision_clair() = capture("supervision-clair", darkTheme = false)

    @Test
    fun supervision_grandTexte() = capture("supervision-grand-texte", fontScale = 1.5f)

    private fun capture(name: String, darkTheme: Boolean = true, fontScale: Float = 1f) =
        composeRule.captureScreen(name, darkTheme, fontScale) {
            SupervisionContent(
                overview = overview(),
                staleBanner = null,
                canManageAgents = true,
                onOpenIncident = {},
                onOpenIncidents = {},
                onOpenActions = {},
                onToggleAgent = {},
                onOpenTopics = {},
                onOpenPerformance = {}
            )
        }

    @Test
    fun detailDuProcessus() = composeRule.captureScreen("processus-detail") {
        ProcessDetail(tile = overview().processes.first())
    }

    @Test
    fun topics_lagOuvert() = composeRule.captureScreen("topics-lag") {
        TopicsContent(
            state = TopicsUiState(
                catalog = catalog(),
                openTopic = "payments",
                lag = TopicLag(
                    topic = "payments",
                    groups = listOf(
                        GroupLag("payments-cg", LagVerdict.STALLED, 1_241_890, 14 * MINUTE_MS, "Aucun membre n'est assigné."),
                        GroupLag("fraud-scoring", LagVerdict.BEHIND, 48_200, MINUTE_MS),
                        GroupLag("archive", LagVerdict.UNKNOWN)
                    ),
                    partialReason = "Groupes examinés : 3 sur 5."
                ),
                trends = mapOf("payments-cg" to LagTrend(312_000, 1_040.0, 0.0, CAPTURE_NOW_MS - 5 * MINUTE_MS))
            ),
            onBack = {},
            onRefresh = {},
            onQueryChange = {},
            onToggleTopic = {},
            onLoadTrend = {}
        )
    }

    @Test
    fun topics_indisponibles() = composeRule.captureScreen("topics-indisponibles", darkTheme = false) {
        TopicsContent(
            state = TopicsUiState(
                catalog = TopicCatalog(readAtEpochMs = CAPTURE_NOW_MS, unavailable = "Aucune connexion MCP configurée")
            ),
            onBack = {},
            onRefresh = {},
            onQueryChange = {},
            onToggleTopic = {},
            onLoadTrend = {}
        )
    }

    @Test
    fun performance() = capturePerformance("performance", performance(relevanceRate = 0.8))

    @Test
    fun performance_sansVerdictHumain() = capturePerformance(
        name = "performance-sans-verdict",
        performance = performance(relevanceRate = null).copy(humanApprovals = 0, humanRejections = 0),
        darkTheme = false
    )

    private fun capturePerformance(name: String, performance: AgentPerformance, darkTheme: Boolean = true) =
        composeRule.captureScreen(name, darkTheme) {
            PerformanceContent(
                reading = PerformanceReading(CAPTURE_NOW_MS, performance),
                onBack = {},
                onRefresh = {}
            )
        }

    private fun performance(relevanceRate: Double?) = AgentPerformance(
        cycles = 96,
        cyclesFailed = 4,
        averageCycleMillis = 18_000,
        decisionsTaken = 23,
        autonomousDecisions = 9,
        humanApprovals = 8,
        humanRejections = 2,
        relevanceRate = relevanceRate,
        averageResolutionMillis = 7 * MINUTE_MS,
        actionsExecuted = 14,
        actionsFailed = 1,
        actionsBlocked = 3,
        approvalsExpired = 2,
        actionsSimulated = 0
    )

    private fun catalog() = TopicCatalog(
        topics = listOf(
            TopicSummary("payments", 12, 12_418_902, CAPTURE_NOW_MS - 2_000),
            TopicSummary("orders", 6, 8_204_311, CAPTURE_NOW_MS - MINUTE_MS),
            TopicSummary("payments.dlq", 1, 1_284, CAPTURE_NOW_MS - 6 * MINUTE_MS, deadLetter = true),
            TopicSummary("reporting", 3)
        ),
        readAtEpochMs = CAPTURE_NOW_MS
    )

    private fun history(vararg states: ProcessState?) = states.mapIndexed { index, state ->
        HistoryPoint(
            atEpochMs = CAPTURE_NOW_MS - (states.size - 1 - index) * 5 * MINUTE_MS,
            state = state,
            delayMillis = when (state) {
                ProcessState.OK -> 0L
                ProcessState.WARNING -> 4 * MINUTE_MS
                ProcessState.ERROR -> (4L + index) * MINUTE_MS
                else -> null
            }
        )
    }

    private fun overview(): OverviewSnapshot {
        val ok = ProcessState.OK
        val warning = ProcessState.WARNING
        val error = ProcessState.ERROR
        val unknown = ProcessState.UNKNOWN
        return OverviewSnapshot(
            environment = KexEnvironment.RECETTE,
            healthStatus = HealthStatus.CRITICAL,
            pendingApprovalsCount = 1,
            nextDecisionTitle = "Redémarrer le consommateur payments-cg",
            agents = listOf(
                AgentSummary("kex", "Kex-anHarness", "Supervision", AgentState.ACTIVE, "SUPERVISED", 0, CAPTURE_NOW_MS)
            ),
            serverTimestampEpochMs = CAPTURE_NOW_MS,
            fetchedAtEpochMs = CAPTURE_NOW_MS,
            processCounts = ProcessCounts(error = 1, warning = 1, unknown = 1, ok = 1),
            processes = listOf(
                ProcessTile(
                    id = "payments",
                    name = "Paiements",
                    state = error,
                    delayMillis = 14 * MINUTE_MS,
                    alertId = "a1",
                    history = history(ok, ok, ok, null, ok, warning, warning, error, error, error, error)
                ),
                ProcessTile(
                    id = "billing",
                    name = "Facturation",
                    state = warning,
                    delayMillis = 4 * MINUTE_MS,
                    alertId = "a2",
                    history = history(ok, ok, ok, null, ok, ok, ok, warning, warning)
                ),
                ProcessTile("reporting", "Reporting", unknown, history = history(ok, ok, ok, null, unknown, unknown, unknown)),
                ProcessTile("orders", "Commandes", ok, 0L)
            ),
            alerts = listOf(
                AlertWindow(
                    incidentId = "a1",
                    severity = IncidentSeverity.P1,
                    title = "Consommateur à l'arrêt",
                    processName = "Paiements",
                    occurrences = 5,
                    firstSeenEpochMs = CAPTURE_NOW_MS - 90 * MINUTE_MS,
                    lastSeenEpochMs = CAPTURE_NOW_MS,
                    needsDecision = true
                ),
                AlertWindow("a2", IncidentSeverity.P2, "Retard de facturation", "Facturation", 2)
            )
        )
    }

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
