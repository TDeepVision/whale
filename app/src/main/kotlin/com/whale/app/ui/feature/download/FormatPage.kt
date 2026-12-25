package com.whale.app.ui.feature.download

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.core.ytdlp.model.Format
import com.whale.app.core.ytdlp.model.VideoInfo
import com.whale.app.domain.model.FormatGroups
import com.whale.app.domain.model.FormatSelection
import com.whale.app.domain.model.VideoClip
import com.whale.app.ui.components.MenuItem
import com.whale.app.ui.components.OverflowMenu
import com.whale.app.ui.components.Thumbnail
import com.whale.app.ui.theme.WhaleMotion
import com.whale.app.ui.util.formatDuration
import com.whale.app.ui.util.isolateLtr
import com.whale.app.ui.util.rememberSizeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** How many formats or subtitles a section shows before "show all". */
private const val COLLAPSED_COUNT = 6

private val fullWidth: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatPage(viewModel: DownloadViewModel, onClose: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheet = state.sheet as? Sheet.Formats
    // Leave as soon as the sheet is gone: confirmed, dismissed, or a shared link replaced it.
    LaunchedEffect(sheet == null) { if (sheet == null) onClose() }
    BackHandler { viewModel.dismissSheet() }
    // Keep the last sheet so the exit transition still has content to draw.
    var lastSheet by remember { mutableStateOf(sheet) }
    SideEffect { if (sheet != null) lastSheet = sheet }
    val current = sheet ?: lastSheet ?: return

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.format_selection)) },
                navigationIcon = {
                    IconButton(onClick = viewModel::dismissSheet) { Icon(Icons.Outlined.Close, stringResource(R.string.action_close)) }
                },
                actions = { TextButton(onClick = viewModel::onFormatsConfirmed) { Text(stringResource(R.string.action_download_it)) } },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        FormatGrid(current, audioMode = state.settings.extractAudio, canClip = state.appSettings.videoClip, viewModel, innerPadding)
    }
}

@Composable
private fun FormatGrid(sheet: Sheet.Formats, audioMode: Boolean, canClip: Boolean, viewModel: DownloadViewModel, innerPadding: PaddingValues) {
    val info = sheet.info
    val groups = remember(info) { FormatGroups.of(info) }
    val suggested = remember(info, audioMode) { FormatSelection.suggested(info, audioMode) }
    val subtitles = remember(info) {
        (info.subtitles + info.automaticCaptions.filterKeys { it !in info.subtitles }).map { (code, list) -> code to (list.firstOrNull()?.name ?: code) }
    }
    // The sections that show everything.
    var expanded by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val duration = info.duration?.roundToInt() ?: 0
    val clipping = canClip && duration > 0

    fun LazyGridScope.section(@StringRes title: Int, formats: List<Format>) {
        if (formats.isEmpty()) return
        val showAll = title in expanded || formats.size <= COLLAPSED_COUNT
        item("header-$title", fullWidth, "header") {
            SectionHeader(title, if (showAll) null else stringResource(R.string.show_all_items, formats.size)) { expanded += title }
        }
        itemsIndexed(if (showAll) formats else formats.take(COLLAPSED_COUNT), key = { index, format -> "$title-$index-${format.formatId}" }, contentType = { _, _ -> "format" }) { _, format ->
            FormatCell(format, sheet.selection.contains(format)) { viewModel.onFormatToggled(format) }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 8.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("video", fullWidth) {
            VideoCard(info, onClip = { viewModel.onClipChanged(VideoClip(0, duration)) }.takeIf { clipping && sheet.clip == null })
        }
        item("clip", fullWidth) {
            AnimatedVisibility(visible = sheet.clip != null && clipping) {
                sheet.clip?.let { VideoClipSlider(it, duration, onChange = viewModel::onClipChanged, onDiscard = { viewModel.onClipChanged(null) }) }
            }
        }
        if (subtitles.isNotEmpty()) {
            item("subtitles", fullWidth) {
                val showAll = R.string.format_subtitles in expanded || subtitles.size <= COLLAPSED_COUNT
                Column {
                    SectionHeader(R.string.format_subtitles, if (showAll) null else stringResource(R.string.show_all)) { expanded += R.string.format_subtitles }
                    FlowRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (if (showAll) subtitles else subtitles.take(COLLAPSED_COUNT)).forEach { (code, label) ->
                            FilterChip(selected = code in sheet.subtitles, onClick = { viewModel.onSubtitleToggled(code) }, label = { Text(label) })
                        }
                    }
                }
            }
        }
        item("suggested-header", fullWidth, "header") { SectionHeader(R.string.format_suggested) }
        item("suggested", fullWidth, "format") {
            FormatCell(
                title = suggested.selected.joinToString(" + ") { it.format ?: it.formatId.orEmpty() }.isolateLtr().ifEmpty { info.title },
                details = listOf(rememberSizeFormatter()(suggested.approxSizeBytes)),
                selected = sheet.selection.isEmpty,
                onClick = viewModel::onSuggestedSelected,
            )
        }
        // The streams that match the chosen type come first: a dubbed video can have 60 audio formats.
        if (audioMode) section(R.string.format_audio, groups.audioOnly)
        section(R.string.format_video_only, groups.videoOnly)
        section(R.string.format_combined, groups.combined)
        if (!audioMode) section(R.string.format_audio, groups.audioOnly)
    }
}

/** The video being downloaded; [onClip] adds the "clip" menu. */
@Composable
private fun VideoCard(info: VideoInfo, onClip: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) {
        Thumbnail(info.thumbnailUrl, Modifier.height(84.dp), badge = formatDuration(info.duration?.toInt()))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(info.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = info.author,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClip != null) {
            OverflowMenu(Modifier.align(Alignment.Bottom)) { close ->
                MenuItem(R.string.clip_video, Icons.Outlined.ContentCut) {
                    close()
                    onClip()
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(@StringRes title: Int, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
        )
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

@Composable
private fun FormatCell(format: Format, selected: Boolean, onClick: () -> Unit) {
    val size = rememberSizeFormatter()(format.sizeBytes)
    val bitrate = (format.tbr ?: format.abr)?.let { "%.0f kbps".format(Locale.ROOT, it) }.orEmpty()
    val codecs = listOfNotNull(format.vcodec, format.acodec).filter { it != "none" }.joinToString(" ").uppercase(Locale.ROOT)
    FormatCell(
        title = (format.format ?: format.formatId.orEmpty()).isolateLtr(),
        details = listOf(
            // Only the Latin "kbps" part is isolated; the size already reads correctly in the app's language.
            listOf(size, bitrate.isolateLtr()).filter { it.isNotEmpty() }.joinToString("  "),
            listOf(format.ext.orEmpty().uppercase(Locale.ROOT), if (codecs.isEmpty()) "" else "($codecs)").filter { it.isNotEmpty() }.joinToString(" ").isolateLtr(),
        ),
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun FormatCell(title: String, details: List<String>, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val outline by animateColorAsState(if (selected) scheme.primary else scheme.outlineVariant, WhaleMotion.effects(), label = "formatOutline")
    val container by animateColorAsState(if (selected) scheme.primaryContainer else scheme.surface, WhaleMotion.effects(), label = "formatContainer")
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(container)
            .border(1.dp, outline, MaterialTheme.shapes.medium)
            .selectable(selected, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) scheme.primary else scheme.onSurface,
        )
        details.filter { it.isNotEmpty() }.forEach {
            Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
