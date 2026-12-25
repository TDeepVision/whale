package com.whale.app.ui.feature.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.core.ytdlp.model.PlaylistEntry
import com.whale.app.ui.components.Thumbnail
import com.whale.app.ui.util.formatDuration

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
    DownloadSheet(onDismiss, onDownload = onConfirm, canDownload = sheet.selected.isNotEmpty()) {
        Text(
            text = sheet.info.title.orEmpty().ifEmpty { stringResource(R.string.playlist_title) },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )
        Uploader(sheet.info.uploader ?: sheet.info.channel, MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TriStateCheckbox(
                state = when {
                    sheet.selected.isEmpty() -> ToggleableState.Off
                    allSelected -> ToggleableState.On
                    else -> ToggleableState.Indeterminate
                },
                onClick = { onSelectAll(!allSelected) },
            )
            Text(
                text = stringResource(R.string.playlist_selected_count, sheet.selected.size, entries.size),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 8.dp).weight(1f),
            )
            TextButton(onClick = { onSelectAll(!allSelected) }) {
                Text(stringResource(if (allSelected) R.string.playlist_clear_all else R.string.playlist_select_all))
            }
        }
        HorizontalDivider()
        // Entries may repeat in a playlist, so the position is part of the key.
        LazyColumn {
            itemsIndexed(entries, key = { index, entry -> "${index}_${entry.id}" }) { index, entry ->
                EntryRow(entry, checked = index + 1 in sheet.selected, onToggle = { onToggle(index + 1) })
            }
        }
    }
}

@Composable
private fun EntryRow(entry: PlaylistEntry, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox) { onToggle() }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, Modifier.padding(start = 4.dp, end = 12.dp))
        Thumbnail(entry.thumbnailUrl, Modifier.padding(4.dp).weight(1f), badge = formatDuration(entry.duration?.toInt()))
        Column(Modifier.padding(vertical = 4.dp, horizontal = 8.dp).weight(2f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.title.orEmpty(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Uploader(entry.uploader ?: entry.channel, MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Uploader(name: String?, style: TextStyle) {
    if (name.isNullOrEmpty()) return
    Text(name, Modifier.fillMaxWidth(), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
