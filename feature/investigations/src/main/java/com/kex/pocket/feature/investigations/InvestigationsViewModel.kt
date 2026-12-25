package com.kex.pocket.feature.investigations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.data.InvestigationRepository
import com.kex.pocket.data.KexSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Le détail d'une enquête se demande à part : la liste du serveur n'en porte que le résumé. */
sealed interface InvestigationDetail {
    data object None : InvestigationDetail
    data object Loading : InvestigationDetail
    data object Unavailable : InvestigationDetail
    data class Loaded(val investigation: Investigation) : InvestigationDetail
}

data class InvestigationsUiState(
    val allInvestigations: List<Investigation> = emptyList(),
    val filteredInvestigations: List<Investigation> = emptyList(),
    val activeFilter: InvestigationStatus? = null,
    val selectedInvestigationId: String? = null,
    val detail: InvestigationDetail = InvestigationDetail.None
) {
    /** L'enquête mise en avant : le détail s'il est arrivé, sinon son résumé. */
    val featuredInvestigation: Investigation?
        get() {
            val summary = featured(allInvestigations, filteredInvestigations, selectedInvestigationId)
            val loaded = (detail as? InvestigationDetail.Loaded)?.investigation
            return loaded?.takeIf { it.id == summary?.id } ?: summary
        }

    fun count(status: InvestigationStatus): Int = allInvestigations.count { it.status == status }
}

private fun featured(all: List<Investigation>, filtered: List<Investigation>, selectedId: String?): Investigation? =
    all.firstOrNull { it.id == selectedId } ?: filtered.firstOrNull() ?: all.firstOrNull()

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InvestigationsViewModel @Inject constructor(
    sessionRepository: KexSessionRepository,
    private val investigationRepository: InvestigationRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow<InvestigationStatus?>(null)
    private val selectedIdFlow = MutableStateFlow<String?>(null)
    private val refreshTick = MutableStateFlow(0)

    private val environment = sessionRepository.preferences
        .map { it.environment }
        .distinctUntilChanged()

    private val selection: Flow<InvestigationsUiState> = combine(
        combine(environment, refreshTick) { env, _ -> env }
            .flatMapLatest { env -> investigationRepository.observeInvestigations(env) },
        filterFlow,
        selectedIdFlow
    ) { list, filter, selectedId ->
        InvestigationsUiState(
            allInvestigations = list,
            filteredInvestigations = if (filter == null) list else list.filter { it.status == filter },
            activeFilter = filter,
            selectedInvestigationId = selectedId
        )
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    private val detail: Flow<InvestigationDetail> = combine(
        selection.map { it.featuredInvestigation?.id }.distinctUntilChanged(),
        refreshTick
    ) { id, _ -> id }.flatMapLatest { id ->
        if (id == null) {
            flowOf(InvestigationDetail.None)
        } else {
            investigationRepository.observeInvestigation(id)
                .map { found -> found?.let(InvestigationDetail::Loaded) ?: InvestigationDetail.Unavailable }
                .onStart { emit(InvestigationDetail.Loading) }
        }
    }

    val state: StateFlow<InvestigationsUiState> = combine(selection, detail) { selected, loaded ->
        selected.copy(detail = loaded)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = InvestigationsUiState()
    )

    fun selectFilter(status: InvestigationStatus?) {
        filterFlow.value = status
    }

    fun selectInvestigation(id: String) {
        selectedIdFlow.value = id
    }

    fun run(investigationId: String) {
        viewModelScope.launch {
            investigationRepository.retryInvestigation(investigationId)
            refreshTick.update { it + 1 }
        }
    }
}
