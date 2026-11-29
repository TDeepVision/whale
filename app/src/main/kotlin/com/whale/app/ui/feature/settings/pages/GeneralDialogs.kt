// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoneyOff
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.domain.model.AppSettings
import com.whale.app.domain.model.SponsorBlockCategory
import com.whale.app.domain.model.YtDlpChannel
import com.whale.app.ui.feature.settings.components.MultiChoiceDialog

@Composable
fun YtDlpUpdateDialog(
    autoUpdate: Boolean,
    channel: YtDlpChannel,
    intervalMillis: Long,
    onAutoUpdateChange: (Boolean) -> Unit,
    onChannelChange: (YtDlpChannel) -> Unit,
    onIntervalChange: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val channels = listOf(
        YtDlpChannel.Stable to R.string.channel_stable,
        YtDlpChannel.Nightly to R.string.channel_nightly,
        YtDlpChannel.Master to R.string.channel_master,
    )
    val intervals = listOf(
        AppSettings.DAY_MILLIS to R.string.every_day,
        AppSettings.WEEK_MILLIS to R.string.every_week,
        AppSettings.MONTH_MILLIS to R.string.every_month,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SyncAlt, null) },
        title = { Text(stringResource(R.string.pref_update)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = autoUpdate,
                            role = Role.Switch,
                            onValueChange = onAutoUpdateChange,
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.pref_auto_update),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = autoUpdate, onCheckedChange = null)
                }
                DialogSubtitle(stringResource(R.string.pref_update_channel))
                channels.forEach { (value, labelRes) ->
                    DialogChoiceRow(
                        text = stringResource(labelRes),
                        selected = channel == value,
                        onClick = { onChannelChange(value) },
                    )
                }
                DialogSubtitle(stringResource(R.string.setting_ytdlp_interval))
                intervals.forEach { (value, labelRes) ->
                    DialogChoiceRow(
                        text = stringResource(labelRes),
                        selected = intervalMillis == value,
                        onClick = { onIntervalChange(value) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pref_done)) }
        },
    )
}

@Composable
fun DownloadArchiveDialog(content: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var draft by remember(content) { mutableStateOf(content) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Edit, null) },
        title = { Text(stringResource(R.string.pref_edit_file)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("archive.txt") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                minLines = 10,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(draft)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun SponsorBlockDialog(
    selected: Set<SponsorBlockCategory>,
    onConfirm: (Set<SponsorBlockCategory>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    MultiChoiceDialog(
        title = stringResource(R.string.pref_sponsorblock),
        icon = Icons.Outlined.MoneyOff,
        selected = selected,
        options = SponsorBlockCategory.entries.map { it to stringResource(sponsorBlockLabel(it)) },
        onConfirm = onConfirm,
        onReset = onReset,
        onDismiss = onDismiss,
    )
}

@Composable
private fun DialogSubtitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun DialogChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun sponsorBlockLabel(category: SponsorBlockCategory): Int = when (category) {
    SponsorBlockCategory.Sponsor -> R.string.sb_sponsor
    SponsorBlockCategory.Intro -> R.string.sb_intro
    SponsorBlockCategory.Outro -> R.string.sb_outro
    SponsorBlockCategory.SelfPromo -> R.string.sb_selfpromo
    SponsorBlockCategory.Preview -> R.string.sb_preview
    SponsorBlockCategory.Filler -> R.string.sb_filler
    SponsorBlockCategory.Interaction -> R.string.sb_interaction
    SponsorBlockCategory.MusicOffTopic -> R.string.sb_music_offtopic
    SponsorBlockCategory.Hook -> R.string.sb_hook
}
