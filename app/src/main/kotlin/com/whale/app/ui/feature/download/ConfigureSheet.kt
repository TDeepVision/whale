package com.whale.app.ui.feature.download

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.domain.model.VideoResolutionPreference
import com.whale.app.ui.feature.settings.AudioCodecOptions
import com.whale.app.ui.feature.settings.ChoiceDialog
import com.whale.app.ui.feature.settings.ResolutionOptions
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigureSheet(
    settings: DownloadSettings,
    custom: Boolean,
    onAudioChange: (Boolean) -> Unit,
    onPlaylistChange: (Boolean) -> Unit,
    onSubtitleChange: (Boolean) -> Unit,
    onThumbnailChange: (Boolean) -> Unit,
    onResolution: (VideoResolutionPreference) -> Unit,
    onAudioCodec: (AudioCodecPreference) -> Unit,
    onConfirm: (custom: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var customPick by remember(custom) { mutableStateOf(custom) }
    var dialog by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Slide the sheet down first, then act, like Seal.
    fun closeThen(action: () -> Unit) { scope.launch { sheetState.hide() }.invokeOnCompletion { action() } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
            Icon(Icons.Outlined.DoneAll, null, Modifier.align(Alignment.CenterHorizontally))
            Text(
                text = stringResource(R.string.configure_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp, bottom = 4.dp),
            )
            Text(
                text = stringResource(R.string.configure_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
            )

            SheetSubtitle(R.string.download_type)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = settings.extractAudio,
                    onClick = { onAudioChange(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) { Text(stringResource(R.string.chip_audio_type)) }
                SegmentedButton(
                    selected = !settings.extractAudio,
                    onClick = { onAudioChange(false) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) { Text(stringResource(R.string.chip_video_type)) }
            }

            SheetSubtitle(R.string.format_selection)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !customPick,
                    onClick = { customPick = false },
                    label = { Text(stringResource(R.string.option_auto)) },
                    leadingIcon = if (!customPick) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
                FilterChip(
                    selected = customPick,
                    onClick = { customPick = true },
                    label = { Text(stringResource(R.string.option_custom)) },
                    leadingIcon = if (customPick) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }

            SheetSubtitle(R.string.format_preferences)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!settings.extractAudio) {
                    AssistChip(
                        onClick = { dialog = "resolution" },
                        label = { Text(stringResource((ResolutionOptions.firstOrNull { it.first == settings.videoResolution } ?: ResolutionOptions.first()).second)) },
                        leadingIcon = { Icon(Icons.Outlined.HighQuality, null) },
                    )
                }
                AssistChip(
                    onClick = { dialog = "codec" },
                    label = { Text(stringResource(R.string.setting_audio_codec)) },
                    leadingIcon = { Icon(Icons.Outlined.AudioFile, null) },
                )
            }

            SheetSubtitle(R.string.additional_settings)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.downloadPlaylist,
                    onClick = { onPlaylistChange(!settings.downloadPlaylist) },
                    label = { Text(stringResource(R.string.setting_playlist)) },
                    leadingIcon = if (settings.downloadPlaylist) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
                FilterChip(
                    selected = settings.downloadSubtitle,
                    onClick = { onSubtitleChange(!settings.downloadSubtitle) },
                    label = { Text(stringResource(R.string.setting_subtitles)) },
                    leadingIcon = if (settings.downloadSubtitle) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
                FilterChip(
                    selected = settings.createThumbnail,
                    onClick = { onThumbnailChange(!settings.createThumbnail) },
                    label = { Text(stringResource(R.string.setting_thumbnail)) },
                    leadingIcon = if (settings.createThumbnail) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                    } else {
                        null
                    },
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = { closeThen(onDismiss) }) {
                    Icon(Icons.Outlined.Cancel, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_cancel))
                }
                Button(onClick = { closeThen { onConfirm(customPick) } }) {
                    Icon(Icons.Outlined.DownloadDone, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_download))
                }
            }
        }
    }

    if (dialog == "resolution") {
        ChoiceDialog(R.string.setting_resolution, settings.videoResolution, ResolutionOptions, onResolution) { dialog = null }
    }
    if (dialog == "codec") {
        ChoiceDialog(R.string.setting_audio_codec, settings.audioCodec, AudioCodecOptions, onAudioCodec) { dialog = null }
    }
}

@Composable
private fun SheetSubtitle(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}
