package com.kex.pocket.feature.actions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.AuditEntry
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.RejectionCategory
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    val pendingRejection: ActionProposal? = null,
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
    private val rejectionFlow = MutableStateFlow<ActionProposal?>(null)
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val inFlightActions = MutableStateFlow<Set<String>>(emptySet())

    private val envActions = sessionRepository.preferences
        .map { it.environment }
        .distinctUntilChanged()
        .flatMapLatest { env ->
            actionRepository.observeActions(env)
        }

    val state: StateFlow<ActionsUiState> = combine(
        envActions,
        actionRepository.observeAuditLog(),
        sessionRepository.preferences,
        sessionRepository.connectionState,
        combine(confirmationFlow, rejectionFlow, feedbackFlow) { c, r, f -> Triple(c, r, f) }
    ) { actions, audit, prefs, conn, (confirm, rejectTarget, feedback) ->
        ActionsUiState(
            pendingActions = actions.filter { it.lifecycle.isPendingDecision },
            recentActions = actions.filter { !it.lifecycle.isPendingDecision },
            auditEntries = audit,
            connectionState = conn,
            userRole = prefs.userRole,
            pendingConfirmation = confirm,
            pendingRejection = rejectTarget,
            feedbackBanner = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ActionsUiState()
    )

    fun evaluateCanApprove(action: ActionProposal): Pair<Boolean, String?> {
        if (action.id in inFlightActions.value) {
            return false to "Soumission déjà en cours pour ${action.code}."
        }
        return when (val result = guard.evaluate(action, state.value.connectionState, state.value.userRole)) {
            is ApprovalGuardResult.Allowed -> true to null
            is ApprovalGuardResult.Blocked -> false to result.reason
        }
    }

    fun requestApprove(action: ActionProposal) {
        if (action.id in inFlightActions.value) {
            feedbackFlow.value = "Soumission déjà en cours pour ${action.code}."
            return
        }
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
        if (pending.requiresBiometric && !biometricVerified) {
            feedbackFlow.value = "Validation biométrique obligatoire pour ${pending.action.code}."
            confirmationFlow.value = null
            return
        }
        if (pending.action.id in inFlightActions.value || !guard.markSubmitted(pending.idempotencyKey)) {
            feedbackFlow.value = "Soumission en double bloquée (${pending.action.code})."
            confirmationFlow.value = null
            return
        }
        confirmationFlow.value = null
        inFlightActions.update { it + pending.action.id }
        viewModelScope.launch {
            try {
                val res = actionRepository.approveAction(
                    actionId = pending.action.id,
                    idempotencyKey = pending.idempotencyKey,
                    biometricVerified = biometricVerified
                )
                feedbackFlow.value = res.fold(
                    onSuccess = {
                        "Action ${pending.action.code} approuvée · Exécution et vérification en cours..."
                    },
                    onFailure = { it.message ?: "Erreur lors de l'approbation." }
                )
            } finally {
                inFlightActions.update { it - pending.action.id }
            }
        }
    }

    fun requestReject(action: ActionProposal) {
        if (action.id in inFlightActions.value) return
        rejectionFlow.value = action
    }

    fun dismissRejection() {
        rejectionFlow.value = null
    }

    fun confirmReject(category: RejectionCategory, note: String = "") {
        val action = rejectionFlow.value ?: return
        rejectionFlow.value = null
        submitRejection(action, category, note.trim().ifBlank { category.label })
    }

    fun reject(action: ActionProposal) {
        submitRejection(action, RejectionCategory.OTHER, "Refusée depuis le cockpit mobile")
    }

    private fun submitRejection(action: ActionProposal, category: RejectionCategory, reason: String) {
        if (action.id in inFlightActions.value) return
        inFlightActions.update { it + action.id }
        viewModelScope.launch {
            try {
                val key = idempotencyKeyGenerator.generate("reject-${action.id.lowercase()}")
                val res = actionRepository.rejectAction(action.id, key, reason, category)
                feedbackFlow.value = res.fold(
                    onSuccess = { "Action ${action.code} refusée (${category.label}) et journalisée." },
                    onFailure = { it.message ?: "Erreur lors du refus." }
                )
            } finally {
                inFlightActions.update { it - action.id }
            }
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }
}
