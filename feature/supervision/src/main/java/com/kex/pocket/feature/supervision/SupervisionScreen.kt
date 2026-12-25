package com.kex.pocket.feature.supervision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.ErrorState
import com.kex.pocket.core.designsystem.components.ShimmerBox
import com.kex.pocket.core.model.UiState

@Composable
fun SupervisionScreen(
    onOpenIncident: (String) -> Unit,
    onOpenIncidents: () -> Unit,
    onOpenActions: () -> Unit,
    onOpenTopics: () -> Unit,
    onOpenPerformance: () -> Unit,
    viewModel: SupervisionViewModel = hiltViewModel()
) {
    val screenState by viewModel.state.collectAsStateWithLifecycle()

    when (val ui = screenState.uiState) {
        UiState.Loading -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(40.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(170.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(220.dp))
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
            onOpenIncidents = onOpenIncidents,
            onOpenActions = onOpenActions,
            onToggleAgent = viewModel::toggleAgentPause,
            onOpenTopics = onOpenTopics,
            onOpenPerformance = onOpenPerformance
        )

        is UiState.Stale -> SupervisionContent(
            overview = ui.data,
            staleBanner = "${ui.reason} (${ui.ageMinutes} min)",
            canManageAgents = screenState.canManageAgents,
            onOpenIncident = onOpenIncident,
            onOpenIncidents = onOpenIncidents,
            onOpenActions = onOpenActions,
            onToggleAgent = viewModel::toggleAgentPause,
            onOpenTopics = onOpenTopics,
            onOpenPerformance = onOpenPerformance
        )
    }
}

