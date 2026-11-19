package com.whale.app.ui.feature.download

import androidx.compose.foundation.clickable
import com.whale.app.ui.theme.pressScale
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.ui.util.byContentDirection
import com.whale.app.ui.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistSheet(
    sheet: Sheet.Playlist,
    onToggle: (Int) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = sheet.info.entries.orEmpty()
    val allSelected = entries.isNotEmpty() && sheet.selected.size == entries.size
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(sheet.info.title.orEmpty().ifEmpty { stringResource(R.string.playlist_title) }, style = MaterialTheme.typography.titleMedium.byContentDirection(), maxLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.playlist_selected_count, sheet.selected.size, entries.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { onSelectAll(!allSelected) }) {
                    Text(stringResource(if (allSelected) R.string.playlist_clear_all else R.string.playlist_select_all))
                }
            }
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                itemsIndexed(entries, key = { index, entry -> "${index}_${entry.id}" }) { index, entry ->
                    val position = index + 1
                    val checked = position in sheet.selected
                    val source = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale(source, 0.99f)
                            .toggleable(value = checked, interactionSource = source, indication = LocalIndication.current, role = Role.Checkbox, onValueChange = { onToggle(position) })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(entry.title.orEmpty(), modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium.byContentDirection(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val subtitle = listOf(
                                entry.uploader ?: entry.channel.orEmpty(),
                                formatDuration(entry.duration?.toInt()),
                            ).filter { it.isNotEmpty() }.joinToString(" • ")
                            if (subtitle.isNotEmpty()) {
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = onConfirm, enabled = sheet.selected.isNotEmpty()) { Text(stringResource(R.string.action_download)) }
            }
        }
    }
}



