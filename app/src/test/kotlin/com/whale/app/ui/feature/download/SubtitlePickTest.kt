package com.whale.app.ui.feature.download

import com.whale.app.domain.model.DownloadSettings
import org.junit.Assert.*
import org.junit.Test

class SubtitlePickTest {
    @Test
    fun noSubtitlesKeepsSettings() {
        val s = DownloadSettings()
        assertSame(s, withSubtitles(s, emptySet()))
    }

    @Test
    fun subtitlesApplyToThisDownloadOnly() {
        val original = DownloadSettings()
        val result = withSubtitles(original, setOf("en", "ar"))
        assertTrue(result.downloadSubtitle)
        assertEquals("ar,en", result.subtitleLanguage)
        assertFalse(original.downloadSubtitle)
        assertEquals(DownloadSettings().subtitleLanguage, original.subtitleLanguage)
    }
}
