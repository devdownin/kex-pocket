package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.ProcessCounts
import com.kex.pocket.core.model.ProcessState
import com.kex.pocket.core.model.ProcessTile

/** Fenêtre de l'axe des alertes : la même partout, pour comparer deux écrans d'un coup d'œil. */
const val LANE_WINDOW_MS: Long = 24 * 60 * 60 * 1_000L

/** La part de chaque état parmi les processus surveillés, avec les comptes écrits dessous. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProcessStateBar(
    counts: ProcessCounts,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val present = ProcessState.entries.filter { counts.of(it) > 0 }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            present.forEach { state ->
                Box(
                    modifier = Modifier
                        .weight(counts.of(state).toFloat())
                        .height(12.dp)
                        .background(state.signal().color(colors))
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            present.forEach { state ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    SignalIcon(signal = state.signal(), contentDescription = null, size = 14.dp)
                    Text(
                        text = "${counts.of(state)} ${state.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                }
            }
        }
    }
}

/** Une tuile par processus : état, nom, retard, derniers cycles. Elle ne s'ouvre que s'il y a quelque chose derrière. */
@Composable
fun ProcessTileCard(
    tile: ProcessTile,
    onOpen: (ProcessTile) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val signal = tile.state.signal()
    val shape = RoundedCornerShape(8.dp)
    val delay = KexTimeFormat.delay(tile.delayMillis)
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, if (tile.state == ProcessState.OK) colors.outline else signal.color(colors), shape)
            .then(
                if (tile.alertId != null || tile.history.isNotEmpty()) {
                    Modifier.clickable(onClickLabel = "Ouvrir le détail") { onOpen(tile) }
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${tile.name}, ${tile.state.label}, $delay"
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SignalIcon(signal = signal, contentDescription = null, size = 14.dp)
            Text(
                text = tile.name,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfacePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = delay,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = colors.onSurfaceSecondary,
            maxLines = 1
        )
        if (tile.history.isNotEmpty()) {
            HistoryStrip(points = tile.history.takeLast(TILE_CYCLES), modifier = Modifier.height(10.dp))
        }
    }
}

private const val TILE_CYCLES = 12

/** Position d'une alerte sur l'axe, en fractions de 0 (il y a 24 h) à 1 (le relevé). */
data class LaneSpan(val start: Float, val end: Float, val startsBefore: Boolean)

/**
 * @return `null` quand une borne manque ou que l'alerte est sortie de la fenêtre : mieux vaut un
 *   couloir vide qu'une barre placée au hasard
 */
fun laneSpan(firstSeenEpochMs: Long?, lastSeenEpochMs: Long?, nowEpochMs: Long): LaneSpan? {
    val first = firstSeenEpochMs ?: return null
    val last = (lastSeenEpochMs ?: return null).coerceAtMost(nowEpochMs)
    val from = nowEpochMs - LANE_WINDOW_MS
    if (last < from || first > last) return null
    fun fraction(at: Long) = ((at - from).toDouble() / LANE_WINDOW_MS).toFloat().coerceIn(0f, 1f)
    return LaneSpan(start = fraction(first), end = fraction(last), startsBefore = first < from)
}

/** Le couloir d'une alerte : de sa première à sa dernière observation, sur 24 h. */
@Composable
fun AlertLane(
    signal: KexSignal,
    firstSeenEpochMs: Long?,
    lastSeenEpochMs: Long?,
    nowEpochMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val accent = signal.color(colors)
    val span = laneSpan(firstSeenEpochMs, lastSeenEpochMs, nowEpochMs)
    val description = when {
        firstSeenEpochMs == null || lastSeenEpochMs == null -> "Dates de l'alerte non fournies"
        span == null -> "Alerte hors de la fenêtre de 24 heures"
        else -> "Vue pour la première fois il y a ${KexTimeFormat.duration(nowEpochMs - firstSeenEpochMs)}, " +
            "pour la dernière il y a ${KexTimeFormat.duration(nowEpochMs - lastSeenEpochMs)}"
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .semantics { contentDescription = description }
    ) {
        val radius = CornerRadius(4.dp.toPx())
        drawRoundRect(color = colors.outline.copy(alpha = 0.55f), cornerRadius = radius)
        listOf(0.25f, 0.5f, 0.75f).forEach { tick ->
            drawLine(
                color = colors.background,
                start = Offset(size.width * tick, 0f),
                end = Offset(size.width * tick, size.height),
                strokeWidth = 1.dp.toPx()
            )
        }
        if (span != null) {
            val minWidth = 6.dp.toPx()
            val width = ((span.end - span.start) * size.width).coerceAtLeast(minWidth)
            val left = (span.end * size.width - width).coerceAtLeast(0f)
            drawRoundRect(
                color = accent,
                topLeft = Offset(left, 0f),
                size = Size(width, size.height),
                // Bord droit franc à gauche : l'alerte a commencé avant la fenêtre.
                cornerRadius = if (span.startsBefore) CornerRadius.Zero else radius
            )
        }
    }
}

/** L'échelle des couloirs, écrite une seule fois ; le bord droit est l'heure du relevé, pas « maintenant ». */
@Composable
fun AlertLaneAxis(
    nowEpochMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        listOf("−24 h", "−12 h", "relevé ${KexTimeFormat.clock(nowEpochMs)}").forEach { label ->
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary)
        }
    }
}

/** Une alerte en deux lignes : état, titre, ce qu'on sait d'elle, puis son couloir. */
@Composable
fun AlertRow(
    severity: IncidentSeverity,
    title: String,
    details: String,
    needsDecision: Boolean,
    firstSeenEpochMs: Long?,
    lastSeenEpochMs: Long?,
    nowEpochMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isResolved: Boolean = false
) {
    val colors = LocalKexColors.current
    val signal = if (isResolved) KexSignal.OK else severity.signal()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SignalIcon(signal = signal, contentDescription = if (isResolved) "résolu" else severity.label.lowercase())
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (needsDecision) {
                Text(
                    text = "À décider",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.amber
                )
            }
        }
        Text(
            text = details,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        AlertLane(
            signal = signal,
            firstSeenEpochMs = firstSeenEpochMs,
            lastSeenEpochMs = lastSeenEpochMs,
            nowEpochMs = nowEpochMs
        )
    }
}
