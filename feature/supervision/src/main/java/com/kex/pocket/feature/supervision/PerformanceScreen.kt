package com.kex.pocket.feature.supervision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.ChartPart
import com.kex.pocket.core.designsystem.components.CountBars
import com.kex.pocket.core.designsystem.components.ErrorState
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.MagnitudeBar
import com.kex.pocket.core.designsystem.components.ShareBar
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.AgentPerformance
import com.kex.pocket.core.model.PerformanceReading
import kotlin.math.roundToInt

@Composable
fun PerformanceScreen(
    onBack: () -> Unit,
    viewModel: PerformanceViewModel = hiltViewModel()
) {
    val reading by viewModel.state.collectAsStateWithLifecycle()
    PerformanceContent(reading = reading, onBack = onBack, onRefresh = viewModel::refresh)
}

/** De quoi décider de l'autonomie de l'agent : a-t-il raison, ses actions passent-elles, tourne-t-il ? */
@Composable
internal fun PerformanceContent(
    reading: PerformanceReading?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        SubScreenHeader(
            title = "Performance de l'agent",
            details = reading?.performance?.let { "Historique récent du serveur · relevé ${KexTimeFormat.clock(reading.readAtEpochMs)}" },
            refreshLabel = "Relire la performance",
            onBack = onBack,
            onRefresh = onRefresh
        )
        val performance = reading?.performance
        when {
            reading == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LocalKexColors.current.cyan)
            performance == null -> ErrorState(
                message = "Performance indisponible",
                cause = reading.unavailable,
                onRetry = onRefresh,
                modifier = Modifier.padding(12.dp)
            )
            else -> Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RelevanceCard(performance = performance)
                DecisionsCard(performance = performance)
                ActionsCard(performance = performance)
                CyclesCard(performance = performance)
            }
        }
    }
}

@Composable
private fun RelevanceCard(performance: AgentPerformance) {
    val rate = performance.relevanceRate
    val ruled = performance.humanApprovals + performance.humanRejections
    PerformanceCard(
        title = "Recommandations approuvées",
        value = rate?.let { "${(it * 100).roundToInt()} %" } ?: "—",
        note = if (rate == null) {
            "Aucun humain n'a encore tranché : le taux n'existe pas."
        } else {
            "Sur $ruled décisions tranchées par un humain. Les actions autonomes n'y comptent pas."
        }
    ) {
        MagnitudeBar(fraction = rate?.toFloat()?.coerceIn(0f, 1f), color = LocalKexColors.current.cyan)
    }
}

@Composable
private fun DecisionsCard(performance: AgentPerformance) {
    val colors = LocalKexColors.current
    PerformanceCard(
        title = "Qui a tranché",
        value = "${performance.decisionsTaken} décisions",
        note = performance.averageResolutionMillis?.let { "Dénouement en ${KexTimeFormat.duration(it)} en moyenne." }
    ) {
        ShareBar(
            parts = listOf(
                ChartPart("approuvées", performance.humanApprovals, colors.emerald),
                ChartPart("rejetées", performance.humanRejections, colors.crimson),
                ChartPart("par l'agent seul", performance.autonomousDecisions, colors.indigo),
                ChartPart("sans verdict", performance.otherDecisions, colors.slate)
            )
        )
    }
}

@Composable
private fun ActionsCard(performance: AgentPerformance) {
    val colors = LocalKexColors.current
    PerformanceCard(title = "Issue des actions") {
        CountBars(
            parts = listOf(
                ChartPart("Exécutées", performance.actionsExecuted, colors.emerald),
                ChartPart("En échec", performance.actionsFailed, colors.crimson),
                ChartPart("Bloquées", performance.actionsBlocked, colors.amber),
                ChartPart("Sans réponse", performance.approvalsExpired, colors.slate),
                ChartPart("Simulées", performance.actionsSimulated, colors.indigo)
            )
        )
    }
}

@Composable
private fun CyclesCard(performance: AgentPerformance) {
    val colors = LocalKexColors.current
    PerformanceCard(
        title = "Cycles d'analyse",
        value = "${performance.cycles} cycles",
        // Pas un délai de détection : le début d'un incident n'est connu de personne ici.
        note = performance.averageCycleMillis?.let { "Un cycle dure ${KexTimeFormat.duration(it)} en moyenne." }
    ) {
        ShareBar(
            parts = listOf(
                ChartPart("aboutis", (performance.cycles - performance.cyclesFailed).coerceAtLeast(0), colors.emerald),
                ChartPart("en échec", performance.cyclesFailed, colors.crimson)
            )
        )
    }
}

@Composable
private fun PerformanceCard(
    title: String,
    value: String? = null,
    note: String? = null,
    chart: @Composable () -> Unit
) {
    val colors = LocalKexColors.current
    KexGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceSecondary)
            value?.let { Text(text = it, style = MaterialTheme.typography.titleLarge, color = colors.onSurfacePrimary) }
            chart()
            note?.let { Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceSecondary) }
        }
    }
}
