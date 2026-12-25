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

/**
 * Pas de filtre « Résolus » : le serveur ne publie que les alertes ouvertes, ce compte vaudrait
 * toujours zéro.
 */
enum class IncidentFilter(val label: String) {
    ALL("Tous"),
    CRITICAL("Critiques"),
    WARNINGS("Avertissements"),
    TO_QUALIFY("À qualifier");

    fun accepts(incident: Incident): Boolean = when (this) {
        ALL -> true
        CRITICAL -> incident.isOpenWith(IncidentSeverity.P1)
        WARNINGS -> incident.isOpenWith(IncidentSeverity.P2)
        TO_QUALIFY -> incident.isOpenWith(IncidentSeverity.P3)
    }

    private fun Incident.isOpenWith(level: IncidentSeverity) = severity == level && status != IncidentStatus.RESOLVED
}

/** Ouverts avant résolus, puis les plus graves, puis les plus récents. */
val INCIDENT_ORDER: Comparator<Incident> =
    compareBy<Incident>({ it.status == IncidentStatus.RESOLVED }, { it.severity })
        .thenByDescending { it.lastSeenEpochMs ?: 0L }

data class IncidentsUiState(
    val allIncidents: List<Incident> = emptyList(),
    val actionsById: Map<String, ActionProposal> = emptyMap(),
    val filteredIncidents: List<Incident> = emptyList(),
    val searchQuery: String = "",
    val activeFilter: IncidentFilter = IncidentFilter.ALL,
    val selectedIncidentId: String? = null
) {
    fun count(filter: IncidentFilter): Int = allIncidents.count(filter::accepts)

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
    private val filterFlow = MutableStateFlow(IncidentFilter.ALL)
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
        val byFilter = incidents.filter(filter::accepts).sortedWith(INCIDENT_ORDER)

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
            selectedIncidentId = selectedId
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
