package com.whale.app.ui.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCategoryTest {
    @Test
    fun eightCategoriesInOrder() {
        assertEquals(
            listOf("General", "Download", "Storage", "Format", "Subtitles", "Network", "Appearance", "About"),
            SettingsCategory.entries.map { it.name },
        )
    }
}
