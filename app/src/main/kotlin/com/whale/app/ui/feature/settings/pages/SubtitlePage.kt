// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.SubtitleConversion
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.SingleChoiceDialog
import com.whale.app.ui.feature.settings.components.TextInputDialog

private val subtitleConversionOptions = listOf(
    SubtitleConversion.None to R.string.pref_not_specified,
    SubtitleConversion.Srt to R.string.format_srt,
    SubtitleConversion.Vtt to R.string.format_vtt,
    SubtitleConversion.Ass to R.string.format_ass,
    SubtitleConversion.Lrc to R.string.format_lrc,
)

@Composable
fun SubtitlePage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val subtitles = d.downloadSubtitle

    var showLanguageDialog by remember { mutableStateOf(false) }
    var showConversionDialog by remember { mutableStateOf(false) }

    SettingsPageScaffold(stringResource(R.string.pref_subtitle), onNavigateBack) {
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_download_subtitles),
                isChecked = subtitles,
                onClick = { viewModel.updateDownload { it.copy(downloadSubtitle = !it.downloadSubtitle) } },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_subtitle_language),
                description = d.subtitleLanguage,
                icon = Icons.Outlined.Language,
                enabled = subtitles,
                onClick = { showLanguageDialog = true },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_convert_subtitle),
                description = stringResource(subtitleConversionLabel(d.convertSubtitle)),
                icon = Icons.Outlined.Sync,
                enabled = subtitles,
                onClick = { showConversionDialog = true },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_auto_subtitle),
                description = stringResource(R.string.pref_auto_subtitle_desc),
                icon = Icons.Outlined.ClosedCaption,
                enabled = subtitles,
                isChecked = d.autoSubtitle,
                onClick = { viewModel.updateDownload { it.copy(autoSubtitle = !it.autoSubtitle) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_auto_translated_subtitles),
                icon = Icons.Outlined.Translate,
                enabled = subtitles && d.autoSubtitle,
                isChecked = d.autoTranslatedSubtitles,
                onClick = { viewModel.updateDownload { it.copy(autoTranslatedSubtitles = !it.autoTranslatedSubtitles) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_embed_subtitles),
                description = stringResource(R.string.pref_embed_subtitles_desc),
                icon = Icons.Outlined.Subtitles,
                enabled = subtitles,
                isChecked = d.embedSubtitle,
                onClick = { viewModel.updateDownload { it.copy(embedSubtitle = !it.embedSubtitle) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_keep_subtitle_files),
                icon = Icons.Outlined.Save,
                enabled = subtitles && d.embedSubtitle,
                isChecked = d.keepSubtitleFiles,
                onClick = { viewModel.updateDownload { it.copy(keepSubtitleFiles = !it.keepSubtitleFiles) } },
            )
        }
        if (d.sponsorBlock || d.embedSubtitle) {
            item {
                PreferenceInfo(
                    text = listOfNotNull(
                        stringResource(R.string.pref_subtitle_sponsorblock).takeIf { d.sponsorBlock },
                        stringResource(R.string.pref_embed_subtitles_mkv_msg).takeIf { d.embedSubtitle },
                    ).joinToString("\n\n"),
                )
            }
        }
    }

    if (showLanguageDialog) {
        TextInputDialog(
            title = stringResource(R.string.pref_subtitle_language),
            icon = Icons.Outlined.Language,
            initial = d.subtitleLanguage,
            label = stringResource(R.string.pref_subtitle_language),
            placeholder = DownloadSettings.DEFAULT_SUBTITLE_LANGUAGE,
            monospace = true,
            onConfirm = { value -> viewModel.updateDownload { it.copy(subtitleLanguage = value) } },
            onDismiss = { showLanguageDialog = false },
        )
    }
    if (showConversionDialog) {
        SingleChoiceDialog(
            title = stringResource(R.string.pref_convert_subtitle),
            icon = Icons.Outlined.Sync,
            current = d.convertSubtitle,
            options = subtitleConversionOptions.map { (value, label) -> value to stringResource(label) },
            onSelect = { value -> viewModel.updateDownload { it.copy(convertSubtitle = value) } },
            onDismiss = { showConversionDialog = false },
        )
    }
}

private fun subtitleConversionLabel(conversion: SubtitleConversion): Int = when (conversion) {
    SubtitleConversion.None -> R.string.pref_not_specified
    SubtitleConversion.Ass -> R.string.format_ass
    SubtitleConversion.Lrc -> R.string.format_lrc
    SubtitleConversion.Srt -> R.string.format_srt
    SubtitleConversion.Vtt -> R.string.format_vtt
}
