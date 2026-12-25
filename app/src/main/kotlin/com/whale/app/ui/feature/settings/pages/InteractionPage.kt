// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.ui.components.SingleChoiceDialog
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.subtitle
import com.whale.app.ui.feature.settings.components.switch

@Composable
fun InteractionPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app
    var showSelection by rememberSaveable { mutableStateOf(false) }
    SettingsPage(R.string.pref_interface_and_interaction, onNavigateBack) {
        subtitle(R.string.pref_settings_before_download)
        switch(R.string.setting_prepare, R.string.setting_prepare_hint, Icons.Outlined.Bolt, a.prepareAutomatically) {
            viewModel.updateApp { it.copy(prepareAutomatically = !it.prepareAutomatically) }
        }
        preference(R.string.setting_default_selection, selectionOptions.labelOf(a.formatSelection), Icons.Outlined.Tune) { showSelection = true }
    }
    if (showSelection) {
        SingleChoiceDialog(R.string.setting_default_selection, a.formatSelection, selectionOptions, { showSelection = false }, Icons.Outlined.Tune) { value ->
            viewModel.updateApp { it.copy(formatSelection = value) }
        }
    }
}

private val selectionOptions = listOf(false to R.string.option_auto, true to R.string.option_custom)
