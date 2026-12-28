package com.kex.pocket.feature.supervision

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.AgentStatusIndicator
import com.kex.pocket.core.designsystem.components.AlertLaneAxis
import com.kex.pocket.core.designsystem.components.AlertRow
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.ProcessStateBar
import com.kex.pocket.core.designsystem.components.ProcessTileCard
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.AgentSummary
import com.kex.pocket.core.model.AlertWindow
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.ProcessTile

private const val TILES_PER_ROW = 3
private const val COLLAPSED_TILES = 9
private const val VISIBLE_ALERTS = 5

/** Ce qui demande une réponse d'abord, puis l'état des processus, puis les alertes et l'agent. */
@Composable
internal fun SupervisionContent(
    overview: OverviewSnapshot,
    staleBanner: String?,
    canManageAgents: Boolean,
    onOpenIncident: (String) -> Unit,
    onOpenIncidents: () -> Unit,
    onOpenActions: () -> Unit,
    onToggleAgent: (String) -> Unit,
    onOpenTopics: () -> Unit,
    onOpenPerformance: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (staleBanner != null) {
            item { StaleBanner(text = staleBanner) }
        }
        if (overview.pendingApprovalsCount > 0) {
            item {
                PendingDecisionRow(
                    count = overview.pendingApprovalsCount,
                    nextTitle = overview.nextDecisionTitle,
                    onClick = onOpenActions
                )
            }
        }
        if (overview.predictedBreaches.isNotEmpty()) {
            item { PredictedBreachesBanner(breaches = overview.predictedBreaches) }
        }
        if (overview.staleDocsCount > 0) {
            item { StaleDocsNotice(count = overview.staleDocsCount) }
        }
        item { ProcessesSection(overview = overview, onOpenIncident = onOpenIncident) }
        item { EntryRow(text = "Topics Kafka et lag des groupes", onClick = onOpenTopics) }
        item {
            AlertsSection(
                alerts = overview.alerts,
                nowEpochMs = overview.fetchedAtEpochMs,
                onOpenIncident = onOpenIncident,
                onOpenIncidents = onOpenIncidents
            )
        }
        item {
            KexGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                Column {
                    overview.agents.forEachIndexed { index, agent ->
                        if (index > 0) HorizontalDivider(color = LocalKexColors.current.outline)
                        AgentRow(agent = agent, canManage = canManageAgents, onToggle = { onToggleAgent(agent.id) })
                    }
                }
            }
        }
        item { EntryRow(text = "Performance de l'agent", onClick = onOpenPerformance) }
    }
}

@Composable
private fun PredictedBreachesBanner(breaches: List<com.kex.pocket.core.model.PredictedBreach>) {
    val colors = LocalKexColors.current
    val first = breaches.first()
    val label = first.metricId ?: first.seriesId
    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = colors.amber,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (breaches.size == 1) {
                    "Prévision Explorer · 1 dépassement actif prévu"
                } else {
                    "Prévision Explorer · ${breaches.size} dépassements actifs prévus"
                },
                style = MaterialTheme.typography.titleSmall,
                color = colors.amber
            )
            Text(
                text = "$label (${first.direction} ${first.threshold})",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StaleDocsNotice(count: Int) {
    val colors = LocalKexColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (count == 1) {
                "Base RAG · 1 composant documenté à actualiser"
            } else {
                "Base RAG · $count composants documentés à actualiser"
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary
        )
    }
}

@Composable
private fun StaleBanner(text: String) {
    val colors = LocalKexColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.amber, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.CloudOff, contentDescription = null, tint = colors.amber, modifier = Modifier.size(16.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = colors.amber)
    }
}

