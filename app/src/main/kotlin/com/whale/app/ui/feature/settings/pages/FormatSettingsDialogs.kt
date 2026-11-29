// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.SpatialAudioOff
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.whale.app.R
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.AudioConversion
import com.whale.app.domain.model.AudioQualityPreference
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.VideoCodecPreference
import com.whale.app.ui.feature.settings.ResolutionOptions
import com.whale.app.ui.feature.settings.components.SingleChoiceDialog
import com.whale.app.ui.feature.settings.components.TextInputDialog

internal enum class FormatDialog {
    AudioFormat,
    AudioQuality,
    AudioConversion,
    VideoFormat,
    VideoQuality,
    Sorting,
    ClipWarning,
    MergeWarning,
}

private val audioCodecOptions = listOf(
    AudioCodecPreference.Any to R.string.pref_not_specified,
    AudioCodecPreference.Opus to R.string.codec_opus,
    AudioCodecPreference.M4a to R.string.codec_m4a,
)

private val audioQualityOptions = listOf(
    AudioQualityPreference.Any to R.string.pref_unlimited,
    AudioQualityPreference.High to R.string.quality_high,
    AudioQualityPreference.Medium to R.string.quality_medium,
    AudioQualityPreference.Low to R.string.quality_low,
)

private val videoCodecOptions = listOf(
    VideoCodecPreference.Quality to R.string.pref_quality,
    VideoCodecPreference.Compatibility to R.string.codec_compatibility,
    VideoCodecPreference.Any to R.string.pref_not_specified,
)

private val audioConversionOptions = listOf(
    AudioConversion.Mp3 to R.string.format_mp3,
    AudioConversion.M4a to R.string.format_m4a,
)

@Composable
internal fun FormatSettingsDialogs(
    dialog: FormatDialog?,
    download: DownloadSettings,
    onDismiss: () -> Unit,
    onUpdateDownload: ((DownloadSettings) -> DownloadSettings) -> Unit,
    onUpdateApp: ((AppSettings) -> AppSettings) -> Unit,
) {
    when (dialog) {
        FormatDialog.AudioFormat -> ChoiceDialog(
            titleRes = R.string.pref_audio_format_preference,
            icon = Icons.Outlined.AudioFile,
            current = download.audioCodec,
            options = audioCodecOptions,
            onSelect = { value -> onUpdateDownload { it.copy(audioCodec = value) } },
            onDismiss = onDismiss,
        )
        FormatDialog.AudioQuality -> ChoiceDialog(
            titleRes = R.string.pref_audio_quality,
            icon = Icons.Outlined.HighQuality,
            current = download.audioQuality,
            options = audioQualityOptions,
            onSelect = { value -> onUpdateDownload { it.copy(audioQuality = value) } },
            onDismiss = onDismiss,
        )
        FormatDialog.AudioConversion -> ChoiceDialog(
            titleRes = R.string.pref_convert_audio_format,
            icon = Icons.Outlined.Sync,
            current = download.audioConversion,
            options = audioConversionOptions,
            onSelect = { value -> onUpdateDownload { it.copy(audioConversion = value) } },
            onDismiss = onDismiss,
        )
        FormatDialog.VideoFormat -> ChoiceDialog(
            titleRes = R.string.pref_video_format_preference,
            icon = Icons.Outlined.VideoFile,
            current = download.videoCodec,
            options = videoCodecOptions,
            onSelect = { value -> onUpdateDownload { it.copy(videoCodec = value) } },
            onDismiss = onDismiss,
        )
        FormatDialog.VideoQuality -> ChoiceDialog(
            titleRes = R.string.pref_video_quality,
            icon = Icons.Outlined.HighQuality,
            current = download.videoResolution,
            options = ResolutionOptions,
            onSelect = { value -> onUpdateDownload { it.copy(videoResolution = value) } },
            onDismiss = onDismiss,
        )
        FormatDialog.Sorting -> TextInputDialog(
            title = stringResource(R.string.pref_format_sorting),
            icon = Icons.AutoMirrored.Outlined.Sort,
            initial = download.sortingFields,
            label = null,
            placeholder = "res,ext:mp4:m4a",
            monospace = true,
            onConfirm = { value -> onUpdateDownload { it.copy(sortingFields = value) } },
            onDismiss = onDismiss,
        )
        FormatDialog.ClipWarning -> ExperimentalFeatureDialog(
            icon = Icons.Outlined.ContentCut,
            message = stringResource(R.string.pref_clip_video_dialog_msg),
            onConfirm = { onUpdateApp { it.copy(videoClip = true) } },
            onDismiss = onDismiss,
        )
        FormatDialog.MergeWarning -> ExperimentalFeatureDialog(
            icon = Icons.Outlined.SpatialAudioOff,
            message = stringResource(R.string.pref_merge_audiostream_desc),
            onConfirm = { onUpdateApp { it.copy(mergeAudioStream = true) } },
            onDismiss = onDismiss,
        )
        null -> Unit
    }
}

@Composable
private fun <T> ChoiceDialog(
    titleRes: Int,
    icon: ImageVector?,
    current: T,
    options: List<Pair<T, Int>>,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    SingleChoiceDialog(
        title = stringResource(titleRes),
        icon = icon,
        current = current,
        options = options.map { (value, label) -> value to stringResource(label) },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}

@Composable
private fun ExperimentalFeatureDialog(
    icon: ImageVector,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, null) },
        title = {
            Text(
                text = stringResource(R.string.pref_enable_experimental_feature),
                textAlign = TextAlign.Center,
            )
        },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
            ) { Text(stringResource(R.string.pref_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
