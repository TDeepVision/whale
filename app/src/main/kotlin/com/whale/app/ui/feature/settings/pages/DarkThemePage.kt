// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceChoice
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.subtitle
import com.whale.app.ui.feature.settings.components.switch

val DarkThemeOptions =
    listOf(DarkThemeMode.FollowSystem to R.string.pref_follow_system, DarkThemeMode.Dark to R.string.pref_on, DarkThemeMode.Light to R.string.pref_off)

@Composable
fun DarkThemePage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app
    SettingsPage(R.string.pref_dark_theme, onNavigateBack) {
        items(DarkThemeOptions, contentType = { "choice" }) { (mode, label) ->
            PreferenceChoice(stringResource(label), a.darkTheme == mode) { viewModel.updateApp { it.copy(darkTheme = mode) } }
        }
        subtitle(R.string.pref_additional_settings)
        switch(R.string.pref_high_contrast, null, Icons.Outlined.Contrast, a.highContrast) { viewModel.updateApp { it.copy(highContrast = !it.highContrast) } }
    }
}
