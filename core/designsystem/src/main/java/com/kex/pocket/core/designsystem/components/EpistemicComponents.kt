package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.KexColorTokens
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.EpistemicType
import com.kex.pocket.core.model.TimelineEntry

fun EpistemicType.color(colors: KexColorTokens): Color = when (this) {
    EpistemicType.OBSERVATION -> colors.slate
    EpistemicType.HYPOTHESIS -> colors.indigo
    EpistemicType.DIAGNOSTIC -> colors.cyan
    EpistemicType.RECOMMENDATION -> colors.amber
    EpistemicType.EXECUTED -> colors.violet
    EpistemicType.VERIFIED -> colors.emerald
}

fun EpistemicType.icon(): ImageVector = when (this) {
    EpistemicType.OBSERVATION -> Icons.Default.Visibility
    EpistemicType.HYPOTHESIS -> Icons.AutoMirrored.Filled.HelpOutline
    EpistemicType.DIAGNOSTIC -> Icons.Default.Bolt
    EpistemicType.RECOMMENDATION -> Icons.Default.Lightbulb
    EpistemicType.EXECUTED -> Icons.Default.Settings
    EpistemicType.VERIFIED -> Icons.Default.CheckCircle
}

@Composable
fun EpistemicBadge(
    type: EpistemicType,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val accent = type.color(colors)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = type.icon(),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = type.label,
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
    }
}

@Composable
fun EpistemicBlock(
    type: EpistemicType,
    content: String,
    modifier: Modifier = Modifier,
    source: String? = null
) {
    val colors = LocalKexColors.current
    val accent = type.color(colors)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceElevated.copy(alpha = 0.7f))
            .semantics(mergeDescendants = true) {}
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EpistemicBadge(type = type)
                if (!source.isNullOrBlank()) {
                    Text(
                        text = "Source : $source",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfacePrimary
            )
        }
    }
}

@Composable
fun AgentActivityTimeline(
    entries: List<TimelineEntry>,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        entries.forEachIndexed { index, entry ->
            val accent = entry.epistemicType.color(colors)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .semantics(mergeDescendants = true) {}
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(22.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    if (index < entries.lastIndex) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .weight(1f)
                                .background(colors.outline.copy(alpha = 0.7f))
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EpistemicBadge(type = entry.epistemicType)
                        Text(
                            text = entry.timestampLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceSecondary
                        )
                        entry.confidencePercent?.let { conf ->
                            Text(
                                text = "$conf%",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurfacePrimary
                    )
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceSecondary
                    )
                }
            }
        }
    }
}
