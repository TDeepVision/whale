// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.BuildConfig
import com.whale.app.R
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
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
    val versionName = AboutConfig.versionName(BuildConfig.VERSION_NAME)

    val copyInfo: (String) -> Unit = { text ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("info", text)))
            Toast.makeText(context, R.string.pref_info_copied, Toast.LENGTH_SHORT).show()
        }
    }

    AboutPageContent(
        versionName = versionName,
        autoUpdate = state.app.appAutoUpdate,
        onAutoUpdateChange = { value -> viewModel.updateApp { it.copy(appAutoUpdate = value) } },
        onOpenUrl = { url ->
            if (!launchUriSafely(url, uriHandler::openUri)) {
                Toast.makeText(context, url, Toast.LENGTH_SHORT).show()
            }
        },
        onOpenCredits = onOpenCredits,
        onCopyVersion = { copyInfo(versionReport(versionName, state.ytDlpVersion)) },
        onNavigateBack = onNavigateBack,
    )
}

@Composable
internal fun AboutPageContent(
    versionName: String,
    autoUpdate: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenCredits: () -> Unit,
    onCopyVersion: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    SettingsPageScaffold(stringResource(R.string.pref_about), onNavigateBack) {
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_readme),
                description = stringResource(R.string.pref_readme_desc),
                icon = Icons.Outlined.Description,
                onClick = { onOpenUrl(AboutConfig.REPO_URL) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_release),
                description = stringResource(R.string.pref_release_desc),
                icon = Icons.Outlined.NewReleases,
                onClick = { onOpenUrl(AboutConfig.RELEASE_URL) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_github_issue),
                description = stringResource(R.string.pref_github_issue_desc),
                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                onClick = { onOpenUrl(AboutConfig.ISSUES_URL) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_sponsor),
                description = stringResource(R.string.pref_sponsor_desc),
                icon = Icons.Outlined.VolunteerActivism,
                onClick = { onOpenUrl(AboutConfig.SPONSOR_URL) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_x),
                description = AboutConfig.X_URL,
                icon = Icons.Outlined.AlternateEmail,
                onClick = { onOpenUrl(AboutConfig.X_URL) },
            )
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
            PreferenceSwitch(
                title = stringResource(R.string.pref_auto_update),
                description = stringResource(R.string.pref_check_for_updates_desc),
                icon = Icons.Outlined.Update,
                isChecked = autoUpdate,
                onClick = { onAutoUpdateChange(!autoUpdate) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_version),
                description = versionName,
                icon = Icons.Outlined.Info,
                onClick = onCopyVersion,
            )
        }
        item {
            AboutFooter()
        }
    }
}

@Composable
private fun AboutFooter() {
    Text(
        text = stringResource(R.string.about_footer),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp).navigationBarsPadding(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
    )
}

private fun versionReport(versionName: String, ytDlpVersion: String?): String = buildString {
    append("Whale $versionName (${BuildConfig.VERSION_CODE})\n")
    if (ytDlpVersion != null) append("yt-dlp $ytDlpVersion\n")
    append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
    append("${Build.MANUFACTURER} ${Build.MODEL}")
}
