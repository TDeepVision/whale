package com.whale.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.whale.app.R

/** A dialog with one action. Both buttons close it; [onConfirm] runs first. Without [cancellable] it only informs. */
@Composable
fun ActionDialog(
    title: String,
    onDismiss: () -> Unit,
    icon: ImageVector? = null,
    @StringRes confirm: Int = R.string.pref_confirm,
    @StringRes dismiss: Int = R.string.action_cancel,
    canConfirm: Boolean = true,
    cancellable: Boolean = true,
    onConfirm: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = icon?.let { { Icon(it, null) } },
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), content = content) },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = {
                    onConfirm()
                    onDismiss()
                },
            ) { Text(stringResource(confirm)) }
        },
        dismissButton = if (cancellable) {
            { TextButton(onClick = onDismiss) { Text(stringResource(dismiss)) } }
        } else {
            null
        },
    )
}

/** One radio option of a dialog. */
@Composable
fun ChoiceRow(selected: Boolean, onSelect: () -> Unit, content: @Composable RowScope.() -> Unit) {
    OptionRow(Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)) {
        RadioButton(selected, onClick = null)
        content()
    }
}

@Composable
fun ChoiceRow(text: String, selected: Boolean, onSelect: () -> Unit) = ChoiceRow(selected, onSelect) { Text(text, style = MaterialTheme.typography.bodyLarge) }

/** One checkbox option of a dialog. */
@Composable
fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    OptionRow(Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = onChange)) {
        Checkbox(checked, onCheckedChange = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun OptionRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Radio options; picking one applies it and closes the dialog. */
@Composable
fun <T> SingleChoiceDialog(
    @StringRes title: Int,
    current: T,
    options: List<Pair<T, Int>>,
    onDismiss: () -> Unit,
    icon: ImageVector? = null,
    onSelect: (T) -> Unit,
) {
    ActionDialog(stringResource(title), onDismiss, icon, confirm = R.string.action_cancel, cancellable = false) {
        options.forEach { (value, label) ->
            ChoiceRow(stringResource(label), value == current) {
                onSelect(value)
                onDismiss()
            }
        }
    }
}

/** A single text field; [validate] returns the message of an unusable value. */
@Composable
fun TextInputDialog(
    title: String,
    icon: ImageVector,
    initial: String,
    onDismiss: () -> Unit,
    label: String? = null,
    placeholder: String = "",
    monospace: Boolean = false,
    lines: Int = 1,
    validate: (String) -> String? = { null },
    onConfirm: (String) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    val error = validate(draft)
    ActionDialog(title, onDismiss, icon, R.string.action_save, canConfirm = error == null, onConfirm = { onConfirm(draft) }) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = label?.let { { Text(it) } },
            placeholder = { Text(placeholder) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            textStyle = if (monospace) monospaceStyle() else MaterialTheme.typography.bodyLarge,
            minLines = lines,
            maxLines = lines.coerceAtLeast(4),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** For commands, templates and file contents. */
@Composable
fun monospaceStyle(): TextStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
