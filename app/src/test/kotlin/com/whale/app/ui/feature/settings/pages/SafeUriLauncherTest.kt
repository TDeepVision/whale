package com.whale.app.ui.feature.settings.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeUriLauncherTest {
    @Test
    fun `opens every configured link`() {
        AboutConfig.links.forEach { link ->
            var opened: String? = null

            assertTrue(launchUriSafely(link) { opened = it })
            assertEquals(link, opened)
        }
    }

    @Test
    fun `returns false instead of throwing when the opener fails`() {
        assertFalse(
            launchUriSafely(AboutConfig.REPO_URL) { throw IllegalArgumentException("rejected url") }
        )
        assertFalse(
            launchUriSafely(AboutConfig.REPO_URL) { throw RuntimeException("no handler") }
        )
    }
}
