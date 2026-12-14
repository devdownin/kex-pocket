package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.TopologyGraph
import com.kex.pocket.core.model.TopologyNode
import com.kex.pocket.core.model.TopologyNodeState
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Interactive 3D Isometric Incident Topology Card (from the mockup):
 * renders 3D beveled cylinders/spheres connected by glowing animated arrows.
 * Tapping any node highlights its telemetry sublabel.
 */
@Composable
fun IncidentTopology3DCanvas(
    topology: TopologyGraph,
    modifier: Modifier = Modifier,
    onNodeSelected: ((TopologyNode) -> Unit)? = null
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current
    var selectedNodeId by remember(topology) {
        mutableStateOf(
            topology.nodes.firstOrNull { it.state == TopologyNodeState.CRITICAL }?.id
                ?: topology.nodes.firstOrNull()?.id
        )
    }

    val pulse: Float
    val flowProgress: Float
    if (reducedMotion) {
        pulse = 0.7f
        flowProgress = 0.5f
    } else {
        val infinite = rememberInfiniteTransition(label = "topology3d")
        val p by infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1300, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "topoPulse"
        )
        val f by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "topoFlow"
        )
        pulse = p
        flowProgress = f
    }

    val selectedNode = topology.nodes.firstOrNull { it.id == selectedNodeId }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (colors.isDark) Color(0xFF0A1120) else colors.surfaceElevated)
            .border(1.dp, colors.outline.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
            .padding(10.dp)
            .semantics {
                contentDescription = "Topologie 3D de l'incident avec ${topology.nodes.size} nœuds"
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .pointerInput(topology) {
                        detectTapGestures { tap ->
                            val hit = topology.nodes.minByOrNull { node ->
                                val nx = node.normalizedX * size.width
                                val ny = node.normalizedY * size.height
                                hypot(tap.x - nx, tap.y - ny)
                            }
                            if (hit != null) {
                                val nx = hit.normalizedX * size.width
                                val ny = hit.normalizedY * size.height
                                if (hypot(tap.x - nx, tap.y - ny) < 48.dp.toPx()) {
                                    selectedNodeId = hit.id
                                    onNodeSelected?.invoke(hit)
                                }
                            }
                        }
                    }
            ) {
                // Isometric floor plane grid
                val gridColor = colors.cyan.copy(alpha = if (colors.isDark) 0.08f else 0.14f)
                val rows = 4
                for (r in 1..rows) {
                    val y = size.height * (0.2f + r * 0.17f)
                    drawLine(
                        color = gridColor,
                        start = Offset(size.width * 0.06f, y),
                        end = Offset(size.width * 0.94f, y),
                        strokeWidth = 1f
                    )
                }

                val nodeCenters = topology.nodes.associate { node ->
                    node.id to Offset(node.normalizedX * size.width, node.normalizedY * size.height)
                }

                // Glowing directional edges with animated energy packet
                topology.edges.forEach { edge ->
                    val start = nodeCenters[edge.fromNodeId] ?: return@forEach
                    val end = nodeCenters[edge.toNodeId] ?: return@forEach
                    val edgeColor = when (edge.state) {
                        TopologyNodeState.HEALTHY -> colors.emerald
                        TopologyNodeState.WARNING -> colors.amber
                        TopologyNodeState.CRITICAL -> colors.crimson
                    }
                    drawGlowArrow(start, end, edgeColor, flowProgress)
                }

                // 3D Isometric cylinder / sphere nodes
                topology.nodes.forEach { node ->
                    val center = nodeCenters[node.id] ?: return@forEach
                    val nodeColor = when (node.state) {
                        TopologyNodeState.HEALTHY -> colors.emerald
                        TopologyNodeState.WARNING -> colors.cyan
                        TopologyNodeState.CRITICAL -> colors.crimson
                    }
                    val isSelected = node.id == selectedNodeId
                    drawIsometricNode3D(
                        center = center,
                        color = nodeColor,
                        isCritical = node.state == TopologyNodeState.CRITICAL,
                        isSelected = isSelected,
                        pulse = pulse
                    )
                }
            }
        }

        if (selectedNode != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surface.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badgeColor = when (selectedNode.state) {
                    TopologyNodeState.HEALTHY -> colors.emerald
                    TopologyNodeState.WARNING -> colors.amber
                    TopologyNodeState.CRITICAL -> colors.crimson
                }
                Text(
                    text = selectedNode.badgeText?.let { "[$it] ${selectedNode.label}" } ?: selectedNode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeColor
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = selectedNode.sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

private fun DrawScope.drawGlowArrow(
    start: Offset,
    end: Offset,
    color: Color,
    flowProgress: Float
) {
    // Soft glow beam
    drawLine(
        color = color.copy(alpha = 0.25f),
        start = start,
        end = end,
        strokeWidth = 7.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Core beam
    drawLine(
        color = color.copy(alpha = 0.9f),
        start = start,
        end = end,
        strokeWidth = 2.2.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Animated energy pulse moving along the edge
    val px = start.x + (end.x - start.x) * flowProgress
    val py = start.y + (end.y - start.y) * flowProgress
    drawCircle(color = Color.White, radius = 3.dp.toPx(), center = Offset(px, py))

    // Arrowhead near target
    val angle = atan2(end.y - start.y, end.x - start.x)
    val tip = Offset(
        end.x - 19.dp.toPx() * cos(angle),
        end.y - 19.dp.toPx() * sin(angle)
    )
    val arrowLen = 8.dp.toPx()
    val p1 = Offset(
        tip.x - arrowLen * cos(angle - 0.5f),
        tip.y - arrowLen * sin(angle - 0.5f)
    )
    val p2 = Offset(
        tip.x - arrowLen * cos(angle + 0.5f),
        tip.y - arrowLen * sin(angle + 0.5f)
    )
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(head, color = color)
}

private fun DrawScope.drawIsometricNode3D(
    center: Offset,
    color: Color,
    isCritical: Boolean,
    isSelected: Boolean,
    pulse: Float
) {
    val rx = 18.dp.toPx()
    val ry = 10.dp.toPx()
    val cylHeight = 14.dp.toPx()

    // Ambient halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = if (isCritical) 0.45f * pulse else 0.28f),
                Color.Transparent
            ),
            center = center,
            radius = rx * 2.1f
        ),
        radius = rx * 2.1f,
        center = center
    )

    // Cylinder base shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.4f),
        topLeft = Offset(center.x - rx, center.y + cylHeight * 0.35f),
        size = Size(rx * 2f, ry * 1.9f)
    )

    // Cylinder body
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.9f), color.copy(alpha = 0.35f)),
            startX = center.x - rx,
            endX = center.x + rx
        ),
        topLeft = Offset(center.x - rx, center.y - cylHeight * 0.4f),
        size = Size(rx * 2f, cylHeight)
    )

    // Cylinder bottom rim
    drawOval(
        color = color.copy(alpha = 0.7f),
        topLeft = Offset(center.x - rx, center.y + cylHeight * 0.6f - ry),
        size = Size(rx * 2f, ry * 1.8f)
    )

    // Cylinder top specular cap
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.85f), color),
            center = Offset(center.x - rx * 0.25f, center.y - cylHeight * 0.4f),
            radius = rx * 1.4f
        ),
        topLeft = Offset(center.x - rx, center.y - cylHeight * 0.4f - ry),
        size = Size(rx * 2f, ry * 1.8f)
    )

    // Selection ring
    if (isSelected) {
        drawOval(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(center.x - rx * 1.25f, center.y - cylHeight * 0.4f - ry * 1.25f),
            size = Size(rx * 2.5f, ry * 2.3f),
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}
