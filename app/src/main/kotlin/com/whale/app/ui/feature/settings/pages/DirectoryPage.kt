// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.data.storage.displayPath
import com.whale.app.domain.model.OutputTemplates
import com.whale.app.domain.model.outputTemplateError
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.CheckRow
import com.whale.app.ui.components.ChoiceRow
import com.whale.app.ui.components.copy
import com.whale.app.ui.components.monospaceStyle
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceSplitSwitch
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.info
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.subtitle
import com.whale.app.ui.feature.settings.components.switch
import com.whale.app.ui.util.isolateLtr
import kotlinx.coroutines.launch

/** What the open folder picker is for. */
private enum class FolderTarget { Video, Audio, CustomCommand, SdCard, SdCardThenEnable }

private enum class DirectoryDialog { Subdirectories, Template, ClearTemp }

@Composable
fun DirectoryPage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // The app may be recreated while the system picker is open.
    var target by rememberSaveable { mutableStateOf(FolderTarget.Video) }
    var dialog by rememberSaveable { mutableStateOf<DirectoryDialog?>(null) }
    val close = { dialog = null }
    val filesPath = remember(context) { (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val folder = uri.toString()
            viewModel.updateDownload {
                when (target) {
                    FolderTarget.Video -> it.copy(videoFolderUri = folder)
                    FolderTarget.Audio -> it.copy(audioFolderUri = folder)
                    FolderTarget.CustomCommand -> it.copy(customCommandFolderUri = folder)
                    FolderTarget.SdCard -> it.copy(sdCardUri = folder)
                    FolderTarget.SdCardThenEnable -> it.copy(sdCardUri = folder, sdCardEnabled = true)
                }
            }
        }
    }
    fun pick(folder: FolderTarget) {
        target = folder
        picker.launch(null)
    }

    val sd = d.sdCardEnabled
    fun folderText(uri: String, default: String) = if (d.privateDirectory) "$filesPath/private" else displayPath(uri, default)
    SettingsPage(R.string.pref_download_directory, onNavigateBack, snackbar) {
        if (state.app.customCommandEnabled) info(R.string.pref_custom_command_enabled_hint)
        subtitle(R.string.pref_general_settings)
        preference(
            title = R.string.pref_video_directory,
            description = folderText(d.videoFolderUri, "Download/Whale"),
            icon = Icons.Outlined.VideoLibrary,
            enabled = !d.privateDirectory && !sd,
        ) { pick(FolderTarget.Video) }
        preference(
            title = R.string.pref_audio_directory,
            description = folderText(d.audioFolderUri, "Download/Whale/Audio"),
            icon = Icons.Outlined.LibraryMusic,
            enabled = !d.privateDirectory && !sd,
        ) { pick(FolderTarget.Audio) }
        preference(R.string.pref_custom_command_directory, displayPath(d.customCommandFolderUri, "Download/Whale"), Icons.Outlined.Folder) {
            pick(FolderTarget.CustomCommand)
        }
        item(R.string.pref_sdcard_directory, "splitSwitch") {
            PreferenceSplitSwitch(
                title = stringResource(R.string.pref_sdcard_directory),
                description = if (d.sdCardUri.isEmpty()) stringResource(R.string.pref_set_directory_desc) else displayPath(d.sdCardUri, "Download/Whale"),
                icon = Icons.Outlined.SdCard,
                checked = sd,
                onClick = { pick(FolderTarget.SdCard) },
                onToggle = {
                    if (d.sdCardUri.isEmpty()) pick(FolderTarget.SdCardThenEnable) else viewModel.updateDownload { it.copy(sdCardEnabled = !it.sdCardEnabled) }
                },
            )
        }
        preference(R.string.pref_subdirectory, R.string.pref_subdirectory_desc, Icons.Outlined.SnippetFolder, enabled = !sd) {
            dialog = DirectoryDialog.Subdirectories
        }

        subtitle(R.string.pref_privacy)
        switch(R.string.pref_private_directory, R.string.pref_private_directory_desc, Icons.Outlined.TabUnselected, d.privateDirectory, enabled = !sd) {
            viewModel.updateDownload { it.copy(privateDirectory = !it.privateDirectory) }
        }

        subtitle(R.string.pref_advanced_settings)
        preference(R.string.pref_output_template, R.string.pref_output_template_desc, Icons.Outlined.FolderSpecial, enabled = !sd) {
            dialog = DirectoryDialog.Template
        }
        switch(R.string.pref_restrict_filenames, R.string.pref_restrict_filenames_desc, Icons.Outlined.Spellcheck, d.restrictFilenames) {
            viewModel.updateDownload { it.copy(restrictFilenames = !it.restrictFilenames) }
        }
        preference(R.string.pref_clear_temp_files, R.string.pref_clear_temp_files_desc, Icons.Outlined.FolderDelete) { dialog = DirectoryDialog.ClearTemp }
    }

    when (dialog) {
        DirectoryDialog.Subdirectories -> SubdirectoryDialog(d.subdirectoryByExtractor, d.subdirectoryByPlaylistTitle, close) { extractor, playlist ->
            viewModel.updateDownload { it.copy(subdirectoryByExtractor = extractor, subdirectoryByPlaylistTitle = playlist) }
        }
        DirectoryDialog.Template -> OutputTemplateDialog(d.outputTemplate, close) { template -> viewModel.updateDownload { it.copy(outputTemplate = template) } }
        DirectoryDialog.ClearTemp -> ActionDialog(
            title = stringResource(R.string.pref_clear_temp_files),
            onDismiss = close,
            icon = Icons.Outlined.FolderDelete,
            onConfirm = {
                viewModel.clearTempFiles { count ->
                    scope.launch { snackbar.showSnackbar(resources.getString(R.string.pref_clear_temp_files_count, count)) }
                }
            },
        ) { Text(stringResource(R.string.pref_clear_temp_files_info, filesPath)) }
        null -> Unit
    }
}

