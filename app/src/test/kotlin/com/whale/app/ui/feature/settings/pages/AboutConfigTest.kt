package com.whale.app.ui.feature.settings.pages

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutConfigTest {
    @Test
    fun `links are distinct https uris`() {
        val links = AboutConfig.links

        assertEquals(links.size, links.toSet().size)
        links.forEach { link ->
            assertTrue(link, link.startsWith("https://"))
            URI(link)
        }
    }

    @Test
    fun `links are the production urls`() {
        assertEquals("https://github.com/TDeepVision/whale", AboutConfig.REPO_URL)
        assertEquals("https://github.com/TDeepVision/whale/releases/latest", AboutConfig.RELEASE_URL)
        assertEquals("https://github.com/TDeepVision/whale/issues", AboutConfig.ISSUES_URL)
        assertEquals("https://ko-fi.com/tdeepvision", AboutConfig.SPONSOR_URL)
        assertEquals("https://x.com/TDeepVision", AboutConfig.X_URL)
        assertEquals("0.1.0-dev", AboutConfig.VERSION_FALLBACK)
    }

    @Test
    fun `no placeholder, telegram or matrix constants remain`() {
        val constants = AboutConfig::class.java.declaredFields
            .filter { it.type == String::class.java }
            .associate { it.name to it.get(null) as String }

        assertEquals(
            setOf("REPO_URL", "RELEASE_URL", "ISSUES_URL", "SPONSOR_URL", "X_URL", "VERSION_FALLBACK"),
            constants.keys,
        )
        assertEquals(constants.filterKeys { it.endsWith("_URL") }.values.toSet(), AboutConfig.links.toSet())
        val obsolete = Regex("placeholder|telegram|t\\.me|matrix", RegexOption.IGNORE_CASE)
        constants.values.forEach { assertFalse(it, obsolete.containsMatchIn(it)) }
    }

    @Test
    fun `version name falls back when blank`() {
        assertEquals(AboutConfig.VERSION_FALLBACK, AboutConfig.versionName(null))
        assertEquals(AboutConfig.VERSION_FALLBACK, AboutConfig.versionName(""))
        assertEquals(AboutConfig.VERSION_FALLBACK, AboutConfig.versionName("  "))
        assertEquals("1.2.3", AboutConfig.versionName("1.2.3"))
    }
}
