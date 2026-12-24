package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kex.pocket.core.designsystem.theme.KexMonoFamily
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.ActionProposal
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.EvidenceItem
import com.kex.pocket.core.model.EvidenceStatus
import com.kex.pocket.core.model.Incident
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.MetricAccentKind
import com.kex.pocket.core.model.MetricChartKind
import com.kex.pocket.core.model.MetricSeries

private const val MAX_EVIDENCE_BYTES = 10_240

@Composable
fun MetricCompactChart(
    series: MetricSeries,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val accent = when (series.accentKind) {
        MetricAccentKind.CYAN -> colors.cyan
        MetricAccentKind.EMERALD -> colors.emerald
        MetricAccentKind.CRIMSON -> colors.crimson
    }

    KexGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(10.dp),
        cornerRadius = 12.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = series.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceSecondary,
                    maxLines = 1
                )
            }
            Text(
                text = series.currentValueLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (series.points.size < 3) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Données insuffisantes",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceSecondary
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                ) {
                    val maxVal = (series.points.maxOrNull() ?: 1f).coerceAtLeast(0.01f)
                    val minVal = (series.points.minOrNull() ?: 0f).coerceAtMost(maxVal * 0.9f)
                    val range = (maxVal - minVal).coerceAtLeast(0.01f)

                    when (series.chartKind) {
                        MetricChartKind.BARS -> {
                            val count = series.points.size
                            val gap = 3.dp.toPx()
                            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                            series.points.forEachIndexed { idx, value ->
                                val norm = ((value - minVal) / range).coerceIn(0.15f, 1f)
                                val barH = size.height * norm
                                val x = idx * (barW + gap)
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(accent, accent.copy(alpha = 0.25f))
                                    ),
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                )
                            }
                        }

                        MetricChartKind.LINE -> {
                            val stepX = size.width / (series.points.size - 1)
                            val linePath = Path()
                            val areaPath = Path()
                            series.points.forEachIndexed { idx, value ->
                                val norm = ((value - minVal) / range).coerceIn(0.08f, 1f)
                                val x = idx * stepX
                                val y = size.height - (norm * size.height * 0.88f)
                                if (idx == 0) {
                                    linePath.moveTo(x, y)
                                    areaPath.moveTo(x, size.height)
                                    areaPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    areaPath.lineTo(x, y)
                                }
                            }
                            areaPath.lineTo(size.width, size.height)
                            areaPath.close()
                            drawPath(
                                areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(accent.copy(alpha = 0.35f), Color.Transparent)
                                )
                            )
                            drawPath(
                                linePath,
                                color = accent,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IncidentSummaryCard(
    incident: Incident,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val accent = when (incident.severity) {
        IncidentSeverity.P1 -> colors.crimson
        IncidentSeverity.P2 -> colors.amber
        IncidentSeverity.P3 -> colors.cyan
        IncidentSeverity.P4 -> colors.emerald
    }

    KexGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        accentColor = accent,
        onClick = onClick
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IncidentSeverityBadge(severity = incident.severity)
                    Text(
                        text = incident.numericCode,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceSecondary
                    )
                }
                Text(
                    text = incident.durationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceSecondary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = incident.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfacePrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = incident.businessImpact,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${incident.application} · ${incident.status.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Text(
                    text = incident.assignedAgent,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.cyan
                )
            }
        }
    }
}

@Composable
fun InvestigationProgress(
    title: String,
    activeStepLabel: String,
    progressPercent: Int?,
    elapsedLabel: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary
            )
            Text(
                text = progressPercent?.let { "$it%" } ?: elapsedLabel,
                style = MaterialTheme.typography.labelMedium,
                color = colors.cyan
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = activeStepLabel,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        if (progressPercent != null) {
            LinearProgressIndicator(
                progress = { (progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = colors.cyan,
                trackColor = colors.outline.copy(alpha = 0.5f)
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = colors.cyan,
                trackColor = colors.outline.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
fun EvidencePanel(
    evidence: EvidenceItem,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    var expanded by remember { mutableStateOf(false) }
    val statusColor = when (evidence.status) {
        EvidenceStatus.OK -> colors.emerald
        EvidenceStatus.WARNING -> colors.amber
        EvidenceStatus.ERROR -> colors.crimson
    }
    val rawBytes = evidence.rawJson.toByteArray()
    val isTruncated = rawBytes.size > MAX_EVIDENCE_BYTES
    val displayJson = remember(evidence.rawJson) {
        if (isTruncated) {
            String(rawBytes, 0, MAX_EVIDENCE_BYTES) + "\n... [Tronqué à 10 Ko — ouvrir sur poste desktop pour la sortie complète]"
        } else {
            evidence.rawJson
        }
    }

    KexGlassCard(
        modifier = modifier.fillMaxWidth(),
        accentColor = if (expanded) statusColor else null,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = evidence.toolName,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                        Text(
                            text = evidence.timestampLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceSecondary
                        )
                    }
                    Text(
                        text = evidence.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Masquer la preuve" else "Voir la donnée brute",
                    tint = colors.onSurfaceSecondary
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.backgroundDeep)
                        .border(1.dp, colors.outline, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = displayJson,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = KexMonoFamily),
                        color = colors.cyan
                    )
                }
            }
        }
    }
}

