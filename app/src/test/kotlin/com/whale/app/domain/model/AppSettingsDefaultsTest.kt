package com.whale.app.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Test

class AppSettingsDefaultsTest {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun `old json without the playback fields gets defaults`() {
        val decoded = json.decodeFromString(AppSettings.serializer(), """{"darkTheme":"Dark"}""")

        assertFalse(decoded.disablePreview)
        assertFalse(decoded.videoClip)
        assertFalse(decoded.mergeAudioStream)
    }
}
