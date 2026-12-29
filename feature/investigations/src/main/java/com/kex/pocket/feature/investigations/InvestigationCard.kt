package com.kex.pocket.feature.investigations

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.HypothesisBars
import com.kex.pocket.core.designsystem.components.InvestigationPathBar
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.LabelledText
import com.kex.pocket.core.designsystem.components.ToolCallStrip
import com.kex.pocket.core.designsystem.components.ToolOutcomeMark
import com.kex.pocket.core.designsystem.components.outcome
import com.kex.pocket.core.designsystem.theme.KexMonoFamily
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.Investigation
import com.kex.pocket.core.model.InvestigationStatus
import com.kex.pocket.core.model.InvestigationStep

private const val COLLAPSED_CALLS = 4

/** L'enquête mise en avant : son parcours, ses hypothèses et ses appels d'outils. */
@Composable
internal fun InvestigationCard(
    investigation: Investigation,
    detail: InvestigationDetail,
    onRun: () -> Unit,
    onOpenAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val statusColor = investigation.status.color(colors)
    KexGlassCard(modifier = modifier.fillMaxWidth(), accentColor = statusColor) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = investigation.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurfacePrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(investigation.status.label, style = MaterialTheme.typography.labelMedium, color = statusColor)
                }
                Text(
                    text = "${investigation.application} · ${investigation.durationLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary
                )
            }
            when (detail) {
                InvestigationDetail.Loading -> DetailNotice(text = "Chargement du détail…")
                InvestigationDetail.Unavailable -> DetailNotice(text = "Détail injoignable : seul le résumé est affiché.")
                InvestigationDetail.None, is InvestigationDetail.Loaded -> Unit
            }
            if (investigation.phases.isNotEmpty()) {
                Section(title = "Parcours") {
                    InvestigationPathBar(phases = investigation.phases, nowEpochMs = investigation.fetchedAtEpochMs)
                }
            }
            if (investigation.hypotheses.isNotEmpty()) {
                Section(title = "Hypothèses · ${investigation.hypotheses.size}") {
                    HypothesisBars(hypotheses = investigation.hypotheses)
                }
            }
            if (investigation.steps.isNotEmpty()) {
                ToolCalls(investigation = investigation)
            }
            investigation.docFreshness?.takeIf {
                it.status == com.kex.pocket.core.model.DocFreshnessStatus.STALE ||
                    it.status == com.kex.pocket.core.model.DocFreshnessStatus.MISSING
            }?.let { badge ->
                val target = badge.componentId?.let { " ($it)" }.orEmpty()
                Text(
                    text = "Base RAG$target · ${badge.status.label}${badge.reason?.let { " — $it" }.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.amber
                )
            }
            investigation.conclusion?.let { LabelledText(label = "Diagnostic", text = it) }
            InvestigationButtons(investigation = investigation, onRun = onRun, onOpenAction = onOpenAction)
        }
    }
}

@Composable
private fun DetailNotice(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = LocalKexColors.current.onSurfaceSecondary)
}

@Composable
private fun InvestigationButtons(investigation: Investigation, onRun: () -> Unit, onOpenAction: (String) -> Unit) {
    val colors = LocalKexColors.current
    val actionId = investigation.linkedActionId
    // Le serveur ne lance qu'une enquête encore en attente : ailleurs, le bouton ne ferait rien.
    val (label, onClick) = when {
        investigation.status == InvestigationStatus.QUEUED -> "Lancer l'enquête" to onRun
        actionId != null -> "Voir l'action associée" to { onOpenAction(actionId) }
        else -> return
    }
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Text(label, color = colors.onSurfacePrimary)
    }
}

@Composable
private fun ToolCalls(investigation: Investigation) {
    val dates = investigation.steps.mapNotNull { it.executedAtEpochMs }
    val start = investigation.phases.firstOrNull()?.startedAtEpochMs ?: dates.minOrNull() ?: 0L
    val end = investigation.phases.lastOrNull()?.let { it.endedAtEpochMs ?: investigation.fetchedAtEpochMs }
    var expanded by remember(investigation.id) { mutableStateOf(false) }
    Section(title = "Appels d'outils · ${investigation.steps.size}") {
        ToolCallStrip(
            steps = investigation.steps,
            startEpochMs = start,
            endEpochMs = maxOf(end ?: 0L, dates.maxOrNull() ?: 0L)
        )
        val visible = if (expanded) investigation.steps else investigation.steps.takeLast(COLLAPSED_CALLS)
        visible.forEach { step -> ToolCallRow(step = step) }
        if (investigation.steps.size > COLLAPSED_CALLS) {
            Text(
                text = if (expanded) "Réduire" else "Voir les ${investigation.steps.size} appels",
                style = MaterialTheme.typography.labelMedium,
                color = LocalKexColors.current.cyan,
                modifier = Modifier
                    .clickable { expanded = !expanded }
                    .padding(vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun ToolCallRow(step: InvestigationStep) {
    val colors = LocalKexColors.current
    var showRaw by remember(step.id) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Afficher la donnée brute") { showRaw = !showRaw }
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolOutcomeMark(outcome = step.outcome())
            Column {
                Text(
                    text = "${step.title} · ${step.outcome().label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfacePrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = step.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary,
                    maxLines = if (showRaw) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showRaw) {
            Text(
                text = step.rawOutput,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = KexMonoFamily),
                color = colors.onSurfaceSecondary,
                modifier = Modifier.padding(start = 20.dp, top = 4.dp)
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = LocalKexColors.current.onSurfacePrimary)
        content()
    }
}
