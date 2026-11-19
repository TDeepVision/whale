package com.whale.app.ui.feature.download

/** What tapping Download does with a link. */
enum class DownloadPath { Direct, Configure, Quick, Lookup }

/**
 * A plain file goes straight to the Rust engine; otherwise the configure sheet comes first when enabled;
 * then Custom (or a playlist) needs the lookup, and Auto downloads with the saved preferences.
 */
fun downloadPath(isDirect: Boolean, configureFirst: Boolean, custom: Boolean, playlist: Boolean): DownloadPath = when {
    isDirect -> DownloadPath.Direct
    configureFirst -> DownloadPath.Configure
    custom || playlist -> DownloadPath.Lookup
    else -> DownloadPath.Quick
}
