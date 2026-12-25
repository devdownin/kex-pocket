package com.kex.pocket.feature.actions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.AuditEntry

@Composable
internal fun AuditDialog(entries: List<AuditEntry>, onDismiss: () -> Unit) {
    val colors = LocalKexColors.current
    AlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text("Journal d'audit serveur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.take(8).forEach { entry ->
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
            TextButton(onClick = { onDismiss() }) {
                Text("Fermer")
            }
        }
    )
}
