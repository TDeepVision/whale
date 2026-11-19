package com.whale.app.ui.feature.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.whale.app.R
import com.whale.app.ui.util.byContentDirection
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr
import kotlinx.coroutines.launch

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

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Slide the sheet down first, then act, like Seal.
    fun closeThen(action: () -> Unit) { scope.launch { sheetState.hide() }.invokeOnCompletion { action() } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = sheet.info.title.orEmpty().ifEmpty { stringResource(R.string.playlist_title) },
                style = MaterialTheme.typography.titleLarge.byContentDirection(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            (sheet.info.uploader ?: sheet.info.channel).orEmpty().takeIf { it.isNotEmpty() }?.let { uploader ->
                Text(
                    text = uploader,
                    style = MaterialTheme.typography.bodyMedium.byContentDirection(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(entries, key = { index, entry -> "${index}_${entry.id}" }) { index, entry ->
                    val position = index + 1
                    val checked = position in sheet.selected
                    val duration = formatDuration(entry.duration?.toInt())
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle(position) })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null,
                            modifier = Modifier.padding(start = 4.dp, end = 12.dp),
                        )
                        Box(
                            Modifier
                                .padding(4.dp)
                                .weight(1f)
                                .aspectRatio(16f / 9f)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            AsyncImage(
                                model = entry.thumbnails?.lastOrNull()?.url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            duration.takeIf { it.isNotEmpty() }?.let {
                                Surface(
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp),
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f),
                                ) {
                                    Text(
                                        text = it.isolateLtr(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.inverseOnSurface,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                        }
                        Column(Modifier.padding(vertical = 4.dp, horizontal = 8.dp).weight(2f)) {
                            Text(
                                text = entry.title.orEmpty(),
                                style = MaterialTheme.typography.titleSmall.byContentDirection(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            (entry.uploader ?: entry.channel).orEmpty().takeIf { it.isNotEmpty() }?.let { uploader ->
                                Text(
                                    text = uploader,
                                    style = MaterialTheme.typography.bodySmall.byContentDirection(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = { closeThen(onDismiss) }) {
                    Icon(Icons.Outlined.Cancel, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_cancel))
                }
                Button(onClick = { closeThen(onConfirm) }, enabled = sheet.selected.isNotEmpty()) {
                    Icon(Icons.Outlined.DownloadDone, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_download))
                }
            }
        }
    }
}
