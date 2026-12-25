package com.kex.pocket.feature.supervision

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kex.pocket.core.designsystem.components.EmptyState
import com.kex.pocket.core.designsystem.components.ErrorState
import com.kex.pocket.core.designsystem.components.GroupLagRow
import com.kex.pocket.core.designsystem.components.LagTrendView
import com.kex.pocket.core.designsystem.components.MagnitudeBar
import com.kex.pocket.core.designsystem.components.barFraction
import com.kex.pocket.core.designsystem.components.countLabel
import com.kex.pocket.core.designsystem.format.KexTimeFormat
import com.kex.pocket.core.designsystem.theme.LocalKexColors
import com.kex.pocket.core.model.LagVerdict
import com.kex.pocket.core.model.TopicCatalog
import com.kex.pocket.core.model.TopicSummary

@Composable
fun TopicsScreen(
    onBack: () -> Unit,
    viewModel: TopicsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TopicsContent(
        state = state,
        onBack = onBack,
        onRefresh = viewModel::refresh,
        onQueryChange = viewModel::search,
        onToggleTopic = viewModel::toggleTopic,
        onLoadTrend = viewModel::loadTrend
    )
}

/** Les topics par volume ; ouvrir une ligne lit le lag de ses groupes. */
@Composable
internal fun TopicsContent(
    state: TopicsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleTopic: (String) -> Unit,
    onLoadTrend: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    val catalog = state.catalog
    Column(modifier = modifier.fillMaxSize()) {
        TopicsHeader(catalog = catalog, onBack = onBack, onRefresh = onRefresh)
        when {
            catalog == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.cyan)
            catalog.unavailable != null -> ErrorState(
                message = "Topics indisponibles",
                cause = catalog.unavailable,
                onRetry = onRefresh,
                modifier = Modifier.padding(12.dp)
            )
            else -> {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Nom du topic") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.cyan, unfocusedBorderColor = colors.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                )
                TopicList(catalog = catalog, state = state, onToggleTopic = onToggleTopic, onLoadTrend = onLoadTrend)
            }
        }
    }
}

@Composable
private fun TopicsHeader(catalog: TopicCatalog?, onBack: () -> Unit, onRefresh: () -> Unit) {
    val colors = LocalKexColors.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour à la supervision", tint = colors.onSurfacePrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Topics Kafka", style = MaterialTheme.typography.titleSmall, color = colors.onSurfacePrimary)
            if (catalog != null && catalog.unavailable == null) {
                Text(
                    text = "${catalog.topics.size} topics · relevé ${KexTimeFormat.clock(catalog.readAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceSecondary
                )
            }
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Relire les topics", tint = colors.onSurfacePrimary)
        }
    }
}

@Composable
private fun TopicList(
    catalog: TopicCatalog,
    state: TopicsUiState,
    onToggleTopic: (String) -> Unit,
    onLoadTrend: (String) -> Unit
) {
    val topics = state.visibleTopics
    val maxRecords = catalog.topics.maxOfOrNull { it.records ?: 0L }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        catalog.partialReason?.let { reason -> item { Note(text = reason) } }
        if (topics.isEmpty()) {
            item {
                EmptyState(
                    title = if (catalog.topics.isEmpty()) "Aucun topic relevé" else "Aucun topic à ce nom",
                    message = if (catalog.topics.isEmpty()) "Le serveur n'en a rendu aucun." else "${catalog.topics.size} topics au total.",
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        items(topics, key = { it.name }) { topic ->
            val isOpen = topic.name == state.openTopic
            TopicRow(
                topic = topic,
                fraction = barFraction(topic.records, maxRecords),
                readAtEpochMs = catalog.readAtEpochMs,
                isOpen = isOpen,
                onClick = { onToggleTopic(topic.name) }
            )
            if (isOpen) TopicGroups(state = state, onLoadTrend = onLoadTrend)
            HorizontalDivider(color = LocalKexColors.current.outline)
        }
    }
}

@Composable
private fun TopicRow(topic: TopicSummary, fraction: Float?, readAtEpochMs: Long, isOpen: Boolean, onClick: () -> Unit) {
    val colors = LocalKexColors.current
    val activity = topic.lastActivityEpochMs?.let { "actif il y a ${KexTimeFormat.duration(readAtEpochMs - it)}" }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (isOpen) "Replier" else "Voir le lag", onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = topic.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurfacePrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (topic.deadLetter) {
                    Text(text = "File d'erreurs", style = MaterialTheme.typography.labelMedium, color = colors.amber)
                }
            }
            MagnitudeBar(fraction = fraction, color = colors.cyan)
            Text(
                text = listOfNotNull(
                    topic.records?.let { "${countLabel(it)} messages" } ?: "messages non mesurés",
                    activity,
                    "${topic.partitions} part."
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceSecondary
            )
        }
        Icon(
            imageVector = if (isOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            tint = colors.onSurfaceSecondary
        )
    }
}

@Composable
private fun TopicGroups(state: TopicsUiState, onLoadTrend: (String) -> Unit) {
    val lag = state.lag
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            lag == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = LocalKexColors.current.cyan)
            lag.unavailable != null -> Note(text = "Lag indisponible : ${lag.unavailable}")
            else -> {
                lag.partialReason?.let { Note(text = it) }
                if (lag.groups.isEmpty()) Note(text = "Aucun groupe relevé sur ce topic.")
                val maxLag = lag.groups.maxOfOrNull { it.recordLag ?: 0L }
                lag.groups.forEach { group ->
                    GroupLagRow(group = group, maxLag = maxLag)
                    if (group.groupId in state.trends) {
                        state.trends[group.groupId]?.let { LagTrendView(trend = it) } ?: Note(text = "Lecture de la tendance…")
                    } else if (group.verdict != LagVerdict.CAUGHT_UP) {
                        TextButton(onClick = { onLoadTrend(group.groupId) }, contentPadding = PaddingValues(0.dp)) {
                            Text("Voir la tendance")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = LocalKexColors.current.onSurfaceSecondary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}
