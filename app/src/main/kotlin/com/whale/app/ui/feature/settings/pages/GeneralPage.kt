// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HistoryToggleOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoneyOff
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PrintDisabled
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.SponsorBlockCategories
import com.whale.app.domain.model.SponsorBlockCategory
import com.whale.app.domain.model.YtDlpChannel
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.CheckRow
import com.whale.app.ui.components.ChoiceRow
import com.whale.app.ui.components.TextInputDialog
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceIcon
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.info
import com.whale.app.ui.feature.settings.components.splitSwitch
import com.whale.app.ui.feature.settings.components.subtitle
import com.whale.app.ui.feature.settings.components.switch
import kotlinx.coroutines.launch

private enum class GeneralDialog { YtDlp, SponsorBlock }

@Composable
fun GeneralPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by rememberSaveable { mutableStateOf<GeneralDialog?>(null) }
    // The archive being edited. Not saved with the page: it can be larger than Android allows for saved state.
    var archive by remember { mutableStateOf<String?>(null) }
    var canNotify by remember { mutableStateOf(hasNotificationPermission(context)) }
    LifecycleResumeEffect(Unit) {
        canNotify = hasNotificationPermission(context)
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = granted
        if (granted) viewModel.updateApp { it.copy(notificationsEnabled = true) }
    }

    SettingsPage(R.string.pref_general_settings, onNavigateBack) {
        if (a.customCommandEnabled) info(R.string.pref_custom_command_enabled_hint)
        item(R.string.pref_ytdlp_update_action, "item") {
            PreferenceItem(
                title = stringResource(R.string.pref_ytdlp_update_action),
                description = state.ytDlpVersion ?: stringResource(R.string.ytdlp_loading),
                leading = {
                    if (state.isUpdating) {
                        CircularProgressIndicator(Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp).padding(2.dp), strokeWidth = 3.dp)
                    } else {
                        PreferenceIcon(Icons.Outlined.Update)
                    }
                },
                trailing = {
                    IconButton(onClick = { dialog = GeneralDialog.YtDlp }) { Icon(Icons.Outlined.Settings, stringResource(R.string.pref_settings)) }
                },
                onClick = { viewModel.updateYtDlp { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() } },
            )
        }
        switch(
            title = R.string.pref_download_notification,
            description = if (canNotify) R.string.pref_download_notification_desc else R.string.pref_permission_denied,
            icon = when {
                !canNotify -> Icons.Outlined.NotificationsOff
                a.notificationsEnabled -> Icons.Outlined.NotificationsActive
                else -> Icons.Outlined.Notifications
            },
            checked = a.notificationsEnabled && canNotify,
        ) {
            if (canNotify) {
                viewModel.updateApp { it.copy(notificationsEnabled = !it.notificationsEnabled) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        switch(
            title = R.string.pref_settings_before_download,
            description = R.string.pref_settings_before_download_desc,
            icon = if (a.configureBeforeDownload) Icons.Outlined.DoneAll else Icons.Outlined.RemoveDone,
            checked = a.configureBeforeDownload,
        ) { viewModel.updateApp { it.copy(configureBeforeDownload = !it.configureBeforeDownload) } }
        switch(R.string.pref_create_thumbnail, R.string.pref_create_thumbnail_summary, Icons.Outlined.Image, d.createThumbnail) {
            viewModel.updateDownload { it.copy(createThumbnail = !it.createThumbnail) }
        }
        switch(R.string.pref_print_details, R.string.pref_print_details_desc, if (d.debug) Icons.Outlined.Print else Icons.Outlined.PrintDisabled, d.debug) {
            viewModel.updateDownload { it.copy(debug = !it.debug) }
        }

        subtitle(R.string.pref_privacy)
        switch(
            title = R.string.pref_private_mode,
            description = R.string.pref_private_mode_desc,
            icon = if (d.privateMode) Icons.Outlined.HistoryToggleOff else Icons.Outlined.History,
            checked = d.privateMode,
        ) { viewModel.updateDownload { it.copy(privateMode = !it.privateMode) } }
        switch(
            title = R.string.pref_disable_preview,
            description = R.string.pref_disable_preview_desc,
            icon = if (a.disablePreview) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            checked = a.disablePreview,
        ) { viewModel.updateApp { it.copy(disablePreview = !it.disablePreview) } }

        subtitle(R.string.pref_advanced_settings)
        switch(R.string.pref_download_playlist, R.string.pref_download_playlist_desc, Icons.AutoMirrored.Outlined.PlaylistAddCheck, d.downloadPlaylist) {
            viewModel.updateDownload { it.copy(downloadPlaylist = !it.downloadPlaylist) }
        }
        splitSwitch(
            title = R.string.pref_download_archive,
            description = R.string.pref_download_archive_desc,
            icon = Icons.Outlined.Archive,
            checked = d.useDownloadArchive,
            onClick = {
                scope.launch { archive = viewModel.readArchive() }
            },
        ) { viewModel.updateDownload { it.copy(useDownloadArchive = !it.useDownloadArchive) } }
        splitSwitch(
            title = R.string.pref_sponsorblock,
            description = R.string.pref_sponsorblock_desc,
            icon = Icons.Outlined.MoneyOff,
            checked = d.sponsorBlock,
            onClick = { dialog = GeneralDialog.SponsorBlock },
        ) { viewModel.updateDownload { it.copy(sponsorBlock = !it.sponsorBlock) } }
        if (d.downloadSubtitle && d.sponsorBlock) info(R.string.pref_subtitle_sponsorblock)
    }

    when (dialog) {
        GeneralDialog.YtDlp -> YtDlpUpdateDialog(a, viewModel::updateApp) { dialog = null }
        GeneralDialog.SponsorBlock -> SponsorBlockDialog(d.sponsorBlockCategories, { dialog = null }) { value ->
            viewModel.updateDownload { it.copy(sponsorBlockCategories = value) }
        }
        null -> Unit
    }
    archive?.let { content ->
        TextInputDialog(
            title = stringResource(R.string.pref_edit_file),
            icon = Icons.Outlined.Edit,
            initial = content,
            onDismiss = { archive = null },
            label = "archive.txt",
            monospace = true,
            lines = 10,
            onConfirm = viewModel::saveArchive,
        )
    }
}

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private val channels = listOf(
    YtDlpChannel.Stable to R.string.channel_stable,
    YtDlpChannel.Nightly to R.string.channel_nightly,
    YtDlpChannel.Master to R.string.channel_master,
)

private val intervals = listOf(
    AppSettings.DAY_MILLIS to R.string.every_day,
    AppSettings.WEEK_MILLIS to R.string.every_week,
    AppSettings.MONTH_MILLIS to R.string.every_month,
)

/** Applies each choice at once, so it only has a "done" button. */
@Composable
private fun YtDlpUpdateDialog(app: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    ActionDialog(stringResource(R.string.pref_update), onDismiss, Icons.Outlined.SyncAlt, R.string.pref_done, cancellable = false) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(app.ytDlpAutoUpdate, role = Role.Switch) { value -> onUpdate { it.copy(ytDlpAutoUpdate = value) } }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.pref_auto_update), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(app.ytDlpAutoUpdate, onCheckedChange = null)
        }
        DialogSubtitle(R.string.pref_update_channel)
        channels.forEach { (value, label) ->
            ChoiceRow(stringResource(label), app.ytDlpChannel == value) { onUpdate { it.copy(ytDlpChannel = value) } }
        }
        DialogSubtitle(R.string.setting_ytdlp_interval)
        intervals.forEach { (value, label) ->
            ChoiceRow(stringResource(label), app.ytDlpUpdateIntervalMillis == value) { onUpdate { it.copy(ytDlpUpdateIntervalMillis = value) } }
        }
    }
}

