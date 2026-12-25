// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPasteGo
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.data.db.CommandTemplateEntity
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.CollapsingPage
import com.whale.app.ui.components.MenuItem
import com.whale.app.ui.components.OverflowMenu
import com.whale.app.ui.components.copy
import com.whale.app.ui.components.paste
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.switch
import kotlinx.coroutines.launch

private const val YT_DLP_USAGE_URL = "https://github.com/yt-dlp/yt-dlp#usage-and-options"

@Composable
fun CommandTemplatesPage(onNavigateBack: () -> Unit, onEditTemplate: (Long) -> Unit, viewModel: CommandTemplatesViewModel = hiltViewModel()) {
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val app by viewModel.appSettings.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val openUrl = rememberUrlOpener()
    val snackbar = remember { SnackbarHostState() }
    // The ticked templates while several are being picked, otherwise null.
    var picked by remember { mutableStateOf<Set<Long>?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    val leaveSelection = { picked = null }

    fun toggle(id: Long) {
        val current = picked.orEmpty()
        picked = if (id in current) current - id else current + id
    }
    fun export(list: List<CommandTemplateEntity>) {
        scope.launch {
            clipboard.copy(viewModel.encode(list))
            snackbar.showSnackbar(resources.getString(R.string.pref_template_exported, list.size))
        }
    }
    fun import() {
        scope.launch {
            val text = clipboard.paste() ?: return@launch
            val count = viewModel.importFromText(text)
            snackbar.showSnackbar(if (count != null) resources.getString(R.string.pref_template_imported, count) else resources.getString(R.string.pref_invalid_input))
        }
    }

    BackHandler(picked != null, leaveSelection)
    CollapsingPage(
        title = picked?.let { stringResource(R.string.pref_selected_item_count, it.size) } ?: stringResource(R.string.pref_custom_command),
        onNavigateBack = if (picked != null) leaveSelection else onNavigateBack,
        snackbar = snackbar,
        actions = {
            val selection = picked
            if (selection != null) {
                IconButton(onClick = { export(templates.filter { it.id in selection }) }, enabled = selection.isNotEmpty()) {
                    Icon(Icons.Outlined.ContentPasteGo, stringResource(R.string.pref_export_to_clipboard))
                }
                IconButton(onClick = { showDelete = true }, enabled = selection.isNotEmpty()) {
                    Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.pref_remove))
                }
            } else {
                IconButton(onClick = { showHelp = true }) {
                    Icon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.pref_how_does_it_work))
                }
                OverflowMenu { close ->
                    MenuItem(R.string.pref_export_to_clipboard, Icons.Outlined.ContentPasteGo) {
                        close()
                        export(templates)
                    }
                    MenuItem(R.string.pref_import_from_clipboard, Icons.AutoMirrored.Outlined.AssignmentReturn) {
                        close()
                        import()
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            switch(R.string.pref_use_custom_command, null, null, app.customCommandEnabled) { viewModel.setEnabled(!app.customCommandEnabled) }
            items(templates, key = { "template-${it.id}" }, contentType = { "template" }) { template ->
                TemplateRow(
                    template = template,
                    inUse = template.id == app.selectedTemplateId,
                    ticked = picked?.let { template.id in it },
                    onClick = { if (picked != null) toggle(template.id) else onEditTemplate(template.id) },
                    onUse = { viewModel.select(template.id) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        toggle(template.id)
                    },
                )
            }
            if (picked == null) {
                item { PreferenceItem(stringResource(R.string.pref_new_template), icon = Icons.Outlined.Add) { onEditTemplate(0) } }
            }
        }
    }

    if (showDelete) {
        val ids = picked.orEmpty()
        ActionDialog(
            title = stringResource(R.string.pref_remove_template),
            onDismiss = { showDelete = false },
            icon = Icons.Outlined.DeleteSweep,
            confirm = R.string.action_delete_selected,
            onConfirm = {
                viewModel.delete(ids)
                leaveSelection()
            },
        ) { Text(stringResource(R.string.pref_remove_multiple_templates_msg, pluralStringResource(R.plurals.pref_item_count, ids.size, ids.size))) }
    }
    if (showHelp) {
        ActionDialog(
            title = stringResource(R.string.pref_how_does_it_work),
            onDismiss = { showHelp = false },
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            confirm = R.string.pref_learn_more,
            cancellable = false,
            onConfirm = { openUrl(YT_DLP_USAGE_URL) },
        ) { Text(stringResource(R.string.pref_custom_command_usage_msg)) }
    }
}

/** [ticked] is null unless several templates are being picked. */
@Composable
private fun TemplateRow(template: CommandTemplateEntity, inUse: Boolean, ticked: Boolean?, onClick: () -> Unit, onUse: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(visible = ticked != null) { Checkbox(ticked == true, onCheckedChange = { onClick() }) }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(template.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(
                text = template.template,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        VerticalDivider(Modifier.height(32.dp).padding(horizontal = 12.dp))
        RadioButton(inUse, onClick = onUse)
    }
}
