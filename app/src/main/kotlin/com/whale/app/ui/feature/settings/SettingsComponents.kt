package com.whale.app.ui.feature.settings

import androidx.compose.foundation.clickable
import com.whale.app.ui.theme.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.domain.model.AudioCodecPreference
import com.whale.app.domain.model.VideoResolutionPreference

/** The resolution choices, shared by settings and the configure sheet. */
val ResolutionOptions: List<Pair<VideoResolutionPreference, Int>> = listOf(
    VideoResolutionPreference.Any to R.string.option_best,
    VideoResolutionPreference.P2160 to R.string.res_2160,
    VideoResolutionPreference.P1440 to R.string.res_1440,
    VideoResolutionPreference.P1080 to R.string.res_1080,
    VideoResolutionPreference.P720 to R.string.res_720,
    VideoResolutionPreference.P480 to R.string.res_480,
    VideoResolutionPreference.P360 to R.string.res_360,
    VideoResolutionPreference.Lowest to R.string.option_lowest,
)

/** The audio codec choices, shared by settings and the configure sheet. */
val AudioCodecOptions: List<Pair<AudioCodecPreference, Int>> = listOf(
    AudioCodecPreference.Any to R.string.option_any,
    AudioCodecPreference.Opus to R.string.codec_opus,
    AudioCodecPreference.M4a to R.string.codec_m4a,
)

@Composable
fun SectionHeader(titleRes: Int) {
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
fun SwitchRow(titleRes: Int, checked: Boolean, onChange: (Boolean) -> Unit, subtitleRes: Int? = null, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(source, 0.99f)
            .toggleable(value = checked, enabled = enabled, interactionSource = source, indication = LocalIndication.current, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
            subtitleRes?.let {
                Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Radio options in a dialog; picking one calls [onSelect] and closes it. */
@Composable
fun <T> ChoiceDialog(titleRes: Int, current: T, options: List<Pair<T, Int>>, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column {
                options.forEach { (value, labelRes) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = value == current, role = Role.RadioButton) {
                                onSelect(value)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == current, onClick = null)
                        Text(stringResource(labelRes), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** A row that shows the current value and opens a dialog with radio options. */
@Composable
fun <T> ChoiceRow(titleRes: Int, current: T, options: List<Pair<T, Int>>, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val currentLabel = options.firstOrNull { it.first == current }?.second
    ValueRow(titleRes, currentLabel?.let { stringResource(it) }.orEmpty()) { open = true }
    if (open) {
        ChoiceDialog(titleRes, current, options, onSelect, onDismiss = { open = false })
    }
}

/** A row that shows a text value and opens a dialog to edit it. */
@Composable
fun TextRow(titleRes: Int, value: String, onChange: (String) -> Unit, placeholder: String = "") {
    var open by remember { mutableStateOf(false) }
    ValueRow(titleRes, value.ifEmpty { placeholder }) { open = true }
    if (open) {
        var draft by remember { mutableStateOf(value) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(titleRes)) },
            text = { OutlinedTextField(value = draft, onValueChange = { draft = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { onChange(draft.trim()); open = false }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
fun ValueRow(titleRes: Int, value: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.fillMaxWidth().pressScale(source, 0.99f).clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
        if (value.isNotEmpty()) {
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A row that shows a summary and opens a dialog of checkboxes. [onReset] restores the default selection. */
@Composable
fun <T> MultiChoiceRow(
    titleRes: Int,
    summary: String,
    selected: Set<T>,
    options: List<Pair<T, Int>>,
    onConfirm: (Set<T>) -> Unit,
    onReset: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    ValueRow(titleRes, summary) { open = true }
    if (open) {
        var draft by remember { mutableStateOf(selected) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(titleRes)) },
            text = {
                Column {
                    options.forEach { (value, labelRes) ->
                        val checked = value in draft
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(value = checked, role = Role.Checkbox) { draft = if (it) draft + value else draft - value }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(stringResource(labelRes), modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                    TextButton(onClick = { onReset(); open = false }) { Text(stringResource(R.string.action_reset_default)) }
                }
            },
            confirmButton = {
                TextButton(enabled = draft.isNotEmpty(), onClick = { onConfirm(draft); open = false }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
