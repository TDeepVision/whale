package com.whale.app.ui.feature.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.ui.util.byContentDirection
import com.whale.app.core.ytdlp.model.Format
import com.whale.app.domain.model.FormatGroups
import com.whale.app.domain.model.FormatSelection
import com.whale.app.ui.util.rememberSizeFormatter
import com.whale.app.ui.util.isolateLtr

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSheet(
    sheet: Sheet.Formats,
    onToggle: (Format) -> Unit,
    onSuggested: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = FormatGroups.of(sheet.info)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(sheet.info.title, style = MaterialTheme.typography.titleMedium.byContentDirection(), maxLines = 2)
            LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    SectionTitle(R.string.format_suggested)
                    SuggestedCard(sheet, onSuggested)
                }
                formatSection(R.string.format_combined, groups.combined, sheet.selection, onToggle)
                formatSection(R.string.format_video_only, groups.videoOnly, sheet.selection, onToggle)
                formatSection(R.string.format_audio, groups.audioOnly, sheet.selection, onToggle)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = onConfirm) { Text(stringResource(R.string.action_download)) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.formatSection(
    titleRes: Int,
    formats: List<Format>,
    selection: FormatSelection,
    onToggle: (Format) -> Unit,
) {
    if (formats.isEmpty()) return
    item { SectionTitle(titleRes) }
    items(formats, key = { "$titleRes-${it.formatId}" }) { format ->
        FormatCard(format, selected = selection.contains(format), onClick = { onToggle(format) })
    }
}

@Composable
private fun SectionTitle(titleRes: Int) {
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun SuggestedCard(sheet: Sheet.Formats, onClick: () -> Unit) {
    val suggested = FormatSelection.suggested(sheet.info)
    val selected = sheet.selection.isEmpty
    SelectableCard(selected, onClick) {
        Text(
            text = suggested.selected.joinToString(" + ") { it.format ?: it.formatId.orEmpty() }.isolateLtr().ifEmpty { sheet.info.title },
            style = MaterialTheme.typography.bodyMedium,
        )
        rememberSizeFormatter()(suggested.approxSizeBytes).takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FormatCard(format: Format, selected: Boolean, onClick: () -> Unit) {
    SelectableCard(selected, onClick) {
        Text((format.format ?: format.formatId.orEmpty()).isolateLtr(), style = MaterialTheme.typography.bodyMedium)
        val sizeText = rememberSizeFormatter()
        val codecs = listOfNotNull(format.vcodec?.takeIf { it != "none" }, format.acodec?.takeIf { it != "none" }).joinToString(" ")
        val details = listOf(
            sizeText(format.sizeBytes),
            (format.tbr ?: format.abr)?.let { "%.0f kbps".format(it) }.orEmpty(),
            listOf(format.ext.orEmpty(), codecs).filter { it.isNotEmpty() }.joinToString(" "),
        ).filter { it.isNotEmpty() }.joinToString(" • ")
        if (details.isNotEmpty()) {
            Text(details.isolateLtr(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SelectableCard(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}






