package com.kex.pocket.feature.supervision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.OverviewSnapshot
import com.kex.pocket.core.model.UiState
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.data.KexSessionRepository
import com.kex.pocket.data.SupervisionRepository
import com.kex.pocket.domain.FreshnessEvaluator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SupervisionScreenState(
    val uiState: UiState<OverviewSnapshot> = UiState.Loading,
    val canManageAgents: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SupervisionViewModel @Inject constructor(
    private val sessionRepository: KexSessionRepository,
    private val supervisionRepository: SupervisionRepository
) : ViewModel() {

    private val freshnessEvaluator = FreshnessEvaluator()

    val state: StateFlow<SupervisionScreenState> = combine(
        sessionRepository.preferences,
        sessionRepository.connectionState,
        sessionRepository.lastSyncedEpochMs
    ) { prefs, connection, lastSynced ->
        Triple(prefs, connection, lastSynced)
    }.flatMapLatest { (prefs, connection, lastSynced) ->
        supervisionRepository.observeOverview(prefs.environment).combine(
            sessionRepository.connectionState
        ) { overview, conn ->
            val freshness = freshnessEvaluator.evaluate(
                lastSyncedEpochMs = lastSynced,
                nowEpochMs = System.currentTimeMillis(),
                connectionState = conn
            )
            val uiState = if (freshness.isStale) {
                UiState.Stale(
                    data = overview,
                    ageMinutes = (freshness.ageSeconds / 60L).coerceAtLeast(1L),
                    reason = "Données en cache — flux SSE interrompu"
                )
            } else {
                UiState.Content(overview)
            }
            SupervisionScreenState(
                uiState = uiState,
                canManageAgents = prefs.userRole.canManageAgents && conn != com.kex.pocket.core.model.ConnectionState.OFFLINE
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SupervisionScreenState()
    )

    fun toggleAgentPause(agentId: String) {
        viewModelScope.launch {
            supervisionRepository.toggleAgentPause(agentId)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            supervisionRepository.forceRefresh()
        }
    }
}
