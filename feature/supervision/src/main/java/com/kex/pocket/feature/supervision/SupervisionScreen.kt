package com.kex.pocket.feature.supervision

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.AgentStatusIndicator
import com.kex.pocket.core.designsystem.components.EpistemicBadge
import com.kex.pocket.core.designsystem.components.ErrorState
import com.kex.pocket.core.designsystem.components.GlobalHealthIndicator
import com.kex.pocket.core.designsystem.components.HolographicAiCube3D
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.MetricCompactChart
import com.kex.pocket.core.designsystem.components.ShimmerBox
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.UiState

@Composable
fun SupervisionScreen(
    onOpenIncident: (String) -> Unit,
    onOpenInvestigation: (String) -> Unit,
    onOpenActions: () -> Unit,
    viewModel: SupervisionViewModel = hiltViewModel()
) {
    val screenState by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalKexColors.current

    when (val ui = screenState.uiState) {
        UiState.Loading -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(220.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(92.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(76.dp))
            }
        }

        is UiState.Error -> {
            ErrorState(
                message = ui.message,
                cause = ui.cause,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(16.dp)
            )
        }

        is UiState.Unavailable -> {
            ErrorState(
                message = ui.message,
                cause = null,
                onRetry = viewModel::refresh,
                modifier = Modifier.padding(16.dp)
            )
        }

        is UiState.Empty -> Unit

        is UiState.Content -> SupervisionContent(
            overview = ui.data,
            staleBanner = null,
            canManageAgents = screenState.canManageAgents,
            onOpenIncident = onOpenIncident,
            onOpenInvestigation = onOpenInvestigation,
            onOpenActions = onOpenActions,
            onToggleAgent = viewModel::toggleAgentPause
        )

        is UiState.Stale -> SupervisionContent(
            overview = ui.data,
            staleBanner = "${ui.reason} (${ui.ageMinutes} min)",
            canManageAgents = screenState.canManageAgents,
            onOpenIncident = onOpenIncident,
            onOpenInvestigation = onOpenInvestigation,
            onOpenActions = onOpenActions,
            onToggleAgent = viewModel::toggleAgentPause
        )
    }
}

@Composable
private fun SupervisionContent(
    overview: OverviewSnapshot,
    staleBanner: String?,
    canManageAgents: Boolean,
    onOpenIncident: (String) -> Unit,
    onOpenInvestigation: (String) -> Unit,
    onOpenActions: () -> Unit,
    onToggleAgent: (String) -> Unit
) {
    val colors = LocalKexColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (staleBanner != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.amber.copy(alpha = 0.16f))
                        .border(1.dp, colors.amber.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, tint = colors.amber, modifier = Modifier.size(18.dp))
                    Text(
                        text = staleBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.amber
                    )
                }
            }
        }

        // 1. Hero 3D System Health Ring (86% SANTÉ DU SYSTÈME)
        item {
            GlobalHealthIndicator(
                healthScore = overview.healthScore,
                healthStatus = overview.healthStatus,
                healthyApps = overview.healthyApps,
                totalApps = overview.totalApps,
                activeAgents = overview.activeAgents,
                totalAgents = overview.totalAgents,
                openIncidents = overview.openIncidents
            )
        }

        // 2. Active AI Agent Card with 3D rotating neural cube
        item {
            val focus = overview.currentAgentFocus
            KexGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = colors.cyan,
                onClick = { focus.investigationId?.let(onOpenInvestigation) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HolographicAiCube3D(
                        size = 56.dp,
                        accentColor = colors.cyan,
                        secondaryColor = colors.electricBlue
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AGENT ACTIF · ${focus.state.label.uppercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.cyan
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${focus.title} (${focus.progressPercent}%)",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurfacePrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (focus.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = colors.cyan,
                            trackColor = colors.outline.copy(alpha = 0.6f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Suivre l'investigation",
                        tint = colors.onSurfaceSecondary
                    )
                }
            }
        }

        // 3. Priority Alert Card (Crimson border glow)
        overview.priorityAlert?.let { alert ->
            item {
                KexGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = colors.crimson,
                    onClick = { onOpenIncident(alert.incidentId) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = colors.crimson,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.crimson
                            )
                            Text(
                                text = alert.subtitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurfacePrimary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Ouvrir l'incident",
                            tint = colors.crimson
                        )
                    }
                }
            }
        }

        // 4. Three Compact Telemetry Charts (Kafka lag · CPU · DLQ)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricCompactChart(series = overview.kafkaLagSeries, modifier = Modifier.weight(1f))
                MetricCompactChart(series = overview.cpuSeries, modifier = Modifier.weight(1f))
                MetricCompactChart(series = overview.dlqSeries, modifier = Modifier.weight(1f))
            }
        }

        // 5. Pending Human Validation banner (links to Actions)
        if (overview.pendingApprovalsCount > 0) {
            item {
                KexGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = colors.amber,
                    onClick = onOpenActions
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ATTENTION REQUISE (${overview.pendingApprovalsCount})",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.amber
                            )
                            // Le compte vient du serveur ; le détail de chaque décision est sur l'écran Actions.
                            Text(
                                text = if (overview.pendingApprovalsCount == 1) {
                                    "Une décision attend une validation humaine"
                                } else {
                                    "${overview.pendingApprovalsCount} décisions attendent une validation humaine"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onSurfacePrimary
                            )
                            Text(
                                text = "Examiner et décider",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Ouvrir les actions",
                            tint = colors.amber
                        )
                    }
                }
            }
        }

        // 6. Fleet of Agents with Pause / Resume controls
        item {
            Text(
                text = "AGENTS DE SUPERVISION",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        item {
            KexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    overview.agents.forEach { agent ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${agent.name} · ${agent.domain}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurfacePrimary
                                )
                                Text(
                                    text = "${agent.activeSkill ?: "Veille"} · ${agent.mcpToolsCount} outils MCP",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceSecondary
                                )
                            }
                            AgentStatusIndicator(state = agent.state)
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { onToggleAgent(agent.id) },
                                enabled = canManageAgents
                            ) {
                                Icon(
                                    imageVector = if (agent.state == AgentState.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = if (agent.state == AgentState.PAUSED) "Reprendre ${agent.name}" else "Suspendre ${agent.name}",
                                    tint = if (canManageAgents) colors.cyan else colors.slate
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Recent Epistemic Activity
        item {
            Text(
                text = "ACTIVITÉ RÉCENTE",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        item {
            KexGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    overview.recentActivity.forEach { evt ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = evt.timeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceSecondary
                            )
                            EpistemicBadge(type = evt.epistemicType)
                            Text(
                                text = evt.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfacePrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
