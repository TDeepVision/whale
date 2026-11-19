package com.whale.app.ui.feature.download

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadPathTest {
    @Test
    fun directLinkSkipsEverything() {
        assertEquals(
            DownloadPath.Direct,
            downloadPath(isDirect = true, configureFirst = true, custom = true, playlist = true),
        )
    }

    @Test
    fun configureShownFirst() {
        assertEquals(
            DownloadPath.Configure,
            downloadPath(isDirect = false, configureFirst = true, custom = false, playlist = false),
        )
    }

    @Test
    fun autoWithoutPlaylistIsQuick() {
        assertEquals(
            DownloadPath.Quick,
            downloadPath(isDirect = false, configureFirst = false, custom = false, playlist = false),
        )
    }

    @Test
    fun customNeedsLookup() {
        assertEquals(
            DownloadPath.Lookup,
            downloadPath(isDirect = false, configureFirst = false, custom = true, playlist = false),
        )
    }

    @Test
    fun playlistNeedsLookupEvenOnAuto() {
        assertEquals(
            DownloadPath.Lookup,
            downloadPath(isDirect = false, configureFirst = false, custom = false, playlist = true),
        )
    }
}
