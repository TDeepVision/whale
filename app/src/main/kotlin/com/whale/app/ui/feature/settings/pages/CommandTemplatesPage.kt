// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPasteGo
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.data.db.CommandTemplateEntity
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSwitchVariant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val YT_DLP_USAGE_URL = "https://github.com/yt-dlp/yt-dlp#usage-and-options"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandTemplatesPage(
    onNavigateBack: () -> Unit,
    onEditTemplate: (Long) -> Unit,
    viewModel: CommandTemplatesViewModel = hiltViewModel(),
) {
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val app by viewModel.appSettings.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    val checked = remember { mutableStateListOf<CommandTemplateEntity>() }
    var isMultiSelect by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    val scrollBehavior =
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState(), canScroll = { true })

    fun toggle(template: CommandTemplateEntity) {
        if (checked.any { it.id == template.id }) checked.removeAll { it.id == template.id } else checked.add(template)
    }

    val exportTemplates: (List<CommandTemplateEntity>) -> Unit = { list ->
        scope.launch {
            clipboard.setClipEntry(
                ClipEntry(ClipData.newPlainText("templates", viewModel.exportToClipboardText(list))),
            )
            snackbarHostState.showSnackbar(resources.getString(R.string.pref_template_exported, list.size))
        }
    }

    BackHandler(isMultiSelect) { isMultiSelect = false }
    LaunchedEffect(isMultiSelect) {
        if (!isMultiSelect) {
            delay(200)
            checked.clear()
        }
    }
    LaunchedEffect(templates, app.selectedTemplateId) {
        if (templates.isNotEmpty() && templates.none { it.id == app.selectedTemplateId }) {
            viewModel.select(templates.first().id)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        if (isMultiSelect) {
                            stringResource(R.string.pref_selected_item_count, checked.size)
                        } else {
                            stringResource(R.string.pref_custom_command)
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (isMultiSelect) {
                        IconButton(onClick = { exportTemplates(checked.toList()) }, enabled = checked.isNotEmpty()) {
                            Icon(Icons.Outlined.ContentPasteGo, stringResource(R.string.pref_export_to_clipboard))
                        }
                        IconButton(onClick = { showDeleteDialog = true }, enabled = checked.isNotEmpty()) {
                            Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.pref_remove))
                        }
                    } else {
                        IconButton(onClick = { showHelpDialog = true }) {
                            Icon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.pref_how_does_it_work))
                        }
                        var menuExpanded by remember { mutableStateOf(false) }
                        Box(Modifier.wrapContentSize(Alignment.TopEnd)) {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Outlined.MoreVert, stringResource(R.string.pref_show_more_actions))
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Outlined.ContentPasteGo, null) },
                                    text = { Text(stringResource(R.string.pref_export_to_clipboard)) },
                                    onClick = {
                                        menuExpanded = false
                                        exportTemplates(templates)
                                    },
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.AssignmentReturn, null) },
                                    text = { Text(stringResource(R.string.pref_import_from_clipboard)) },
                                    onClick = {
                                        menuExpanded = false
                                        scope.launch {
                                            val text = clipboard.getClipEntry()?.clipData
                                                ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                                            if (!text.isNullOrEmpty()) {
                                                val count = viewModel.importFromText(text)
                                                snackbarHostState.showSnackbar(
                                                    if (count >= 0) {
                                                        resources.getString(R.string.pref_template_imported, count)
                                                    } else {
                                                        resources.getString(R.string.pref_invalid_input)
                                                    },
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                PreferenceSwitchVariant(
                    title = stringResource(R.string.pref_use_custom_command),
                    isChecked = app.customCommandEnabled,
                    onClick = { viewModel.setEnabled(!app.customCommandEnabled) },
                )
            }
            items(templates, key = { it.id }) { template ->
                CommandTemplateItem(
                    template = template,
                    isSelected = template.id == app.selectedTemplateId,
                    isMultiSelect = isMultiSelect,
                    isChecked = checked.any { it.id == template.id },
                    onClick = { if (isMultiSelect) toggle(template) else onEditTemplate(template.id) },
                    onSelect = { viewModel.select(template.id) },
                    onCheckedChange = { toggle(template) },
                    onLongClick = {
                        if (!isMultiSelect) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isMultiSelect = true
                            checked.add(template)
                        }
                    },
                )
            }
            if (!isMultiSelect) {
                item {
                    PreferenceItem(title = stringResource(R.string.pref_new_template), icon = Icons.Outlined.Add) {
                        onEditTemplate(0)
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        CommandTemplateDeleteDialog(
            count = checked.size,
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                viewModel.delete(checked.toList())
                isMultiSelect = false
                showDeleteDialog = false
            },
        )
    }
    if (showHelpDialog) {
        CommandTemplateHelpDialog(
            onDismiss = { showHelpDialog = false },
            onLearnMore = {
                showHelpDialog = false
                uriHandler.openUri(YT_DLP_USAGE_URL)
            },
        )
    }
}
