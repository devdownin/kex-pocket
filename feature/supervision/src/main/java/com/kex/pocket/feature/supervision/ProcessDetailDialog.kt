package com.kex.pocket.feature.supervision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.ProcessHistoryChart
import com.kex.pocket.core.designsystem.components.SignalIcon
import com.kex.pocket.core.designsystem.components.signal
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.ProcessTile

@Composable
internal fun ProcessDetailDialog(
    tile: ProcessTile,
    onOpenIncident: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = tile.name, style = MaterialTheme.typography.titleMedium) },
        text = { ProcessDetail(tile = tile, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            tile.alertId?.let { alertId ->
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenIncident(alertId)
                    }
                ) { Text("Ouvrir l'alerte") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fermer") } }
    )
}

/** L'état courant puis les derniers cycles ; le contenu du dialogue, isolé pour être capturé seul. */
@Composable
internal fun ProcessDetail(tile: ProcessTile, modifier: Modifier = Modifier) {
    val colors = LocalKexColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SignalIcon(signal = tile.state.signal(), contentDescription = null)
            Text(
                text = "${tile.state.label} · ${KexTimeFormat.delay(tile.delayMillis)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfacePrimary
            )
        }
        ProcessHistoryChart(points = tile.history)
    }
}
