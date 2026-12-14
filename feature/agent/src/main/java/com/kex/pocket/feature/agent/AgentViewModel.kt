package com.kex.pocket.feature.agent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.AgentContextBanner
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.QuickPrompt
import com.kex.pocket.data.AgentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AgentUiState(
    val contextBanner: AgentContextBanner = AgentContextBanner(
        entityId = "INC-204",
        title = "Agent Kex-anHarness — Investigation #204",
        agentState = AgentState.INVESTIGATING,
        activeSkill = "KafkaDiagnosisSkill",
        mcpTools = emptyList()
    ),
    val messages: List<AgentMessage> = emptyList(),
    val quickPrompts: List<QuickPrompt> = emptyList()
)

@HiltViewModel
class AgentViewModel @Inject constructor(
    private val agentRepository: AgentRepository
) : ViewModel() {

    val state: StateFlow<AgentUiState> = combine(
        agentRepository.activeContext,
        agentRepository.messages,
        agentRepository.quickPrompts
    ) { banner, msgs, prompts ->
        AgentUiState(banner, msgs, prompts)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AgentUiState()
    )

    fun focusEntity(entityId: String) {
        viewModelScope.launch {
            agentRepository.focusOnEntity(entityId)
        }
    }

    fun sendPrompt(text: String) {
        viewModelScope.launch {
            agentRepository.sendPrompt(text)
        }
    }
}
