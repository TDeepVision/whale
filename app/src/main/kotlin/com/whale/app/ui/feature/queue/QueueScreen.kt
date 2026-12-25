package com.whale.app.ui.feature.queue

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.files.FileOpener
import com.whale.app.ui.components.CollapsingPage
import com.whale.app.ui.components.EmptyState
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.download.TaskCard
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@Composable
fun QueueScreen(onNavigateBack: () -> Unit, viewModel: QueueViewModel = hiltViewModel()) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val showThumbnail by viewModel.showThumbnail.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    fun open(task: DownloadTask) {
        val file = (task.state as? DownloadState.Completed)?.files?.let { files -> files.firstOrNull { it.isMedia } ?: files.firstOrNull() }
        if (file == null || !FileOpener.open(context, file)) scope.launch { snackbar.showSnackbar(resources.getString(R.string.file_missing)) }
    }

    CollapsingPage(
        title = stringResource(R.string.action_queue),
        onNavigateBack = onNavigateBack,
        snackbar = snackbar,
        actions = {
            if (tasks.any { it.state.isFinished }) {
                IconButton(onClick = viewModel::clearFinished) { Icon(Icons.Outlined.ClearAll, stringResource(R.string.clear_finished)) }
            }
        },
    ) { innerPadding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = innerPadding) {
            if (tasks.isEmpty()) item { EmptyState(Icons.Outlined.Downloading, stringResource(R.string.queue_empty)) }
            items(tasks, key = { it.id }, contentType = { "task" }) { task ->
                TaskCard(
                    task = task,
                    onCancel = { viewModel.cancel(task.id) },
                    onPause = { viewModel.pause(task.id) },
                    onRetry = { viewModel.retry(task.id) },
                    onRemove = { viewModel.remove(task.id) },
                    onOpen = { open(task) },
                    onCopyError = { report -> scope.launch { clipboard.copy(report) } },
                    modifier = Modifier.animateItem(),
                    showThumbnail = showThumbnail,
                )
            }
        }
    }
}
