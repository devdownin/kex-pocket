package com.kex.pocket.feature.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.AgentStatusIndicator
import com.kex.pocket.core.designsystem.components.EpistemicBlock
import com.kex.pocket.core.designsystem.components.EvidencePanel
import com.kex.pocket.core.designsystem.components.HolographicAiCube3D
import com.kex.pocket.core.designsystem.components.KexGlassCard
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.AgentMessage
import com.kex.pocket.core.model.EvidenceItem
import com.kex.pocket.core.model.EvidenceStatus

@Composable
fun AgentScreen(
    initialContextEntityId: String? = null,
    onOpenAction: (String) -> Unit,
    viewModel: AgentViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalKexColors.current
    var inputText by remember { mutableStateOf("") }
    var inspectedEvidence by remember { mutableStateOf<EvidenceItem?>(null) }

    LaunchedEffect(initialContextEntityId) {
        if (!initialContextEntityId.isNullOrBlank()) {
            viewModel.focusEntity(initialContextEntityId)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Pinned Active Context Banner
        KexGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            accentColor = colors.cyan,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.contextBanner.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurfacePrimary,
                        modifier = Modifier.weight(1f)
                    )
                    AgentStatusIndicator(state = state.contextBanner.agentState)
                }
                Text(
                    text = "Skill: ${state.contextBanner.activeSkill} · MCP: ${state.contextBanner.mcpTools.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceSecondary
                )
            }
        }

        // Structured Conversation Feed
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.messages, key = { it.id }) { msg ->
                if (msg.isFromUser) {
                    UserMessageBubble(msg)
                } else {
                    StructuredAgentCard(
                        message = msg,
                        onEvidenceClick = { inspectedEvidence = it },
                        onRecommendationClick = onOpenAction
                    )
                }
            }
        }

        // Contextual Quick Prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.quickPrompts.forEach { qp ->
                AssistChip(
                    onClick = { viewModel.sendPrompt(qp.promptText) },
                    label = { Text(qp.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Parler à l'agent...") },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.cyan,
                    unfocusedBorderColor = colors.outline,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        viewModel.sendPrompt(inputText)
                        inputText = ""
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.cyan)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Envoyer",
                    tint = Color(0xFF04101A)
                )
            }
        }
    }

    inspectedEvidence?.let { evidence ->
        AlertDialog(
            onDismissRequest = { inspectedEvidence = null },
            title = { Text("Preuve MCP · ${evidence.label}") },
            text = { EvidencePanel(evidence = evidence) },
            confirmButton = {
                TextButton(onClick = { inspectedEvidence = null }) {
                    Text("Fermer")
                }
            }
        )
    }
}

@Composable
private fun UserMessageBubble(msg: AgentMessage) {
    val colors = LocalKexColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(colors.electricBlue.copy(alpha = 0.22f))
                .border(1.dp, colors.electricBlue.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = "${msg.senderLabel} · ${msg.timestampLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.cyan
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = msg.text.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfacePrimary
            )
        }
    }
}

@Composable
private fun StructuredAgentCard(
    message: AgentMessage,
    onEvidenceClick: (EvidenceItem) -> Unit,
    onRecommendationClick: (String) -> Unit
) {
    val colors = LocalKexColors.current
    KexGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = if (message.showHeroAiCube) colors.cyan else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message.senderLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfacePrimary
                )
                Text(
                    text = message.timestampLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceSecondary
                )
            }

            if (message.showHeroAiCube) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.backgroundDeep.copy(alpha = 0.7f))
                        .border(1.dp, colors.cyan.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HolographicAiCube3D(
                        size = 112.dp,
                        accentColor = colors.cyan,
                        secondaryColor = colors.electricBlue
                    )
                    message.liveStatusLabel?.let { status ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.emerald)
                            )
                            Text(
                                text = status,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.emerald
                            )
                        }
                    }
                }
            }

            if (!message.text.isNullOrBlank()) {
                Text(
                    text = message.text!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfacePrimary
                )
            }

            if (message.bulletFindings.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    message.bulletFindings.forEach { bullet ->
                        Text(
                            text = bullet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfacePrimary
                        )
                    }
                }
            }

            message.epistemicBlocks.forEach { block ->
                EpistemicBlock(
                    type = block.type,
                    source = block.source,
                    content = block.content
                )
            }

            if (message.comparisonTable.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.backgroundDeep)
                        .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Période", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary, modifier = Modifier.weight(1f))
                        Text("Latence P95", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary, modifier = Modifier.weight(1f))
                        Text("Erreurs", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceSecondary, modifier = Modifier.weight(0.8f))
                    }
                    HorizontalDivider(color = colors.outline)
                    message.comparisonTable.forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(row.period, style = MaterialTheme.typography.bodySmall, color = colors.onSurfacePrimary, modifier = Modifier.weight(1f))
                            Text(row.latencyP95, style = MaterialTheme.typography.labelMedium, color = colors.cyan, modifier = Modifier.weight(1f))
                            Text(row.errorRate, style = MaterialTheme.typography.labelMedium, color = colors.amber, modifier = Modifier.weight(0.8f))
                        }
                    }
                }
            }

            if (message.evidences.isNotEmpty()) {
                Text(
                    text = "Evidences",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfaceSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    message.evidences.forEach { ev ->
                        val chipColor = when (ev.status) {
                            EvidenceStatus.OK -> colors.emerald
                            EvidenceStatus.WARNING -> colors.amber
                            EvidenceStatus.ERROR -> colors.crimson
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(chipColor.copy(alpha = 0.14f))
                                .border(1.dp, chipColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .clickable { onEvidenceClick(ev) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (ev.status == EvidenceStatus.WARNING) Icons.Default.Warning else Icons.Default.Check,
                                contentDescription = null,
                                tint = chipColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = ev.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfacePrimary
                            )
                        }
                    }
                }
            }

            message.recommendationCta?.let { rec ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.emerald.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Recommandation :",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = rec.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurfacePrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onRecommendationClick(rec.actionId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.emerald,
                            contentColor = Color(0xFF03150E)
                        )
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(rec.buttonLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
