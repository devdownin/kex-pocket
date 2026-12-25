package com.kex.pocket.feature.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.riskLabel
import com.kex.pocket.core.designsystem.format.rememberNowEpochMs
import com.kex.pocket.core.designsystem.theme.KexMonoFamily
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.security.BiometricAuthenticator

@Composable
fun ActionsScreen(
    biometricAuthenticator: BiometricAuthenticator,
    viewModel: ActionsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by rememberNowEpochMs()
    var showAuditDialog by remember { mutableStateOf(false) }

    ActionsContent(
        state = state,
        nowEpochMs = now,
        evaluateCanApprove = viewModel::evaluateCanApprove,
        onApprove = viewModel::requestApprove,
        onReject = viewModel::reject,
        onClearFeedback = viewModel::clearFeedback,
        onOpenAudit = { showAuditDialog = true }
    )

    state.pendingConfirmation?.let { pending ->
        ConfirmationDialog(
            pending = pending,
            biometricAuthenticator = biometricAuthenticator,
            onConfirm = viewModel::confirmApproved,
            onDismiss = viewModel::dismissConfirmation
        )
    }

    if (showAuditDialog) {
        AuditDialog(entries = state.auditEntries, onDismiss = { showAuditDialog = false })
    }
}

@Composable
private fun ConfirmationDialog(
    pending: PendingApprovalConfirmation,
    biometricAuthenticator: BiometricAuthenticator,
    onConfirm: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalKexColors.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirmation d'exécution sécurisée") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(pending.action.title, style = MaterialTheme.typography.titleMedium)
                Text("Environnement : ${pending.action.environment.displayName}", style = MaterialTheme.typography.bodySmall)
                Text("Cible : ${pending.action.targetComponent}", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Risque : ${riskLabel(pending.action.riskLevel, pending.action.risk)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Clé d'idempotence : ${pending.idempotencyKey}",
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
                                onSuccess = { onConfirm(true) },
                                onError = { onDismiss() },
                                allowFallbackWithoutBiometrics = !pending.action.environment.isProduction
                            )
                        } else {
                            onDismiss()
                        }
                    } else {
                        onConfirm(false)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.emerald,
                    contentColor = colors.onAccent
                )
            ) {
                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Signer & Exécuter", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}

