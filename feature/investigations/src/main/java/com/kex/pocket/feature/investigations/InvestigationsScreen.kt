package com.kex.pocket.feature.investigations

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
                showFeatured = false,
                onSelectFilter = viewModel::selectFilter,
                onSelectInvestigation = viewModel::selectInvestigation,
                onRun = viewModel::run,
                onOpenAction = onOpenAction,
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
            )
            state.featuredInvestigation?.let { investigation ->
                LazyColumn(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    item {
                        InvestigationCard(
                            investigation = investigation,
                            detail = state.detail,
                            onRun = { viewModel.run(investigation.id) },
                            onOpenAction = onOpenAction
                        )
                    }
                }
            }
        }
    } else {
        InvestigationsFeed(
            state = state,
            showFeatured = true,
            onSelectFilter = viewModel::selectFilter,
            onSelectInvestigation = viewModel::selectInvestigation,
            onRun = viewModel::run,
            onOpenAction = onOpenAction,
            modifier = Modifier.fillMaxSize()
        )
    }
}
