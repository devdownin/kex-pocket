package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.KexColorTokens
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.HypothesisStatus
import com.kex.pocket.core.model.InvestigationHypothesis
import com.kex.pocket.core.model.InvestigationPhase
import com.kex.pocket.core.model.InvestigationPhaseKind
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState

/** Durée cumulée d'un état : une enquête qui boucle entre deux états y passe plusieurs fois. */
data class PhaseTotal(val label: String, val kind: InvestigationPhaseKind, val millis: Long, val visits: Int)

fun phaseTotals(phases: List<InvestigationPhase>, nowEpochMs: Long): List<PhaseTotal> =
    phases.groupBy { it.state }.values.map { visits ->
        PhaseTotal(
            label = visits.first().label,
            kind = visits.first().kind,
            millis = visits.sumOf { it.durationMillis(nowEpochMs) },
            visits = visits.size
        )
    }

private fun InvestigationPhase.durationMillis(nowEpochMs: Long): Long =
    ((endedAtEpochMs ?: nowEpochMs) - startedAtEpochMs).coerceAtLeast(0)

private fun InvestigationPhaseKind.color(colors: KexColorTokens): Color = when (this) {
    InvestigationPhaseKind.WORK -> colors.cyan
    InvestigationPhaseKind.WAITING_HUMAN -> colors.amber
    InvestigationPhaseKind.FAILED -> colors.crimson
    InvestigationPhaseKind.CLOSED -> colors.emerald
}

/** Le parcours de l'enquête : un segment par passage dans un état, large comme le temps passé. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvestigationPathBar(
    phases: List<InvestigationPhase>,
    nowEpochMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val current = phases.lastOrNull() ?: return
    val total = phases.sumOf { it.durationMillis(nowEpochMs) }.coerceAtLeast(1)
    val totals = phaseTotals(phases, nowEpochMs)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .semantics {
                    contentDescription = "Parcours de l'enquête, état actuel ${current.label}"
                },
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            phases.forEachIndexed { idx, phase ->
                // Un passage éclair garde une largeur visible : 1,5 % de la barre.
                val weight = (phase.durationMillis(nowEpochMs).toFloat() / total).coerceAtLeast(0.015f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(phase.kind.color(colors).copy(alpha = if (idx == phases.lastIndex) 1f else 0.5f))
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            totals.forEach { phase ->
                val again = if (phase.visits > 1) " ×${phase.visits}" else ""
                val duration = if (phase.kind == InvestigationPhaseKind.CLOSED) "" else " ${KexTimeFormat.duration(phase.millis)}"
                Text(
                    text = "${phase.label}$again$duration",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (phase.label == current.label) phase.kind.color(colors) else colors.onSurfaceSecondary
                )
            }
        }
    }
}

/** Les hypothèses et leur confiance ; sans score publié, la piste reste vide et le dit. */
@Composable
fun HypothesisBars(
    hypotheses: List<InvestigationHypothesis>,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        hypotheses.forEach { hypothesis ->
            val accent = when (hypothesis.status) {
                HypothesisStatus.CONFIRMED -> colors.emerald
                HypothesisStatus.SUPPORTED, HypothesisStatus.PROPOSED -> colors.cyan
                HypothesisStatus.REFUTED, HypothesisStatus.INCONCLUSIVE, HypothesisStatus.UNKNOWN -> colors.slate
            }
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = hypothesis.statement,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfacePrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KexMeter(
                        fraction = hypothesis.confidencePercent?.let { it / 100f },
                        accent = accent,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${hypothesis.status.label} · ${percentLabel(hypothesis.confidencePercent)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                }
            }
        }
    }
}

/** Le sort d'un appel d'outil, tel que le lecteur doit le distinguer : réussir n'est pas mesurer. */
enum class ToolCallOutcome(val label: String, private val plural: String = label) {
    MEASURED("réussi", "réussis"),
    NOT_MEASURED("sans mesure"),
    FAILED("en échec"),
    REFUSED("refusé", "refusés"),
    PENDING("en cours"),
    UNKNOWN("indéterminé", "indéterminés");

