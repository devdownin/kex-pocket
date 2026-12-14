package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.HealthStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Signature 3D Luminous System Health Ring inspired by the cockpit mockup:
 * dual-layer cyan/amber glowing arcs, calibrated ticks, breathing radial halo,
 * and an isometric 3D cluster diagram in the center.
 */
@Composable
fun SystemHealthRing3D(
    healthScore: Int,
    healthStatus: HealthStatus,
    modifier: Modifier = Modifier,
    diameter: Dp = 228.dp
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current
    val clampedScore = healthScore.coerceIn(0, 100)
    val animatedScore by animateFloatAsState(
        targetValue = if (healthStatus == HealthStatus.INDETERMINATE) 0f else clampedScore.toFloat(),
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 900, easing = FastOutSlowInEasing),
        label = "healthScore"
    )

    val pulseAlpha: Float
    val orbitAngle: Float
    if (reducedMotion) {
        pulseAlpha = 0.28f
        orbitAngle = 35f
    } else {
        val infinite = rememberInfiniteTransition(label = "healthRing")
        val pulse by infinite.animateFloat(
            initialValue = 0.16f,
            targetValue = 0.36f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        val orbit by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(14000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orbit"
        )
        pulseAlpha = pulse
        orbitAngle = orbit
    }

    val secondaryAccent = when (healthStatus) {
        HealthStatus.HEALTHY -> colors.emerald
        HealthStatus.DEGRADED -> colors.amber
        HealthStatus.CRITICAL -> colors.crimson
        HealthStatus.INDETERMINATE -> colors.slate
    }

    Box(
        modifier = modifier
            .size(diameter)
            .semantics {
                contentDescription = "Santé du système $clampedScore pour cent, ${healthStatus.label}"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(diameter)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension * 0.44f
            val innerRadius = size.minDimension * 0.36f
            val strokeWidth = size.minDimension * 0.055f

            // Ambient 3D halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.cyan.copy(alpha = pulseAlpha * 0.55f),
                        secondaryAccent.copy(alpha = pulseAlpha * 0.25f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = outerRadius * 1.25f
                ),
                radius = outerRadius * 1.25f,
                center = center
            )

            // Calibrated outer telemetry ticks
            for (i in 0 until 48) {
                val angleRad = (i * 7.5) * PI / 180.0
                val isMajor = i % 6 == 0
                val startR = outerRadius + strokeWidth * 0.65f
                val endR = startR + if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                drawLine(
                    color = if (isMajor) colors.cyan.copy(alpha = 0.45f) else colors.outline.copy(alpha = 0.5f),
                    start = Offset(
                        center.x + (startR * cos(angleRad)).toFloat(),
                        center.y + (startR * sin(angleRad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (endR * cos(angleRad)).toFloat(),
                        center.y + (endR * sin(angleRad)).toFloat()
                    ),
                    strokeWidth = if (isMajor) 2f else 1f
                )
            }

            // Track ring
            val arcTopLeft = Offset(center.x - outerRadius, center.y - outerRadius)
            val arcSize = Size(outerRadius * 2f, outerRadius * 2f)
            drawArc(
                color = colors.outline.copy(alpha = 0.42f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Glowing sweep arc (Cyan -> Electric Blue -> Amber/Status)
            val sweep = (animatedScore / 100f) * 320f
            val glowBrush = Brush.sweepGradient(
                0.0f to secondaryAccent,
                0.35f to colors.cyan,
                0.75f to colors.electricBlue,
                1.0f to secondaryAccent
            )
            // Outer soft glow pass
            drawArc(
                brush = glowBrush,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                alpha = 0.28f,
                style = Stroke(width = strokeWidth * 1.85f, cap = StrokeCap.Round)
            )
            // Crisp luminous foreground arc
            drawArc(
                brush = glowBrush,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Inner 3D depth ring
            val innerTopLeft = Offset(center.x - innerRadius, center.y - innerRadius)
            val innerSize = Size(innerRadius * 2f, innerRadius * 2f)
            drawArc(
                color = colors.cyan.copy(alpha = 0.28f),
                startAngle = orbitAngle,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = secondaryAccent.copy(alpha = 0.32f),
                startAngle = orbitAngle + 180f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = innerTopLeft,
                size = innerSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Mini isometric 3D cluster icons below percentage
            val iconY = center.y + innerRadius * 0.40f
            drawIsometricMiniCube(
                center = Offset(center.x - 24.dp.toPx(), iconY),
                radius = 7.dp.toPx(),
                strokeColor = colors.cyan
            )
            drawLine(
                color = colors.cyan.copy(alpha = 0.55f),
                start = Offset(center.x - 15.dp.toPx(), iconY),
                end = Offset(center.x - 9.dp.toPx(), iconY),
                strokeWidth = 1.5.dp.toPx()
            )
            drawIsometricMiniCube(
                center = Offset(center.x, iconY),
                radius = 8.dp.toPx(),
                strokeColor = colors.electricBlue
            )
            drawLine(
                color = secondaryAccent.copy(alpha = 0.55f),
                start = Offset(center.x + 9.dp.toPx(), iconY),
                end = Offset(center.x + 15.dp.toPx(), iconY),
                strokeWidth = 1.5.dp.toPx()
            )
            drawIsometricMiniCube(
                center = Offset(center.x + 24.dp.toPx(), iconY),
                radius = 7.dp.toPx(),
                strokeColor = secondaryAccent
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (healthStatus == HealthStatus.INDETERMINATE) "--" else "${animatedScore.toInt()}%",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = colors.onSurfacePrimary
            )
            Text(
                text = "SANTÉ DU SYSTÈME",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceSecondary
            )
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

private fun DrawScope.drawIsometricMiniCube(
    center: Offset,
    radius: Float,
    strokeColor: Color
) {
    val top = Offset(center.x, center.y - radius)
    val left = Offset(center.x - radius * 0.88f, center.y - radius * 0.35f)
    val right = Offset(center.x + radius * 0.88f, center.y - radius * 0.35f)
    val bottomLeft = Offset(center.x - radius * 0.88f, center.y + radius * 0.45f)
    val bottomRight = Offset(center.x + radius * 0.88f, center.y + radius * 0.45f)
    val bottom = Offset(center.x, center.y + radius)

    val topFace = Path().apply {
        moveTo(top.x, top.y)
        lineTo(right.x, right.y)
        lineTo(center.x, center.y + radius * 0.15f)
        lineTo(left.x, left.y)
        close()
    }
    drawPath(topFace, color = strokeColor.copy(alpha = 0.26f))
    drawPath(topFace, color = strokeColor, style = Stroke(width = 1.3f))

    val leftFace = Path().apply {
        moveTo(left.x, left.y)
        lineTo(center.x, center.y + radius * 0.15f)
        lineTo(bottom.x, bottom.y)
        lineTo(bottomLeft.x, bottomLeft.y)
        close()
    }
    drawPath(leftFace, color = strokeColor.copy(alpha = 0.12f))
    drawPath(leftFace, color = strokeColor.copy(alpha = 0.85f), style = Stroke(width = 1.2f))

    val rightFace = Path().apply {
        moveTo(right.x, right.y)
        lineTo(bottomRight.x, bottomRight.y)
        lineTo(bottom.x, bottom.y)
        lineTo(center.x, center.y + radius * 0.15f)
        close()
    }
    drawPath(rightFace, color = strokeColor.copy(alpha = 0.18f))
    drawPath(rightFace, color = strokeColor.copy(alpha = 0.85f), style = Stroke(width = 1.2f))
}
