package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.KexColorTokens
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.HistoryPoint
import com.kex.pocket.core.model.ProcessState

/** Hauteur d'une barre : plus l'état est grave, plus elle est haute, pour se lire sans la couleur. */
private fun ProcessState.barHeight(): Float = when (this) {
    ProcessState.ERROR -> 1f
    ProcessState.WARNING -> 0.65f
    ProcessState.OK -> 0.35f
    ProcessState.UNKNOWN -> 1f
}

/** Une colonne par cycle ; « sans mesure » est creux et un cycle qui n'a pas relevé le processus un simple trait. */
private fun DrawScope.drawCycle(state: ProcessState?, left: Float, width: Float, colors: KexColorTokens) {
    when (state) {
        null -> drawLine(
            color = colors.outline,
            start = Offset(left, size.height - 1.dp.toPx() / 2),
            end = Offset(left + width, size.height - 1.dp.toPx() / 2),
            strokeWidth = 1.dp.toPx()
        )
        ProcessState.UNKNOWN -> {
            val stroke = 1.dp.toPx()
            drawRect(
                color = colors.slate,
                topLeft = Offset(left + stroke / 2, stroke / 2),
                size = Size((width - stroke).coerceAtLeast(0f), size.height - stroke),
                style = Stroke(stroke)
            )
        }
        else -> {
            val height = size.height * state.barHeight()
            drawRect(
                color = state.signal().color(colors),
                topLeft = Offset(left, size.height - height),
                size = Size(width, height)
            )
        }
    }
}

/** L'état d'un processus, cycle après cycle, du plus ancien au plus récent. */
@Composable
fun HistoryStrip(
    points: List<HistoryPoint>,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val description = historySummary(points)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
    ) {
        if (points.isEmpty()) return@Canvas
        val gap = 2.dp.toPx()
        val width = (size.width - gap * (points.size - 1)) / points.size
        points.forEachIndexed { index, point -> drawCycle(point.state, index * (width + gap), width, colors) }
    }
}

/** Ce que la bande dit à un lecteur d'écran : le compte de chaque état, trous compris. */
fun historySummary(points: List<HistoryPoint>): String {
    val counted = ProcessState.entries.mapNotNull { state ->
        points.count { it.state == state }.takeIf { it > 0 }?.let { "$it ${state.label}" }
    }
    val missed = points.count { it.state == null }.takeIf { it > 0 }?.let { "$it sans relevé" }
    return "${points.size} derniers cycles : ${(counted + listOfNotNull(missed)).joinToString()}"
}

/** Les morceaux continus de la courbe : un retard absent coupe la ligne, il ne la fait pas tomber à zéro. */
fun delaySegments(points: List<HistoryPoint>): List<List<IndexedValue<Long>>> {
    val segments = mutableListOf<MutableList<IndexedValue<Long>>>()
    var previous = -2
    points.forEachIndexed { index, point ->
        val delay = point.delayMillis ?: return@forEachIndexed
        if (index != previous + 1) segments.add(mutableListOf())
        segments.last().add(IndexedValue(index, delay.coerceAtLeast(0)))
        previous = index
    }
    return segments
}

/** Le retard sur les mêmes colonnes que la bande d'états, de zéro au plus grand retard observé. */
@Composable
fun DelayCurve(
    points: List<HistoryPoint>,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val segments = delaySegments(points)
    val max = segments.flatten().maxOfOrNull { it.value }
    if (max == null) {
        Text(
            text = "Retard non mesuré sur ces cycles.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary,
            modifier = modifier
        )
        return
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (max == 0L) "Retard : aucun sur ces cycles" else "Retard, au plus ${KexTimeFormat.duration(max)}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceSecondary
        )
        val description = "Dernier retard mesuré : ${KexTimeFormat.delay(segments.last().last().value)}"
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .semantics { contentDescription = description }
        ) {
            val column = size.width / points.size
            val inset = 4.dp.toPx()
            fun place(point: IndexedValue<Long>) = Offset(
                x = column * (point.index + 0.5f),
                y = size.height - inset - (size.height - 2 * inset) * (point.value.toFloat() / max.coerceAtLeast(1))
            )
            drawLine(colors.outline, Offset(0f, size.height - inset), Offset(size.width, size.height - inset), 1.dp.toPx())
            segments.forEach { segment ->
                val path = Path()
                segment.map(::place).forEachIndexed { index, at -> if (index == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y) }
                drawPath(path, colors.cyan, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                // Une mesure isolée n'a pas de ligne : sans son point, elle disparaîtrait.
                if (segment.size == 1) drawCircle(colors.cyan, 2.dp.toPx(), place(segment.first()))
            }
            drawCircle(colors.cyan, inset, place(segments.last().last()))
        }
    }
}

/** L'historique d'un processus en grand : états, retard, bornes de temps et légende. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProcessHistoryChart(
    points: List<HistoryPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val colors = LocalKexColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HistoryStrip(points = points, modifier = Modifier.height(32.dp))
        DelayCurve(points = points)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(points.first(), points.last()).forEach {
                Text(
                    text = KexTimeFormat.clock(it.atEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceSecondary
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            points.map { it.state }.distinct().sortedBy { it?.ordinal ?: Int.MAX_VALUE }.forEach { state ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Canvas(modifier = Modifier.size(width = 8.dp, height = 12.dp)) { drawCycle(state, 0f, size.width, colors) }
                    Text(
                        text = "${points.count { it.state == state }} ${state?.label ?: "sans relevé"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                }
            }
        }
    }
}
