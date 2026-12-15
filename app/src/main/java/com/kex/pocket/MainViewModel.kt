package com.kex.pocket

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.database.UserPreferences
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.IncidentStatus
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.NotificationEntry
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.data.ActionRepository
import com.kex.pocket.data.IncidentRepository
import com.kex.pocket.data.InvestigationRepository
import com.kex.pocket.data.KexSessionRepository
import com.kex.pocket.data.NotificationRepository
import com.kex.pocket.domain.FreshnessEvaluator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppChromeState(
    val preferences: UserPreferences = UserPreferences(),
    val connectionState: ConnectionState = ConnectionState.LIVE,
    val freshnessLabel: String = "SSE · Live",
    val isStale: Boolean = false,
    val openCriticalIncidentsBadge: Int = 0,
    val runningInvestigationsBadge: Int = 0,
    val pendingActionsBadge: Int = 0,
    val unreadNotificationsCount: Int = 0,
    val notifications: List<NotificationEntry> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    private val sessionRepository: KexSessionRepository,
    incidentRepository: IncidentRepository,
    investigationRepository: InvestigationRepository,
    actionRepository: ActionRepository,
    private val notificationRepository: NotificationRepository
) : ViewModel() {

    private val freshnessEvaluator = FreshnessEvaluator()

    private val envBadges = sessionRepository.preferences
        .map { it.environment }
        .distinctUntilChanged()
        .flatMapLatest { env ->
            combine(
                incidentRepository.observeIncidents(env),
                investigationRepository.observeInvestigations(env),
                actionRepository.observeActions(env)
            ) { incidents, investigations, actions ->
                Triple(
                    incidents.count { (it.severity == IncidentSeverity.P1 || it.severity == IncidentSeverity.P2) && it.status != IncidentStatus.RESOLVED },
                    investigations.count { it.status == InvestigationStatus.RUNNING },
                    actions.count { it.lifecycle.isPendingDecision }
                )
            }
        }

    val state: StateFlow<AppChromeState> = combine(
        sessionRepository.preferences,
        sessionRepository.connectionState,
        sessionRepository.lastSyncedEpochMs,
        envBadges,
        notificationRepository.notifications
    ) { prefs, conn, lastSync, badges, notifs ->
        val freshness = freshnessEvaluator.evaluate(lastSync, System.currentTimeMillis(), conn)
        AppChromeState(
            preferences = prefs,
            connectionState = conn,
            freshnessLabel = freshness.displayLabel,
            isStale = freshness.isStale,
            openCriticalIncidentsBadge = badges.first,
            runningInvestigationsBadge = badges.second,
            pendingActionsBadge = badges.third,
            unreadNotificationsCount = notifs.count { !it.isRead },
            notifications = notifs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppChromeState()
    )

    fun selectEnvironment(environment: KexEnvironment) {
        viewModelScope.launch { sessionRepository.selectEnvironment(environment) }
    }

    fun toggleTheme(darkTheme: Boolean) {
        viewModelScope.launch { sessionRepository.setDarkTheme(darkTheme) }
    }

    fun toggleOfflineSimulation(offline: Boolean) {
        viewModelScope.launch { sessionRepository.setSimulatedOffline(offline) }
    }

    fun saveApiKey(apiKey: String) {
        viewModelScope.launch { sessionRepository.setApiKey(apiKey) }
    }

    fun selectRole(role: UserRole) {
        viewModelScope.launch { sessionRepository.setUserRole(role) }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { notificationRepository.markAsRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { notificationRepository.markAllRead() }
    }
}
