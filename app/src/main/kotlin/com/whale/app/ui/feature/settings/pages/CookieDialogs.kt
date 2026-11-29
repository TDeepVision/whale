// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.GeneratingTokens
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.whale.app.R
import com.whale.app.data.db.CookieProfileEntity

@Composable
fun CookieGeneratorDialog(
    profile: CookieProfileEntity,
    onDismiss: () -> Unit,
    onConfirm: (CookieProfileEntity) -> Unit,
    onGenerate: (String) -> Unit,
) {
    var url by remember(profile) { mutableStateOf(profile.url) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Cookie, null) },
        title = { Text(stringResource(R.string.pref_cookies)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.pref_url)) },
                    maxLines = 1,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
                if (profile.content.isNotEmpty()) {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = profile.content,
                        onValueChange = {},
                        readOnly = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 6,
                    )
                }
                TextButton(
                    enabled = url.isNotBlank(),
                    onClick = { if (url.isNotBlank()) onGenerate(url) },
                ) {
                    Icon(Icons.Outlined.GeneratingTokens, null)
                    Text(
                        text = stringResource(R.string.pref_generate_new_cookies),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            TextButton(enabled = url.isNotBlank(), onClick = { onConfirm(profile.copy(url = url)) }) {
                Text(stringResource(R.string.action_save))
            }
        },
    )
}

@Composable
fun DeleteCookieDialog(url: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Delete, null) },
        title = { Text(stringResource(R.string.pref_remove)) },
        text = { Text(stringResource(R.string.pref_remove_cookie_profile_desc, url)) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.pref_remove)) }
        },
    )
}

@Composable
fun ClearCookiesDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.DeleteForever, null) },
        title = { Text(stringResource(R.string.pref_clear_all_cookies)) },
        text = { Text(stringResource(R.string.pref_clear_all_cookies_desc)) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.pref_clear_all_cookies)) }
        },
    )
}

@Composable
fun CookiesHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, null) },
        title = { Text(stringResource(R.string.pref_how_does_it_work)) },
        text = { Text(stringResource(R.string.pref_cookies_usage_msg)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pref_done)) }
        },
    )
}
