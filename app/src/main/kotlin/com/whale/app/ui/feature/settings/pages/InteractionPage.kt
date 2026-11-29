// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.SingleChoiceDialog

@Composable
fun InteractionPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app
    var showSelectionDialog by remember { mutableStateOf(false) }

    SettingsPageScaffold(stringResource(R.string.pref_interface_and_interaction), onNavigateBack) {
        item { PreferenceSubtitle(stringResource(R.string.pref_settings_before_download)) }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.setting_prepare),
                description = stringResource(R.string.setting_prepare_hint),
                icon = Icons.Outlined.Bolt,
                isChecked = a.prepareAutomatically,
                onClick = { viewModel.updateApp { it.copy(prepareAutomatically = !it.prepareAutomatically) } },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.setting_default_selection),
                description = stringResource(if (a.formatSelection) R.string.option_custom else R.string.option_auto),
                icon = Icons.Outlined.Tune,
                onClick = { showSelectionDialog = true },
            )
        }
    }

    if (showSelectionDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.setting_default_selection),
            icon = Icons.Outlined.Tune,
            current = a.formatSelection,
            options = listOf(
                false to stringResource(R.string.option_auto),
                true to stringResource(R.string.option_custom),
            ),
            onSelect = { value -> viewModel.updateApp { it.copy(formatSelection = value) } },
            onDismiss = { showSelectionDialog = false },
        )
    }
}
