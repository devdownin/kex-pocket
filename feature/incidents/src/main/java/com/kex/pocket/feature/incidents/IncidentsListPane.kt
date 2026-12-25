package com.kex.pocket.feature.incidents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.AlertLaneAxis
import com.kex.pocket.core.designsystem.components.AlertRow
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.components.KexSignal
import com.kex.pocket.core.designsystem.components.SignalIcon
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentStatus

@Composable
internal fun IncidentsListPane(
    state: IncidentsUiState,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (IncidentFilter) -> Unit,
    onSelectIncident: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 12.dp)) {
        item {
            IncidentToolbar(state = state, onQueryChange = onQueryChange, onFilterSelected = onFilterSelected)
        }
        if (state.filteredIncidents.isEmpty()) {
            item {
                // Un filtre vide ne dit rien de la santé des services : on dit seulement ce qu'il contient.
                EmptyState(
                    title = if (state.allIncidents.isEmpty()) "Aucun incident ouvert" else "Rien dans ce filtre",
                    message = if (state.allIncidents.isEmpty()) {
                        "Le serveur n'en signale aucun au dernier relevé."
                    } else {
                        "${state.allIncidents.size} incident(s) au total, dans « Tous »."
                    },
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            items(state.filteredIncidents, key = { it.id }) { incident ->
                AlertRow(
                    severity = incident.severity,
                    title = incident.title,
                    details = incident.rowDetails(),
                    needsDecision = state.pendingActionFor(incident) != null,
                    firstSeenEpochMs = incident.firstSeenEpochMs,
                    lastSeenEpochMs = incident.lastSeenEpochMs,
                    nowEpochMs = incident.fetchedAtEpochMs,
                    onClick = { onSelectIncident(incident.id) },
                    isResolved = incident.status == IncidentStatus.RESOLVED
                )
                HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
            }
            item {
                AlertLaneAxis(
                    nowEpochMs = state.filteredIncidents.first().fetchedAtEpochMs,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun Incident.rowDetails(): String = listOfNotNull(
    "Résolu".takeIf { status == IncidentStatus.RESOLVED },
    application,
    "vu $occurrences fois".takeIf { occurrences > 0 },
    durationLabel
).joinToString(" · ")

@Composable
private fun IncidentToolbar(
    state: IncidentsUiState,
    onQueryChange: (String) -> Unit,
    onFilterSelected: (IncidentFilter) -> Unit
) {
    val colors = LocalKexColors.current
    var searching by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier.padding(start = 12.dp, end = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IncidentFilters(state = state, onFilterSelected = onFilterSelected, modifier = Modifier.weight(1f))
            IconButton(
                onClick = {
                    if (searching) onQueryChange("")
                    searching = !searching
                }
            ) {
                Icon(
                    imageVector = if (searching) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (searching) "Fermer la recherche" else "Rechercher un incident",
                    tint = colors.onSurfacePrimary
                )
            }
        }
        if (searching) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Titre, processus ou numéro") },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.cyan,
                    unfocusedBorderColor = colors.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
            )
        }
    }
}

@Composable
private fun IncidentFilters(
    state: IncidentsUiState,
    onFilterSelected: (IncidentFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        IncidentFilter.entries.forEachIndexed { index, filter ->
            val signal = when (filter) {
                IncidentFilter.ALL -> null
                IncidentFilter.CRITICAL -> KexSignal.ERROR
                IncidentFilter.WARNINGS -> KexSignal.WARNING
                IncidentFilter.TO_QUALIFY -> KexSignal.UNKNOWN
            }
            val count = state.count(filter)
            SegmentedButton(
                selected = filter == state.activeFilter,
                onClick = { onFilterSelected(filter) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = IncidentFilter.entries.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = colors.surfaceElevated,
                    activeContentColor = colors.onSurfacePrimary,
                    inactiveContentColor = colors.onSurfaceSecondary,
                    activeBorderColor = colors.outline,
                    inactiveBorderColor = colors.outline
                ),
                icon = {},
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "${filter.label} : $count" }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (signal != null) SignalIcon(signal = signal, contentDescription = null)
                    Text(
                        text = if (signal == null) "${filter.label} $count" else "$count",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
