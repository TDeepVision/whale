package com.whale.app.ui.feature.download

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.whale.app.R
import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.FormatGroups
import com.whale.app.domain.model.FormatSelection
import com.whale.app.domain.model.VideoClip
import com.whale.app.ui.util.byContentDirection
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr
import com.whale.app.ui.util.rememberSizeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatPage(viewModel: DownloadViewModel, onClose: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheet = state.sheet as? Sheet.Formats

    // Leave as soon as the sheet is gone: confirmed, dismissed, or a deep link changed the state.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(sheet != null) {
        if (sheet != null) shown = true else if (shown) onClose()
    }
    LaunchedEffect(Unit) { if (sheet == null) onClose() }

    BackHandler { viewModel.dismissSheet() }

    // Keep the last sheet so the exit transition still has content to draw.
    var lastSheet by remember { mutableStateOf(sheet) }
    SideEffect { if (sheet != null) lastSheet = sheet }
    val current = sheet ?: lastSheet
    if (current == null) {
        Box(Modifier.fillMaxSize())
        return
    }

    val info = current.info
    val groups = FormatGroups.of(info)
    val audioMode = state.settings.extractAudio
    val suggested = FormatSelection.suggested(info, audioMode)
    val suggestedTitle = suggested.selected.joinToString(" + ") { it.format ?: it.formatId.orEmpty() }
        .isolateLtr()
        .ifEmpty { info.title }
    val subtitles = info.subtitles.entries.map { (code, list) -> code to (list.firstOrNull()?.name ?: code) }
    val automatic = info.automaticCaptions.filterKeys { it !in info.subtitles }
        .map { (code, list) -> code to (list.firstOrNull()?.name ?: code) }
    val subtitleLanguages = subtitles + automatic

    var allSubs by remember { mutableStateOf(false) }
    var audioExpanded by remember { mutableStateOf(false) }
    var videoExpanded by remember { mutableStateOf(false) }
    var combinedExpanded by remember { mutableStateOf(false) }
    var showClipDialog by remember { mutableStateOf(false) }
    var clipRevision by remember { mutableIntStateOf(0) }

    val duration = info.duration ?: 0.0
    val clippingAvailable = state.appSettings.videoClip && duration > 0

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.format_selection)) },
                navigationIcon = {
                    IconButton(onClick = viewModel::dismissSheet) {
                        Icon(Icons.Outlined.Close, stringResource(R.string.action_close))
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::onFormatsConfirmed) { Text(stringResource(R.string.action_download_it)) }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 8.dp,
                end = 8.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 8.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                VideoCard(
                    info = info,
                    clippingAvailable = clippingAvailable,
                    isClipping = current.clip != null,
                    onClip = { viewModel.onClipChanged(VideoClip(0, duration.roundToInt())) },
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                val clip = current.clip
                AnimatedVisibility(visible = clip != null && clippingAvailable) {
                    if (clip != null) {
                        var commit by remember { mutableStateOf(false) }
                        val sliderState = remember(clipRevision, clippingAvailable) {
                            RangeSliderState(
                                activeRangeStart = clip.startSeconds.toFloat(),
                                activeRangeEnd = clip.endSeconds.toFloat(),
                                valueRange = 0f..duration.toFloat(),
                                onValueChangeFinished = { commit = true },
                            )
                        }
                        LaunchedEffect(commit) {
                            if (commit) {
                                val max = duration.roundToInt()
                                viewModel.onClipChanged(
                                    VideoClip(
                                        sliderState.activeRangeStart.roundToInt().coerceIn(0, max),
                                        sliderState.activeRangeEnd.roundToInt().coerceIn(0, max),
                                    ),
                                )
                                commit = false
                            }
                        }
                        Column {
                            VideoSelectionSlider(
                                state = sliderState,
                                onDurationClick = { showClipDialog = true },
                                onDiscard = { viewModel.onClipChanged(null) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }

            if (subtitleLanguages.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.format_subtitles),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            if (subtitleLanguages.size > 6 && !allSubs) {
                                TextButton(onClick = { allSubs = true }) { Text(stringResource(R.string.show_all)) }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            subtitleLanguages.take(if (allSubs) Int.MAX_VALUE else 6).forEach { (code, label) ->
                                FilterChip(
                                    selected = code in current.subtitles,
                                    onClick = { viewModel.onSubtitleToggled(code) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionHeader(R.string.format_suggested)
                    FormatCell(
                        title = suggestedTitle,
                        line1 = rememberSizeFormatter()(suggested.approxSizeBytes),
                        line2 = "",
                        selected = current.selection.isEmpty,
                        onClick = viewModel::onSuggestedSelected,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // The streams that match the chosen type come first: a dubbed video can have 60 audio formats.
            if (audioMode) {
                audioSection(groups, current.selection, audioExpanded, { audioExpanded = true }, viewModel::onFormatToggled)
            }
            formatSection(
                key = "video",
                titleRes = R.string.format_video_only,
                formats = groups.videoOnly,
                selection = current.selection,
                expanded = videoExpanded,
                onExpand = { videoExpanded = true },
                onToggle = viewModel::onFormatToggled,
            )
            formatSection(
                key = "combined",
                titleRes = R.string.format_combined,
                formats = groups.combined,
                selection = current.selection,
                expanded = combinedExpanded,
                onExpand = { combinedExpanded = true },
                onToggle = viewModel::onFormatToggled,
            )
            if (!audioMode) {
                audioSection(groups, current.selection, audioExpanded, { audioExpanded = true }, viewModel::onFormatToggled)
            }
        }
    }

    val clip = current.clip
    if (showClipDialog && clip != null) {
        VideoClipDialog(
            onDismissRequest = { showClipDialog = false },
            initialValue = clip.startSeconds.toFloat()..clip.endSeconds.toFloat(),
            valueRange = 0f..duration.toFloat(),
            onConfirm = { range ->
                clipRevision++
                val max = duration.roundToInt()
                viewModel.onClipChanged(
                    VideoClip(
                        range.start.roundToInt().coerceIn(0, max),
                        range.endInclusive.roundToInt().coerceIn(0, max),
                    ),
                )
            },
        )
    }
}

@Composable
private fun VideoCard(
    info: VideoInfo,
    clippingAvailable: Boolean,
    isClipping: Boolean,
    onClip: () -> Unit,
) {
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            Box(
                Modifier
                    .height(84.dp)
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                AsyncImage(
                    model = info.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                formatDuration(info.duration?.toInt()).takeIf { it.isNotEmpty() }?.let { duration ->
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.8f),
                    ) {
                        Text(
                            text = duration.isolateLtr(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.titleSmall.byContentDirection(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = info.author,
                    style = MaterialTheme.typography.bodySmall.byContentDirection(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        if (clippingAvailable && !isClipping) {
            Box(Modifier.align(Alignment.BottomEnd)) {
                var menuExpanded by remember { mutableStateOf(false) }
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.show_more_actions),
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.clip_video)) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCut, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onClip()
                        },
                    )
                }
            }
        }
    }
}

private fun LazyGridScope.audioSection(
    groups: FormatGroups,
    selection: FormatSelection,
    expanded: Boolean,
    onExpand: () -> Unit,
    onToggle: (Format) -> Unit,
) = formatSection("audio", R.string.format_audio, groups.audioOnly, selection, expanded, onExpand, onToggle)

private fun LazyGridScope.formatSection(
    key: String,
    titleRes: Int,
    formats: List<Format>,
    selection: FormatSelection,
    expanded: Boolean,
    onExpand: () -> Unit,
    onToggle: (Format) -> Unit,
) {
    if (formats.isEmpty()) return
    item(span = { GridItemSpan(maxLineSpan) }, key = "$key-header") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (formats.size > 6 && !expanded) {
                TextButton(onClick = onExpand) { Text(stringResource(R.string.show_all_items, formats.size)) }
            }
        }
    }
    items(formats.take(if (expanded) formats.size else 6)) { format ->
        FormatCell(format = format, selected = selection.contains(format), onClick = { onToggle(format) })
    }
}

@Composable
private fun SectionHeader(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun FormatCell(format: Format, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val size = rememberSizeFormatter()(format.sizeBytes)
    val bitrate = (format.tbr ?: format.abr)?.let { "%.0f kbps".format(Locale.ROOT, it) }.orEmpty()
    val codecs = listOfNotNull(
        format.vcodec?.takeIf { it != "none" },
        format.acodec?.takeIf { it != "none" },
    ).joinToString(" ").uppercase()
    FormatCell(
        title = format.format ?: format.formatId.orEmpty(),
        // Only the Latin "kbps" part is isolated; the size already reads correctly in the app's language.
        line1 = listOf(size, bitrate.isolateLtr()).filter { it.isNotEmpty() }.joinToString("  "),
        line2 = listOfNotNull(format.ext?.uppercase(), codecs.takeIf { it.isNotEmpty() }?.let { "($it)" }).joinToString(" "),
        selected = selected,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun FormatCell(
    title: String,
    line1: String,
    line2: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outline by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "formatOutline",
    )
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        label = "formatContainer",
    )
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, outline, MaterialTheme.shapes.medium)
            .background(container)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Text(
            text = title.isolateLtr(),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        if (line1.isNotEmpty()) {
            Text(
                text = line1,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (line2.isNotEmpty()) {
            Text(
                text = line2.isolateLtr(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