    fun counted(count: Int): String = "$count ${if (count > 1) plural else label}"

    fun color(colors: KexColorTokens): Color = when (this) {
        MEASURED -> colors.emerald
        NOT_MEASURED -> colors.amber
        FAILED, REFUSED -> colors.crimson
        PENDING -> colors.cyan
        UNKNOWN -> colors.slate
    }
}

fun InvestigationStep.outcome(): ToolCallOutcome = when (state) {
    InvestigationStepState.DONE -> if (measured == false) ToolCallOutcome.NOT_MEASURED else ToolCallOutcome.MEASURED
    InvestigationStepState.FAILED -> ToolCallOutcome.FAILED
    InvestigationStepState.REFUSED -> ToolCallOutcome.REFUSED
    InvestigationStepState.RUNNING, InvestigationStepState.PENDING -> ToolCallOutcome.PENDING
    InvestigationStepState.UNKNOWN -> ToolCallOutcome.UNKNOWN
}

/** Les appels d'outils sur l'axe du temps de l'enquête, une marque par appel daté. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolCallStrip(
    steps: List<InvestigationStep>,
    startEpochMs: Long,
    endEpochMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val dated = steps.filter { it.executedAtEpochMs != null }
    val span = (endEpochMs - startEpochMs).coerceAtLeast(1)
    val summary = steps.groupingBy { it.outcome() }.eachCount().toSortedMap()
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (dated.isNotEmpty()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .semantics { contentDescription = "${dated.size} appels d'outils placés dans le temps" }
            ) {
                val middle = size.height / 2
                val radius = 5.dp.toPx()
                drawLine(
                    color = colors.outline,
                    start = Offset(0f, middle),
                    end = Offset(size.width, middle),
                    strokeWidth = 2.dp.toPx()
                )
                dated.forEach { step ->
                    val at = ((step.executedAtEpochMs!! - startEpochMs).toFloat() / span).coerceIn(0f, 1f)
                    val x = radius + at * (size.width - 2 * radius)
                    drawOutcome(step.outcome(), Offset(x, middle), radius, colors)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(startEpochMs, endEpochMs).forEach { at ->
                    Text(
                        text = KexTimeFormat.clock(at),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceSecondary
                    )
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            summary.forEach { (outcome, count) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ToolOutcomeMark(outcome = outcome)
                    Text(
                        text = outcome.counted(count),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                }
            }
        }
    }
}

@Composable
fun ToolOutcomeMark(
    outcome: ToolCallOutcome,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Canvas(modifier = modifier.size(12.dp)) {
        drawOutcome(outcome, center, 5.dp.toPx(), colors)
    }
}

/** Disque : mesuré. Anneau : sans mesure. Croix : échec. Barre : refus. Petit point : en cours ou inconnu. */
private fun DrawScope.drawOutcome(outcome: ToolCallOutcome, at: Offset, radius: Float, colors: KexColorTokens) {
    val color = outcome.color(colors)
    val stroke = 2.dp.toPx()
    // Un liseré de fond sépare deux marques qui se chevauchent.
    drawCircle(color = colors.surface, radius = radius + stroke / 2, center = at)
    when (outcome) {
        ToolCallOutcome.MEASURED -> drawCircle(color = color, radius = radius, center = at)
        ToolCallOutcome.NOT_MEASURED ->
            drawCircle(color = color, radius = radius - stroke / 2, center = at, style = Stroke(width = stroke))
        ToolCallOutcome.FAILED -> {
            val arm = radius * 0.75f
            drawLine(color, at + Offset(-arm, -arm), at + Offset(arm, arm), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(color, at + Offset(-arm, arm), at + Offset(arm, -arm), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        ToolCallOutcome.REFUSED ->
            drawLine(color, at + Offset(-radius, 0f), at + Offset(radius, 0f), strokeWidth = stroke * 1.5f, cap = StrokeCap.Round)
        ToolCallOutcome.PENDING, ToolCallOutcome.UNKNOWN -> drawCircle(color = color, radius = radius * 0.5f, center = at)
    }
}