@Composable
private fun SubdirectoryDialog(extractor: Boolean, playlistTitle: Boolean, onDismiss: () -> Unit, onConfirm: (extractor: Boolean, playlistTitle: Boolean) -> Unit) {
    var byExtractor by rememberSaveable { mutableStateOf(extractor) }
    var byPlaylist by rememberSaveable { mutableStateOf(playlistTitle) }
    ActionDialog(
        title = stringResource(R.string.pref_subdirectory),
        onDismiss = onDismiss,
        icon = Icons.Outlined.SnippetFolder,
        onConfirm = { onConfirm(byExtractor, byPlaylist) },
    ) {
        Text(stringResource(R.string.pref_subdirectory_desc))
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        CheckRow(stringResource(R.string.pref_website), byExtractor) { byExtractor = it }
        CheckRow(stringResource(R.string.pref_playlist_title), byPlaylist) { byPlaylist = it }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        val example = listOfNotNull("...", "website".takeIf { byExtractor }, "playlist_title".takeIf { byPlaylist }, "file_name").joinToString("/")
        Text(stringResource(R.string.pref_subdirectory_hint) + "\n" + example.isolateLtr())
    }
}

@Composable
private fun OutputTemplateDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val presets = listOf(OutputTemplates.DEFAULT, OutputTemplates.WITH_ID)
    var isCustom by rememberSaveable { mutableStateOf(current !in presets) }
    var preset by rememberSaveable { mutableStateOf(if (isCustom) OutputTemplates.DEFAULT else current) }
    var custom by rememberSaveable { mutableStateOf(if (isCustom) current else OutputTemplates.DEFAULT) }
    val error = if (isCustom) outputTemplateError(custom) else null
    ActionDialog(
        title = stringResource(R.string.pref_output_template),
        onDismiss = onDismiss,
        icon = Icons.Outlined.FolderSpecial,
        canConfirm = error == null,
        onConfirm = { onConfirm(if (isCustom) custom else preset) },
    ) {
        Text(stringResource(R.string.pref_output_template_desc))
        presets.forEach { template ->
            ChoiceRow(selected = !isCustom && preset == template, onSelect = { isCustom = false; preset = template }) { Text(template, style = monospaceStyle()) }
        }
        ChoiceRow(selected = isCustom, onSelect = { isCustom = true }) {
            OutlinedTextField(
                value = custom,
                onValueChange = {
                    custom = it
                    isCustom = true
                },
                label = { Text(stringResource(R.string.pref_custom)) },
                isError = error != null,
                supportingText = error?.let { { Text(stringResource(it)) } },
                textStyle = monospaceStyle(),
            )
        }
    }
}
