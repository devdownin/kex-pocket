package com.kex.pocket.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors

data class ChartPart(val label: String, val count: Int, val color: Color)

/** Les parts d'un total, comptes écrits dessous ; une part nulle reste écrite, sans segment. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareBar(
    parts: List<ChartPart>,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val present = parts.filter { it.count > 0 }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (present.isEmpty()) colors.outline.copy(alpha = 0.25f) else Color.Transparent),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            present.forEach { part ->
                Box(
                    modifier = Modifier
                        .weight(part.count.toFloat())
                        .height(12.dp)
                        .background(part.color)
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { part ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) {}
                ) {
                    Box(modifier = Modifier.size(8.dp).background(part.color, RoundedCornerShape(2.dp)))
                    Text(
                        text = "${part.count} ${part.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfacePrimary
                    )
                }
            }
        }
    }
}

/** Des comptes comparés à la même échelle, celle du plus grand. */
@Composable
fun CountBars(
    parts: List<ChartPart>,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val max = parts.maxOfOrNull { it.count.toLong() }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.forEach { part ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {}
            ) {
                Text(
                    text = part.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary,
                    modifier = Modifier.width(112.dp)
                )
                MagnitudeBar(
                    fraction = barFraction(part.count.toLong(), max),
                    color = part.color,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${part.count}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfacePrimary
                )
            }
        }
    }
}
