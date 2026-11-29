package com.whale.app.ui.feature.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.whale.app.BuildConfig
import com.whale.app.R

@Composable
fun SettingsScreen(
    category: SettingsCategory,
    onNavigateBack: () -> Unit,
) {
    SettingsPageScaffold(title = stringResource(category.titleRes), onNavigateBack = onNavigateBack) {
        when (category) {
            SettingsCategory.About -> aboutRows()
            else -> Unit
        }
    }
}

private fun LazyListScope.aboutRows() {
    // ---- about ----
    item { ValueRow(R.string.setting_version, BuildConfig.VERSION_NAME) {} }
    item { ValueRow(R.string.setting_license, stringResource(R.string.license_text)) {} }
}
