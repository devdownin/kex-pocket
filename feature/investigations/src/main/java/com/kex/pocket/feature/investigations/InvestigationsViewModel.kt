package com.kex.pocket.feature.investigations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.data.InvestigationRepository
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InvestigationsUiState(
    val allInvestigations: List<Investigation> = emptyList(),
    val filteredInvestigations: List<Investigation> = emptyList(),
    val activeFilter: InvestigationStatus? = null,
    val selectedInvestigationId: String? = null,
    val runningCount: Int = 0,
    val completedCount: Int = 42
) {
    val featuredInvestigation: Investigation?
        get() = allInvestigations.firstOrNull { it.id == selectedInvestigationId }
            ?: filteredInvestigations.firstOrNull()
            ?: allInvestigations.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InvestigationsViewModel @Inject constructor(
    sessionRepository: KexSessionRepository,
    private val investigationRepository: InvestigationRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow<InvestigationStatus?>(null)
    private val selectedIdFlow = MutableStateFlow<String?>("INV-1042")

    private val envInvestigations = sessionRepository.preferences
        .map { it.environment }
        .distinctUntilChanged()
        .flatMapLatest { env ->
            investigationRepository.observeInvestigations(env)
        }

    val state: StateFlow<InvestigationsUiState> = combine(
        envInvestigations,
        filterFlow,
        selectedIdFlow
    ) { list, filter, selectedId ->
        val filtered = if (filter == null) list else list.filter { it.status == filter }
        InvestigationsUiState(
            allInvestigations = list,
            filteredInvestigations = filtered,
            activeFilter = filter,
            selectedInvestigationId = selectedId,
            runningCount = list.count {
                it.status == InvestigationStatus.RUNNING ||
                    it.status == InvestigationStatus.QUEUED ||
                    it.status == InvestigationStatus.WAITING_APPROVAL
            },
            completedCount = 41 + list.count { it.status == InvestigationStatus.COMPLETED }
        )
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

    fun retry(investigationId: String) {
        viewModelScope.launch {
            investigationRepository.retryInvestigation(investigationId)
        }
    }
}
