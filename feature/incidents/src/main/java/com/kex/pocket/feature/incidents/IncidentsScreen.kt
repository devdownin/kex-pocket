package com.kex.pocket.feature.incidents

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.format.rememberNowEpochMs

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
    val now by rememberNowEpochMs()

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
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight()
            )
            val detail = state.selectedIncident ?: state.filteredIncidents.firstOrNull()
            if (detail != null) {
                IncidentDetailPane(
                    incident = detail,
                    linkedAction = state.pendingActionFor(detail),
                    nowEpochMs = now,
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
                nowEpochMs = now,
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
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

