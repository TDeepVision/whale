package com.whale.app.ui.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.BuildConfig
import com.whale.app.R
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DarkThemeMode

@Composable
fun SettingsScreen(
    category: SettingsCategory,
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val a = state.app

    SettingsPageScaffold(title = stringResource(category.titleRes), onNavigateBack = onNavigateBack) {
        when (category) {
            SettingsCategory.Appearance -> appearanceRows(a, viewModel)
            SettingsCategory.About -> aboutRows()
            SettingsCategory.General,
            SettingsCategory.Directory,
            SettingsCategory.Format,
            SettingsCategory.Network,
            SettingsCategory.Commands,
            SettingsCategory.Interaction -> Unit
        }
    }
}

private fun LazyListScope.appearanceRows(a: AppSettings, viewModel: SettingsViewModel) {
    // ---- appearance ----
    item {
        ChoiceRow(
            R.string.setting_dark_theme, a.darkTheme,
            listOf(DarkThemeMode.FollowSystem to R.string.theme_system, DarkThemeMode.Light to R.string.theme_light, DarkThemeMode.Dark to R.string.theme_dark),
        ) { v -> viewModel.updateApp { it.copy(darkTheme = v) } }
    }
    item {
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore(',').substringBefore('-')
        ChoiceRow(
            R.string.setting_language, tag,
            listOf("" to R.string.theme_system, "ar" to R.string.language_arabic, "en" to R.string.language_english),
        ) { v -> AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(v)) }
    }
}

private fun LazyListScope.aboutRows() {
    // ---- about ----
    item { ValueRow(R.string.setting_version, BuildConfig.VERSION_NAME) {} }
    item { ValueRow(R.string.setting_license, stringResource(R.string.license_text)) {} }
}
