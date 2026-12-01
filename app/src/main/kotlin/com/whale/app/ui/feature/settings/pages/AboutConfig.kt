package com.whale.app.ui.feature.settings.pages

/** Single source of truth for About page links. */
object AboutConfig {
    const val REPO_URL = "https://github.com/TDeepVision/whale"
    const val RELEASE_URL = "https://github.com/TDeepVision/whale/releases/latest"
    const val ISSUES_URL = "https://github.com/TDeepVision/whale/issues"
    const val SPONSOR_URL = "https://ko-fi.com/tdeepvision"
    const val X_URL = "https://x.com/TDeepVision"

    /** Shown when BuildConfig.VERSION_NAME is blank. */
    const val VERSION_FALLBACK = "0.1.0-dev"

    val links: List<String> get() = listOf(REPO_URL, RELEASE_URL, ISSUES_URL, SPONSOR_URL, X_URL)

    fun versionName(raw: String?): String = raw?.takeIf { it.isNotBlank() } ?: VERSION_FALLBACK
}
