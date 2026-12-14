package com.kex.pocket.feature.actions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.UserRole
import com.kex.pocket.core.security.IdempotencyKeyGenerator
import com.kex.pocket.data.ActionRepository
import com.kex.pocket.data.KexSessionRepository
import com.kex.pocket.domain.ActionApprovalGuard
import com.kex.pocket.domain.ApprovalGuardResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PendingApprovalConfirmation(
    val action: ActionProposal,
    val idempotencyKey: String,
    val requiresBiometric: Boolean
)

data class ActionsUiState(
    val pendingActions: List<ActionProposal> = emptyList(),
    val recentActions: List<ActionProposal> = emptyList(),
    val auditEntries: List<AuditEntry> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.LIVE,
    val userRole: UserRole = UserRole.SRE_ADMIN,
    val pendingConfirmation: PendingApprovalConfirmation? = null,
    val feedbackBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActionsViewModel @Inject constructor(
    sessionRepository: KexSessionRepository,
    private val actionRepository: ActionRepository,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator
) : ViewModel() {

    private val guard = ActionApprovalGuard()
    private val confirmationFlow = MutableStateFlow<PendingApprovalConfirmation?>(null)
    private val feedbackFlow = MutableStateFlow<String?>(null)

    private val envActions = sessionRepository.preferences.flatMapLatest { prefs ->
        actionRepository.observeActions(prefs.environment)
    }

    val state: StateFlow<ActionsUiState> = combine(
        envActions,
        actionRepository.observeAuditLog(),
        sessionRepository.preferences,
        sessionRepository.connectionState,
        combine(confirmationFlow, feedbackFlow) { c, f -> c to f }
    ) { actions, audit, prefs, conn, (confirm, feedback) ->
        ActionsUiState(
            pendingActions = actions.filter { it.lifecycle.isPendingDecision },
            recentActions = actions.filter { !it.lifecycle.isPendingDecision },
            auditEntries = audit,
            connectionState = conn,
            userRole = prefs.userRole,
            pendingConfirmation = confirm,
            feedbackBanner = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ActionsUiState()
    )

    fun evaluateCanApprove(action: ActionProposal): Pair<Boolean, String?> {
        return when (val result = guard.evaluate(action, state.value.connectionState, state.value.userRole)) {
            is ApprovalGuardResult.Allowed -> true to null
            is ApprovalGuardResult.Blocked -> false to result.reason
        }
    }

    fun requestApprove(action: ActionProposal) {
        when (val result = guard.evaluate(action, state.value.connectionState, state.value.userRole)) {
            is ApprovalGuardResult.Blocked -> {
                feedbackFlow.value = result.reason
            }

            is ApprovalGuardResult.Allowed -> {
                confirmationFlow.value = PendingApprovalConfirmation(
                    action = action,
                    idempotencyKey = idempotencyKeyGenerator.generate(action.id.lowercase()),
                    requiresBiometric = result.requiresBiometric
                )
            }
        }
    }

    fun dismissConfirmation() {
        confirmationFlow.value = null
    }

    fun confirmApproved(biometricVerified: Boolean) {
        val pending = confirmationFlow.value ?: return
        confirmationFlow.value = null
        viewModelScope.launch {
            val res = actionRepository.approveAction(
                actionId = pending.action.id,
                idempotencyKey = pending.idempotencyKey,
                biometricVerified = biometricVerified
            )
            feedbackFlow.value = res.fold(
                onSuccess = { "Action ${pending.action.code} approuvée · Exécution et vérification en cours..." },
                onFailure = { it.message ?: "Erreur lors de l'approbation." }
            )
        }
    }

    fun reject(action: ActionProposal) {
        viewModelScope.launch {
            val key = idempotencyKeyGenerator.generate("reject-${action.id.lowercase()}")
            val res = actionRepository.rejectAction(action.id, key, "Refusée depuis le cockpit mobile")
            feedbackFlow.value = res.fold(
                onSuccess = { "Action ${action.code} refusée et journalisée." },
                onFailure = { it.message ?: "Erreur lors du refus." }
            )
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }
}
