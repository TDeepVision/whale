// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.GeneratingTokens
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.data.db.CookieProfileEntity
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.ButtonLabel
import com.whale.app.ui.components.CollapsingPage
import com.whale.app.ui.components.MenuItem
import com.whale.app.ui.components.OverflowMenu
import com.whale.app.ui.components.copy
import com.whale.app.ui.components.monospaceStyle
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.switch
import com.whale.app.ui.util.SnackbarMessages
import com.whale.app.ui.util.isolateLtr
import kotlinx.coroutines.launch

@Composable
fun CookiesPage(onNavigateBack: () -> Unit, onOpenWebView: (String) -> Unit, viewModel: CookiesViewModel = hiltViewModel()) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val useCookies by viewModel.useCookies.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    var showHelp by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CookieProfileEntity?>(null) }
    var deleting by remember { mutableStateOf<CookieProfileEntity?>(null) }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let(viewModel::export) }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }
    SnackbarMessages(viewModel.messages, snackbar)

    CollapsingPage(
        title = stringResource(R.string.pref_cookies),
        onNavigateBack = onNavigateBack,
        snackbar = snackbar,
        actions = {
            IconButton(onClick = { showHelp = true }) {
                Icon(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.pref_how_does_it_work))
            }
            OverflowMenu { close ->
                MenuItem(R.string.pref_export_to_file, Icons.Outlined.FileCopy, enabled = stats.cookies > 0) {
                    close()
                    exportFile.launch("cookies.txt")
                }
                MenuItem(R.string.pref_import_from_file, Icons.Outlined.FileOpen) {
                    close()
                    importFile.launch(arrayOf("text/plain", "text/*", "application/octet-stream"))
                }
                MenuItem(R.string.pref_clear_all_cookies, Icons.Outlined.DeleteForever) {
                    close()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showClear = true
                }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            switch(R.string.pref_use_cookies, null, null, useCookies, enabled = useCookies || stats.cookies > 0) { viewModel.setUseCookies(!useCookies) }
            items(profiles, key = { "profile-${it.id}" }, contentType = { "item" }) { profile ->
                PreferenceItem(
                    title = profile.url,
                    onClickLabel = stringResource(R.string.pref_edit),
                    onLongClickLabel = stringResource(R.string.pref_remove),
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        deleting = profile
                    },
                    onClick = { editing = profile },
                )
            }
            item {
                PreferenceItem(stringResource(R.string.pref_generate_new_cookies), icon = Icons.Outlined.Add) {
                    editing = CookieProfileEntity(url = "https://", content = "")
                }
            }
            if (stats.cookies > 0) {
                item { PreferenceInfo(stringResource(R.string.pref_cookies_in_database, stats.cookies, stats.sites)) }
            }
        }
    }

    editing?.let { profile ->
        ProfileDialog(profile, onDismiss = { editing = null }, onSave = { viewModel.save(profile.copy(url = it)) }, onGenerate = onOpenWebView)
    }
    deleting?.let { profile ->
        ActionDialog(
            title = stringResource(R.string.pref_remove),
            onDismiss = { deleting = null },
            icon = Icons.Outlined.Delete,
            confirm = R.string.pref_remove,
            onConfirm = { viewModel.delete(profile) },
        ) { Text(stringResource(R.string.pref_remove_cookie_profile_desc, profile.url.isolateLtr())) }
    }
    if (showClear) {
        ActionDialog(
            title = stringResource(R.string.pref_clear_all_cookies),
            onDismiss = { showClear = false },
            icon = Icons.Outlined.DeleteForever,
            confirm = R.string.pref_clear_all_cookies,
            onConfirm = viewModel::clearAll,
        ) { Text(stringResource(R.string.pref_clear_all_cookies_desc)) }
    }
    if (showHelp) {
        ActionDialog(
            title = stringResource(R.string.pref_how_does_it_work),
            onDismiss = { showHelp = false },
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            confirm = R.string.pref_done,
            cancellable = false,
        ) { Text(stringResource(R.string.pref_cookies_usage_msg)) }
    }
}

/** Edits the site of a profile, or signs in on it in the in-app browser to get new cookies. */
@Composable
private fun ProfileDialog(profile: CookieProfileEntity, onDismiss: () -> Unit, onSave: (url: String) -> Unit, onGenerate: (url: String) -> Unit) {
    var url by remember { mutableStateOf(profile.url) }
    ActionDialog(
        title = stringResource(R.string.pref_cookies),
        onDismiss = onDismiss,
        icon = Icons.Outlined.Cookie,
        confirm = R.string.action_save,
        canConfirm = url.isNotBlank(),
        onConfirm = { onSave(url.trim()) },
    ) {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            label = { Text(stringResource(R.string.pref_url)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        )
        if (profile.content.isNotEmpty()) {
            OutlinedTextField(
                value = profile.content,
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                readOnly = true,
                textStyle = monospaceStyle(),
                maxLines = 6,
            )
        }
        TextButton(
            enabled = url.isNotBlank(),
            onClick = {
                onDismiss()
                onGenerate(url.trim())
            },
        ) { ButtonLabel(Icons.Outlined.GeneratingTokens, R.string.pref_generate_new_cookies) }
    }
}
