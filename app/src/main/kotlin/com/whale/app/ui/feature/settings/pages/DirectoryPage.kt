// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.SnippetFolder
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material.icons.outlined.TabUnselected
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.data.storage.displayPath
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.PreferenceSwitchWithDivider
import kotlinx.coroutines.launch
import java.io.File

private enum class FolderTarget { Video, Audio, CustomCommand, SdCard }

@Composable
fun DirectoryPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var target by remember { mutableStateOf(FolderTarget.Video) }
    var enableSdCardOnPick by remember { mutableStateOf(false) }
    var showSubdirectories by remember { mutableStateOf(false) }
    var showTemplate by remember { mutableStateOf(false) }
    var showClearTemp by remember { mutableStateOf(false) }

    val privatePath = remember(context) {
        File(context.getExternalFilesDir(null) ?: context.filesDir, "private").absolutePath
    }
    val tempPath = remember(context) {
        (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            val value = uri.toString()
            viewModel.updateDownload { s ->
                when (target) {
                    FolderTarget.Video -> s.copy(videoFolderUri = value)
                    FolderTarget.Audio -> s.copy(audioFolderUri = value)
                    FolderTarget.CustomCommand -> s.copy(customCommandFolderUri = value)
                    FolderTarget.SdCard -> s.copy(
                        sdCardUri = value,
                        sdCardEnabled = s.sdCardEnabled || enableSdCardOnPick,
                    )
                }
            }
        }
        enableSdCardOnPick = false
    }

    fun pick(folder: FolderTarget, enableSdCard: Boolean = false) {
        target = folder
        enableSdCardOnPick = enableSdCard
        picker.launch(null)
    }

    val sd = d.sdCardEnabled

    SettingsPageScaffold(
        title = stringResource(R.string.pref_download_directory),
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
    ) {
        if (a.customCommandEnabled) {
            item { PreferenceInfo(text = stringResource(R.string.pref_custom_command_enabled_hint)) }
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_general_settings)) }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_video_directory),
                description = if (d.privateDirectory) privatePath else displayPath(d.videoFolderUri, "Download/Whale"),
                icon = Icons.Outlined.VideoLibrary,
                enabled = !d.privateDirectory && !sd,
                onClick = { pick(FolderTarget.Video) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_audio_directory),
                description = if (d.privateDirectory) privatePath else displayPath(d.audioFolderUri, "Download/Whale/Audio"),
                icon = Icons.Outlined.LibraryMusic,
                enabled = !d.privateDirectory && !sd,
                onClick = { pick(FolderTarget.Audio) },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_custom_command_directory),
                description = displayPath(d.customCommandFolderUri, "Download/Whale"),
                icon = Icons.Outlined.Folder,
                onClick = { pick(FolderTarget.CustomCommand) },
            )
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_sdcard_directory),
                description = if (d.sdCardUri.isEmpty()) {
                    stringResource(R.string.pref_set_directory_desc)
                } else {
                    displayPath(d.sdCardUri, "Download/Whale")
                },
                icon = Icons.Outlined.SdCard,
                isChecked = d.sdCardEnabled,
                onClick = { pick(FolderTarget.SdCard) },
                onChecked = {
                    if (d.sdCardUri.isEmpty()) {
                        pick(FolderTarget.SdCard, enableSdCard = true)
                    } else {
                        viewModel.updateDownload { it.copy(sdCardEnabled = !it.sdCardEnabled) }
                    }
                },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_subdirectory),
                description = stringResource(R.string.pref_subdirectory_desc),
                icon = Icons.Outlined.SnippetFolder,
                enabled = !sd,
                onClick = { showSubdirectories = true },
            )
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_privacy)) }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_private_directory),
                description = stringResource(R.string.pref_private_directory_desc),
                icon = Icons.Outlined.TabUnselected,
                enabled = !sd,
                isChecked = d.privateDirectory,
                onClick = { viewModel.updateDownload { it.copy(privateDirectory = !it.privateDirectory) } },
            )
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_advanced_settings)) }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_output_template),
                description = stringResource(R.string.pref_output_template_desc),
                icon = Icons.Outlined.FolderSpecial,
                enabled = !sd,
                onClick = { showTemplate = true },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_restrict_filenames),
                description = stringResource(R.string.pref_restrict_filenames_desc),
                icon = Icons.Outlined.Spellcheck,
                isChecked = d.restrictFilenames,
                onClick = { viewModel.updateDownload { it.copy(restrictFilenames = !it.restrictFilenames) } },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_clear_temp_files),
                description = stringResource(R.string.pref_clear_temp_files_desc),
                icon = Icons.Outlined.FolderDelete,
                onClick = { showClearTemp = true },
            )
        }
    }

    if (showSubdirectories) {
        SubdirectoryDialog(
            extractor = d.subdirectoryByExtractor,
            playlistTitle = d.subdirectoryByPlaylistTitle,
            onConfirm = { extractor, playlistTitle ->
                viewModel.updateDownload {
                    it.copy(subdirectoryByExtractor = extractor, subdirectoryByPlaylistTitle = playlistTitle)
                }
            },
            onDismiss = { showSubdirectories = false },
        )
    }
    if (showTemplate) {
        OutputTemplateDialog(
            current = d.outputTemplate,
            onConfirm = { template, kind ->
                viewModel.updateDownload { it.copy(outputTemplate = template, outputTemplateKind = kind) }
            },
            onDismiss = { showTemplate = false },
        )
    }
    if (showClearTemp) {
        ClearTempFilesDialog(
            path = tempPath,
            onConfirm = {
                viewModel.clearTempFiles { count ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            resources.getString(R.string.pref_clear_temp_files_count, count),
                        )
                    }
                }
            },
            onDismiss = { showClearTemp = false },
        )
    }
}
