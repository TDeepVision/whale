package com.whale.app.ui.feature.download

import android.Manifest
import android.content.ClipData
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.core.download.DownloadState
import com.whale.app.core.download.summarizeError
import com.whale.app.ui.util.isolateLtr
import java.util.Locale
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

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            viewModel.onUrlChange(sharedUrl)
            onSharedUrlConsumed()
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

    DownloadContent(
        state = state,
        onUrlChange = viewModel::onUrlChange,
        onPaste = {
            scope.launch {
                val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (!text.isNullOrBlank()) viewModel.onUrlChange(text.trim())
            }
        },
        onDownload = startDownload,
        onCancel = viewModel::cancel,
        onCopyError = { report ->
            scope.launch { clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(ClipData.newPlainText("error", report))) }
        },
        onOpenSettings = onOpenSettings,
        onOpenQueue = onOpenQueue,
        onOpenDownloads = onOpenDownloads,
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
        Sheet.Configure -> ConfigureSheet(
            settings = state.settings,
            custom = state.appSettings.formatSelection,
            onAudioChange = viewModel::setExtractAudio,
            onPlaylistChange = viewModel::setDownloadPlaylist,
            onSubtitleChange = viewModel::setDownloadSubtitle,
            onThumbnailChange = viewModel::setCreateThumbnail,
            onResolution = viewModel::setVideoResolution,
            onAudioCodec = viewModel::setAudioCodec,
            onConfirm = viewModel::onConfigureConfirmed,
            onDismiss = viewModel::dismissSheet,
        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadContent(
    state: DownloadUiState,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onDownload: () -> Unit,
    onCancel: (String) -> Unit,
    onCopyError: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenDownloads: () -> Unit,
) {
    val current = state.currentTask
    val progress = current?.let { homeProgress(it.state) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                modifier = Modifier.padding(horizontal = 8.dp),
                navigationIcon = { TopIcon(Icons.Outlined.Settings, R.string.screen_settings_title, onOpenSettings) },
                actions = {
                    TopIcon(Icons.Outlined.Downloading, R.string.action_queue, onOpenQueue, badge = state.activeCount)
                    TopIcon(Icons.Outlined.Subscriptions, R.string.screen_downloads_title, onOpenDownloads)
                },
            )
        },
        floatingActionButton = { Fabs(onPaste, onDownload, if (progress == null) Modifier.imePadding() else Modifier) },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding).fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 12.dp, top = 24.dp)) {
                Row(
                    Modifier.padding(horizontal = 12.dp).padding(top = 12.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
                    AnimatedVisibility(visible = state.isFetching || state.isPreparing) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(start = 12.dp).size(16.dp),
                            strokeWidth = 3.dp,
                        )
                    }
                }
                AnimatedVisibility(visible = current?.state?.isActive == true) {
                    Text(
                        text = stringResource(R.string.downloading_indicator),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp, top = 3.dp),
                    )
                }
            }

            Column(Modifier.padding(horizontal = 24.dp).padding(top = 24.dp)) {
                OutlinedTextField(
                    value = state.url,
                    onValueChange = onUrlChange,
                    label = { Text(stringResource(R.string.url_label)) },
                    modifier = Modifier.padding(vertical = 16.dp).fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    maxLines = 3,
                    isError = state.inputError != null,
                    supportingText = state.inputError?.let { error ->
                        { Text(stringResource(if (error == InputError.Empty) R.string.error_url_empty else R.string.error_url_invalid)) }
                    },
                    trailingIcon = if (state.url.isNotEmpty()) {
                        {
                            IconButton(onClick = { onUrlChange("") }) {
                                Icon(Icons.Outlined.Cancel, stringResource(R.string.action_clear))
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onDownload() }),
                )

                AnimatedVisibility(visible = progress != null) {
                    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        val animated by animateFloatAsState(
                            targetValue = (progress ?: 0f).coerceAtLeast(0f),
                            animationSpec = tween(300, easing = FastOutSlowInEasing),
                            label = "homeProgress",
                        )
                        if ((progress ?: 0f) < 0f) {
                            LinearProgressIndicator(Modifier.weight(0.75f).clip(MaterialTheme.shapes.large))
                        } else {
                            LinearProgressIndicator(
                                progress = { animated },
                                modifier = Modifier.weight(0.75f).clip(MaterialTheme.shapes.large),
                            )
                        }
                        Text(
                            text = (if ((progress ?: 0f) < 0f) "0%" else String.format(Locale.ROOT, "%.1f%%", animated * 100)).isolateLtr(),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.25f),
                        )
                    }
                }

                if (current != null) {
                    when {
                        current.state.isActive -> OutlinedButton(
                            onClick = { onCancel(current.id) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                        ) {
                            Icon(Icons.Outlined.Cancel, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_cancel))
                        }
                        current.state is DownloadState.Paused -> Text(
                            text = stringResource(R.string.state_paused),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        current.state is DownloadState.Canceled -> Text(
                            text = stringResource(R.string.state_canceled),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val error: Pair<Int, String>? = state.fetchError?.let { R.string.error_fetch_info to it }
                    ?: (current?.state as? DownloadState.Failed)?.let { failureTitle(it.kind) to it.report }
                // Keep the last shown error so the exit animation still has content to draw.
                var lastError by remember { mutableStateOf<Pair<Int, String>?>(null) }
                SideEffect { if (error != null) lastError = error }
                AnimatedVisibility(visible = error != null) {
                    (error ?: lastError)?.let { (titleRes, report) ->
                        ErrorCard(titleRes = titleRes, report = report, onCopy = { onCopyError(report) })
                    }
                }

                Spacer(Modifier.navigationBarsPadding().height(160.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopIcon(icon: ImageVector, labelRes: Int, onClick: () -> Unit, badge: Int = 0) {
    val label = stringResource(labelRes)
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick) {
            if (badge > 0) {
                BadgedBox(badge = { Badge { Text("$badge") } }) {
                    Icon(icon, label)
                }
            } else {
                Icon(icon, label)
            }
        }
    }
}

@Composable
private fun Fabs(onPaste: () -> Unit, onDownload: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(6.dp), horizontalAlignment = Alignment.End) {
        FloatingActionButton(onClick = onPaste, modifier = Modifier.padding(vertical = 12.dp)) {
            Icon(Icons.Outlined.ContentPaste, stringResource(R.string.action_paste))
        }
        FloatingActionButton(onClick = onDownload, modifier = Modifier.padding(vertical = 12.dp)) {
            Icon(Icons.Outlined.FileDownload, stringResource(R.string.action_download))
        }
    }
}

@Composable
private fun ErrorCard(titleRes: Int, report: String, onCopy: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(vertical = 16.dp),
    ) {
        Column(Modifier.animateContentSize().padding(horizontal = 12.dp, vertical = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(titleRes),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            var expanded by remember(report) { mutableStateOf(false) }
            Text(
                text = summarizeError(report),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = if (expanded) Int.MAX_VALUE else 8,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = !expanded) { expanded = true }
                    .padding(4.dp),
            )
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onCopy,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.task_copy_error))
            }
        }
    }
}
