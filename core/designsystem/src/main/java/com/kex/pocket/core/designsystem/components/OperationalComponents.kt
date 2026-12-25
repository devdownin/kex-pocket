package com.kex.pocket.core.designsystem.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.KexMonoFamily
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.EvidenceItem
import com.kex.pocket.core.model.EvidenceStatus

private const val MAX_EVIDENCE_BYTES = 10_240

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
