package com.whale.app.ui.feature.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.whale.app.R
import com.whale.app.ui.util.byContentDirection
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.download.FailureKind
import com.whale.app.ui.util.rememberSizeFormatter
import com.whale.app.ui.util.ProgressText
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr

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
) {
    val state = task.state
    val canOpen = state is DownloadState.Completed
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        onClick = { if (canOpen) onOpen() },
        enabled = canOpen,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Thumbnail(task)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = task.title,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleSmall.byContentDirection(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val formatSize = rememberSizeFormatter()
                val subtitle = listOf(formatSize(task.sizeBytes), task.author).filter { it.isNotEmpty() }.joinToString(" • ")
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StateLine(state)
            }
            Actions(state, isDirect = task.request.direct != null, onCancel, onPause, onRetry, onRemove, onCopyError)
        }
    }
}

@Composable
private fun Thumbnail(task: DownloadTask) {
    Box(modifier = Modifier.size(width = 96.dp, height = 56.dp).clip(RoundedCornerShape(10.dp))) {
        AsyncImage(
            model = task.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        formatDuration(task.durationSeconds).takeIf { it.isNotEmpty() }?.let { duration ->
            Text(
                text = duration,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun StateLine(state: DownloadState) {
    when (state) {
        DownloadState.Queued -> StatusText(stringResource(R.string.state_queued))
        DownloadState.FetchingInfo -> {
            StatusText(stringResource(R.string.state_fetching))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        is DownloadState.Running -> {
            if (state.percent > 0f) {
                LinearProgressIndicator(progress = { (state.percent / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            StatusText(ProgressText.format(state.line).isolateLtr())
        }
        is DownloadState.Paused -> {
            val total = state.total
            if (total != null && total > 0) {
                LinearProgressIndicator(progress = { (state.downloaded.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            }
            StatusText(stringResource(R.string.state_paused))
        }
        is DownloadState.Completed -> StatusText(stringResource(R.string.state_completed), MaterialTheme.colorScheme.primary)
        DownloadState.Canceled -> StatusText(stringResource(R.string.state_canceled))
        is DownloadState.Failed -> {
            StatusText(stringResource(failureTitle(state.kind)), MaterialTheme.colorScheme.error)
            if (state.message.isNotEmpty()) StatusText(state.message.isolateLtr(), MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun StatusText(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Actions(
    state: DownloadState,
    isDirect: Boolean,
    onCancel: () -> Unit,
    onPause: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onCopyError: (String) -> Unit,
) {
    Column {
        when (state) {
            is DownloadState.Queued, DownloadState.FetchingInfo ->
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, stringResource(R.string.task_cancel)) }
            is DownloadState.Running -> {
                if (isDirect) {
                    IconButton(onClick = onPause) { Icon(Icons.Rounded.Pause, stringResource(R.string.task_pause)) }
                }
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, stringResource(R.string.task_cancel)) }
            }
            is DownloadState.Failed -> {
                IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, stringResource(R.string.task_retry)) }
                IconButton(onClick = { onCopyError(state.report) }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.task_copy_error)) }
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Delete, stringResource(R.string.task_remove)) }
            }
            is DownloadState.Paused -> {
                IconButton(onClick = onRetry) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.task_resume)) }
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Delete, stringResource(R.string.task_remove)) }
            }
            DownloadState.Canceled -> {
                IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, stringResource(R.string.task_retry)) }
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Delete, stringResource(R.string.task_remove)) }
            }
            is DownloadState.Completed ->
                IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, stringResource(R.string.task_remove)) }
        }
    }
}

fun failureTitle(kind: FailureKind): Int = when (kind) {
    FailureKind.FetchInfo -> R.string.error_fetch_info
    FailureKind.AlreadyDownloaded -> R.string.error_already_downloaded
    FailureKind.Storage -> R.string.error_storage
    FailureKind.Generic -> R.string.error_download
}








