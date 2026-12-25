package com.kex.pocket.feature.supervision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicLag
import com.kex.pocket.core.model.TopicSummary
import com.kex.pocket.data.KafkaRepository
import com.kex.pocket.data.KexSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * @param catalog `null` tant que la liste n'est pas lue
 * @param lag le relevé du topic ouvert ; `null` pendant sa lecture
 * @param trends par groupe ; une valeur `null` est une lecture en cours
 */
data class TopicsUiState(
    val catalog: TopicCatalog? = null,
    val query: String = "",
    val openTopic: String? = null,
    val lag: TopicLag? = null,
    val trends: Map<String, LagTrend?> = emptyMap()
) {
    /** Les topics non mesurés ferment la marche, sans passer pour vides. */
    val visibleTopics: List<TopicSummary>
        get() = catalog?.topics.orEmpty()
            .filter { it.name.contains(query.trim(), ignoreCase = true) }
            .sortedWith(compareBy({ -(it.records ?: -1L) }, { it.name }))
}

/** Chaque lecture coûte un appel d'outil au serveur : une à la fois, et seulement ce qui est ouvert. */
@HiltViewModel
class TopicsViewModel @Inject constructor(
    private val sessionRepository: KexSessionRepository,
    private val kafkaRepository: KafkaRepository
) : ViewModel() {

    private val _state = MutableStateFlow(TopicsUiState())
    val state: StateFlow<TopicsUiState> = _state.asStateFlow()
    private var catalogJob: Job? = null

    /** Toutes les lectures du topic ouvert : fermer le topic les abandonne ensemble. */
    private var topicReads = Job()
    private val oneAtATime = Mutex()

    override fun onCleared() = topicReads.cancel()

    init {
        viewModelScope.launch {
            sessionRepository.preferences.map { it.environment }.distinctUntilChanged().collectLatest { load() }
        }
    }

    fun refresh() = load()

    private fun load() {
        topicReads.cancel()
        catalogJob?.cancel()
        _state.update { TopicsUiState(query = it.query) }
        catalogJob = viewModelScope.launch {
            val environment = sessionRepository.preferences.first().environment
            val catalog = kafkaRepository.topics(environment)
            _state.update { it.copy(catalog = catalog) }
        }
    }

    fun search(query: String) = _state.update { it.copy(query = query) }

    fun toggleTopic(topic: String) {
        topicReads.cancel()
        topicReads = Job()
        val closing = _state.value.openTopic == topic
        _state.update { it.copy(openTopic = topic.takeUnless { closing }, lag = null, trends = emptyMap()) }
        if (closing) return
        viewModelScope.launch(topicReads) {
            val lag = oneAtATime.withLock { kafkaRepository.topicLag(topic) }
            _state.update { it.copy(lag = lag) }
        }
    }

    fun loadTrend(groupId: String) {
        val topic = _state.value.openTopic ?: return
        _state.update { it.copy(trends = it.trends + (groupId to null)) }
        viewModelScope.launch(topicReads) {
            val trend = oneAtATime.withLock { kafkaRepository.lagTrend(topic, groupId) }
            _state.update { it.copy(trends = it.trends + (groupId to trend)) }
        }
    }
}
