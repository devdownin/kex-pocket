package com.kex.pocket.feature.actions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.ApprovalPanel
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.theme.KexMonoFamily
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.security.BiometricAuthenticator

@Composable
fun ActionsScreen(
    biometricAuthenticator: BiometricAuthenticator,
    viewModel: ActionsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalKexColors.current
    val context = LocalContext.current
    var showAuditDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Actions & Validations · ${state.pendingActions.size} en attente",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary
                )
                TextButton(onClick = { showAuditDialog = true }) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.cyan)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Audit (${state.auditEntries.size})", color = colors.cyan)
                }
            }
        }

        state.feedbackBanner?.let { banner ->
            item {
                KexGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = colors.cyan,
                    onClick = viewModel::clearFeedback
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                }
            }
        }

        if (state.pendingActions.isEmpty()) {
            item {
                EmptyState(
                    title = "Aucune décision en attente",
                    message = "Toutes les recommandations de l'agent ont été traitées."
                )
            }
        } else {
            items(state.pendingActions, key = { it.id }) { action ->
                val (canApprove, disabledReason) = viewModel.evaluateCanApprove(action)
                ApprovalPanel(
                    action = action,
                    canApprove = canApprove,
                    disabledReason = disabledReason,
                    onApproveClick = { viewModel.requestApprove(action) },
                    onRejectClick = { viewModel.reject(action) },
                    showRiskGauge = true
                )
            }
        }

        if (state.recentActions.isNotEmpty()) {
            item {
                Text(
                    text = "CYCLE DE VIE DES ACTIONS RÉCENTES",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(state.recentActions, key = { it.id }) { action ->
                ApprovalPanel(
                    action = action,
                    canApprove = false,
                    disabledReason = null,
                    onApproveClick = {},
                    onRejectClick = {},
                    showRiskGauge = false
                )
            }
        }
    }

    // Confirmation + BiometricPrompt Dialog
    state.pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirmation,
            title = { Text("Confirmation d'exécution sécurisée") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pending.action.title, style = MaterialTheme.typography.titleMedium)
                    Text("Environnement : ${pending.action.environment.displayName}", style = MaterialTheme.typography.bodySmall)
                    Text("Cible : ${pending.action.targetComponent}", style = MaterialTheme.typography.bodySmall)
                    Text("Risque : ${pending.action.risk.label} ${pending.action.riskSubtitle}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Idempotency-Key : ${pending.idempotencyKey}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = KexMonoFamily),
                        color = colors.cyan
                    )
                    if (pending.requiresBiometric) {
                        Text(
                            text = "Authentification biométrique Android requise avant soumission serveur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.amber
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val activity = context as? FragmentActivity
                        if (pending.requiresBiometric) {
                            if (activity != null) {
                                biometricAuthenticator.authenticate(
                                    activity = activity,
                                    title = "Validation ${pending.action.code}",
                                    subtitle = "${pending.action.environment.displayName} · ${pending.action.title}",
                                    onSuccess = { viewModel.confirmApproved(biometricVerified = true) },
                                    onError = { viewModel.dismissConfirmation() },
                                    allowFallbackWithoutBiometrics = !pending.action.environment.isProduction
                                )
                            } else {
                                viewModel.dismissConfirmation()
                            }
                        } else {
                            viewModel.confirmApproved(biometricVerified = false)
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.emerald,
                        contentColor = Color(0xFF03150E)
                    )
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Signer & Exécuter", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConfirmation) {
                    Text("Annuler")
                }
            }
        )
    }

    // Audit Log Modal Dialog
    if (showAuditDialog) {
        AlertDialog(
            onDismissRequest = { showAuditDialog = false },
            title = { Text("Journal d'audit serveur") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.auditEntries.take(8).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceElevated)
                                .border(
                                    1.dp,
                                    (if (entry.isSuccess) colors.emerald else colors.crimson).copy(alpha = 0.45f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(8.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isSuccess) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                contentDescription = null,
                                tint = if (entry.isSuccess) colors.emerald else colors.crimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.timestampLabel} · ${entry.actionCode} · ${entry.actor}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceSecondary
                                )
                                Text(
                                    text = entry.command,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurfacePrimary
                                )
                                Text(
                                    text = entry.outcome,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.isSuccess) colors.emerald else colors.crimson
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAuditDialog = false }) {
                    Text("Fermer")
                }
            }
        )
    }
}
