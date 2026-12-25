package com.whale.app.ui.feature.downloads

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.core.files.FileOpener
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.ButtonLabel
import com.whale.app.ui.components.CheckRow
import com.whale.app.ui.components.ChoiceRow
import com.whale.app.ui.components.CollapsingPage
import com.whale.app.ui.components.EmptyState
import com.whale.app.ui.components.MenuItem
import com.whale.app.ui.components.OverflowMenu
import com.whale.app.ui.components.Thumbnail
import com.whale.app.ui.components.copy
import com.whale.app.ui.theme.WhaleMotion
import com.whale.app.ui.util.SnackbarMessages
import com.whale.app.ui.util.isolateLtr
import com.whale.app.ui.util.rememberSizeFormatter
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(onNavigateBack: () -> Unit, viewModel: DownloadsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var detail by remember { mutableStateOf<DownloadedVideoEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<DownloadedVideoEntity?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    val selecting = state.isSelecting

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { viewModel.export(it, BackupType.FullBackup) } }
    val exportText = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let { viewModel.export(it, BackupType.UrlList) } }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }
    SnackbarMessages(viewModel.messages, snackbar)

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshFiles()
        onPauseOrDispose { }
    }

    // Back first leaves selection, then closes the search field.
    BackHandler(enabled = state.searchOpen) { viewModel.setSearchOpen(false) }
    BackHandler(enabled = selecting) { viewModel.clearSelection() }

    fun open(item: DownloadedVideoEntity) {
        scope.launch {
            val file = viewModel.fileOf(item)
            if (file == null || !FileOpener.open(context, file)) snackbar.showSnackbar(resources.getString(R.string.file_missing))
        }
    }

    CollapsingPage(
        title = stringResource(R.string.screen_downloads_title),
        onNavigateBack = onNavigateBack,
        snackbar = snackbar,
        actions = {
            IconToggleButton(
                checked = state.searchOpen,
                onCheckedChange = viewModel::setSearchOpen,
                colors = IconButtonDefaults.iconToggleButtonColors(
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) { Icon(Icons.Outlined.Search, stringResource(R.string.action_search)) }
            OverflowMenu { close ->
                MenuItem(R.string.action_export, Icons.Outlined.Output, enabled = !state.isHistoryEmpty) {
                    close()
                    showExport = true
                }
                MenuItem(R.string.action_import, Icons.Outlined.Restore) {
                    close()
                    importFile.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = selecting,
                enter = slideInVertically(WhaleMotion.spatial()) { it } + fadeIn(WhaleMotion.effects()),
                exit = slideOutVertically(WhaleMotion.spatial()) { it } + fadeOut(WhaleMotion.effects()),
            ) {
                SelectionBar(
                    counts = selectionCounts(state.selectedIds, state.files),
                    level = state.selectionLevel,
                    onToggleAll = {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        viewModel.toggleSelectAll()
                    },
                    onDelete = { confirmDeleteSelected = true },
                )
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
            // The field sits under the bar, so it stays visible whatever the list scroll position is.
            AnimatedVisibility(
                visible = state.searchOpen,
                enter = expandVertically(WhaleMotion.spatial()) + fadeIn(WhaleMotion.effects()),
                exit = shrinkVertically(WhaleMotion.spatial()) + fadeOut(WhaleMotion.effects()),
            ) { SearchField(state.filters.query, viewModel::onQueryChange) }
            LazyColumn(Modifier.weight(1f).imePadding(), contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())) {
                item(key = "filters", contentType = "filters") { FilterRow(state, viewModel) }
                if (state.isLoading) {
                    item(key = "loading") { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() } }
                } else if (state.items.isEmpty()) {
                    item(key = "empty") {
                        if (state.isHistoryEmpty) {
                            EmptyState(Icons.Outlined.Subscriptions, stringResource(R.string.downloads_empty))
                        } else {
                            EmptyState(Icons.Outlined.SearchOff, stringResource(R.string.downloads_no_match))
                        }
                    }
                }
                items(state.items, key = { it.id }, contentType = { "download" }) { item ->
                    val selected = item.id in state.selectedIds
                    HistoryRow(
                        item = item,
                        file = state.files[item.id],
                        selecting = selecting,
                        selected = selected,
                        onClick = {
                            if (selecting) {
                                haptics.performHapticFeedback(if (selected) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                viewModel.toggleSelected(item.id)
                            } else {
                                open(item)
                            }
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleSelected(item.id)
                        },
                        onMore = { detail = item },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    detail?.let { item ->
        DetailSheet(
            item = item,
            onDismiss = { detail = null },
            onDelete = {
                detail = null
                pendingDelete = item
            },
        )
    }
    pendingDelete?.let { item ->
        DeleteDialog(item.title, onDismiss = { pendingDelete = null }) { alsoFile -> viewModel.delete(setOf(item.id), alsoFile) }
    }
    if (confirmDeleteSelected) {
        val ids = state.selectedIds
        DeleteDialog(pluralStringResource(R.plurals.delete_selected_message, ids.size, ids.size), onDismiss = { confirmDeleteSelected = false }) { alsoFile ->
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            viewModel.delete(ids, alsoFile)
        }
    }
    if (showExport) {
        ExportDialog(onDismiss = { showExport = false }) { type ->
            when (type) {
                BackupType.FullBackup -> exportJson.launch("whale-history.json")
                BackupType.UrlList -> exportText.launch("whale-urls.txt")
            }
        }
    }
}

/** Seal's search bar: a rounded surface holding a borderless field, focused as soon as it appears. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().focusRequester(focus),
        placeholder = { Text(stringResource(R.string.search_downloads)) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = {
            if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Outlined.Clear, stringResource(R.string.action_clear)) }
        },
    )
}

/** Audio / Video chips, then a divider and one chip per platform found in the history. */
@Composable
private fun FilterRow(state: DownloadsUiState, viewModel: DownloadsViewModel) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        item { FilterChip(state.filters.audio, onClick = viewModel::toggleAudio, label = { Text(stringResource(R.string.filter_audio)) }) }
        item { FilterChip(state.filters.video, onClick = viewModel::toggleVideo, label = { Text(stringResource(R.string.filter_video)) }) }
        if (state.platforms.isNotEmpty()) item { VerticalDivider(Modifier.height(24.dp)) }
        items(state.platforms, key = { it }) { platform ->
            val unknown = platform.equals("Generic", ignoreCase = true) || platform.equals("Unknown", ignoreCase = true)
            FilterChip(
                selected = state.filters.platform == platform,
                onClick = { viewModel.togglePlatform(platform) },
                label = { Text(if (unknown) stringResource(R.string.platform_other) else platform) },
            )
        }
    }
}

/** One download: thumbnail, title, author and size, with a per-item menu. Flat, no card. */
@Composable
private fun HistoryRow(
    item: DownloadedVideoEntity,
    file: StoredFile?,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatSize = rememberSizeFormatter()
    val clicks = if (selecting) {
        Modifier.toggleable(selected, role = Role.Checkbox) { onClick() }
    } else {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = stringResource(R.string.action_select))
    }
    Row(
        modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f) else Color.Transparent)
            .then(clicks)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = selecting,
            enter = fadeIn(WhaleMotion.effects()) + expandHorizontally(WhaleMotion.spatial(), expandFrom = Alignment.Start),
            exit = fadeOut(WhaleMotion.effects()) + shrinkHorizontally(WhaleMotion.spatial(), shrinkTowards = Alignment.Start),
        ) { Checkbox(selected, onCheckedChange = null, Modifier.padding(start = 4.dp, end = 16.dp)) }
        Thumbnail(item.thumbnailUrl, Modifier.height(90.dp))
        // Grows with large font sizes instead of cutting the text.
        Column(Modifier.weight(1f).heightIn(min = 90.dp).padding(start = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.author.isNotEmpty()) SecondaryText(item.author)
            }
            if (file?.exists == false) {
                SecondaryText(stringResource(R.string.item_unavailable), MaterialTheme.colorScheme.error)
            } else {
                SecondaryText(formatSize(file?.sizeBytes?.toDouble()))
            }
        }
        val menuAlpha by animateFloatAsState(if (selecting) 0f else 1f, WhaleMotion.effects(), label = "menuAlpha")
        IconButton(onClick = onMore, enabled = !selecting, modifier = Modifier.graphicsLayer { alpha = menuAlpha }) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SecondaryText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Seal-style details sheet: title, author, the source link (tap to copy) and Share / Delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailSheet(item: DownloadedVideoEntity, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(item.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (item.author.isNotEmpty()) {
                Text(item.author, Modifier.fillMaxWidth().padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).clickable { scope.launch { clipboard.copy(item.url) } }.heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.url.isolateLtr(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.Link, stringResource(R.string.action_copy_link), tint = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.url), null))
                    },
                ) { ButtonLabel(Icons.Rounded.Share, R.string.action_share) }
                OutlinedButton(onClick = onDelete) { ButtonLabel(Icons.Rounded.Delete, R.string.action_delete) }
            }
        }
    }
}

/** Seal's export chooser: a full re-importable backup or just the links. */
@Composable
private fun ExportDialog(onDismiss: () -> Unit, onExport: (BackupType) -> Unit) {
    var type by remember { mutableStateOf(BackupType.FullBackup) }
    ActionDialog(stringResource(R.string.export_title), onDismiss, Icons.Outlined.Output, R.string.action_export, onConfirm = { onExport(type) }) {
        ChoiceRow(stringResource(R.string.export_full_backup), type == BackupType.FullBackup) { type = BackupType.FullBackup }
        ChoiceRow(stringResource(R.string.export_urls), type == BackupType.UrlList) { type = BackupType.UrlList }
    }
}

@Composable
private fun DeleteDialog(message: String, onDismiss: () -> Unit, onConfirm: (deleteFile: Boolean) -> Unit) {
    var alsoFile by remember { mutableStateOf(false) }
    ActionDialog(stringResource(R.string.delete_title), onDismiss, confirm = R.string.action_delete, onConfirm = { onConfirm(alsoFile) }) {
        Text(message, Modifier.padding(bottom = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        CheckRow(stringResource(R.string.delete_file_too), alsoFile) { alsoFile = it }
    }
}
