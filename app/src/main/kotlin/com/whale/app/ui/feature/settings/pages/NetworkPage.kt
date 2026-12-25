// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whale.app.R
import com.whale.app.domain.model.DownloadSettings
import com.whale.app.ui.components.ActionDialog
import com.whale.app.ui.components.SingleChoiceDialog
import com.whale.app.ui.components.TextInputDialog
import com.whale.app.ui.components.copy
import com.whale.app.ui.feature.settings.SettingsViewModel
import com.whale.app.ui.feature.settings.components.SettingsPage
import com.whale.app.ui.feature.settings.components.info
import com.whale.app.ui.feature.settings.components.preference
import com.whale.app.ui.feature.settings.components.splitSwitch
import com.whale.app.ui.feature.settings.components.subtitle
import com.whale.app.ui.feature.settings.components.switch

private enum class NetworkDialog { RateLimit, Proxy, Concurrent }

private val concurrentOptions =
    listOf(1 to R.string.concurrent_1, 8 to R.string.concurrent_8, 16 to R.string.concurrent_16, 32 to R.string.concurrent_32)

@Composable
fun NetworkPage(onNavigateBack: () -> Unit, onOpenCookies: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val d = state.download
    var dialog by rememberSaveable { mutableStateOf<NetworkDialog?>(null) }
    val close = { dialog = null }

    SettingsPage(R.string.pref_network, onNavigateBack) {
        if (state.app.customCommandEnabled) info(R.string.pref_custom_command_enabled_hint)
        subtitle(R.string.pref_general)
        splitSwitch(R.string.pref_rate_limit, R.string.pref_rate_limit_desc, Icons.Outlined.Speed, d.rateLimit, onClick = { dialog = NetworkDialog.RateLimit }) {
            viewModel.updateDownload { it.copy(rateLimit = !it.rateLimit) }
        }
        switch(
            title = R.string.pref_download_with_cellular,
            description = R.string.pref_download_with_cellular_desc,
            icon = if (d.allowCellular) Icons.Outlined.SignalCellular4Bar else Icons.Outlined.SignalCellularConnectedNoInternet4Bar,
            checked = d.allowCellular,
        ) { viewModel.updateDownload { it.copy(allowCellular = !it.allowCellular) } }

        subtitle(R.string.pref_advanced_settings)
        switch(R.string.pref_aria2, R.string.pref_aria2_desc, Icons.Outlined.Bolt, d.useAria2c) {
            viewModel.updateDownload { it.copy(useAria2c = !it.useAria2c) }
        }
        splitSwitch(R.string.pref_proxy, R.string.pref_proxy_desc, Icons.Outlined.VpnKey, d.useProxy, onClick = { dialog = NetworkDialog.Proxy }) {
            viewModel.updateDownload { it.copy(useProxy = !it.useProxy) }
        }
        preference(R.string.pref_concurrent_download, R.string.pref_concurrent_download_desc, Icons.Outlined.OfflineBolt, enabled = !d.useAria2c) {
            dialog = NetworkDialog.Concurrent
        }
        switch(R.string.pref_force_ipv4, R.string.pref_force_ipv4_desc, Icons.Outlined.SettingsEthernet, d.forceIpv4) {
            viewModel.updateDownload { it.copy(forceIpv4 = !it.forceIpv4) }
        }
        preference(R.string.pref_cookies, R.string.pref_cookies_desc, Icons.Outlined.Cookie, onClick = onOpenCookies)
    }

    when (dialog) {
        NetworkDialog.RateLimit -> {
            val invalid = stringResource(R.string.pref_invalid_input)
            TextInputDialog(
                title = stringResource(R.string.pref_rate_limit),
                icon = Icons.Outlined.Speed,
                initial = d.maxDownloadRateKbps,
                onDismiss = close,
                label = "KB/s",
                placeholder = DownloadSettings.DEFAULT_MAX_RATE_KBPS,
                validate = { input -> invalid.takeUnless { input.all(Char::isDigit) && (input.toIntOrNull() ?: 0) > 0 } },
            ) { value -> viewModel.updateDownload { it.copy(maxDownloadRateKbps = value) } }
        }
        NetworkDialog.Proxy -> ProxyDialog(d.proxyUrl, d.userAgent, close) { url, agent ->
            viewModel.updateDownload { it.copy(proxyUrl = url, userAgent = agent) }
        }
        NetworkDialog.Concurrent -> SingleChoiceDialog(R.string.pref_concurrent_download, d.concurrentFragments, concurrentOptions, close, Icons.Outlined.OfflineBolt) { value ->
            viewModel.updateDownload { it.copy(concurrentFragments = value) }
        }
        null -> Unit
    }
}

@Composable
private fun ProxyDialog(proxyUrl: String, userAgent: String, onDismiss: () -> Unit, onConfirm: (url: String, userAgent: String) -> Unit) {
    var url by rememberSaveable { mutableStateOf(proxyUrl) }
    var agent by rememberSaveable { mutableStateOf(userAgent) }
    ActionDialog(stringResource(R.string.pref_proxy), onDismiss, Icons.Outlined.VpnKey, R.string.action_save, onConfirm = { onConfirm(url.trim(), agent.trim()) }) {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.pref_proxy)) },
            placeholder = { Text("socks5://127.0.0.1:1080") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        )
        OutlinedTextField(
            value = agent,
            onValueChange = { agent = it },
            label = { Text(stringResource(R.string.setting_user_agent)) },
            placeholder = { Text(stringResource(R.string.option_default)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
