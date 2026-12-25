// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.SignalWifi4Bar
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewComfy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.ui.components.CollapsingPage

@Composable
fun SettingsRootPage(onNavigateBack: () -> Unit, onOpenCategory: (SettingsCategory) -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CollapsingPage(stringResource(R.string.pref_settings), onNavigateBack, prominent = true) { padding ->
        LazyColumn(contentPadding = padding) {
            items(SettingsCategory.entries, key = { it.name }) { category ->
                CategoryRow(
                    title = stringResource(category.titleRes),
                    description = stringResource(category.descriptionRes),
                    icon = when (category) {
                        SettingsCategory.General -> Icons.Rounded.SettingsApplications
                        SettingsCategory.Directory -> Icons.Rounded.Folder
                        SettingsCategory.Format -> if (state.download.extractAudio) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile
                        SettingsCategory.Network -> if (viewModel.isMetered) Icons.Rounded.SignalCellular4Bar else Icons.Rounded.SignalWifi4Bar
                        SettingsCategory.Commands -> Icons.Rounded.Terminal
                        SettingsCategory.Appearance -> Icons.Rounded.Palette
                        SettingsCategory.Interaction -> Icons.Rounded.ViewComfy
                        SettingsCategory.About -> Icons.Rounded.Info
                    },
                    onClick = { onOpenCategory(category) },
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(title: String, description: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            Text(
                text = description,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
