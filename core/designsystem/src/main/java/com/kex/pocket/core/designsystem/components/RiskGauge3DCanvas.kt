package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.ActionRisk
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Signature 3D Luminous Semi-Circular Risk Gauge (from screen 5 of the mockup):
 * Emerald -> Amber -> Crimson glowing arc with specular highlight and animated needle.
 */
@Composable
fun RiskGauge3DCanvas(
    risk: ActionRisk,
    riskSubtitle: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current
    val needlePos by animateFloatAsState(
        targetValue = risk.normalizedNeedle,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 850, easing = FastOutSlowInEasing),
        label = "riskNeedle"
    )

    val riskColor = when (risk) {
        ActionRisk.LOW -> colors.emerald
        ActionRisk.MODERATE -> colors.amber
        ActionRisk.HIGH -> colors.crimson
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Niveau de risque ${risk.label}, $riskSubtitle" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(122.dp)
            ) {
                val radius = (size.minDimension * 0.82f).coerceAtMost(size.width * 0.40f)
                val center = Offset(size.width / 2f, size.height * 0.88f)
                val arcTopLeft = Offset(center.x - radius, center.y - radius)
                val arcSize = Size(radius * 2f, radius * 2f)
                val strokeWidth = 22.dp.toPx()

                // Ambient glow behind arc
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(riskColor.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(center.x, center.y - radius * 0.35f),
                        radius = radius * 1.25f
                    ),
                    radius = radius * 1.25f,
                    center = Offset(center.x, center.y - radius * 0.35f)
                )

                // Background dark groove
                drawArc(
                    color = colors.outline.copy(alpha = 0.45f),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Segmented 3-zone luminous arc (Emerald -> Amber -> Crimson)
                val segments = listOf(
                    Triple(180f, 58f, colors.cyan),
                    Triple(242f, 56f, colors.amber),
                    Triple(302f, 58f, colors.crimson)
                )
                segments.forEach { (start, sweep, segColor) ->
                    // Glow pass
                    drawArc(
                        color = segColor.copy(alpha = 0.28f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth * 1.4f, cap = StrokeCap.Butt)
                    )
                    // Crisp pass
                    drawArc(
                        color = segColor,
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth * 0.85f, cap = StrokeCap.Butt)
                    )
                }

                // Specular glass highlight arc
                drawArc(
                    color = Color.White.copy(alpha = 0.25f),
                    startAngle = 185f,
                    sweepAngle = 170f,
                    useCenter = false,
                    topLeft = Offset(arcTopLeft.x + 5.dp.toPx(), arcTopLeft.y + 5.dp.toPx()),
                    size = Size(arcSize.width - 10.dp.toPx(), arcSize.height - 10.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Animated needle
                val angleRad = (180.0 + needlePos * 180.0) * PI / 180.0
                val needleLen = radius * 0.82f
                val tip = Offset(
                    center.x + (needleLen * cos(angleRad)).toFloat(),
                    center.y + (needleLen * sin(angleRad)).toFloat()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = center,
                    end = tip,
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White,
                    start = center,
                    end = tip,
                    strokeWidth = 3.2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Metallic 3D hub
                drawCircle(color = colors.surfaceElevated, radius = 10.dp.toPx(), center = center)
                drawCircle(color = riskColor, radius = 6.dp.toPx(), center = center)
                drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = center)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "RISQUE : ${risk.label}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = riskColor
        )
        Text(
            text = riskSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary
        )
    }
}
