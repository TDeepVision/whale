// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.BuildConfig
import com.whale.app.R
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceItem
import kotlinx.coroutines.launch

@Composable
fun AboutPage(
    onNavigateBack: () -> Unit,
    onOpenCredits: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val copyInfo: (String) -> Unit = { text ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("info", text)))
            Toast.makeText(context, R.string.pref_info_copied, Toast.LENGTH_SHORT).show()
        }
    }

    SettingsPageScaffold(stringResource(R.string.pref_about), onNavigateBack) {
        if (BuildConfig.REPO_URL.isNotBlank()) {
            item {
                PreferenceItem(
                    title = stringResource(R.string.pref_readme),
                    description = stringResource(R.string.pref_readme_desc),
                    icon = Icons.Outlined.Description,
                    onClick = { uriHandler.openUri(BuildConfig.REPO_URL) },
                )
            }
        }
        if (BuildConfig.RELEASE_URL.isNotBlank()) {
            item {
                PreferenceItem(
                    title = stringResource(R.string.pref_release),
                    description = stringResource(R.string.pref_release_desc),
                    icon = Icons.Outlined.NewReleases,
                    onClick = { uriHandler.openUri(BuildConfig.RELEASE_URL) },
                )
            }
        }
        if (BuildConfig.SPONSOR_URL.isNotBlank()) {
            item {
                PreferenceItem(
                    title = stringResource(R.string.pref_sponsor),
                    description = stringResource(R.string.pref_sponsor_desc),
                    icon = Icons.Outlined.VolunteerActivism,
                    onClick = { uriHandler.openUri(BuildConfig.SPONSOR_URL) },
                )
            }
        }
        if (BuildConfig.TELEGRAM_URL.isNotBlank()) {
            item {
                PreferenceItem(
                    title = stringResource(R.string.pref_telegram_channel),
                    description = BuildConfig.TELEGRAM_URL,
                    icon = Icons.AutoMirrored.Outlined.Send,
                    onClick = { uriHandler.openUri(BuildConfig.TELEGRAM_URL) },
                )
            }
        }
        if (BuildConfig.MATRIX_URL.isNotBlank()) {
            item {
                PreferenceItem(
                    title = stringResource(R.string.pref_matrix_space),
                    description = BuildConfig.MATRIX_URL,
                    icon = Icons.Outlined.Forum,
                    onClick = { uriHandler.openUri(BuildConfig.MATRIX_URL) },
                )
            }
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_credits),
                description = stringResource(R.string.pref_credits_desc),
                icon = Icons.Outlined.AutoAwesome,
                onClick = onOpenCredits,
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_version),
                description = BuildConfig.VERSION_NAME,
                icon = Icons.Outlined.Info,
                onClick = { copyInfo(versionReport(state.ytDlpVersion)) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_package_name),
                description = context.packageName,
                onClick = { copyInfo(context.packageName) },
            )
        }
    }
}

private fun versionReport(ytDlpVersion: String?): String = buildString {
    append("Whale ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
    if (ytDlpVersion != null) append("yt-dlp $ytDlpVersion\n")
    append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
    append("${Build.MANUFACTURER} ${Build.MODEL}")
}
