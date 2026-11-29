// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings

import android.net.ConnectivityManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.ui.feature.settings.components.SettingItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRootPage(
    onNavigateBack: () -> Unit,
    onOpenCategory: (SettingsCategory) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val metered = remember {
        context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val typography = MaterialTheme.typography

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            val overrideTypography =
                remember(typography) { typography.copy(headlineMedium = typography.displaySmall) }

            MaterialTheme(typography = overrideTypography) {
                LargeTopAppBar(
                    title = { Text(text = stringResource(id = R.string.pref_settings)) },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    expandedHeight = TopAppBarDefaults.LargeAppBarExpandedHeight + 24.dp,
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(contentPadding = innerPadding) {
            items(SettingsCategory.entries) { category ->
                val icon =
                    when (category) {
                        SettingsCategory.General -> Icons.Rounded.SettingsApplications
                        SettingsCategory.Directory -> Icons.Rounded.Folder
                        SettingsCategory.Format ->
                            if (state.download.extractAudio) Icons.Rounded.AudioFile
                            else Icons.Rounded.VideoFile
                        SettingsCategory.Network ->
                            if (metered) Icons.Rounded.SignalCellular4Bar
                            else Icons.Rounded.SignalWifi4Bar
                        SettingsCategory.Commands -> Icons.Rounded.Terminal
                        SettingsCategory.Appearance -> Icons.Rounded.Palette
                        SettingsCategory.Interaction -> Icons.Rounded.ViewComfy
                        SettingsCategory.About -> Icons.Rounded.Info
                    }
                SettingItem(
                    title = stringResource(category.titleRes),
                    description = stringResource(category.descriptionRes),
                    icon = icon,
                ) {
                    onOpenCategory(category)
                }
            }
        }
    }
}
