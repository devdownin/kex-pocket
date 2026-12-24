package com.kex.pocket.feature.incidents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.data.ActionRepository
import com.kex.pocket.data.IncidentRepository
import com.kex.pocket.data.KexSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class IncidentFilter(val label: String) {
    CRITICAL("Critiques"),
    WARNINGS("Avertissements"),
    RESOLVED("Résolus"),
    ALL("Tous")
}

data class IncidentsUiState(
    val allIncidents: List<Incident> = emptyList(),
    val actionsById: Map<String, ActionProposal> = emptyMap(),
    val filteredIncidents: List<Incident> = emptyList(),
    val searchQuery: String = "",
    val activeFilter: IncidentFilter = IncidentFilter.CRITICAL,
    val selectedIncidentId: String? = null,
    val criticalCount: Int = 0,
    val warningCount: Int = 0,
    val resolvedCount: Int = 0
) {
    val selectedIncident: Incident?
        get() = allIncidents.firstOrNull { it.id == selectedIncidentId }

    /** L'action réellement liée à l'incident, si elle attend encore une décision. */
    fun pendingActionFor(incident: Incident): ActionProposal? =
        incident.linkedActionId?.let(actionsById::get)?.takeIf { it.lifecycle.isPendingDecision }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class IncidentsViewModel @Inject constructor(
    sessionRepository: KexSessionRepository,
    incidentRepository: IncidentRepository,
    actionRepository: ActionRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow(IncidentFilter.CRITICAL)
    private val selectedIdFlow = MutableStateFlow<String?>(null)

    private val environment = sessionRepository.preferences
        .map { it.environment }
        .distinctUntilChanged()

    private val envIncidents = environment.flatMapLatest { env -> incidentRepository.observeIncidents(env) }

    private val envActions = environment
        .flatMapLatest { env -> actionRepository.observeActions(env) }
        .map { actions -> actions.associateBy { it.id } }
        .onStart { emit(emptyMap()) }

    val state: StateFlow<IncidentsUiState> = combine(
        envIncidents,
        envActions,
        queryFlow,
        filterFlow,
        selectedIdFlow
    ) { incidents, actionsById, query, filter, selectedId ->
        val criticalCount = incidents.count { it.severity == IncidentSeverity.P1 && it.status != IncidentStatus.RESOLVED }
        val warningCount = incidents.count { it.severity == IncidentSeverity.P2 && it.status != IncidentStatus.RESOLVED }
        val resolvedCount = incidents.count { it.status == IncidentStatus.RESOLVED }

        val byFilter = when (filter) {
            IncidentFilter.CRITICAL -> incidents.filter { it.severity == IncidentSeverity.P1 && it.status != IncidentStatus.RESOLVED }
            IncidentFilter.WARNINGS -> incidents.filter { it.severity == IncidentSeverity.P2 && it.status != IncidentStatus.RESOLVED }
            IncidentFilter.RESOLVED -> incidents.filter { it.status == IncidentStatus.RESOLVED }
            IncidentFilter.ALL -> incidents
        }

        val filtered = if (query.isBlank()) {
            byFilter
        } else {
            val q = query.trim().lowercase()
            byFilter.filter {
                it.title.lowercase().contains(q) ||
                    it.application.lowercase().contains(q) ||
                    it.numericCode.lowercase().contains(q)
            }
        }

        IncidentsUiState(
            allIncidents = incidents,
            actionsById = actionsById,
            filteredIncidents = filtered,
            searchQuery = query,
            activeFilter = filter,
            selectedIncidentId = selectedId,
            criticalCount = criticalCount,
            warningCount = warningCount,
            resolvedCount = resolvedCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = IncidentsUiState()
    )

    fun onQueryChanged(query: String) {
        queryFlow.value = query
    }

    fun onFilterSelected(filter: IncidentFilter) {
        filterFlow.value = filter
    }

    fun selectIncident(incidentId: String?) {
        selectedIdFlow.value = incidentId
    }
}
