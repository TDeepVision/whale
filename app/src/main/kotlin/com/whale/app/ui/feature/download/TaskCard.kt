package com.whale.app.ui.feature.download

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.core.download.DownloadPhase
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.ui.components.Thumbnail
import com.whale.app.ui.util.ProgressText
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr
import com.whale.app.ui.util.rememberSizeFormatter

@Composable
fun TaskCard(
    task: DownloadTask,
    onCancel: () -> Unit,
    onPause: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onCopyError: (String) -> Unit,
    modifier: Modifier = Modifier,
    showThumbnail: Boolean = true,
) {
    val size = rememberSizeFormatter()(task.sizeBytes)
    Row(
        modifier.fillMaxWidth().clickable(enabled = task.state is DownloadState.Completed, onClick = onOpen).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showThumbnail) Thumbnail(task.thumbnailUrl, Modifier.width(96.dp), badge = formatDuration(task.durationSeconds))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(task.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val subtitle = listOf(size, task.author).filter { it.isNotEmpty() }.joinToString(" • ")
            if (subtitle.isNotEmpty()) StatusText(subtitle, maxLines = 1)
            StateLine(task.state)
        }
        Column {
            when (val state = task.state) {
                DownloadState.Queued, DownloadState.FetchingInfo -> Action(Icons.Outlined.Close, R.string.task_cancel, onCancel)
                is DownloadState.Running -> {
                    if (task.canPause) Action(Icons.Outlined.Pause, R.string.task_pause, onPause)
                    Action(Icons.Outlined.Close, R.string.task_cancel, onCancel)
                }
                is DownloadState.Failed -> {
                    Action(Icons.Outlined.Refresh, R.string.task_retry, onRetry)
                    Action(Icons.Outlined.ContentCopy, R.string.task_copy_error) { onCopyError(state.report) }
                    Action(Icons.Outlined.Delete, R.string.task_remove, onRemove)
                }
                is DownloadState.Paused -> {
                    Action(Icons.Outlined.PlayArrow, R.string.task_resume, onRetry)
                    Action(Icons.Outlined.Delete, R.string.task_remove, onRemove)
                }
                DownloadState.Canceled -> {
                    Action(Icons.Outlined.Refresh, R.string.task_retry, onRetry)
                    Action(Icons.Outlined.Delete, R.string.task_remove, onRemove)
                }
                is DownloadState.Completed -> Action(Icons.Outlined.Close, R.string.task_remove, onRemove)
            }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, stringResource(label)) }
}

@Composable
private fun StateLine(state: DownloadState) {
    when (state) {
        DownloadState.Queued -> StatusText(stringResource(R.string.state_queued))
        DownloadState.FetchingInfo -> {
            StatusText(stringResource(R.string.state_fetching))
            ProgressBar(null)
        }
        is DownloadState.Running -> {
            ProgressBar(state.percent.takeIf { it > 0f && state.phase != DownloadPhase.Processing }?.div(100f))
            // Wrap only between the " • " parts, never inside "34.12 MB/s".
            val line = ProgressText.format(state.line).split(" • ").joinToString(" • ") { it.replace(' ', '\u00A0').replace("/", "/\u2060") }
            state.phase.labelRes?.let { StatusText(stringResource(it)) }
            if (line.isNotEmpty()) StatusText(line.isolateLtr())
        }
        is DownloadState.Paused -> {
            state.total?.takeIf { it > 0 }?.let { ProgressBar(state.downloaded.toFloat() / it) }
            StatusText(stringResource(R.string.state_paused))
        }
        is DownloadState.Completed -> StatusText(stringResource(R.string.state_completed), MaterialTheme.colorScheme.primary)
        DownloadState.Canceled -> StatusText(stringResource(R.string.state_canceled))
        is DownloadState.Failed -> {
            StatusText(stringResource(state.kind.titleRes), MaterialTheme.colorScheme.error)
            if (state.message.isNotEmpty()) StatusText(state.message.isolateLtr(), MaterialTheme.colorScheme.error)
        }
    }
}

/** A bar at [fraction], or a moving one while it is unknown. */
@Composable
private fun ProgressBar(fraction: Float?) {
    if (fraction == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StatusText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines: Int = 2) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
