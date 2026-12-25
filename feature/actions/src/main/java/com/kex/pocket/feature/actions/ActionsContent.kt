package com.kex.pocket.feature.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.ApprovalPanel
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.PastDecisionRow
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.ActionProposal

/** Les décisions à prendre en cartes, les passées en lignes : seules les premières attendent un geste. */
@Composable
internal fun ActionsContent(
    state: ActionsUiState,
    nowEpochMs: Long,
    evaluateCanApprove: (ActionProposal) -> Pair<Boolean, String?>,
    onApprove: (ActionProposal) -> Unit,
    onReject: (ActionProposal) -> Unit,
    onClearFeedback: () -> Unit,
    onOpenAudit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "À décider · ${state.pendingActions.size}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfacePrimary
                )
                TextButton(onClick = onOpenAudit) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Audit ${state.auditEntries.size}")
                }
            }
        }
        state.feedbackBanner?.let { banner ->
            item {
                KexGlassCard(modifier = Modifier.fillMaxWidth(), accentColor = colors.cyan, onClick = onClearFeedback) {
                    Text(text = banner, style = MaterialTheme.typography.bodySmall, color = colors.onSurfacePrimary)
                }
            }
        }
        if (state.pendingActions.isEmpty()) {
            item {
                EmptyState(title = "Aucune décision en attente", message = "Rien à approuver au dernier relevé.")
            }
        } else {
            items(state.pendingActions, key = { it.id }) { action ->
                val (canApprove, disabledReason) = evaluateCanApprove(action)
                ApprovalPanel(
                    action = action,
                    nowEpochMs = nowEpochMs,
                    canApprove = canApprove,
                    disabledReason = disabledReason,
                    onApproveClick = { onApprove(action) },
                    onRejectClick = { onReject(action) }
                )
            }
        }
        if (state.recentActions.isNotEmpty()) {
            item { PastDecisions(actions = state.recentActions) }
        }
    }
}

@Composable
private fun PastDecisions(actions: List<ActionProposal>) {
    val colors = LocalKexColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Décisions passées · ${actions.size}",
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurfacePrimary
        )
        Text(
            text = "Jalons : proposée, approuvée, exécutée, vérifiée",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary
        )
        KexGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            Column {
                actions.forEachIndexed { index, action ->
                    if (index > 0) HorizontalDivider(color = colors.outline.copy(alpha = 0.6f))
                    PastDecisionRow(action = action)
                }
            }
        }
    }
}
