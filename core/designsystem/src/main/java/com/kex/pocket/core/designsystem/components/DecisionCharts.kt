package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.ActionLifecycleSteps
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.ActionRisk

/** « 82 % », ou « non chiffrée » : une confiance absente n'est pas une confiance nulle. */
fun percentLabel(percent: Int?): String = percent?.let { "$it %" } ?: "non chiffrée"

/** Une piste et sa part remplie ; [fraction] nulle laisse la piste vide. */
@Composable
fun KexMeter(
    fraction: Float?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val radius = CornerRadius(3.dp.toPx())
        drawRoundRect(color = colors.outline.copy(alpha = 0.7f), cornerRadius = radius)
        if (fraction != null && fraction > 0f) {
            drawRoundRect(
                color = accent,
                size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
                cornerRadius = radius
            )
        }
    }
}

/** Ce qu'il reste avant l'échéance d'une décision. */
data class ExpiryState(val label: String, val remainingFraction: Float?, val isUrgent: Boolean)

/** L'échéance se calcule à l'affichage : un compte figé au chargement mentirait dès la minute suivante. */
fun expiryState(proposedAtEpochMs: Long?, expiresAtEpochMs: Long?, nowEpochMs: Long): ExpiryState {
    val expiresAt = expiresAtEpochMs ?: return ExpiryState("sans échéance", null, isUrgent = false)
    val remaining = expiresAt - nowEpochMs
    if (remaining <= 0) return ExpiryState("expirée", 0f, isUrgent = true)
    val window = proposedAtEpochMs?.let { expiresAt - it }?.takeIf { it > 0 }
    return ExpiryState(
        label = KexTimeFormat.duration(remaining),
        remainingFraction = window?.let { (remaining.toFloat() / it).coerceIn(0f, 1f) },
        isUrgent = remaining < URGENT_MS
    )
}

private const val URGENT_MS = 5 * 60 * 1_000L

/** Quatre crans, N0 à N3. Un niveau non déclaré n'en remplit aucun et le dit. */
@Composable
fun RiskSteps(
    level: Int?,
    risk: ActionRisk,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val accent = when (risk) {
        ActionRisk.LOW -> colors.emerald
        ActionRisk.MODERATE -> colors.amber
        ActionRisk.HIGH -> colors.crimson
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Risque ${riskLabel(level, risk)}" },
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        repeat(RISK_LEVEL_COUNT) { step ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (level != null && step <= level) accent else colors.outline.copy(alpha = 0.7f))
            )
        }
    }
}

private const val RISK_LEVEL_COUNT = 4

fun riskLabel(level: Int?, risk: ActionRisk): String =
    if (level == null) "non déclaré" else "N$level ${risk.label.lowercase()}"

/** Risque, confiance et échéance côte à côte : ce qu'il faut peser avant d'approuver. */
@Composable
fun DecisionGauges(
    action: ActionProposal,
    nowEpochMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val expiry = expiryState(action.proposedAtEpochMs, action.expiresAtEpochMs, nowEpochMs)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GaugeColumn(title = "Risque", value = riskLabel(action.riskLevel, action.risk), modifier = Modifier.weight(1f)) {
            RiskSteps(level = action.riskLevel, risk = action.risk)
        }
        GaugeColumn(title = "Confiance", value = percentLabel(action.diagnosticConfidence), modifier = Modifier.weight(1f)) {
            KexMeter(fraction = action.diagnosticConfidence?.let { it / 100f }, accent = colors.cyan)
        }
        GaugeColumn(title = "Expire dans", value = expiry.label, modifier = Modifier.weight(1f)) {
            KexMeter(fraction = expiry.remainingFraction, accent = if (expiry.isUrgent) colors.crimson else colors.amber)
        }
    }
}

