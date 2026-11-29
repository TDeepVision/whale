// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.data.db.CommandTemplateEntity

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CommandTemplateItem(
    template: CommandTemplateEntity,
    isSelected: Boolean,
    isMultiSelect: Boolean,
    isChecked: Boolean,
    onClick: () -> Unit,
    onSelect: () -> Unit,
    onCheckedChange: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(visible = isMultiSelect) {
                Checkbox(checked = isChecked, onCheckedChange = { onCheckedChange() })
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    text = template.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = template.template,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            VerticalDivider(
                modifier = Modifier.height(32.dp).padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 1.dp,
            )
            RadioButton(selected = isSelected, onClick = onSelect)
        }
    }
}

@Composable
internal fun CommandTemplateDeleteDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.DeleteSweep, null) },
        title = { Text(stringResource(R.string.pref_remove_template)) },
        text = {
            Text(
                stringResource(
                    R.string.pref_remove_multiple_templates_msg,
                    pluralStringResource(R.plurals.pref_item_count, count, count),
                ),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete_selected)) }
        },
    )
}

@Composable
internal fun CommandTemplateHelpDialog(onDismiss: () -> Unit, onLearnMore: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, null) },
        title = { Text(stringResource(R.string.pref_how_does_it_work)) },
        text = { Text(stringResource(R.string.pref_custom_command_usage_msg)) },
        confirmButton = {
            TextButton(onClick = onLearnMore) { Text(stringResource(R.string.pref_learn_more)) }
        },
    )
}
