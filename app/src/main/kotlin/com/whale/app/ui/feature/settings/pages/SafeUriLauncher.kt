package com.whale.app.ui.feature.settings.pages

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler

/** Opens [url] via [open]; returns false instead of throwing when no handler exists or the URL is rejected. */
fun launchUriSafely(url: String, open: (String) -> Unit): Boolean =
    runCatching { open(url) }.fold(onSuccess = { true }, onFailure = { false })

/** Opens links in the browser; without one it shows the link instead. */
@Composable
fun rememberUrlOpener(): (String) -> Unit {
    val context = LocalContext.current
    val handler = LocalUriHandler.current
    return { url -> if (!launchUriSafely(url, handler::openUri)) Toast.makeText(context, url, Toast.LENGTH_SHORT).show() }
}
