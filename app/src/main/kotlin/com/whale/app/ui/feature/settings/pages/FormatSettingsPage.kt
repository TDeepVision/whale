// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.AudioQualityPreference
import com.whale.app.domain.model.VideoCodecPreference
import com.whale.app.domain.model.VideoResolutionPreference
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.PreferenceSwitchWithDivider

@Composable
fun FormatSettingsPage(
    onNavigateBack: () -> Unit,
    onOpenSubtitles: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app
    val audio = d.extractAudio

    var dialog by remember { mutableStateOf<FormatDialog?>(null) }

    SettingsPageScaffold(stringResource(R.string.pref_format), onNavigateBack) {
        if (a.customCommandEnabled) {
            item { PreferenceInfo(text = stringResource(R.string.pref_custom_command_enabled_hint)) }
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_audio)) }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_extract_audio),
                description = stringResource(R.string.pref_extract_audio_summary),
                icon = Icons.Outlined.MusicNote,
                isChecked = audio,
                onClick = { viewModel.updateDownload { it.copy(extractAudio = !it.extractAudio) } },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_audio_format_preference),
                description = stringResource(audioCodecLabel(d.audioCodec)),
                icon = Icons.Outlined.AudioFile,
                onClick = { dialog = FormatDialog.AudioFormat },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_audio_quality),
                description = stringResource(audioQualityLabel(d.audioQuality)),
                icon = Icons.Outlined.HighQuality,
                onClick = { dialog = FormatDialog.AudioQuality },
            )
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_convert_audio_format),
                description = stringResource(R.string.pref_convert_to, d.audioConversion.ytdlpValue),
                icon = Icons.Outlined.Sync,
                enabled = audio,
                isChecked = d.convertAudio,
                onClick = { dialog = FormatDialog.AudioConversion },
                onChecked = { viewModel.updateDownload { it.copy(convertAudio = !it.convertAudio) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_embed_metadata),
                description = stringResource(R.string.pref_embed_metadata_desc),
                icon = Icons.Outlined.ArtTrack,
                enabled = audio,
                isChecked = d.embedMetadata,
                onClick = { viewModel.updateDownload { it.copy(embedMetadata = !it.embedMetadata) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_crop_artwork),
                description = stringResource(R.string.pref_crop_artwork_desc),
                icon = Icons.Outlined.Crop,
                enabled = audio && d.embedMetadata,
                isChecked = d.cropArtwork,
                onClick = { viewModel.updateDownload { it.copy(cropArtwork = !it.cropArtwork) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.setting_embed_thumbnail),
                icon = Icons.Outlined.Image,
                enabled = audio,
                isChecked = d.embedThumbnail,
                onClick = { viewModel.updateDownload { it.copy(embedThumbnail = !it.embedThumbnail) } },
            )
        }

        item { PreferenceSubtitle(stringResource(R.string.pref_video)) }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_video_format_preference),
                description = stringResource(videoCodecLabel(d.videoCodec)),
                icon = Icons.Outlined.VideoFile,
                enabled = !audio && !d.customFormatSorting,
                onClick = { dialog = FormatDialog.VideoFormat },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_video_quality),
                description = stringResource(videoResolutionLabel(d.videoResolution)),
                icon = Icons.Outlined.HighQuality,
                enabled = !audio && !d.customFormatSorting,
                onClick = { dialog = FormatDialog.VideoQuality },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_remux_container_mkv),
                description = stringResource(R.string.pref_remux_container_mkv_desc),
                icon = Icons.Outlined.Movie,
                enabled = !(d.downloadSubtitle && d.embedSubtitle) && !audio,
                isChecked = (d.downloadSubtitle && d.embedSubtitle) || d.mergeToMkv,
                onClick = { viewModel.updateDownload { it.copy(mergeToMkv = !it.mergeToMkv) } },
            )
        }
        if (d.downloadSubtitle && d.embedSubtitle) {
            item { PreferenceInfo(text = stringResource(R.string.pref_embed_subtitles_mkv_msg)) }
        }

        item { PreferenceSubtitle(stringResource(R.string.pref_advanced_settings)) }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_subtitle),
                description = stringResource(R.string.pref_subtitle_desc),
                icon = Icons.Outlined.Subtitles,
                onClick = onOpenSubtitles,
            )
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_format_sorting),
                description = stringResource(R.string.pref_format_sorting_desc),
                icon = Icons.AutoMirrored.Outlined.Sort,
                isChecked = d.customFormatSorting,
                onClick = { dialog = FormatDialog.Sorting },
                onChecked = { viewModel.updateDownload { it.copy(customFormatSorting = !it.customFormatSorting) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_format_selection),
                description = stringResource(R.string.pref_format_selection_desc),
                icon = Icons.Outlined.VideoSettings,
                isChecked = a.formatSelection,
                onClick = { viewModel.updateApp { it.copy(formatSelection = !it.formatSelection) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_clip_video),
                description = stringResource(R.string.pref_clip_video_desc),
                icon = Icons.Outlined.ContentCut,
                enabled = a.formatSelection,
                isChecked = a.videoClip,
                onClick = {
                    if (a.videoClip) viewModel.updateApp { it.copy(videoClip = false) }
                    else dialog = FormatDialog.ClipWarning
                },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_merge_audiostream),
                description = stringResource(R.string.pref_merge_audiostream_desc),
                icon = Icons.Outlined.SpatialAudioOff,
                enabled = a.formatSelection,
                isChecked = a.mergeAudioStream,
                onClick = {
                    if (a.mergeAudioStream) viewModel.updateApp { it.copy(mergeAudioStream = false) }
                    else dialog = FormatDialog.MergeWarning
                },
            )
        }
    }

    FormatSettingsDialogs(
        dialog = dialog,
        download = d,
        onDismiss = { dialog = null },
        onUpdateDownload = viewModel::updateDownload,
        onUpdateApp = viewModel::updateApp,
    )
}

fun audioCodecLabel(preference: AudioCodecPreference): Int = when (preference) {
    AudioCodecPreference.Any -> R.string.pref_not_specified
    AudioCodecPreference.Opus -> R.string.codec_opus
    AudioCodecPreference.M4a -> R.string.codec_m4a
}

fun audioQualityLabel(preference: AudioQualityPreference): Int = when (preference) {
    AudioQualityPreference.Any -> R.string.pref_unlimited
    AudioQualityPreference.High -> R.string.quality_high
    AudioQualityPreference.Medium -> R.string.quality_medium
    AudioQualityPreference.Low -> R.string.quality_low
}

fun videoCodecLabel(preference: VideoCodecPreference): Int = when (preference) {
    VideoCodecPreference.Quality -> R.string.pref_quality
    VideoCodecPreference.Compatibility -> R.string.codec_compatibility
    VideoCodecPreference.Any -> R.string.pref_not_specified
}

fun videoResolutionLabel(preference: VideoResolutionPreference): Int = when (preference) {
    VideoResolutionPreference.Any -> R.string.pref_unlimited
    VideoResolutionPreference.P2160 -> R.string.res_2160
    VideoResolutionPreference.P1440 -> R.string.res_1440
    VideoResolutionPreference.P1080 -> R.string.res_1080
    VideoResolutionPreference.P720 -> R.string.res_720
    VideoResolutionPreference.P480 -> R.string.res_480
    VideoResolutionPreference.P360 -> R.string.res_360
    VideoResolutionPreference.Lowest -> R.string.option_lowest
}
