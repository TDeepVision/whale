// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.ArtTrack
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.SpatialAudioOff
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.AudioConversion
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.SingleChoiceDialog
import com.whale.app.ui.components.TextInputDialog
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceSplitSwitch
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.info
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.splitSwitch
import com.whale.app.ui.feature.settings.components.subtitle
import com.whale.app.ui.feature.settings.components.switch

private enum class FormatDialog { AudioFormat, AudioQuality, AudioConversion, VideoFormat, VideoQuality, Sorting, ClipWarning, MergeWarning }

@Composable
fun FormatSettingsPage(onNavigateBack: () -> Unit, onOpenSubtitles: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val audio = d.extractAudio
    val subtitlesNeedMkv = d.downloadSubtitle && d.embedSubtitle
    var dialog by rememberSaveable { mutableStateOf<FormatDialog?>(null) }

    SettingsPage(R.string.pref_format, onNavigateBack) {
        if (a.customCommandEnabled) info(R.string.pref_custom_command_enabled_hint)
        subtitle(R.string.pref_audio)
        switch(R.string.pref_extract_audio, R.string.pref_extract_audio_summary, Icons.Outlined.MusicNote, audio) {
            viewModel.updateDownload { it.copy(extractAudio = !it.extractAudio) }
        }
        preference(R.string.pref_audio_format_preference, audioCodecLabel(d.audioCodec), Icons.Outlined.AudioFile) { dialog = FormatDialog.AudioFormat }
        preference(R.string.pref_audio_quality, audioQualityLabel(d.audioQuality), Icons.Outlined.HighQuality) { dialog = FormatDialog.AudioQuality }
        item(R.string.pref_convert_audio_format, "splitSwitch") {
            PreferenceSplitSwitch(
                title = stringResource(R.string.pref_convert_audio_format),
                description = stringResource(R.string.pref_convert_to, d.audioConversion.ytdlpValue),
                icon = Icons.Outlined.Sync,
                enabled = audio,
                checked = d.convertAudio,
                onClick = { dialog = FormatDialog.AudioConversion },
                onToggle = { viewModel.updateDownload { it.copy(convertAudio = !it.convertAudio) } },
            )
        }
        switch(R.string.pref_embed_metadata, R.string.pref_embed_metadata_desc, Icons.Outlined.ArtTrack, d.embedMetadata, enabled = audio) {
            viewModel.updateDownload { it.copy(embedMetadata = !it.embedMetadata) }
        }
        switch(R.string.pref_crop_artwork, R.string.pref_crop_artwork_desc, Icons.Outlined.Crop, d.cropArtwork, enabled = audio && d.embedMetadata) {
            viewModel.updateDownload { it.copy(cropArtwork = !it.cropArtwork) }
        }

        subtitle(R.string.pref_video)
        preference(R.string.pref_video_format_preference, videoCodecLabel(d.videoCodec), Icons.Outlined.VideoFile, enabled = !audio && !d.customFormatSorting) {
            dialog = FormatDialog.VideoFormat
        }
        preference(R.string.pref_video_quality, videoResolutionLabel(d.videoResolution), Icons.Outlined.HighQuality, enabled = !audio && !d.customFormatSorting) {
            dialog = FormatDialog.VideoQuality
        }
        switch(
            title = R.string.pref_remux_container_mkv,
            description = R.string.pref_remux_container_mkv_desc,
            icon = Icons.Outlined.Movie,
            checked = subtitlesNeedMkv || d.mergeToMkv,
            enabled = !subtitlesNeedMkv && !audio,
        ) { viewModel.updateDownload { it.copy(mergeToMkv = !it.mergeToMkv) } }
        if (subtitlesNeedMkv) info(R.string.pref_embed_subtitles_mkv_msg)
        // Audio files get their cover from "embed metadata"; this one is for videos.
        switch(R.string.setting_embed_thumbnail, null, Icons.Outlined.Image, d.embedThumbnail, enabled = !audio) {
            viewModel.updateDownload { it.copy(embedThumbnail = !it.embedThumbnail) }
        }

        subtitle(R.string.pref_advanced_settings)
        preference(R.string.pref_subtitle, R.string.pref_subtitle_desc, Icons.Outlined.Subtitles, onClick = onOpenSubtitles)
        splitSwitch(
            title = R.string.pref_format_sorting,
            description = R.string.pref_format_sorting_desc,
            icon = Icons.AutoMirrored.Outlined.Sort,
            checked = d.customFormatSorting,
            onClick = { dialog = FormatDialog.Sorting },
        ) { viewModel.updateDownload { it.copy(customFormatSorting = !it.customFormatSorting) } }
        switch(R.string.pref_format_selection, R.string.pref_format_selection_desc, Icons.Outlined.VideoSettings, a.formatSelection) {
            viewModel.updateApp { it.copy(formatSelection = !it.formatSelection) }
        }
        switch(R.string.pref_clip_video, R.string.pref_clip_video_desc, Icons.Outlined.ContentCut, a.videoClip, enabled = a.formatSelection) {
            if (a.videoClip) viewModel.updateApp { it.copy(videoClip = false) } else dialog = FormatDialog.ClipWarning
        }
        switch(R.string.pref_merge_audiostream, R.string.pref_merge_audiostream_desc, Icons.Outlined.SpatialAudioOff, a.mergeAudioStream, enabled = a.formatSelection) {
            if (a.mergeAudioStream) viewModel.updateApp { it.copy(mergeAudioStream = false) } else dialog = FormatDialog.MergeWarning
        }
    }

    val close = { dialog = null }
    when (dialog) {
        FormatDialog.AudioFormat -> SingleChoiceDialog(R.string.pref_audio_format_preference, d.audioCodec, AudioCodecOptions, close, Icons.Outlined.AudioFile) { value ->
            viewModel.updateDownload { it.copy(audioCodec = value) }
        }
        FormatDialog.AudioQuality -> SingleChoiceDialog(R.string.pref_audio_quality, d.audioQuality, AudioQualityOptions, close, Icons.Outlined.HighQuality) { value ->
            viewModel.updateDownload { it.copy(audioQuality = value) }
        }
        FormatDialog.AudioConversion -> SingleChoiceDialog(R.string.pref_convert_audio_format, d.audioConversion, AudioConversionOptions, close, Icons.Outlined.Sync) { value ->
            viewModel.updateDownload { it.copy(audioConversion = value) }
        }
        FormatDialog.VideoFormat -> SingleChoiceDialog(R.string.pref_video_format_preference, d.videoCodec, VideoCodecOptions, close, Icons.Outlined.VideoFile) { value ->
            viewModel.updateDownload { it.copy(videoCodec = value) }
        }
        FormatDialog.VideoQuality -> SingleChoiceDialog(R.string.pref_video_quality, d.videoResolution, VideoResolutionOptions, close, Icons.Outlined.HighQuality) { value ->
            viewModel.updateDownload { it.copy(videoResolution = value) }
        }
        FormatDialog.Sorting -> TextInputDialog(
            title = stringResource(R.string.pref_format_sorting),
            icon = Icons.AutoMirrored.Outlined.Sort,
            initial = d.sortingFields,
            onDismiss = close,
            placeholder = "res,ext:mp4:m4a",
            monospace = true,
        ) { value -> viewModel.updateDownload { it.copy(sortingFields = value) } }
        FormatDialog.ClipWarning -> ExperimentalFeatureDialog(Icons.Outlined.ContentCut, R.string.pref_clip_video_dialog_msg, close) {
            viewModel.updateApp { it.copy(videoClip = true) }
        }
        FormatDialog.MergeWarning -> ExperimentalFeatureDialog(Icons.Outlined.SpatialAudioOff, R.string.pref_merge_audiostream_desc, close) {
            viewModel.updateApp { it.copy(mergeAudioStream = true) }
        }
        null -> Unit
    }
}

@Composable
private fun ExperimentalFeatureDialog(icon: ImageVector, @StringRes message: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ActionDialog(stringResource(R.string.pref_enable_experimental_feature), onDismiss, icon, onConfirm = onConfirm) { Text(stringResource(message)) }
}