@Composable
fun RecommendationCard(
    title: String,
    subtitle: String,
    expiresInSeconds: Int?,
    ctaLabel: String,
    onCtaClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    // Sans échéance publiée par le serveur, on ne montre pas un compte à rebours à zéro.
    val expiryLabel = expiresInSeconds?.let { remaining ->
        val mins = (remaining / 60).coerceAtLeast(0)
        val secs = (remaining % 60).coerceAtLeast(0)
        "Expire dans %02d:%02d".format(mins, secs)
    } ?: "Sans échéance"

    KexGlassCard(modifier = modifier.fillMaxWidth(), accentColor = colors.amber) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EpistemicBadge(type = EpistemicType.RECOMMENDATION)
                Text(
                    text = expiryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.amber
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfacePrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onCtaClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.emerald,
                    contentColor = Color(0xFF03150E)
                )
            ) {
                Text(ctaLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ApprovalPanel(
    action: ActionProposal,
    canApprove: Boolean,
    disabledReason: String?,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit,
    modifier: Modifier = Modifier,
    showRiskGauge: Boolean = true
) {
    val colors = LocalKexColors.current
    val borderAccent = when {
        action.lifecycle.isFailed -> colors.crimson
        action.lifecycle.isVerified -> colors.emerald
        action.lifecycle.isPendingDecision -> colors.crimson
        else -> colors.cyan
    }

    KexGlassCard(
        modifier = modifier.fillMaxWidth(),
        accentColor = borderAccent
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (action.lifecycle.isPendingDecision) {
                        "ACTION CRITIQUE · APPROBATION REQUISE"
                    } else {
                        "${action.code} · CYCLE DE VIE"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = borderAccent
                )
                if (action.lifecycle.isPendingDecision) {
                    val m = action.expiresInSeconds / 60
                    val s = action.expiresInSeconds % 60
                    Text(
                        text = "%02d:%02d".format(m, s),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.amber
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = action.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp),
                color = colors.onSurfacePrimary
            )

            if (showRiskGauge && action.lifecycle.isPendingDecision) {
                Spacer(modifier = Modifier.height(8.dp))
                RiskGauge3DCanvas(
                    risk = action.risk,
                    riskSubtitle = action.riskSubtitle
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            ActionLifecycleStepper(action = action)

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Evidence & Context",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurfacePrimary
            )
            Text(
                text = action.evidenceContext,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )

            action.lifecycle.failureReason?.let { reason ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Erreur d'exécution : $reason",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.crimson
                )
            }

            action.postVerificationSummary?.let { verified ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = verified,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.emerald
                )
            }

            if (action.lifecycle.isPendingDecision) {
                Spacer(modifier = Modifier.height(12.dp))
                if (!canApprove && !disabledReason.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.amber.copy(alpha = 0.14f))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = colors.amber, modifier = Modifier.size(16.dp))
                        Text(
                            text = disabledReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.amber
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onApproveClick,
                        enabled = canApprove,
                        modifier = Modifier
                            .weight(1.45f)
                            .heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.emerald,
                            contentColor = Color(0xFF03150E)
                        )
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approuver & Exécuter", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onRejectClick,
                        enabled = canApprove,
                        modifier = Modifier
                            .weight(0.75f)
                            .heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Text("Rejeter", color = colors.onSurfacePrimary)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Rôle requis : ${action.requiredRole} · Journalisé",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceSecondary
                )
            }
        }
    }
}

@Composable
fun ActionLifecycleStepper(
    action: ActionProposal,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val l = action.lifecycle

    val steps = listOf(
        Triple("Proposée", true, false),
        Triple("Approuvée", l.approvedAt != null, l.rejectedAt != null),
        Triple("Exécutée", l.executedAt != null, l.failedAt != null && l.executedAt == null),
        Triple(if (l.isFailed) "ÉCHEC EXÉC." else "Vérifié", l.isVerified, l.isFailed)
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEach { (label, done, failed) ->
            val tint = when {
                failed -> colors.crimson
                done -> colors.emerald
                else -> colors.onSurfaceSecondary.copy(alpha = 0.55f)
            }
            val icon = when {
                failed -> Icons.Default.Cancel
                done -> Icons.Default.CheckCircle
                else -> Icons.Default.RadioButtonUnchecked
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    maxLines = 1
                )
            }
        }
    }
}