@Composable
private fun GaugeColumn(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    gauge: @Composable () -> Unit
) {
    val colors = LocalKexColors.current
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary, maxLines = 1)
        gauge()
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfacePrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** La carte d'une décision à prendre. L'approbation reste soumise au garde-fou de l'appelant. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApprovalPanel(
    action: ActionProposal,
    nowEpochMs: Long,
    canApprove: Boolean,
    disabledReason: String?,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val fontScale = LocalDensity.current.fontScale
    KexGlassCard(modifier = modifier.fillMaxWidth(), accentColor = colors.amber) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurfacePrimary
                )
                Text(
                    text = "${action.targetComponent} · ${action.code}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary
                )
            }
            DecisionGauges(action = action, nowEpochMs = nowEpochMs)
            LabelledText(label = "Pourquoi", text = action.reason)
            LabelledText(label = "Effet attendu", text = action.expectedOutcome)
            LabelledText(label = "Preuves", text = action.evidenceContext)
            if (!canApprove && !disabledReason.isNullOrBlank()) {
                ApprovalLock(reason = disabledReason)
            }
            // En grands caractères, les deux boutons passent l'un sous l'autre plutôt que de couper leur mot.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApproveClick,
                    enabled = canApprove,
                    modifier = Modifier
                        .weight(1.5f)
                        .widthIn(min = 140.dp * fontScale)
                        .heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.emerald, contentColor = colors.onAccent)
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Approuver")
                }
                OutlinedButton(
                    onClick = onRejectClick,
                    enabled = canApprove,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = 110.dp * fontScale)
                        .heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.outline)
                ) {
                    Text("Rejeter", color = colors.onSurfacePrimary)
                }
            }
            Text(
                text = "Rôle requis : ${action.requiredRole} · journalisé",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
        }
    }
}

@Composable
private fun ApprovalLock(reason: String) {
    val colors = LocalKexColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, colors.amber, RoundedCornerShape(8.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = colors.amber, modifier = Modifier.size(16.dp))
        Text(text = reason, style = MaterialTheme.typography.bodySmall, color = colors.amber)
    }
}

/** Un champ que le serveur n'a pas rempli ne prend pas de place à l'écran. */
@Composable
fun LabelledText(
    label: String,
    text: String,
    modifier: Modifier = Modifier
) {
    if (text.isBlank() || text == "—") return
    val colors = LocalKexColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary)
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = colors.onSurfacePrimary)
    }
}

/** Les quatre jalons d'une décision, dans l'ordre où le serveur les franchit. */
enum class MilestoneState { DONE, FAILED, NOT_REACHED }

fun lifecycleMilestones(lifecycle: ActionLifecycleSteps): List<Pair<String, MilestoneState>> {
    fun state(done: Boolean, failed: Boolean = false) = when {
        failed -> MilestoneState.FAILED
        done -> MilestoneState.DONE
        else -> MilestoneState.NOT_REACHED
    }
    val failedAtExecution = lifecycle.isFailed && lifecycle.executedAt == null
    return listOf(
        "proposée" to MilestoneState.DONE,
        "approuvée" to state(done = lifecycle.approvedAt != null, failed = lifecycle.rejectedAt != null),
        "exécutée" to state(done = lifecycle.executedAt != null, failed = failedAtExecution),
        "vérifiée" to state(done = lifecycle.isVerified, failed = lifecycle.isFailed && !failedAtExecution)
    )
}

/** L'issue en un mot ; un rejet ou un échec prime sur le dernier jalon franchi, qui se lirait comme un succès. */
fun outcomeLabel(lifecycle: ActionLifecycleSteps): String = when {
    lifecycle.rejectedAt != null -> "rejetée"
    lifecycle.isFailed -> "en échec"
    else -> lifecycleMilestones(lifecycle).last { it.second == MilestoneState.DONE }.first
}

/** Une décision passée, sur une ligne : ses quatre jalons, son titre, son issue. */
@Composable
fun PastDecisionRow(
    action: ActionProposal,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val milestones = lifecycleMilestones(action.lifecycle)
    val failure = action.lifecycle.failureReason
    val outcome = failure ?: action.postVerificationSummary ?: outcomeLabel(action.lifecycle)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = action.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                milestones.forEach { (label, state) -> MilestoneMark(label = label, state = state) }
            }
        }
        Text(
            text = listOfNotNull(
                KexTimeFormat.clock(action.serverTimestampEpochMs),
                outcome,
                action.lifecycle.actorName?.takeIf { it !in outcome }
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = if (failure != null) colors.crimson else colors.onSurfaceSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MilestoneMark(label: String, state: MilestoneState) {
    val colors = LocalKexColors.current
    val (icon, tint, suffix) = when (state) {
        MilestoneState.DONE -> Triple(Icons.Default.CheckCircle, colors.emerald, "")
        MilestoneState.FAILED -> Triple(Icons.Default.Cancel, colors.crimson, " : non")
        MilestoneState.NOT_REACHED -> Triple(Icons.Default.RadioButtonUnchecked, colors.onSurfaceSecondary, " : pas encore")
    }
    Icon(imageVector = icon, contentDescription = label + suffix, tint = tint, modifier = Modifier.size(14.dp))
}
