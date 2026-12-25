package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.KexColorTokens
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.ProcessState

/** Les quatre états de l'app : une forme et une couleur chacun, pour rester lisibles sans la couleur. */
enum class KexSignal(val icon: ImageVector) {
    ERROR(Icons.Default.Cancel),
    WARNING(Icons.Default.Warning),
    UNKNOWN(Icons.AutoMirrored.Filled.Help),
    OK(Icons.Default.CheckCircle);

    fun color(colors: KexColorTokens): Color = when (this) {
        ERROR -> colors.crimson
        WARNING -> colors.amber
        UNKNOWN -> colors.slate
        OK -> colors.emerald
    }
}

fun ProcessState.signal(): KexSignal = when (this) {
    ProcessState.ERROR -> KexSignal.ERROR
    ProcessState.WARNING -> KexSignal.WARNING
    ProcessState.UNKNOWN -> KexSignal.UNKNOWN
    ProcessState.OK -> KexSignal.OK
}

fun IncidentSeverity.signal(): KexSignal = when (this) {
    IncidentSeverity.P1 -> KexSignal.ERROR
    IncidentSeverity.P2 -> KexSignal.WARNING
    IncidentSeverity.P3 -> KexSignal.UNKNOWN
    IncidentSeverity.P4 -> KexSignal.OK
}

@Composable
fun SignalIcon(
    signal: KexSignal,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp
) {
    Icon(
        imageVector = signal.icon,
        contentDescription = contentDescription,
        tint = signal.color(LocalKexColors.current),
        modifier = modifier.size(size)
    )
}
