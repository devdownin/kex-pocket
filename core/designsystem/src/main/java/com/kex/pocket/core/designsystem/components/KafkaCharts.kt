package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.GroupLag
import com.kex.pocket.core.model.LagTrend
import com.kex.pocket.core.model.LagVerdict
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.absoluteValue

fun LagVerdict.signal(): KexSignal = when (this) {
    LagVerdict.STALLED -> KexSignal.ERROR
    LagVerdict.BEHIND -> KexSignal.WARNING
    LagVerdict.PARTIAL, LagVerdict.AHEAD, LagVerdict.UNKNOWN -> KexSignal.UNKNOWN
    LagVerdict.CAUGHT_UP -> KexSignal.OK
}

/** « 12 418 902 » : un ordre de grandeur se lit aux groupes de chiffres. */
fun countLabel(value: Long): String = NumberFormat.getIntegerInstance(Locale.FRANCE).format(value)

/** @return `null` sans mesure ou sans échelle : pas de barre, plutôt qu'une barre vide qui dirait zéro */
fun barFraction(value: Long?, max: Long?): Float? =
    if (value == null || max == null || max <= 0) null else (value.toDouble() / max).toFloat().coerceIn(0f, 1f)

@Composable
fun MagnitudeBar(
    fraction: Float?,
    color: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(shape)
            .background(LocalKexColors.current.outline.copy(alpha = if (fraction == null) 0.25f else 0.55f))
    ) {
        if (fraction != null && fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceAtLeast(MIN_VISIBLE_FRACTION))
                    .background(color, shape)
            )
        }
    }
}

/** Un groupe : verdict de l'outil, lag rapporté au plus en retard du topic, et l'explication fournie. */
@Composable
fun GroupLagRow(
    group: GroupLag,
    maxLag: Long?,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val signal = group.verdict.signal()
    val lag = group.recordLag?.let { "${countLabel(it)} messages" } ?: "lag non mesuré"
    val age = group.lagMillis?.takeIf { it > 0 }?.let(KexTimeFormat::duration)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SignalIcon(signal = signal, contentDescription = null)
            Text(
                text = group.groupId,
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfacePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(text = group.verdict.label, style = MaterialTheme.typography.labelMedium, color = signal.color(colors))
        }
        MagnitudeBar(fraction = barFraction(group.recordLag, maxLag), color = signal.color(colors))
        Text(
            text = listOfNotNull(lag, age).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary
        )
        group.explanation?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceSecondary)
        }
    }
}

/** Le lag monte ou descend, et pourquoi : débit produit contre débit consommé, à la même échelle. */
@Composable
fun LagTrendView(
    trend: LagTrend,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    trend.unavailable?.let {
        Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceSecondary, modifier = modifier)
        return
    }
    val max = listOfNotNull(trend.producedPerSecond, trend.consumedPerSecond).maxOrNull()?.takeIf { it > 0 }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = trendLabel(trend),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfacePrimary
        )
        listOf(
            Triple("Produit", trend.producedPerSecond, colors.indigo),
            Triple("Consommé", trend.consumedPerSecond, colors.cyan)
        ).forEach { (label, rate, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceSecondary,
                    modifier = Modifier.width(76.dp)
                )
                MagnitudeBar(
                    fraction = if (rate == null || max == null) null else (rate / max).toFloat(),
                    color = color,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = rate?.let(::rateLabel) ?: "—",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfacePrimary
                )
            }
        }
    }
}

fun trendLabel(trend: LagTrend): String {
    val since = trend.sinceEpochMs?.let { " depuis ${KexTimeFormat.clock(it)}" }.orEmpty()
    val change = trend.lagChange ?: return "Variation du lag non mesurée$since"
    return when {
        change > 0 -> "Le lag a monté de ${countLabel(change)}$since"
        change < 0 -> "Le lag a baissé de ${countLabel(change.absoluteValue)}$since"
        else -> "Lag inchangé$since"
    }
}

/** Un débit faible n'est pas nul : sous 10 par seconde, une décimale. */
fun rateLabel(perSecond: Double): String =
    if (perSecond in 0.0..<10.0 && perSecond > 0) "%.1f/s".format(Locale.FRANCE, perSecond) else "${countLabel(perSecond.toLong())}/s"

private const val MIN_VISIBLE_FRACTION = 0.01f
