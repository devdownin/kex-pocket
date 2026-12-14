package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.InvestigationStep
import com.kex.pocket.core.model.InvestigationStepState

/**
 * Signature 3D Isometric Investigation Pipeline (from screen 4 of the mockup):
 * Diagonal stepped 3D beveled tiles connected by luminous conduits.
 * Each step is tappable to inspect its MCP tool output.
 */
@Composable
fun InvestigationPipeline3DCanvas(
    steps: List<InvestigationStep>,
    selectedStepId: String?,
    onStepClick: (InvestigationStep) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current

    val pulse: Float = if (reducedMotion) {
        0.75f
    } else {
        val infinite = rememberInfiniteTransition(label = "pipeline3d")
        val p by infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "tilePulse"
        )
        p
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        steps.forEachIndexed { index, step ->
            val accent = when (step.state) {
                InvestigationStepState.DONE -> colors.emerald
                InvestigationStepState.RUNNING -> colors.amber
                InvestigationStepState.PENDING -> colors.slate
                InvestigationStepState.FAILED -> colors.crimson
            }
            val isRightAligned = index % 2 == 1
            val isSelected = step.id == selectedStepId

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onStepClick(step) }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Step 3D isometric tile + vertical/diagonal connector
                val indentDp = (index * 16).coerceAtMost(64).dp
                if (!isRightAligned) {
                    Spacer(modifier = Modifier.width(indentDp))
                } else {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        StepTextContent(step = step, accent = accent, alignEnd = true)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }

                Canvas(modifier = Modifier.size(width = 74.dp, height = 66.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    if (index < steps.lastIndex) {
                        val nextDx = if (!isRightAligned) 16.dp.toPx() else -10.dp.toPx()
                        drawLine(
                            color = accent.copy(alpha = 0.45f),
                            start = Offset(center.x, center.y + 18.dp.toPx()),
                            end = Offset(center.x + nextDx, size.height + 10.dp.toPx()),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    drawIsometricPlatformTile(
                        center = center,
                        accent = accent,
                        isRunning = step.state == InvestigationStepState.RUNNING,
                        isPending = step.state == InvestigationStepState.PENDING,
                        isSelected = isSelected,
                        pulse = pulse
                    )
                }

                if (!isRightAligned) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        StepTextContent(step = step, accent = accent, alignEnd = false)
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }
        }
    }
}

@Composable
private fun StepTextContent(
    step: InvestigationStep,
    accent: Color,
    alignEnd: Boolean
) {
    val colors = LocalKexColors.current
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(
            text = step.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.onSurfacePrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        val statusText = when (step.state) {
            InvestigationStepState.DONE -> "${step.state.label} · ${step.durationLabel ?: ""}"
            InvestigationStepState.RUNNING -> "${step.state.label} · ${step.progressPercent ?: 0}%"
            InvestigationStepState.PENDING -> step.state.label
            InvestigationStepState.FAILED -> "${step.state.label} · ${step.mcpTool}"
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium,
            color = accent
        )
    }
}

private fun DrawScope.drawIsometricPlatformTile(
    center: Offset,
    accent: Color,
    isRunning: Boolean,
    isPending: Boolean,
    isSelected: Boolean,
    pulse: Float
) {
    val halfW = 26.dp.toPx()
    val halfH = 14.dp.toPx()
    val depth = 9.dp.toPx()

    if (!isPending) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = if (isRunning) 0.42f * pulse else 0.24f),
                    Color.Transparent
                ),
                center = center,
                radius = halfW * 1.45f
            ),
            radius = halfW * 1.45f,
            center = center
        )
    }

    val top = Offset(center.x, center.y - halfH)
    val right = Offset(center.x + halfW, center.y)
    val bottom = Offset(center.x, center.y + halfH)
    val left = Offset(center.x - halfW, center.y)

    // Left 3D extruded bevel
    val leftSide = Path().apply {
        moveTo(left.x, left.y)
        lineTo(bottom.x, bottom.y)
        lineTo(bottom.x, bottom.y + depth)
        lineTo(left.x, left.y + depth)
        close()
    }
    drawPath(leftSide, color = accent.copy(alpha = if (isPending) 0.08f else 0.25f))
    drawPath(leftSide, color = accent.copy(alpha = if (isPending) 0.35f else 0.8f), style = Stroke(1.3f))

    // Right 3D extruded bevel
    val rightSide = Path().apply {
        moveTo(right.x, right.y)
        lineTo(bottom.x, bottom.y)
        lineTo(bottom.x, bottom.y + depth)
        lineTo(right.x, right.y + depth)
        close()
    }
    drawPath(rightSide, color = accent.copy(alpha = if (isPending) 0.12f else 0.38f))
    drawPath(rightSide, color = accent.copy(alpha = if (isPending) 0.35f else 0.85f), style = Stroke(1.3f))

    // Top diamond face
    val topFace = Path().apply {
        moveTo(top.x, top.y)
        lineTo(right.x, right.y)
        lineTo(bottom.x, bottom.y)
        lineTo(left.x, left.y)
        close()
    }
    drawPath(
        topFace,
        brush = Brush.linearGradient(
            colors = listOf(
                accent.copy(alpha = if (isPending) 0.10f else 0.48f),
                accent.copy(alpha = if (isPending) 0.05f else 0.18f)
            ),
            start = top,
            end = bottom
        )
    )
    drawPath(
        topFace,
        color = if (isSelected) Color.White else accent.copy(alpha = if (isPending) 0.5f else 0.95f),
        style = Stroke(width = if (isSelected) 2.2f else 1.6f)
    )

    // Inner glowing node glyph
    drawCircle(
        color = if (isRunning) Color.White.copy(alpha = pulse) else accent.copy(alpha = if (isPending) 0.4f else 0.9f),
        radius = if (isRunning) 5.5.dp.toPx() else 4.dp.toPx(),
        center = center
    )
}
