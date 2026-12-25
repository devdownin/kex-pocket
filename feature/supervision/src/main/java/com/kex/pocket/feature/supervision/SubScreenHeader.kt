package com.kex.pocket.feature.supervision

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.kex.pocket.core.designsystem.theme.LocalKexColors

/** L'en-tête des écrans ouverts depuis la supervision : retour, titre, ce qui a été lu, relecture. */
@Composable
internal fun SubScreenHeader(
    title: String,
    details: String?,
    refreshLabel: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKexColors.current
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour à la supervision", tint = colors.onSurfacePrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.onSurfacePrimary)
            details?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceSecondary)
            }
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = refreshLabel, tint = colors.onSurfacePrimary)
        }
    }
}
