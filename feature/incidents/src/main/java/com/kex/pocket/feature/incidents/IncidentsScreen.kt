package com.kex.pocket.feature.incidents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.AgentActivityTimeline
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.components.EpistemicBlock
import com.kex.pocket.core.designsystem.components.EvidencePanel
import com.kex.pocket.core.designsystem.components.IncidentSeverityBadge
import com.kex.pocket.core.designsystem.components.IncidentSummaryCard
import com.kex.pocket.core.designsystem.components.IncidentTopology3DCanvas
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.MetricCompactChart
import com.kex.pocket.core.designsystem.components.RecommendationCard
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity

@Composable
fun IncidentsScreen(
    isExpandedScreen: Boolean,
    initialIncidentId: String? = null,
    onOpenInvestigation: (String) -> Unit,
    onOpenActions: () -> Unit,
    onAskAgent: (String) -> Unit,
    viewModel: IncidentsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(initialIncidentId) {
        if (!initialIncidentId.isNullOrBlank()) {
            viewModel.selectIncident(initialIncidentId)
        }
    }

    if (isExpandedScreen) {
        Row(modifier = Modifier.fillMaxSize()) {
            IncidentsListPane(
                state = state,
                onQueryChange = viewModel::onQueryChanged,
                onFilterSelected = viewModel::onFilterSelected,
                onSelectIncident = viewModel::selectIncident,
                onOpenInvestigation = onOpenInvestigation,
                onOpenActions = onOpenActions,
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight()
            )
            val detail = state.selectedIncident ?: state.filteredIncidents.firstOrNull()
            if (detail != null) {
                IncidentDetailPane(
                    incident = detail,
                    linkedAction = state.pendingActionFor(detail),
                    showBackButton = false,
                    onBack = {},
                    onOpenInvestigation = onOpenInvestigation,
                    onOpenActions = onOpenActions,
                    onAskAgent = onAskAgent,
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                )
            }
        }
    } else {
        val selected = state.selectedIncident
        if (selected != null) {
            IncidentDetailPane(
                incident = selected,
                linkedAction = state.pendingActionFor(selected),
                showBackButton = true,
                onBack = { viewModel.selectIncident(null) },
                onOpenInvestigation = onOpenInvestigation,
                onOpenActions = onOpenActions,
                onAskAgent = onAskAgent,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            IncidentsListPane(
                state = state,
                onQueryChange = viewModel::onQueryChanged,
                onFilterSelected = viewModel::onFilterSelected,
                onSelectIncident = viewModel::selectIncident,
                onOpenInvestigation = onOpenInvestigation,
                onOpenActions = onOpenActions,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun IncidentsListPane(
    state: IncidentsUiState,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (IncidentFilter) -> Unit,
    onSelectIncident: (String) -> Unit,
    onOpenInvestigation: (String) -> Unit,
    onOpenActions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Search") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.cyan,
                    unfocusedBorderColor = colors.outline,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IncidentFilter.entries.forEach { filter ->
                    val label = when (filter) {
                        IncidentFilter.CRITICAL -> "Critiques (${state.criticalCount})"
                        IncidentFilter.WARNINGS -> "Avertissements (${state.warningCount})"
                        IncidentFilter.RESOLVED -> "Résolus (${state.resolvedCount})"
                        IncidentFilter.ALL -> "Tous (${state.allIncidents.size})"
                    }
                    val selected = filter == state.activeFilter
                    val chipAccent = when (filter) {
                        IncidentFilter.CRITICAL -> colors.crimson
                        IncidentFilter.WARNINGS -> colors.amber
                        IncidentFilter.RESOLVED -> colors.emerald
                        IncidentFilter.ALL -> colors.cyan
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onFilterSelected(filter) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipAccent.copy(alpha = 0.22f),
                            selectedLabelColor = chipAccent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.outline,
                            selectedBorderColor = chipAccent
                        )
                    )
                }
            }
        }

        if (state.filteredIncidents.isEmpty()) {
            item {
                EmptyState(
                    title = "Aucun incident dans ce filtre",
                    message = "Tous les services correspondants sont nominaux."
                )
            }
        } else {
            items(state.filteredIncidents, key = { it.id }) { incident ->
                if (incident.severity == IncidentSeverity.P1) {
                    HeroCriticalIncidentCard(
                        incident = incident,
                        onOpenDetail = { onSelectIncident(incident.id) },
                        onOpenInvestigation = { incident.linkedInvestigationId?.let(onOpenInvestigation) },
                        onOpenActions = onOpenActions
                    )
                } else {
                    IncidentSummaryCard(
                        incident = incident,
                        onClick = { onSelectIncident(incident.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCriticalIncidentCard(
    incident: Incident,
    onOpenDetail: () -> Unit,
    onOpenInvestigation: () -> Unit,
    onOpenActions: () -> Unit
) {
    val colors = LocalKexColors.current
    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = colors.crimson,
        onClick = onOpenDetail
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "CRITIQUE · ${incident.numericCode}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.crimson
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = incident.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.onSurfacePrimary
            )
            Text(
                text = "${incident.detectedAgoLabel} · ${incident.durationLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "3D Incident Topology Card",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfacePrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            IncidentTopology3DCanvas(topology = incident.topology)

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Impact",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary
            )
            Text(
                text = incident.businessImpact,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onOpenInvestigation,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.onSurfacePrimary
                ),
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text("Consulter l'investigation")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                border = BorderStroke(1.dp, colors.crimson.copy(alpha = 0.6f))
            ) {
                Text("Voir recommandations", color = colors.onSurfacePrimary)
            }
        }
    }
}

@Composable
private fun IncidentDetailPane(
    incident: Incident,
    linkedAction: ActionProposal?,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenInvestigation: (String) -> Unit,
    onOpenActions: () -> Unit,
    onAskAgent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = colors.onSurfacePrimary)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IncidentSeverityBadge(severity = incident.severity)
                            Text(incident.numericCode, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceSecondary)
                        }
                        Text(incident.title, style = MaterialTheme.typography.headlineSmall, color = colors.onSurfacePrimary)
                    }
                }
            }

            // Section 1: Business Impact + Compact Sparkline
            item {
                KexGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. RÉSUMÉ MÉTIER & IMPACT", style = MaterialTheme.typography.labelMedium, color = colors.cyan)
                        Text(incident.businessImpact, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfacePrimary)
                        MetricCompactChart(series = incident.impactSeries)
                    }
                }
            }

            // Section 2: 3D Topology
            item {
                IncidentTopology3DCanvas(topology = incident.topology)
            }

            // Section 3: AI Diagnostic (Epistemic)
            item {
                EpistemicBlock(
                    type = EpistemicType.DIAGNOSTIC,
                    source = "${incident.assignedAgent} · Confiance ${incident.diagnosticConfidence}%",
                    content = incident.diagnosticSummary
                )
            }

            // Section 4: Recommendation Card
            // L'action liée telle que le serveur la décrit, jamais un texte d'exemple.
            if (linkedAction != null) {
                item {
                    RecommendationCard(
                        title = linkedAction.title,
                        subtitle = "Risque ${linkedAction.risk.label} · ${linkedAction.expectedOutcome}",
                        expiresInSeconds = linkedAction.expiresInSeconds.takeIf { it > 0 },
                        ctaLabel = "Examiner & Approuver",
                        onCtaClick = onOpenActions
                    )
                }
            }

            // Section 5: MCP Evidences (expandable JSON accordions)
            item {
                Text("SOURCES ET PREUVES MCP (${incident.evidences.size})", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceSecondary)
            }
            items(incident.evidences, key = { it.id }) { evidence ->
                EvidencePanel(evidence = evidence)
            }

            // Section 6: Epistemic Reasoning Timeline
            item {
                Text("CHRONOLOGIE DE RAISONNEMENT", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceSecondary)
            }
            item {
                KexGlassCard(modifier = Modifier.fillMaxWidth()) {
                    AgentActivityTimeline(entries = incident.timeline)
                }
            }

            if (incident.linkedInvestigationId != null) {
                item {
                    OutlinedButton(
                        onClick = { onOpenInvestigation(incident.linkedInvestigationId!!) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, colors.cyan)
                    ) {
                        Text("Ouvrir l'investigation liée", color = colors.cyan)
                    }
                }
            }
        }

        // Section 7: Contextual FAB to query Agent IA
        ExtendedFloatingActionButton(
            onClick = { onAskAgent(incident.id) },
            containerColor = colors.cyan,
            contentColor = Color(0xFF04101A),
            icon = { Icon(Icons.Default.SmartToy, contentDescription = null) },
            text = { Text("Interroger l'agent", fontWeight = FontWeight.Bold) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }
}
