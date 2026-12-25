package com.kex.pocket.feature.supervision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.PerformanceReading
import com.kex.pocket.data.KexSessionRepository
import com.kex.pocket.data.SupervisionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PerformanceViewModel @Inject constructor(
    sessionRepository: KexSessionRepository,
    private val supervisionRepository: SupervisionRepository
) : ViewModel() {

    private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** `null` pendant une lecture : l'ancien relevé ne reste pas affiché sous un nouvel environnement. */
    val state: StateFlow<PerformanceReading?> = combine(
        sessionRepository.preferences.map { it.environment }.distinctUntilChanged(),
        refreshes.onStart { emit(Unit) }
    ) { environment, _ -> environment }
        .flatMapLatest { environment ->
            flow {
                emit(null)
                emit(supervisionRepository.agentPerformance(environment))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    fun refresh() {
        refreshes.tryEmit(Unit)
    }
}
