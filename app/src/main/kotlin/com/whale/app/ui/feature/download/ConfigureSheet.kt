package com.whale.app.ui.feature.download

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.components.SingleChoiceDialog
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.pages.AudioCodecOptions
import com.whale.app.ui.feature.settings.pages.VideoResolutionOptions
import com.whale.app.ui.feature.settings.pages.videoResolutionLabel

private enum class ConfigureDialog { Resolution, AudioCodec }

@Composable
fun ConfigureSheet(
    settings: DownloadSettings,
    custom: Boolean,
    onUpdate: ((DownloadSettings) -> DownloadSettings) -> Unit,
    onConfirm: (custom: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var customPick by rememberSaveable { mutableStateOf(custom) }
    var dialog by rememberSaveable { mutableStateOf<ConfigureDialog?>(null) }
    DownloadSheet(onDismiss, onDownload = { onConfirm(customPick) }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Icon(Icons.Outlined.DoneAll, null, Modifier.align(Alignment.CenterHorizontally))
            Text(
                text = stringResource(R.string.configure_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
            )
            Text(
                text = stringResource(R.string.configure_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )

            SheetSubtitle(R.string.download_type)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(true to R.string.chip_audio_type, false to R.string.chip_video_type).forEachIndexed { index, (audio, label) ->
                    SegmentedButton(
                        selected = settings.extractAudio == audio,
                        onClick = { onUpdate { it.copy(extractAudio = audio) } },
                        shape = SegmentedButtonDefaults.itemShape(index, count = 2),
                    ) { Text(stringResource(label)) }
                }
            }

            SheetSubtitle(R.string.format_selection)
            ChipRow {
                CheckChip(R.string.option_auto, !customPick) { customPick = false }
                CheckChip(R.string.option_custom, customPick) { customPick = true }
            }

            SheetSubtitle(R.string.format_preferences)
            ChipRow {
                if (!settings.extractAudio) {
                    AssistChip(
                        onClick = { dialog = ConfigureDialog.Resolution },
                        label = { Text(stringResource(videoResolutionLabel(settings.videoResolution))) },
                        leadingIcon = { Icon(Icons.Outlined.HighQuality, null, Modifier.size(AssistChipDefaults.IconSize)) },
                    )
                }
                AssistChip(
                    onClick = { dialog = ConfigureDialog.AudioCodec },
                    label = { Text(stringResource(R.string.setting_audio_codec)) },
                    leadingIcon = { Icon(Icons.Outlined.AudioFile, null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }

            SheetSubtitle(R.string.additional_settings)
            ChipRow {
                CheckChip(R.string.setting_playlist, settings.downloadPlaylist) { onUpdate { it.copy(downloadPlaylist = !it.downloadPlaylist) } }
                CheckChip(R.string.setting_subtitles, settings.downloadSubtitle) { onUpdate { it.copy(downloadSubtitle = !it.downloadSubtitle) } }
                CheckChip(R.string.setting_thumbnail, settings.createThumbnail) { onUpdate { it.copy(createThumbnail = !it.createThumbnail) } }
            }
        }
    }
    when (dialog) {
        ConfigureDialog.Resolution -> SingleChoiceDialog(R.string.setting_resolution, settings.videoResolution, VideoResolutionOptions, { dialog = null }) { value ->
            onUpdate { it.copy(videoResolution = value) }
        }
        ConfigureDialog.AudioCodec -> SingleChoiceDialog(R.string.setting_audio_codec, settings.audioCodec, AudioCodecOptions, { dialog = null }) { value ->
            onUpdate { it.copy(audioCodec = value) }
        }
        null -> Unit
    }
}

@Composable
private fun ChipRow(chips: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
}

@Composable
private fun CheckChip(@StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = if (selected) { { Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) } } else null,
    )
}

@Composable
private fun SheetSubtitle(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}
