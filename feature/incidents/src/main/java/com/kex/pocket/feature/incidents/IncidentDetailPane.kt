package com.kex.pocket.feature.incidents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.components.AgentActivityTimeline
import com.kex.pocket.core.designsystem.components.AlertLane
import com.kex.pocket.core.designsystem.components.AlertLaneAxis
import com.kex.pocket.core.designsystem.components.DecisionGauges
import com.kex.pocket.core.designsystem.components.EvidencePanel
import com.kex.pocket.core.designsystem.components.IncidentSeverityBadge
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.components.KexMeter
import com.kex.pocket.core.designsystem.components.KexSignal
import com.kex.pocket.core.designsystem.components.LabelledText
import com.kex.pocket.core.designsystem.components.percentLabel
import com.kex.pocket.core.designsystem.components.signal
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentStatus

@Composable
internal fun IncidentDetailPane(
    incident: Incident,
    linkedAction: ActionProposal?,
    nowEpochMs: Long,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onOpenInvestigation: (String) -> Unit,
    onOpenActions: () -> Unit,
    onAskAgent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { IncidentHeader(incident = incident, onBack = onBack.takeIf { showBackButton }) }
        item { IncidentSummary(incident = incident) }
        // L'action liée telle que le serveur la décrit, jamais un texte d'exemple.
        if (linkedAction != null) {
            item { LinkedDecision(action = linkedAction, nowEpochMs = nowEpochMs, onOpenActions = onOpenActions) }
        }
        item {
            IncidentLinks(
                onAskAgent = { onAskAgent(incident.id) },
                onOpenInvestigation = incident.linkedInvestigationId?.let { id -> { onOpenInvestigation(id) } }
            )
        }
        if (incident.evidences.isNotEmpty()) {
            item { SectionTitle(text = "Preuves · ${incident.evidences.size}") }
            items(incident.evidences, key = { it.id }) { evidence -> EvidencePanel(evidence = evidence) }
        }
        if (incident.timeline.isNotEmpty()) {
            item { SectionTitle(text = "Raisonnement") }
            item {
                KexGlassCard(modifier = Modifier.fillMaxWidth()) {
                    AgentActivityTimeline(entries = incident.timeline)
                }
            }
        }
    }
}

/** Des boutons dans le fil de l'écran : un bouton flottant masquait les preuves qu'il commente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncidentLinks(onAskAgent: () -> Unit, onOpenInvestigation: (() -> Unit)?) {
    val colors = LocalKexColors.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onOpenInvestigation != null) {
            OutlinedButton(
                onClick = onOpenInvestigation,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Text("Voir l'enquête", color = colors.onSurfacePrimary, maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = onAskAgent,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            border = BorderStroke(1.dp, colors.cyan)
        ) {
            Text("Interroger l'agent", color = colors.cyan, maxLines = 1)
        }
    }
}

@Composable
private fun IncidentHeader(incident: Incident, onBack: (() -> Unit)?) {
    val colors = LocalKexColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = colors.onSurfacePrimary)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(incident.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurfacePrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IncidentSeverityBadge(severity = incident.severity)
                Text(
                    text = "${incident.numericCode} · ${incident.status.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary
                )
            }
        }
    }
}

@Composable
private fun IncidentSummary(incident: Incident) {
    val colors = LocalKexColors.current
    KexGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = listOfNotNull(
                    incident.application,
                    "vu ${incident.occurrences} fois".takeIf { incident.occurrences > 0 },
                    incident.durationLabel
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AlertLane(
                    signal = if (incident.status == IncidentStatus.RESOLVED) KexSignal.OK else incident.severity.signal(),
                    firstSeenEpochMs = incident.firstSeenEpochMs,
                    lastSeenEpochMs = incident.lastSeenEpochMs,
                    nowEpochMs = incident.fetchedAtEpochMs
                )
                AlertLaneAxis(nowEpochMs = incident.fetchedAtEpochMs)
            }
            LabelledText(label = "Impact", text = incident.businessImpact)
            LabelledText(label = "Diagnostic", text = incident.diagnosticSummary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Confiance", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary)
                KexMeter(
                    fraction = incident.diagnosticConfidence?.let { it / 100f },
                    accent = colors.cyan,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = percentLabel(incident.diagnosticConfidence),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfacePrimary
                )
            }
        }
    }
}

@Composable
private fun LinkedDecision(action: ActionProposal, nowEpochMs: Long, onOpenActions: () -> Unit) {
    val colors = LocalKexColors.current
    KexGlassCard(modifier = Modifier.fillMaxWidth(), accentColor = colors.amber) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(action.title, style = MaterialTheme.typography.titleSmall, color = colors.onSurfacePrimary)
            DecisionGauges(action = action, nowEpochMs = nowEpochMs)
            LabelledText(label = "Effet attendu", text = action.expectedOutcome)
            Button(
                onClick = onOpenActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.amber, contentColor = colors.onAccent)
            ) {
                Text("Examiner la décision")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = LocalKexColors.current.onSurfacePrimary
    )
}
