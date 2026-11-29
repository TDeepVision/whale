package com.whale.app.ui.feature.settings.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ApplyOpacityTest {
    @Test
    fun disabledAppliesSixtyTwoPercentAlpha() {
        assertEquals(0.62f, Color.Red.applyOpacity(false).alpha, 0.001f)
    }

    @Test
    fun enabledKeepsColor() {
        assertEquals(Color.Red, Color.Red.applyOpacity(true))
    }
}