@Composable
private fun PendingDecisionRow(count: Int, nextTitle: String?, onClick: () -> Unit) {
    val colors = LocalKexColors.current
    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = colors.amber,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Rule, contentDescription = null, tint = colors.amber, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (count == 1) "1 décision à prendre" else "$count décisions à prendre",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfacePrimary
                )
                nextTitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(text = "Examiner", style = MaterialTheme.typography.labelMedium, color = colors.amber)
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.amber, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ProcessesSection(overview: OverviewSnapshot, onOpenIncident: (String) -> Unit) {
    val colors = LocalKexColors.current
    val total = overview.processCounts.total
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(text = if (total == 0) "Processus" else "Processus · $total surveillés")
        if (total == 0) {
            Text(
                text = "Aucun processus relevé pour l'instant : l'état du système est inconnu.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
        } else {
            ProcessStateBar(counts = overview.processCounts)
        }
        ProcessGrid(processes = overview.processes, onOpenIncident = onOpenIncident)
    }
}

@Composable
private fun ProcessGrid(processes: List<ProcessTile>, onOpenIncident: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var openedId by rememberSaveable { mutableStateOf<String?>(null) }
    processes.firstOrNull { it.id == openedId }?.let { opened ->
        ProcessDetailDialog(
            tile = opened,
            onOpenIncident = onOpenIncident,
            onDismiss = { openedId = null }
        )
    }
    val visible = if (expanded) processes else processes.take(COLLAPSED_TILES)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        visible.chunked(TILES_PER_ROW).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { tile ->
                    ProcessTileCard(
                        tile = tile,
                        // Sans historique, un écran intermédiaire n'apprendrait rien : on va droit à l'alerte.
                        onOpen = {
                            val alertId = it.alertId
                            if (it.history.isEmpty() && alertId != null) onOpenIncident(alertId) else openedId = it.id
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(TILES_PER_ROW - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
        if (processes.size > COLLAPSED_TILES) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Réduire" else "Voir les ${processes.size} processus")
            }
        }
    }
}

@Composable
private fun EntryRow(text: String, onClick: () -> Unit) {
    val colors = LocalKexColors.current
    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.onSurfaceSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AlertsSection(
    alerts: List<AlertWindow>,
    nowEpochMs: Long,
    onOpenIncident: (String) -> Unit,
    onOpenIncidents: () -> Unit
) {
    val colors = LocalKexColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionTitle(text = "Alertes ouvertes · ${alerts.size}")
            if (alerts.size > VISIBLE_ALERTS) {
                TextButton(onClick = onOpenIncidents) { Text("Tout voir") }
            }
        }
        if (alerts.isEmpty()) {
            Text(
                text = "Aucune alerte ouverte au dernier relevé.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
        } else {
            KexGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                Column {
                    alerts.take(VISIBLE_ALERTS).forEach { alert ->
                        AlertRow(
                            severity = alert.severity,
                            title = alert.title,
                            details = "${alert.processName} · vue ${alert.occurrences} fois",
                            needsDecision = alert.needsDecision,
                            firstSeenEpochMs = alert.firstSeenEpochMs,
                            lastSeenEpochMs = alert.lastSeenEpochMs,
                            nowEpochMs = nowEpochMs,
                            onClick = { onOpenIncident(alert.incidentId) }
                        )
                    }
                    AlertLaneAxis(
                        nowEpochMs = nowEpochMs,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentRow(agent: AgentSummary, canManage: Boolean, onToggle: () -> Unit) {
    val colors = LocalKexColors.current
    val heartbeat = agent.lastHeartbeatEpochMs.takeIf { it > 0 }?.let { "cycle de ${KexTimeFormat.clock(it)}" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = agent.name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = agent.stateReason ?: listOfNotNull(agent.activeSkill, heartbeat).joinToString(" · ").ifBlank { agent.domain },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        AgentStatusIndicator(state = agent.state)
        TextButton(onClick = onToggle, enabled = canManage) {
            Text(if (agent.state == AgentState.PAUSED) "Reprendre" else "Suspendre")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = LocalKexColors.current.onSurfacePrimary
    )
}
