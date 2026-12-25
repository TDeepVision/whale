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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.components.SingleChoiceDialog
import com.whale.app.ui.components.TextInputDialog
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.info
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.switch

private enum class SubtitleDialog { Language, Conversion }

@Composable
fun SubtitlePage(onNavigateBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val on = d.downloadSubtitle
    var dialog by rememberSaveable { mutableStateOf<SubtitleDialog?>(null) }

    SettingsPage(R.string.pref_subtitle, onNavigateBack) {
        switch(R.string.pref_download_subtitles, null, null, on) { viewModel.updateDownload { it.copy(downloadSubtitle = !it.downloadSubtitle) } }
        preference(R.string.pref_subtitle_language, d.subtitleLanguage, Icons.Outlined.Language, on) { dialog = SubtitleDialog.Language }
        preference(R.string.pref_convert_subtitle, SubtitleConversionOptions.labelOf(d.convertSubtitle), Icons.Outlined.Sync, on) { dialog = SubtitleDialog.Conversion }
        switch(R.string.pref_auto_subtitle, R.string.pref_auto_subtitle_desc, Icons.Outlined.ClosedCaption, d.autoSubtitle, on) {
            viewModel.updateDownload { it.copy(autoSubtitle = !it.autoSubtitle) }
        }
        switch(R.string.pref_auto_translated_subtitles, null, Icons.Outlined.Translate, d.autoTranslatedSubtitles, on && d.autoSubtitle) {
            viewModel.updateDownload { it.copy(autoTranslatedSubtitles = !it.autoTranslatedSubtitles) }
        }
        switch(R.string.pref_embed_subtitles, R.string.pref_embed_subtitles_desc, Icons.Outlined.Subtitles, d.embedSubtitle, on) {
            viewModel.updateDownload { it.copy(embedSubtitle = !it.embedSubtitle) }
        }
        switch(R.string.pref_keep_subtitle_files, null, Icons.Outlined.Save, d.keepSubtitleFiles, on && d.embedSubtitle) {
            viewModel.updateDownload { it.copy(keepSubtitleFiles = !it.keepSubtitleFiles) }
        }
        if (d.sponsorBlock) info(R.string.pref_subtitle_sponsorblock)
        if (d.embedSubtitle) info(R.string.pref_embed_subtitles_mkv_msg)
    }

    when (dialog) {
        SubtitleDialog.Language -> TextInputDialog(
            title = stringResource(R.string.pref_subtitle_language),
            icon = Icons.Outlined.Language,
            initial = d.subtitleLanguage,
            onDismiss = { dialog = null },
            placeholder = DownloadSettings.DEFAULT_SUBTITLE_LANGUAGE,
            monospace = true,
        ) { value -> viewModel.updateDownload { it.copy(subtitleLanguage = value) } }
        SubtitleDialog.Conversion -> SingleChoiceDialog(
            title = R.string.pref_convert_subtitle,
            current = d.convertSubtitle,
            options = SubtitleConversionOptions,
            onDismiss = { dialog = null },
            icon = Icons.Outlined.Sync,
        ) { value -> viewModel.updateDownload { it.copy(convertSubtitle = value) } }
        null -> Unit
    }
}
