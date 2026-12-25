// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.BuildConfig
import com.whale.app.R
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.switch
import com.whale.app.ui.feature.update.UpdateDialog
import com.whale.app.ui.feature.update.UpdateStatus
import com.whale.app.ui.feature.update.UpdateViewModel
import kotlinx.coroutines.launch

@Composable
fun AboutPage(
    onNavigateBack: () -> Unit,
    onOpenCredits: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    updates: UpdateViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val update by updates.uiState.collectAsStateWithLifecycle()
    val openUrl = rememberUrlOpener()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val versionName = AboutConfig.versionName(BuildConfig.VERSION_NAME)
    AboutPageContent(
        versionName = versionName,
        updateStatus = update.status,
        autoUpdate = state.app.appAutoUpdate,
        onAutoUpdateChange = { value -> viewModel.updateApp { it.copy(appAutoUpdate = value) } },
        onOpenUrl = openUrl,
        onOpenCredits = onOpenCredits,
        onCheckForUpdate = updates::checkNow,
        onCopyVersion = {
            scope.launch {
                clipboard.copy(versionReport(versionName, state.ytDlpVersion))
                Toast.makeText(context, R.string.pref_info_copied, Toast.LENGTH_SHORT).show()
            }
        },
        onNavigateBack = onNavigateBack,
    )
    update.offer?.let { UpdateDialog(it, openUrl, onDismiss = updates::closeOffer) }
}

@Composable
internal fun AboutPageContent(
    versionName: String,
    updateStatus: UpdateStatus,
    autoUpdate: Boolean,
    onAutoUpdateChange: (Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenCredits: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onCopyVersion: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    SettingsPage(R.string.pref_about, onNavigateBack) {
        preference(R.string.pref_readme, R.string.pref_readme_desc, Icons.Outlined.Description) { onOpenUrl(AboutConfig.REPO_URL) }
        preference(R.string.pref_release, R.string.pref_release_desc, Icons.Outlined.NewReleases) { onOpenUrl(AboutConfig.RELEASE_URL) }
        preference(R.string.pref_github_issue, R.string.pref_github_issue_desc, Icons.AutoMirrored.Outlined.HelpOutline) { onOpenUrl(AboutConfig.ISSUES_URL) }
        preference(R.string.pref_sponsor, R.string.pref_sponsor_desc, Icons.Outlined.VolunteerActivism) { onOpenUrl(AboutConfig.SPONSOR_URL) }
        preference(R.string.pref_x, AboutConfig.X_URL, Icons.Outlined.AlternateEmail) { onOpenUrl(AboutConfig.X_URL) }
        preference(R.string.pref_credits, R.string.pref_credits_desc, Icons.Outlined.AutoAwesome, onClick = onOpenCredits)
        switch(R.string.pref_auto_update, R.string.pref_check_for_updates_desc, Icons.Outlined.Update, autoUpdate) { onAutoUpdateChange(!autoUpdate) }
        item(R.string.pref_version, "item") {
            PreferenceItem(
                title = stringResource(R.string.pref_version),
                description = listOfNotNull(versionName, updateStatus.message()?.let { stringResource(it) }).joinToString("\n"),
                icon = Icons.Outlined.Info,
                onClickLabel = stringResource(R.string.update_check),
                onLongClickLabel = stringResource(android.R.string.copy),
                onLongClick = onCopyVersion,
                onClick = onCheckForUpdate,
            )
        }
        item {
            Text(
                text = stringResource(R.string.about_footer),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
            )
        }
    }
}

@StringRes
private fun UpdateStatus.message(): Int? = when (this) {
    UpdateStatus.Idle -> null
    UpdateStatus.Checking -> R.string.update_checking
    UpdateStatus.UpToDate -> R.string.update_up_to_date
    UpdateStatus.Available -> R.string.update_available
    UpdateStatus.Failed -> R.string.update_check_failed
}

private fun versionReport(versionName: String, ytDlpVersion: String?): String = listOfNotNull(
    "Whale $versionName (${BuildConfig.VERSION_CODE})",
    ytDlpVersion?.let { "yt-dlp $it" },
    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    "${Build.MANUFACTURER} ${Build.MODEL}",
).joinToString("\n")
