package com.whale.app.ui.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsCategoryTest {
    @Test
    fun eightCategoriesInOrder() {
        assertEquals(
            listOf("General", "Directory", "Format", "Network", "Commands", "Appearance", "Interaction", "About"),
            SettingsCategory.entries.map { it.name },
        )
    }
}
