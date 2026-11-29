package com.whale.app.ui.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.BuildConfig
import com.whale.app.R
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.OutputTemplates

@Composable
fun SettingsScreen(
    category: SettingsCategory,
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val context = LocalContext.current

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            viewModel.updateDownload { it.copy(useCustomFolder = true, customFolderUri = uri.toString()) }
        }
    }

    SettingsPageScaffold(title = stringResource(category.titleRes), onNavigateBack = onNavigateBack) {
        when (category) {
            SettingsCategory.Directory -> {
                storageRows(context, d, folderPicker, viewModel)
                downloadRows(d, viewModel)
            }
            SettingsCategory.Appearance -> appearanceRows(a, viewModel)
            SettingsCategory.About -> aboutRows()
            SettingsCategory.General,
            SettingsCategory.Format,
            SettingsCategory.Network,
            SettingsCategory.Commands,
            SettingsCategory.Interaction -> Unit
        }
    }
}

private fun LazyListScope.downloadRows(d: DownloadSettings, viewModel: SettingsViewModel) {
    // ---- download ----
    item { SwitchRow(R.string.setting_extract_audio, d.extractAudio, { v -> viewModel.updateDownload { it.copy(extractAudio = v) } }) }
    item { SwitchRow(R.string.setting_playlist, d.downloadPlaylist, { v -> viewModel.updateDownload { it.copy(downloadPlaylist = v) } }) }
    item { SwitchRow(R.string.setting_thumbnail, d.createThumbnail, { v -> viewModel.updateDownload { it.copy(createThumbnail = v) } }) }
    item { SwitchRow(R.string.setting_embed_metadata, d.embedMetadata, { v -> viewModel.updateDownload { it.copy(embedMetadata = v) } }) }
    item { SwitchRow(R.string.setting_embed_thumbnail, d.embedThumbnail, { v -> viewModel.updateDownload { it.copy(embedThumbnail = v) } }) }
    item { SwitchRow(R.string.setting_crop_artwork, d.cropArtwork, { v -> viewModel.updateDownload { it.copy(cropArtwork = v) } }, R.string.setting_crop_artwork_hint, enabled = d.embedMetadata) }
    item { SwitchRow(R.string.setting_restrict_filenames, d.restrictFilenames, { v -> viewModel.updateDownload { it.copy(restrictFilenames = v) } }) }
    item { SwitchRow(R.string.setting_merge_mkv, d.mergeToMkv, { v -> viewModel.updateDownload { it.copy(mergeToMkv = v) } }) }
    item { SwitchRow(R.string.setting_archive, d.useDownloadArchive, { v -> viewModel.updateDownload { it.copy(useDownloadArchive = v) } }, R.string.setting_archive_hint) }
    item { SwitchRow(R.string.setting_subdir_extractor, d.subdirectoryByExtractor, { v -> viewModel.updateDownload { it.copy(subdirectoryByExtractor = v) } }) }
    item { SwitchRow(R.string.setting_subdir_playlist, d.subdirectoryByPlaylistTitle, { v -> viewModel.updateDownload { it.copy(subdirectoryByPlaylistTitle = v) } }) }
    item {
        ChoiceRow(
            R.string.setting_output_template, d.outputTemplate,
            listOf(OutputTemplates.WITH_ID to R.string.template_with_id, OutputTemplates.DEFAULT to R.string.template_title_only),
        ) { v -> viewModel.updateDownload { it.copy(outputTemplate = v) } }
    }
}

private fun LazyListScope.storageRows(
    context: Context,
    d: DownloadSettings,
    folderPicker: ManagedActivityResultLauncher<Uri?, Uri?>,
    viewModel: SettingsViewModel,
) {
    // ---- storage ----
    item {
        val folderName = if (d.useCustomFolder) {
            DocumentFile.fromTreeUri(context, Uri.parse(d.customFolderUri))?.name ?: stringResource(R.string.folder_unavailable)
        } else {
            stringResource(R.string.folder_default)
        }
        ValueRow(R.string.setting_download_folder, folderName) { folderPicker.launch(null) }
    }
    item {
        if (d.useCustomFolder) {
            OutlinedButton(
                onClick = { viewModel.updateDownload { it.copy(useCustomFolder = false, customFolderUri = "") } },
                modifier = Modifier.padding(horizontal = 20.dp),
            ) { Text(stringResource(R.string.folder_reset)) }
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
