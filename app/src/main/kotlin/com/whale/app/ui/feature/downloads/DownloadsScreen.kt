package com.whale.app.ui.feature.downloads

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whale.app.ui.theme.WhaleMotion
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.whale.app.R
import com.whale.app.core.download.ExportedFile
import com.whale.app.core.files.FileOpener
import com.whale.app.data.db.DownloadedVideoEntity
import com.whale.app.ui.util.byContentDirection
import com.whale.app.ui.util.isolateLtr
import com.whale.app.ui.util.rememberSizeFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(onNavigateBack: () -> Unit, viewModel: DownloadsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var detail by remember { mutableStateOf<DownloadedVideoEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<DownloadedVideoEntity?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    val missingMessage = stringResource(R.string.file_missing)
    val selecting = state.isSelecting
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(Unit) { viewModel.refreshFiles() }

    // Back first leaves selection, then closes the search field.
    BackHandler(enabled = selecting) { viewModel.clearSelection() }
    BackHandler(enabled = !selecting && state.searchOpen) { viewModel.closeSearch() }

    val openItem: (DownloadedVideoEntity) -> Unit = { item ->
        scope.launch {
            val file = ExportedFile(item.title, item.filePath, viewModel.mimeType(item), isMedia = true)
            val intent = if (viewModel.fileExists(item)) FileOpener.viewIntent(context, file) else null
            if (intent == null) {
                snackbar.showSnackbar(missingMessage)
            } else {
                try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { snackbar.showSnackbar(missingMessage) }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopBar(
                onNavigateBack = onNavigateBack,
                searchOpen = state.searchOpen,
                query = state.filters.query,
                onQueryChange = viewModel::onQueryChange,
                onOpenSearch = viewModel::openSearch,
                onCloseSearch = viewModel::closeSearch,
                onSelectAll = viewModel::toggleSelectAll,
                selectAllEnabled = state.items.isNotEmpty(),
                scrollBehavior = scrollBehavior,
            )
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
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = innerPadding) {
            item {
                FilterRow(state, viewModel)
            }
            if (state.items.isEmpty()) {
                item {
                    Text(
                        text = stringResource(if (state.isHistoryEmpty) R.string.downloads_empty else R.string.downloads_no_match),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 32.dp).fillMaxWidth(),
                    )
                }
            }
            items(state.items, key = { it.id }) { item ->
                val isSelected = item.id in state.selectedIds
                HistoryRow(
                    item = item,
                    file = state.files[item.id],
                    selecting = selecting,
                    selected = isSelected,
                    onClick = {
                        if (selecting) {
                            haptics.performToggle(!isSelected)
                            viewModel.toggleSelected(item.id)
                        } else {
                            openItem(item)
                        }
                    },
                    onLongClick = {
                        // A long press starts selection with this item; in selection mode it just toggles.
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleSelected(item.id)
                    },
                    onMore = { detail = item },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    detail?.let { item ->
        DetailSheet(
            item = item,
            onDismiss = { detail = null },
            onCopyLink = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("link", item.url))) } },
            onShare = {
                detail = null
                context.startActivity(
                    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.url), null),
                )
            },
            onDelete = {
                detail = null
                pendingDelete = item
            },
        )
    }
    pendingDelete?.let { item ->
        DeleteDialog(
            title = item.title,
            onConfirm = { alsoFile ->
                viewModel.delete(item, alsoFile)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (confirmDeleteSelected) {
        val count = state.selectedIds.size
        DeleteDialog(
            title = pluralStringResource(R.plurals.delete_selected_message, count, count),
            onConfirm = { alsoFile ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                viewModel.deleteSelected(alsoFile)
                confirmDeleteSelected = false
            },
            onDismiss = { confirmDeleteSelected = false },
        )
    }
}

private fun HapticFeedback.performToggle(on: Boolean) =
    performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

/** Search and overflow actions; the search icon turns the bar into a search field with a clear button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(
    onNavigateBack: () -> Unit,
    searchOpen: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSelectAll: () -> Unit,
    selectAllEnabled: Boolean,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    if (searchOpen) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Box(Modifier.statusBarsPadding().padding(vertical = 8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).focusRequester(focus),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_downloads)) },
                leadingIcon = {
                    IconButton(onClick = onCloseSearch) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_close_search))
                    }
                },
                trailingIcon = {
                    // Clears the text first; the field stays open so another search can start right away.
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.action_clear)) }
                    }
                },
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { /* the list already follows the text */ }),
            )
        }
    } else {
        var menuOpen by remember { mutableStateOf(false) }
        LargeTopAppBar(
            title = { Text(stringResource(R.string.screen_downloads_title)) },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                }
            },
            actions = {
                IconButton(onClick = onOpenSearch) { Icon(Icons.Outlined.Search, stringResource(R.string.action_search)) }
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.action_more)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_select_all)) },
                            enabled = selectAllEnabled,
                            onClick = {
                                menuOpen = false
                                onSelectAll()
                            },
                        )
                    }
                }
            },
            scrollBehavior = scrollBehavior,
        )
    }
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
        item {
            FilterChip(selected = state.filters.audio, onClick = viewModel::toggleAudio, label = { Text(stringResource(R.string.filter_audio)) })
        }
        item {
            FilterChip(selected = state.filters.video, onClick = viewModel::toggleVideo, label = { Text(stringResource(R.string.filter_video)) })
        }
        if (state.platforms.isNotEmpty()) {
            item { VerticalDivider(modifier = Modifier.height(24.dp)) }
            items(state.platforms, key = { "platform-$it" }) { platform ->
                FilterChip(
                    selected = state.filters.platform == platform,
                    onClick = { viewModel.togglePlatform(platform) },
                    label = { Text(platformLabel(platform)) },
                )
            }
        }
    }
}

