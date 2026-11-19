package com.whale.app.ui.feature.download

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.DownloadTask
import com.whale.app.core.download.summarizeError
import com.whale.app.core.files.FileOpener
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(
    sharedUrl: String? = null,
    onSharedUrlConsumed: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    viewModel: DownloadViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            viewModel.onUrlChange(sharedUrl)
            onSharedUrlConsumed()
        }
    }

    val fetchErrorTitle = stringResource(R.string.error_fetch_info)
    LaunchedEffect(state.fetchError) {
        state.fetchError?.let { report ->
            snackbar.showSnackbar(message = fetchErrorTitle + "\n" + summarizeError(report))
            viewModel.clearFetchError()
        }
    }

    // Android 13+ needs a runtime permission for notifications; ask once, then continue regardless.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onDownloadClicked()
    }
    val startDownload = {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            state.appSettings.notificationsEnabled &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission && state.url.isNotBlank()) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else viewModel.onDownloadClicked()
    }

    val bottomPadding = 16.dp
    DownloadContent(
        state = state,
        snackbar = snackbar,
        bottomPadding = bottomPadding,
        onUrlChange = viewModel::onUrlChange,
        onPaste = {
            scope.launch {
                val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (!text.isNullOrBlank()) viewModel.onUrlChange(text.trim())
            }
        },
        onDownload = startDownload,
        viewModel = viewModel,
        onOpen = { task ->
            (task.state as? DownloadState.Completed)?.files?.firstOrNull { it.isMedia }
                ?.let { FileOpener.viewIntent(context, it) }
                ?.let { intent -> try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { /* no viewer installed */ } }
        },
        onCopyError = { report ->
            scope.launch { clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(ClipData.newPlainText("error", report))) }
        },
    )

    if (state.showMeteredPrompt) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::onMeteredDismissed,
            title = { Text(stringResource(R.string.metered_title)) },
            text = { Text(stringResource(R.string.metered_message)) },
            confirmButton = { TextButton(onClick = viewModel::onMeteredConfirmed) { Text(stringResource(R.string.action_continue)) } },
            dismissButton = { TextButton(onClick = viewModel::onMeteredDismissed) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    when (val sheet = state.sheet) {
        Sheet.None -> Unit
        is Sheet.Formats -> FormatSheet(
            sheet = sheet,
            onToggle = viewModel::onFormatToggled,
            onSuggested = viewModel::onSuggestedSelected,
            onConfirm = viewModel::onFormatsConfirmed,
            onDismiss = viewModel::dismissSheet,
        )
        is Sheet.Playlist -> PlaylistSheet(
            sheet = sheet,
            onToggle = viewModel::onPlaylistItemToggled,
            onSelectAll = viewModel::onPlaylistSelectAll,
            onConfirm = viewModel::onPlaylistConfirmed,
            onDismiss = viewModel::dismissSheet,
        )
    }
}

@Composable
private fun DownloadContent(
    state: DownloadUiState,
    snackbar: SnackbarHostState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDownload: () -> Unit,
    viewModel: DownloadViewModel,
    onOpen: (DownloadTask) -> Unit,
    onCopyError: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
        }
        item {
            UrlField(state, onUrlChange, onPaste, onDownload)
            if (state.isPreparing && !state.isFetching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                Text(
                    text = stringResource(R.string.preparing_link),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        item {
            QuickOptions(state, viewModel)
        }
        item {
            Button(onClick = onDownload, enabled = !state.isFetching, modifier = Modifier.fillMaxWidth()) {
                if (state.isFetching) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.fetching_info), modifier = Modifier.padding(start = 8.dp))
                } else {
                    Text(stringResource(R.string.action_download))
                }
            }
        }
        if (state.tasks.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.recent_tasks), style = MaterialTheme.typography.titleMedium)
                    if (state.tasks.any { !it.state.isActive }) {
                        TextButton(onClick = viewModel::clearFinished) { Text(stringResource(R.string.clear_finished)) }
                    }
                }
            }
            items(state.tasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onCancel = { viewModel.cancel(task.id) },
                    onPause = { viewModel.pause(task.id) },
                    onRetry = { viewModel.retry(task.id) },
                    onRemove = { viewModel.remove(task.id) },
                    onOpen = { onOpen(task) },
                    onCopyError = onCopyError,
                )
            }
        }
    }
    SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottomPadding))
    }
}

@Composable
private fun UrlField(state: DownloadUiState, onUrlChange: (String) -> Unit, onPaste: () -> Unit, onDownload: () -> Unit) {
    OutlinedTextField(
        value = state.url,
        onValueChange = onUrlChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.url_label)) },
        singleLine = true,
        isError = state.inputError != null,
        supportingText = state.inputError?.let { error ->
            { Text(stringResource(if (error == InputError.Empty) R.string.error_url_empty else R.string.error_url_invalid)) }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onDownload() }),
        trailingIcon = {
            if (state.url.isEmpty()) {
                IconButton(onClick = onPaste) { Icon(Icons.Rounded.ContentPaste, stringResource(R.string.action_paste)) }
            } else {
                IconButton(onClick = { onUrlChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.action_clear)) }
            }
        },
    )
}

@Composable
private fun QuickOptions(state: DownloadUiState, viewModel: DownloadViewModel) {
    val s = state.settings
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { OptionChip(R.string.chip_audio, s.extractAudio, viewModel::setExtractAudio) }
        item { OptionChip(R.string.chip_playlist, s.downloadPlaylist, viewModel::setDownloadPlaylist) }
        item { OptionChip(R.string.chip_subtitles, s.downloadSubtitle, viewModel::setDownloadSubtitle) }
        item { OptionChip(R.string.chip_thumbnail, s.createThumbnail, viewModel::setCreateThumbnail) }
    }
}

@Composable
private fun OptionChip(labelRes: Int, selected: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(selected = selected, onClick = { onChange(!selected) }, label = { Text(stringResource(labelRes)) })
}





