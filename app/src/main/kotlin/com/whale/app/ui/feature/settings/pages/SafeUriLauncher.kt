package com.whale.app.ui.feature.settings.pages

/** Opens [url] via [open]; returns false instead of throwing when no handler exists or the URL is rejected. */
fun launchUriSafely(url: String, open: (String) -> Unit): Boolean =
    runCatching { open(url) }.fold(onSuccess = { true }, onFailure = { false })
