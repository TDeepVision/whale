package com.whale.app

import com.whale.app.ui.navigation.DownloadRoute
import com.whale.app.ui.navigation.TopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelDestinationTest {
    @Test
    fun `bottom bar has exactly three destinations in the agreed order`() {
        assertEquals(
            listOf(
                TopLevelDestination.Download,
                TopLevelDestination.Downloads,
                TopLevelDestination.Settings,
            ),
            TopLevelDestination.entries,
        )
    }

    @Test
    fun `download is the home destination`() {
        assertTrue(TopLevelDestination.entries.first().route == DownloadRoute)
    }
}
