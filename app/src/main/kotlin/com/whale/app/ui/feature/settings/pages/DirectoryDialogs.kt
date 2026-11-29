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
import androidx.compose.material.icons.outlined.FolderDelete
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.SnippetFolder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.whale.app.domain.model.OutputTemplates
import com.whale.app.domain.model.outputTemplateError

private const val TEMPLATE_DEFAULT = 1
private const val TEMPLATE_WITH_ID = 2
private const val TEMPLATE_CUSTOM = 3

@Composable
fun SubdirectoryDialog(
    extractor: Boolean,
    playlistTitle: Boolean,
    onConfirm: (Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var byExtractor by remember { mutableStateOf(extractor) }
    var byPlaylistTitle by remember { mutableStateOf(playlistTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.SnippetFolder, contentDescription = null) },
        title = { Text(stringResource(R.string.pref_subdirectory)) },
        text = {
            Column {
                Text(stringResource(R.string.pref_subdirectory_desc))
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                CheckRow(
                    text = stringResource(R.string.pref_website),
                    checked = byExtractor,
                    onToggle = { byExtractor = !byExtractor },
                )
                CheckRow(
                    text = stringResource(R.string.pref_playlist_title),
                    checked = byPlaylistTitle,
                    onToggle = { byPlaylistTitle = !byPlaylistTitle },
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                val example = buildString {
                    append(".../")
                    if (byExtractor) append("website/")
                    if (byPlaylistTitle) append("playlist_title/")
                    append("file_name")
                }
                Text(stringResource(R.string.pref_subdirectory_hint) + "\n" + example)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(byExtractor, byPlaylistTitle)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.pref_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun OutputTemplateDialog(
    current: String,
    onConfirm: (String, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialKind = when (current) {
        OutputTemplates.DEFAULT -> TEMPLATE_DEFAULT
        OutputTemplates.WITH_ID -> TEMPLATE_WITH_ID
        else -> TEMPLATE_CUSTOM
    }
    var kind by remember { mutableIntStateOf(initialKind) }
    var custom by remember {
        mutableStateOf(if (initialKind == TEMPLATE_CUSTOM) current else OutputTemplates.DEFAULT)
    }
    val error = outputTemplateError(custom)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.FolderSpecial, contentDescription = null) },
        title = { Text(stringResource(R.string.pref_output_template)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.pref_output_template_desc))
                TemplateRow(OutputTemplates.DEFAULT, kind == TEMPLATE_DEFAULT) { kind = TEMPLATE_DEFAULT }
                TemplateRow(OutputTemplates.WITH_ID, kind == TEMPLATE_WITH_ID) { kind = TEMPLATE_WITH_ID }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = kind == TEMPLATE_CUSTOM,
                        onClick = { kind = TEMPLATE_CUSTOM },
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                    OutlinedTextField(
                        value = custom,
                        onValueChange = {
                            custom = it
                            kind = TEMPLATE_CUSTOM
                        },
                        label = { Text(stringResource(R.string.pref_custom)) },
                        isError = kind == TEMPLATE_CUSTOM && error != null,
                        supportingText = if (kind == TEMPLATE_CUSTOM && error != null) {
                            { Text(stringResource(error)) }
                        } else {
                            null
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = kind != TEMPLATE_CUSTOM || error == null,
                onClick = {
                    val template = when (kind) {
                        TEMPLATE_DEFAULT -> OutputTemplates.DEFAULT
                        TEMPLATE_WITH_ID -> OutputTemplates.WITH_ID
                        else -> custom
                    }
                    onConfirm(template, kind)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.pref_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun ClearTempFilesDialog(path: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.FolderDelete, contentDescription = null) },
        title = { Text(stringResource(R.string.pref_clear_temp_files)) },
        text = {
            Text(
                stringResource(R.string.pref_clear_temp_files_info, path),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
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

@Composable
private fun CheckRow(text: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox) { onToggle() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics {})
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TemplateRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.clearAndSetSemantics {})
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
