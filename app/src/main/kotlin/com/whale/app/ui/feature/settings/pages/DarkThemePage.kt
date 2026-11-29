// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceSingleChoiceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import com.whale.app.ui.feature.settings.components.PreferenceSwitchVariant

@Composable
fun DarkThemePage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app

    SettingsPageScaffold(stringResource(R.string.pref_dark_theme), onNavigateBack) {
        item {
            PreferenceSingleChoiceItem(
                text = stringResource(R.string.pref_follow_system),
                selected = a.darkTheme == DarkThemeMode.FollowSystem,
            ) { viewModel.updateApp { it.copy(darkTheme = DarkThemeMode.FollowSystem) } }
        }
        item {
            PreferenceSingleChoiceItem(
                text = stringResource(R.string.pref_on),
                selected = a.darkTheme == DarkThemeMode.Dark,
            ) { viewModel.updateApp { it.copy(darkTheme = DarkThemeMode.Dark) } }
        }
        item {
            PreferenceSingleChoiceItem(
                text = stringResource(R.string.pref_off),
                selected = a.darkTheme == DarkThemeMode.Light,
            ) { viewModel.updateApp { it.copy(darkTheme = DarkThemeMode.Light) } }
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_additional_settings)) }
        item {
            PreferenceSwitchVariant(
                title = stringResource(R.string.pref_high_contrast),
                icon = Icons.Outlined.Contrast,
                isChecked = a.highContrast,
                onClick = { viewModel.updateApp { it.copy(highContrast = !it.highContrast) } },
            )
        }
    }
}
