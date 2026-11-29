// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FileOpen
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.data.db.CookieProfileEntity
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSwitchVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookiesPage(
    onNavigateBack: () -> Unit,
    onOpenWebView: (String) -> Unit,
    viewModel: CookiesViewModel = hiltViewModel(),
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val useCookies by viewModel.useCookies.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val (cookieCount, siteCount) = stats
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior =
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState(), canScroll = { true })

    var showHelpDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<CookieProfileEntity?>(null) }
    var deletingProfile by remember { mutableStateOf<CookieProfileEntity?>(null) }

    val exportLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri != null) {
                scope.launch {
                    val failure = withContext(Dispatchers.IO) {
                        runCatching {
                            val text =
                                File(context.filesDir, "cookies.txt").takeIf { it.isFile }?.readText().orEmpty()
                            val output = context.contentResolver.openOutputStream(uri)
                                ?: error("Could not open the export file")
                            output.use { it.write(text.toByteArray()) }
                        }
                    }
                    if (failure.isFailure) {
                        snackbarHostState.showSnackbar(resources.getString(R.string.pref_cookie_export_failed))
                    }
                }
            }
        }

    val importLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importUri(uri)
        }

    LaunchedEffect(viewModel) {
        viewModel.message.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.pref_cookies)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showHelpDialog = true }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.HelpOutline,
                            stringResource(R.string.pref_how_does_it_work),
                        )
                    }
                    var menuExpanded by remember { mutableStateOf(false) }
                    Box(Modifier.wrapContentSize(Alignment.TopEnd)) {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Outlined.MoreVert, stringResource(R.string.pref_show_more_actions))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.FileCopy, null) },
                                text = { Text(stringResource(R.string.pref_export_to_file)) },
                                enabled = cookieCount > 0,
                                onClick = {
                                    menuExpanded = false
                                    exportLauncher.launch("cookies.txt")
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.FileOpen, null) },
                                text = { Text(stringResource(R.string.pref_import_from_file)) },
                                onClick = {
                                    menuExpanded = false
                                    importLauncher.launch(
                                        arrayOf("text/plain", "text/*", "application/octet-stream"),
                                    )
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.DeleteForever, null) },
                                text = { Text(stringResource(R.string.pref_clear_all_cookies)) },
                                onClick = {
                                    menuExpanded = false
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showClearDialog = true
                                },
                            )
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
                    title = stringResource(R.string.pref_use_cookies),
                    enabled = useCookies || cookieCount > 0,
                    isChecked = useCookies,
                    onClick = { if (useCookies || cookieCount > 0) viewModel.setUseCookies(!useCookies) },
                )
            }
            items(profiles, key = { it.id }) { profile ->
                PreferenceItem(
                    title = profile.url,
                    onClickLabel = stringResource(R.string.pref_edit),
                    onLongClickLabel = stringResource(R.string.pref_remove),
                    onClick = { editingProfile = profile },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        deletingProfile = profile
                    },
                )
            }
            item {
                PreferenceItem(
                    title = stringResource(R.string.pref_generate_new_cookies),
                    icon = Icons.Outlined.Add,
                    onClick = { editingProfile = CookieProfileEntity(url = "https://", content = "") },
                )
            }
            if (cookieCount > 0) {
                item {
                    PreferenceInfo(
                        text = stringResource(R.string.pref_cookies_in_database, cookieCount, siteCount),
                    )
                }
            }
        }
    }

    editingProfile?.let { profile ->
        CookieGeneratorDialog(
            profile = profile,
            onDismiss = { editingProfile = null },
            onConfirm = { updated ->
                editingProfile = null
                scope.launch { viewModel.addOrUpdateProfile(updated) }
            },
            onGenerate = { url ->
                editingProfile = null
                onOpenWebView(url)
            },
        )
    }
    deletingProfile?.let { profile ->
        DeleteCookieDialog(
            url = profile.url,
            onDismiss = { deletingProfile = null },
            onConfirm = {
                deletingProfile = null
                viewModel.deleteProfile(profile)
            },
        )
    }
    if (showClearDialog) {
        ClearCookiesDialog(
            onDismiss = { showClearDialog = false },
            onConfirm = {
                showClearDialog = false
                viewModel.clearAll()
            },
        )
    }
    if (showHelpDialog) {
        CookiesHelpDialog(onDismiss = { showHelpDialog = false })
    }
}
