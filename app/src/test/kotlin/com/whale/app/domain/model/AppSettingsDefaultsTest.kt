package com.whale.app.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `app auto update is disabled by default`() {
        assertFalse(AppSettings().appAutoUpdate)
    }

    @Test
    fun `old json without app auto update gets false`() {
        val decoded = json.decodeFromString(AppSettings.serializer(), """{"darkTheme":"Dark"}""")

        assertFalse(decoded.appAutoUpdate)
    }

    @Test
    fun `app auto update round trips`() {
        val encoded = json.encodeToString(AppSettings.serializer(), AppSettings(appAutoUpdate = true))

        assertTrue(json.decodeFromString(AppSettings.serializer(), encoded).appAutoUpdate)
    }
}
