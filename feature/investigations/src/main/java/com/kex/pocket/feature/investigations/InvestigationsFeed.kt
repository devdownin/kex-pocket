package com.kex.pocket.feature.investigations

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.theme.KexColorTokens
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus

internal fun InvestigationStatus.color(colors: KexColorTokens): Color = when (this) {
    InvestigationStatus.RUNNING -> colors.cyan
    InvestigationStatus.WAITING_APPROVAL -> colors.amber
    InvestigationStatus.COMPLETED -> colors.emerald
    InvestigationStatus.FAILED -> colors.crimson
    InvestigationStatus.QUEUED, InvestigationStatus.INTERRUPTED -> colors.slate
}

@Composable
internal fun InvestigationsFeed(
    state: InvestigationsUiState,
    showFeatured: Boolean,
    onSelectFilter: (InvestigationStatus?) -> Unit,
    onSelectInvestigation: (String) -> Unit,
    onRun: (String) -> Unit,
    onOpenAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val featured = state.featuredInvestigation
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 12.dp)) {
        item { StatusFilters(state = state, onSelectFilter = onSelectFilter) }
        if (showFeatured && featured != null) {
            item {
                InvestigationCard(
                    investigation = featured,
                    detail = state.detail,
                    onRun = { onRun(featured.id) },
                    onOpenAction = onOpenAction,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        if (state.filteredInvestigations.isEmpty()) {
            item {
                EmptyState(
                    title = "Aucune enquête",
                    message = if (state.activeFilter == null) {
                        "Le serveur n'en a ouvert aucune."
                    } else {
                        "Aucune enquête dans l'état « ${state.activeFilter.label} »."
                    },
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            items(state.filteredInvestigations, key = { it.id }) { investigation ->
                InvestigationRow(
                    investigation = investigation,
                    isSelected = investigation.id == featured?.id,
                    onClick = { onSelectInvestigation(investigation.id) }
                )
                HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
            }
        }
    }
}

/** Seuls les états présents ont un filtre : une rangée de zéros ne ferait que pousser la liste. */
@Composable
private fun StatusFilters(state: InvestigationsUiState, onSelectFilter: (InvestigationStatus?) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = state.activeFilter == null,
            onClick = { onSelectFilter(null) },
            label = { Text("Toutes ${state.allInvestigations.size}") }
        )
        InvestigationStatus.entries
            .filter { state.count(it) > 0 || it == state.activeFilter }
            .forEach { status ->
                FilterChip(
                    selected = state.activeFilter == status,
                    onClick = { onSelectFilter(status) },
                    label = { Text("${status.label} ${state.count(status)}") }
                )
            }
    }
}

@Composable
private fun InvestigationRow(
    investigation: Investigation,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKexColors.current
    val statusColor = investigation.status.color(colors)
    val calls = investigation.toolCallCount
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) colors.surfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.size(8.dp).background(statusColor, CircleShape))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = investigation.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(investigation.application, calls?.let { "$it appels" }, investigation.durationLabel)
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(text = investigation.status.label, style = MaterialTheme.typography.labelMedium, color = statusColor)
    }
}