@Composable
private fun platformLabel(extractor: String): String =
    if (extractor.equals("Generic", ignoreCase = true) || extractor.equals("Unknown", ignoreCase = true)) {
        stringResource(R.string.platform_other)
    } else {
        extractor
    }

/** One download: thumbnail, title, author and size, with a per-item menu. Flat, no card. */
@OptIn(ExperimentalFoundationApi::class)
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
    val isAudio = file?.type == MediaType.Audio
    val formatSize = rememberSizeFormatter()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f) else Color.Transparent)
            .semantics { this.selected = selected }
            .then(
                if (selecting) {
                    Modifier.selectable(selected = selected, onClick = onClick)
                } else {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = stringResource(R.string.action_select),
                    )
                },
            ),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            AnimatedVisibility(
                visible = selecting,
                modifier = Modifier.align(Alignment.CenterVertically),
                enter = fadeIn(WhaleMotion.effects()) + expandHorizontally(WhaleMotion.spatial(), expandFrom = Alignment.Start),
                exit = fadeOut(WhaleMotion.effects()) + shrinkHorizontally(WhaleMotion.spatial(), shrinkTowards = Alignment.Start),
            ) {
                Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(start = 4.dp, end = 16.dp))
            }
            Thumbnail(item.thumbnailUrl, isAudio)
            Column(
                modifier = Modifier.padding(horizontal = 12.dp).weight(1f).height(90.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = item.title,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleSmall.byContentDirection(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val author = item.author.takeIf { it.isNotEmpty() }
                    if (author != null) {
                        Text(
                            text = author,
                            modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                            style = MaterialTheme.typography.bodySmall.byContentDirection(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val unavailable = file?.exists == false
                    Text(
                        text = if (unavailable) stringResource(R.string.item_unavailable) else formatSize(file?.sizeBytes?.toDouble()),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unavailable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    ItemMenu(onMore, enabled = !selecting)
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(url: String, isAudio: Boolean) {
    Box(
        modifier = Modifier
            .height(90.dp)
            .aspectRatio(if (isAudio) 1f else 16f / 9f, matchHeightConstraintsFirst = true)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isEmpty()) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
@Composable
private fun ItemMenu(onMore: () -> Unit, enabled: Boolean) {
    val alpha by animateFloatAsState(if (enabled) 1f else 0f, WhaleMotion.effects(), label = "menuAlpha")
    IconButton(onClick = onMore, enabled = enabled, modifier = Modifier.size(32.dp).graphicsLayer { this.alpha = alpha }) {
        Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more), modifier = Modifier.size(20.dp))
    }
}

/** Seal-style details sheet: title, author, the source link (tap to copy) and Share / Delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailSheet(
    item: DownloadedVideoEntity,
    onDismiss: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(
                text = item.title,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineSmall.byContentDirection(),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.author.isNotEmpty()) {
                Text(
                    text = item.author,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    style = MaterialTheme.typography.titleMedium.byContentDirection(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).clickable(onClick = onCopyLink),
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
                Icon(Icons.Rounded.Link, stringResource(R.string.action_copy_link), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 12.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = onShare) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.action_share), modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.action_delete), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
@Composable
private fun DeleteDialog(title: String, onConfirm: (deleteFile: Boolean) -> Unit, onDismiss: () -> Unit) {
    var alsoFile by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = {
            Column {
                Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    Checkbox(checked = alsoFile, onCheckedChange = { alsoFile = it })
                    Text(stringResource(R.string.delete_file_too), modifier = Modifier.padding(start = 4.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(alsoFile) }) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

