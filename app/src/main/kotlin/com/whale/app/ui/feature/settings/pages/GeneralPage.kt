// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DoneAll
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
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.SponsorBlockCategories
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.UpdateStatus
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.PreferenceSwitchWithDivider
import kotlinx.coroutines.launch

@Composable
fun GeneralPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showYtDlpDialog by remember { mutableStateOf(false) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    var archiveContent by remember { mutableStateOf("") }
    var showSponsorBlockDialog by remember { mutableStateOf(false) }

    var notificationGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    LifecycleResumeEffect(Unit) {
        notificationGranted = hasNotificationPermission(context)
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationGranted = granted
        if (granted) viewModel.updateApp { it.copy(notificationsEnabled = true) }
    }

    val updatedText = stringResource(R.string.ytdlp_updated)
    val upToDateText = stringResource(R.string.ytdlp_up_to_date)
    val failedText = stringResource(R.string.ytdlp_update_failed)
    LaunchedEffect(state.updateStatus) {
        val message = when (state.updateStatus) {
            is UpdateStatus.Updated -> updatedText
            UpdateStatus.UpToDate -> upToDateText
            is UpdateStatus.Failed -> failedText
            else -> null
        }
        if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    SettingsPageScaffold(stringResource(R.string.pref_general_settings), onNavigateBack) {
        if (a.customCommandEnabled) {
            item { PreferenceInfo(text = stringResource(R.string.pref_custom_command_enabled_hint)) }
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_ytdlp_update_action),
                description = state.ytDlpVersion ?: stringResource(R.string.ytdlp_loading),
                leadingIcon = {
                    if (state.updateStatus == UpdateStatus.Running) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp).padding(2.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Update,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                trailingIcon = {
                    IconButton(onClick = { showYtDlpDialog = true }) {
                        Icon(Icons.Outlined.Settings, stringResource(R.string.pref_settings))
                    }
                },
                onClick = viewModel::updateYtDlp,
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_download_notification),
                description = stringResource(
                    if (notificationGranted) R.string.pref_download_notification_desc else R.string.pref_permission_denied,
                ),
                icon = when {
                    !notificationGranted -> Icons.Outlined.NotificationsOff
                    !a.notificationsEnabled -> Icons.Outlined.Notifications
                    else -> Icons.Outlined.NotificationsActive
                },
                isChecked = a.notificationsEnabled && notificationGranted,
                onClick = {
                    if (!notificationGranted) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        viewModel.updateApp { it.copy(notificationsEnabled = !it.notificationsEnabled) }
                    }
                },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_settings_before_download),
                description = stringResource(R.string.pref_settings_before_download_desc),
                icon = if (a.configureBeforeDownload) Icons.Outlined.DoneAll else Icons.Outlined.RemoveDone,
                isChecked = a.configureBeforeDownload,
                onClick = { viewModel.updateApp { it.copy(configureBeforeDownload = !it.configureBeforeDownload) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_create_thumbnail),
                description = stringResource(R.string.pref_create_thumbnail_summary),
                icon = Icons.Outlined.Image,
                isChecked = d.createThumbnail,
                onClick = { viewModel.updateDownload { it.copy(createThumbnail = !it.createThumbnail) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_print_details),
                description = stringResource(R.string.pref_print_details_desc),
                icon = if (d.debug) Icons.Outlined.Print else Icons.Outlined.PrintDisabled,
                isChecked = d.debug,
                onClick = { viewModel.updateDownload { it.copy(debug = !it.debug) } },
            )
        }

        item { PreferenceSubtitle(stringResource(R.string.pref_privacy)) }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_private_mode),
                description = stringResource(R.string.pref_private_mode_desc),
                icon = if (d.privateMode) Icons.Outlined.HistoryToggleOff else Icons.Outlined.History,
                isChecked = d.privateMode,
                onClick = { viewModel.updateDownload { it.copy(privateMode = !it.privateMode) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_disable_preview),
                description = stringResource(R.string.pref_disable_preview_desc),
                icon = if (a.disablePreview) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                isChecked = a.disablePreview,
                onClick = { viewModel.updateApp { it.copy(disablePreview = !it.disablePreview) } },
            )
        }

        item { PreferenceSubtitle(stringResource(R.string.pref_advanced_settings)) }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_download_playlist),
                description = stringResource(R.string.pref_download_playlist_desc),
                icon = Icons.AutoMirrored.Outlined.PlaylistAddCheck,
                isChecked = d.downloadPlaylist,
                onClick = { viewModel.updateDownload { it.copy(downloadPlaylist = !it.downloadPlaylist) } },
            )
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_download_archive),
                description = stringResource(R.string.pref_download_archive_desc),
                icon = Icons.Outlined.Archive,
                isChecked = d.useDownloadArchive,
                onClick = {
                    scope.launch {
                        archiveContent = viewModel.readArchive()
                        showArchiveDialog = true
                    }
                },
                onChecked = { viewModel.updateDownload { it.copy(useDownloadArchive = !it.useDownloadArchive) } },
            )
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_sponsorblock),
                description = stringResource(R.string.pref_sponsorblock_desc),
                icon = Icons.Outlined.MoneyOff,
                isChecked = d.sponsorBlock,
                onClick = { showSponsorBlockDialog = true },
                onChecked = { viewModel.updateDownload { it.copy(sponsorBlock = !it.sponsorBlock) } },
            )
        }
        if (d.downloadSubtitle && d.sponsorBlock) {
            item { PreferenceInfo(text = stringResource(R.string.pref_subtitle_sponsorblock)) }
        }
    }

    if (showYtDlpDialog) {
        YtDlpUpdateDialog(
            autoUpdate = a.ytDlpAutoUpdate,
            channel = a.ytDlpChannel,
            intervalMillis = a.ytDlpUpdateIntervalMillis,
            onAutoUpdateChange = { value -> viewModel.updateApp { it.copy(ytDlpAutoUpdate = value) } },
            onChannelChange = { value -> viewModel.updateApp { it.copy(ytDlpChannel = value) } },
            onIntervalChange = { value -> viewModel.updateApp { it.copy(ytDlpUpdateIntervalMillis = value) } },
            onDismiss = { showYtDlpDialog = false },
        )
    }
    if (showArchiveDialog) {
        DownloadArchiveDialog(
            content = archiveContent,
            onSave = viewModel::saveArchive,
            onDismiss = { showArchiveDialog = false },
        )
    }
    if (showSponsorBlockDialog) {
        SponsorBlockDialog(
            selected = SponsorBlockCategories.parse(d.sponsorBlockCategories),
            onConfirm = { selected ->
                viewModel.updateDownload { it.copy(sponsorBlockCategories = SponsorBlockCategories.toValue(selected)) }
            },
            onReset = {
                viewModel.updateDownload { it.copy(sponsorBlockCategories = DownloadSettings.DEFAULT_SPONSORBLOCK_CATEGORIES) }
            },
            onDismiss = { showSponsorBlockDialog = false },
        )
    }
}

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
