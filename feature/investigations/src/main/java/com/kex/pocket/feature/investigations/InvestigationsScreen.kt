package com.kex.pocket.feature.investigations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.components.InvestigationPipeline3DCanvas
import com.kex.pocket.core.designsystem.components.InvestigationProgress
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.theme.KexMonoFamily
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStep

@Composable
fun InvestigationsScreen(
    isExpandedScreen: Boolean,
    initialInvestigationId: String? = null,
    onOpenAction: (String) -> Unit,
    viewModel: InvestigationsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(initialInvestigationId) {
        if (!initialInvestigationId.isNullOrBlank()) {
            viewModel.selectInvestigation(initialInvestigationId)
        }
    }

    if (isExpandedScreen) {
        Row(modifier = Modifier.fillMaxSize()) {
            InvestigationsFeed(
                state = state,
                showHeroPipelineInline = false,
                onSelectFilter = viewModel::selectFilter,
                onSelectInvestigation = viewModel::selectInvestigation,
                onRetry = viewModel::retry,
                onOpenAction = onOpenAction,
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
            )
            state.featuredInvestigation?.let { inv ->
                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    item {
                        HeroInvestigationPipelineCard(
                            investigation = inv,
                            onRetry = { viewModel.retry(inv.id) },
                            onOpenAction = onOpenAction
                        )
                    }
                }
            }
        }
    } else {
        InvestigationsFeed(
            state = state,
            showHeroPipelineInline = true,
            onSelectFilter = viewModel::selectFilter,
            onSelectInvestigation = viewModel::selectInvestigation,
            onRetry = viewModel::retry,
            onOpenAction = onOpenAction,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun InvestigationsFeed(
    state: InvestigationsUiState,
    showHeroPipelineInline: Boolean,
    onSelectFilter: (InvestigationStatus?) -> Unit,
    onSelectInvestigation: (String) -> Unit,
    onRetry: (String) -> Unit,
    onOpenAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Investigations · ${state.runningCount} en cours · ${state.completedCount} terminées",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
        }

        // 6-state filter chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = state.activeFilter == null,
                    onClick = { onSelectFilter(null) },
                    label = { Text("Toutes") }
                )
                InvestigationStatus.entries.forEach { status ->
                    FilterChip(
                        selected = state.activeFilter == status,
                        onClick = { onSelectFilter(status) },
                        label = { Text(status.label) }
                    )
                }
            }
        }

        if (showHeroPipelineInline && state.featuredInvestigation != null) {
            item {
                HeroInvestigationPipelineCard(
                    investigation = state.featuredInvestigation!!,
                    onRetry = { onRetry(state.featuredInvestigation!!.id) },
                    onOpenAction = onOpenAction
                )
            }
        }

        if (state.filteredInvestigations.isEmpty()) {
            item {
                EmptyState(
                    title = "Aucune investigation",
                    message = "Aucune tâche ne correspond à cet état."
                )
            }
        } else {
            item {
                Text(
                    text = "HISTORIQUE & FILE D'EXÉCUTION",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceSecondary
                )
            }
            items(state.filteredInvestigations, key = { it.id }) { inv ->
                InvestigationSummaryRow(
                    investigation = inv,
                    isSelected = inv.id == state.featuredInvestigation?.id,
                    onClick = { onSelectInvestigation(inv.id) },
                    onRetry = { onRetry(inv.id) }
                )
            }
        }
    }
}

@Composable
private fun HeroInvestigationPipelineCard(
    investigation: Investigation,
    onRetry: () -> Unit,
    onOpenAction: (String) -> Unit
) {
    val colors = LocalKexColors.current
    var selectedStep by remember(investigation.id) { mutableStateOf<InvestigationStep?>(null) }

    val statusColor = when (investigation.status) {
        InvestigationStatus.RUNNING -> colors.cyan
        InvestigationStatus.WAITING_APPROVAL -> colors.amber
        InvestigationStatus.COMPLETED -> colors.emerald
        InvestigationStatus.FAILED -> colors.crimson
        InvestigationStatus.QUEUED, InvestigationStatus.INTERRUPTED -> colors.slate
    }

    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = statusColor
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = investigation.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfacePrimary
            )
            Text(
                text = "Skill: ${investigation.skillName} · ${investigation.durationLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            InvestigationPipeline3DCanvas(
                steps = investigation.steps,
                selectedStepId = selectedStep?.id,
                onStepClick = { step ->
                    selectedStep = if (selectedStep?.id == step.id) null else step
                }
            )

            selectedStep?.let { step ->
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.backgroundDeep)
                        .border(1.dp, colors.cyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Étape ${step.index} · Outil MCP : ${step.mcpTool}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.cyan
                    )
                    Text(
                        text = step.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = step.rawOutput,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = KexMonoFamily),
                        color = colors.onSurfaceSecondary
                    )
                }
            }

            investigation.conclusion?.let { conclusion ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = conclusion,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor
                )
            }

            if (investigation.status == InvestigationStatus.FAILED) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, colors.crimson)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Relancer l'investigation", color = colors.crimson)
                }
            } else if (investigation.linkedActionId != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onOpenAction(investigation.linkedActionId!!) },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, colors.emerald)
                ) {
                    Text("Voir l'action corrective associée", color = colors.emerald)
                }
            }
        }
    }
}

@Composable
private fun InvestigationSummaryRow(
    investigation: Investigation,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRetry: () -> Unit
) {
    val colors = LocalKexColors.current
    val statusColor = when (investigation.status) {
        InvestigationStatus.RUNNING -> colors.cyan
        InvestigationStatus.WAITING_APPROVAL -> colors.amber
        InvestigationStatus.COMPLETED -> colors.emerald
        InvestigationStatus.FAILED -> colors.crimson
        InvestigationStatus.QUEUED, InvestigationStatus.INTERRUPTED -> colors.slate
    }
    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (isSelected) statusColor else null,
        onClick = onClick
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = investigation.status.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
                Text(
                    text = "${investigation.application} · ${investigation.durationLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceSecondary
                )
            }
            InvestigationProgress(
                title = investigation.title,
                activeStepLabel = investigation.objective,
                progressPercent = investigation.progressPercent,
                elapsedLabel = investigation.durationLabel
            )
            if (investigation.status == InvestigationStatus.FAILED) {
                OutlinedButton(
                    onClick = onRetry,
                    border = BorderStroke(1.dp, colors.crimson)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Relancer", color = colors.crimson)
                }
            }
        }
    }
}
