// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SignalCellular4Bar
import androidx.compose.material.icons.outlined.SignalCellularConnectedNoInternet4Bar
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.feature.settings.SettingsPageScaffold
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.PreferenceInfo
import com.whale.app.ui.feature.settings.components.PreferenceItem
import com.whale.app.ui.feature.settings.components.PreferenceSubtitle
import com.whale.app.ui.feature.settings.components.PreferenceSwitch
import com.whale.app.ui.feature.settings.components.PreferenceSwitchWithDivider
import com.whale.app.ui.feature.settings.components.SingleChoiceDialog
import com.whale.app.ui.feature.settings.components.TextInputDialog

private val concurrentOptions = listOf(
    1 to R.string.concurrent_1,
    8 to R.string.concurrent_8,
    16 to R.string.concurrent_16,
    32 to R.string.concurrent_32,
)

@Composable
fun NetworkPage(
    onNavigateBack: () -> Unit,
    onOpenCookies: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    val a = state.app

    var showRateLimit by remember { mutableStateOf(false) }
    var showProxy by remember { mutableStateOf(false) }
    var showConcurrent by remember { mutableStateOf(false) }
    val invalidInput = stringResource(R.string.pref_invalid_input)

    SettingsPageScaffold(stringResource(R.string.pref_network), onNavigateBack) {
        if (a.customCommandEnabled) {
            item { PreferenceInfo(text = stringResource(R.string.pref_custom_command_enabled_hint)) }
        }
        item { PreferenceSubtitle(stringResource(R.string.pref_general)) }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_rate_limit),
                description = stringResource(R.string.pref_rate_limit_desc),
                icon = Icons.Outlined.Speed,
                isChecked = d.rateLimit,
                onClick = { showRateLimit = true },
                onChecked = { viewModel.updateDownload { it.copy(rateLimit = !it.rateLimit) } },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_download_with_cellular),
                description = stringResource(R.string.pref_download_with_cellular_desc),
                icon = if (d.allowCellular) {
                    Icons.Outlined.SignalCellular4Bar
                } else {
                    Icons.Outlined.SignalCellularConnectedNoInternet4Bar
                },
                isChecked = d.allowCellular,
                onClick = { viewModel.updateDownload { it.copy(allowCellular = !it.allowCellular) } },
            )
        }

        item { PreferenceSubtitle(stringResource(R.string.pref_advanced_settings)) }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_aria2),
                description = stringResource(R.string.pref_aria2_desc),
                icon = Icons.Outlined.Bolt,
                isChecked = d.useAria2c,
                onClick = { viewModel.updateDownload { it.copy(useAria2c = !it.useAria2c) } },
            )
        }
        item {
            PreferenceSwitchWithDivider(
                title = stringResource(R.string.pref_proxy),
                description = stringResource(R.string.pref_proxy_desc),
                icon = Icons.Outlined.VpnKey,
                isChecked = d.useProxy,
                onClick = { showProxy = true },
                onChecked = { viewModel.updateDownload { it.copy(useProxy = !it.useProxy) } },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_concurrent_download),
                description = stringResource(R.string.pref_concurrent_download_desc),
                icon = Icons.Outlined.OfflineBolt,
                enabled = !d.useAria2c,
                onClick = { showConcurrent = true },
            )
        }
        item {
            PreferenceSwitch(
                title = stringResource(R.string.pref_force_ipv4),
                description = stringResource(R.string.pref_force_ipv4_desc),
                icon = Icons.Outlined.SettingsEthernet,
                isChecked = d.forceIpv4,
                onClick = { viewModel.updateDownload { it.copy(forceIpv4 = !it.forceIpv4) } },
            )
        }
        item {
            PreferenceItem(
                title = stringResource(R.string.pref_cookies),
                description = stringResource(R.string.pref_cookies_desc),
                icon = Icons.Outlined.Cookie,
                onClick = onOpenCookies,
            )
        }
    }

    if (showRateLimit) {
        TextInputDialog(
            title = stringResource(R.string.pref_rate_limit),
            icon = Icons.Outlined.Speed,
            initial = d.maxDownloadRateKbps,
            label = "KB/s",
            placeholder = DownloadSettings.DEFAULT_MAX_RATE_KBPS,
            validate = { input ->
                if (input.isNotEmpty() && input.all(Char::isDigit) && (input.toIntOrNull() ?: 0) > 0) null else invalidInput
            },
            onConfirm = { value -> viewModel.updateDownload { it.copy(maxDownloadRateKbps = value) } },
            onDismiss = { showRateLimit = false },
        )
    }
    if (showProxy) {
        ProxyDialog(
            proxyUrl = d.proxyUrl,
            userAgent = d.userAgent,
            onConfirm = { url, agent ->
                viewModel.updateDownload { it.copy(proxyUrl = url, userAgent = agent) }
            },
            onDismiss = { showProxy = false },
        )
    }
    if (showConcurrent) {
        SingleChoiceDialog(
            title = stringResource(R.string.pref_concurrent_download),
            icon = Icons.Outlined.OfflineBolt,
            current = d.concurrentFragments,
            options = concurrentOptions.map { (value, label) -> value to stringResource(label) },
            onSelect = { value -> viewModel.updateDownload { it.copy(concurrentFragments = value) } },
            onDismiss = { showConcurrent = false },
        )
    }
}

@Composable
private fun ProxyDialog(
    proxyUrl: String,
    userAgent: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftUrl by remember(proxyUrl) { mutableStateOf(proxyUrl) }
    var draftAgent by remember(userAgent) { mutableStateOf(userAgent) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.VpnKey, null) },
        title = { Text(stringResource(R.string.pref_proxy)) },
        text = {
            Column {
                OutlinedTextField(
                    value = draftUrl,
                    onValueChange = { draftUrl = it },
                    label = { Text(stringResource(R.string.pref_proxy)) },
                    placeholder = { Text("socks5://127.0.0.1:1080") },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = draftAgent,
                    onValueChange = { draftAgent = it },
                    label = { Text(stringResource(R.string.setting_user_agent)) },
                    placeholder = { Text(stringResource(R.string.option_default)) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(draftUrl, draftAgent)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
