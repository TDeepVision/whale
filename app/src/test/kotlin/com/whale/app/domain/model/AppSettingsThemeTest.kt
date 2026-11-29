package com.whale.app.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsThemeTest {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun `theme fields round trip through json`() {
        val settings = AppSettings(
            seedColor = 0xFF123456.toInt(),
            paletteStyleIndex = 3,
            dynamicColor = false,
            highContrast = true,
        )

        val decoded = json.decodeFromString(AppSettings.serializer(), json.encodeToString(AppSettings.serializer(), settings))

        assertEquals(settings, decoded)
    }

    @Test
    fun `old json without theme fields gets defaults`() {
        val decoded = json.decodeFromString(AppSettings.serializer(), """{"darkTheme":"Dark"}""")

        assertEquals(AppSettings.DEFAULT_SEED_COLOR, decoded.seedColor)
        assertTrue(decoded.dynamicColor)
        assertEquals(0, decoded.paletteStyleIndex)
        assertFalse(decoded.highContrast)
    }
}