@Composable
private fun DialogSubtitle(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun SponsorBlockDialog(categories: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var draft by remember { mutableStateOf(SponsorBlockCategories.parse(categories)) }
    ActionDialog(
        title = stringResource(R.string.pref_sponsorblock),
        onDismiss = onDismiss,
        icon = Icons.Outlined.MoneyOff,
        confirm = R.string.action_save,
        canConfirm = draft.isNotEmpty(),
        onConfirm = { onConfirm(SponsorBlockCategories.toValue(draft)) },
    ) {
        SponsorBlockCategory.entries.forEach { category ->
            CheckRow(stringResource(sponsorBlockLabel(category)), category in draft) { draft = if (it) draft + category else draft - category }
        }
        TextButton(onClick = { draft = SponsorBlockCategories.parse(DownloadSettings.DEFAULT_SPONSORBLOCK_CATEGORIES) }) {
            Text(stringResource(R.string.action_reset_default))
        }
    }
}

private fun sponsorBlockLabel(category: SponsorBlockCategory): Int = when (category) {
    SponsorBlockCategory.Sponsor -> R.string.sb_sponsor
    SponsorBlockCategory.Intro -> R.string.sb_intro
    SponsorBlockCategory.Outro -> R.string.sb_outro
    SponsorBlockCategory.SelfPromo -> R.string.sb_selfpromo
    SponsorBlockCategory.Preview -> R.string.sb_preview
    SponsorBlockCategory.Filler -> R.string.sb_filler
    SponsorBlockCategory.Interaction -> R.string.sb_interaction
    SponsorBlockCategory.MusicOffTopic -> R.string.sb_music_offtopic
    SponsorBlockCategory.Hook -> R.string.sb_hook
}
