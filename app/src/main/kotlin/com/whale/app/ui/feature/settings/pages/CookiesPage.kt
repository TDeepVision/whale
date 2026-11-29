// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceSwitch

@Composable
fun CookiesPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download

    SettingsPageScaffold(stringResource(R.string.pref_cookies), onNavigateBack) {
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_cookies),
                description = stringResource(R.string.pref_cookies_desc),
                icon = Icons.Outlined.Cookie,
                isChecked = d.useCookies,
                onClick = { viewModel.updateDownload { it.copy(useCookies = !it.useCookies) } },
            )
        }
    }
}
