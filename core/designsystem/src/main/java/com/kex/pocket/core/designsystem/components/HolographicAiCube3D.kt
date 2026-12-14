package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private val CubeVertices = listOf(
    Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f),
    Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f)
)

private val OctaVertices = listOf(
    Vec3(0f, -1.35f, 0f), Vec3(0f, 1.35f, 0f),
    Vec3(-1.35f, 0f, 0f), Vec3(1.35f, 0f, 0f),
    Vec3(0f, 0f, -1.35f), Vec3(0f, 0f, 1.35f)
)

private val CubeEdges = listOf(
    0 to 1, 1 to 2, 2 to 3, 3 to 0,
    4 to 5, 5 to 6, 6 to 7, 7 to 4,
    0 to 4, 1 to 5, 2 to 6, 3 to 7
)

private val OctaEdges = listOf(
    0 to 2, 0 to 3, 0 to 4, 0 to 5,
    1 to 2, 1 to 3, 1 to 4, 1 to 5,
    2 to 4, 4 to 3, 3 to 5, 5 to 2
)

/**
 * True perspective-projected 3D rotating wireframe holographic AI neural polyhedron.
 * Respects LocalReducedMotion by freezing at an iconic isometric angle.
 */
@Composable
fun HolographicAiCube3D(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    accentColor: Color = LocalKexColors.current.cyan,
    secondaryColor: Color = LocalKexColors.current.electricBlue
) {
    val reducedMotion = LocalReducedMotion.current
    val angleY: Float
    val angleX: Float
    val pulse: Float

    if (reducedMotion) {
        angleY = 0.65f
        angleX = 0.45f
        pulse = 0.7f
    } else {
        val infinite = rememberInfiniteTransition(label = "aiCube3D")
        val rotY by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rotY"
        )
        val rotX by infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(4500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "rotX"
        )
        val glow by infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow"
        )
        angleY = rotY
        angleX = rotX
        pulse = glow
    }

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val scale = this.size.minDimension * 0.27f

        // Holographic core radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.36f * pulse),
                    secondaryColor.copy(alpha = 0.16f * pulse),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = this.size.minDimension * 0.48f
            ),
            radius = this.size.minDimension * 0.48f,
            center = Offset(cx, cy)
        )

        fun project(v: Vec3): Pair<Offset, Float> {
            val cosY = cos(angleY)
            val sinY = sin(angleY)
            val x1 = v.x * cosY - v.z * sinY
            val z1 = v.x * sinY + v.z * cosY

            val cosX = cos(angleX)
            val sinX = sin(angleX)
            val y2 = v.y * cosX - z1 * sinX
            val z2 = v.y * sinX + z1 * cosX

            val perspective = 3.6f / (3.6f - z2)
            return Offset(cx + x1 * scale * perspective, cy + y2 * scale * perspective) to z2
        }

        // Outer octahedron wireframe
        val octaProjected = OctaVertices.map { project(it) }
        OctaEdges.forEach { (a, b) ->
            val (p1, z1) = octaProjected[a]
            val (p2, z2) = octaProjected[b]
            val depthAlpha = (((z1 + z2) / 2f + 1.5f) / 3f).coerceIn(0.25f, 0.9f)
            drawLine(
                color = secondaryColor.copy(alpha = depthAlpha * 0.72f),
                start = p1,
                end = p2,
                strokeWidth = 1.4.dp.toPx()
            )
        }

        // Inner cube wireframe
        val cubeProjected = CubeVertices.map { project(it) }
        CubeEdges.forEach { (a, b) ->
            val (p1, z1) = cubeProjected[a]
            val (p2, z2) = cubeProjected[b]
            val depthAlpha = (((z1 + z2) / 2f + 1.5f) / 3f).coerceIn(0.35f, 1f)
            drawLine(
                color = accentColor.copy(alpha = depthAlpha),
                start = p1,
                end = p2,
                strokeWidth = 1.6.dp.toPx()
            )
        }

        // Glowing vertices
        cubeProjected.forEach { (pt, z) ->
            val r = (2.1f + ((z + 1.5f) / 3f) * 1.6f).dp.toPx()
            drawCircle(color = accentColor.copy(alpha = 0.35f), radius = r * 1.8f, center = pt)
            drawCircle(color = Color.White.copy(alpha = 0.92f), radius = r * 0.55f, center = pt)
        }

        // Center neural core
        drawCircle(
            color = Color.White.copy(alpha = 0.85f * pulse),
            radius = this.size.minDimension * 0.06f,
            center = Offset(cx, cy)
        )
    }
}
