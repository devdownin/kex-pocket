package com.kex.pocket.core.designsystem.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.designsystem.theme.LocalReducedMotion
import com.kex.pocket.core.model.AgentState
import com.kex.pocket.core.model.ConnectionState
import com.kex.pocket.core.model.HealthStatus
import com.kex.pocket.core.model.IncidentSeverity
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.NotificationEntry

@Composable
fun GlobalHealthIndicator(
    healthScore: Int,
    healthStatus: HealthStatus,
    healthyApps: Int,
    totalApps: Int,
    activeAgents: Int,
    totalAgents: Int,
    openIncidents: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SystemHealthRing3D(
            healthScore = healthScore,
            healthStatus = healthStatus
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "$healthyApps/$totalApps Apps saines · $activeAgents/$totalAgents Agents actifs · $openIncidents Incidents",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceSecondary
        )
    }
}

@Composable
fun AgentStatusIndicator(
    state: AgentState,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val reducedMotion = LocalReducedMotion.current
    val accent = when (state) {
        AgentState.ACTIVE -> colors.emerald
        AgentState.INVESTIGATING -> colors.cyan
        AgentState.WAITING_APPROVAL -> colors.amber
        AgentState.PAUSED -> colors.slate
        AgentState.ERROR -> colors.crimson
    }
    val dotAlpha = if (reducedMotion || state == AgentState.PAUSED) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "agentDot")
        val a by infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "alpha"
        )
        a
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = dotAlpha))
        )
        Text(
            text = state.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
    }
}

@Composable
fun IncidentSeverityBadge(
    severity: IncidentSeverity,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val (accent, icon) = when (severity) {
        IncidentSeverity.P1 -> colors.crimson to Icons.Default.Error
        IncidentSeverity.P2 -> colors.amber to Icons.Default.Warning
        IncidentSeverity.P3 -> colors.cyan to Icons.Default.Info
        IncidentSeverity.P4 -> colors.emerald to Icons.Default.CheckCircle
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
        Text(
            text = "${severity.code} ${severity.label}",
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
    }
}

@Composable
fun EnvironmentSelector(
    currentEnvironment: KexEnvironment,
    onEnvironmentSelected: (KexEnvironment) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    var expanded by remember { mutableStateOf(false) }
    var pendingProdConfirm by remember { mutableStateOf(false) }

    val pillColor = when (currentEnvironment) {
        KexEnvironment.PROD_EU_WEST -> colors.crimson
        KexEnvironment.RECETTE -> colors.amber
        KexEnvironment.DEV -> colors.emerald
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(pillColor.copy(alpha = 0.16f))
                .border(1.dp, pillColor.copy(alpha = 0.72f), RoundedCornerShape(999.dp))
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (currentEnvironment.isProduction) colors.emerald else pillColor)
            )
            Text(
                text = currentEnvironment.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = if (currentEnvironment.isProduction) colors.onSurfacePrimary else pillColor
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Changer d'environnement",
                tint = colors.onSurfaceSecondary,
                modifier = Modifier.size(16.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            KexEnvironment.entries.forEach { env ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = env.displayName,
                            color = if (env.isProduction) colors.crimson else colors.onSurfacePrimary,
                            fontWeight = if (env == currentEnvironment) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        expanded = false
                        if (env == currentEnvironment) return@DropdownMenuItem
                        if (env.isProduction) {
                            pendingProdConfirm = true
                        } else {
                            onEnvironmentSelected(env)
                        }
                    }
                )
            }
        }
    }

    if (pendingProdConfirm) {
        AlertDialog(
            onDismissRequest = { pendingProdConfirm = false },
            title = { Text("Basculer sur PROD-EU-WEST ?") },
            text = {
                Text("Vous allez basculer sur l'environnement de Production. Toute action opérationnelle exigera une validation biométrique et sera journalisée.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingProdConfirm = false
                        onEnvironmentSelected(KexEnvironment.PROD_EU_WEST)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.crimson)
                ) {
                    Text("Confirmer PROD")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingProdConfirm = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
fun DataFreshnessIndicator(
    connectionState: ConnectionState,
    label: String,
    isStale: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val accent = when {
        connectionState == ConnectionState.OFFLINE -> colors.crimson
        isStale || connectionState == ConnectionState.RECONNECTING -> colors.amber
        else -> colors.cyan
    }

    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = if (connectionState == ConnectionState.OFFLINE) Icons.Default.CloudOff else Icons.Default.Sensors,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accent
        )
    }
}

@Composable
fun NotificationItem(
    entry: NotificationEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val borderTint = if (!entry.isRead) colors.cyan else null
    KexGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        accentColor = borderTint,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = if (entry.severity == IncidentSeverity.P1) colors.crimson else colors.cyan,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IncidentSeverityBadge(severity = entry.severity)
                    Text(
                        text = "${entry.environment.code} · ${entry.timestampLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceSecondary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfacePrimary
                )
                Text(
                    text = entry.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    KexGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = colors.emerald,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = colors.onSurfacePrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceSecondary)
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    cause: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    KexGlassCard(modifier = modifier.fillMaxWidth(), accentColor = colors.crimson) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Error,
                contentDescription = null,
                tint = colors.crimson,
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = message, style = MaterialTheme.typography.titleMedium, color = colors.onSurfacePrimary)
            if (!cause.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = cause, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceSecondary)
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRetry,
                border = BorderStroke(1.dp, colors.cyan)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Réessayer")
            }
        }
    }
}
