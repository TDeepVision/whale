package com.whale.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlInputTest {
    @Test
    fun `full links are only trimmed`() {
        assertEquals("https://youtu.be/abc?t=5", UrlInput.normalize("  https://youtu.be/abc?t=5 \n"))
        assertEquals("HTTP://Example.com/x", UrlInput.normalize("HTTP://Example.com/x"))
    }

    @Test
    fun `links without a scheme get https`() {
        assertEquals("https://youtu.be/abc", UrlInput.normalize("youtu.be/abc"))
        assertEquals("https://www.youtube.com/watch?v=1", UrlInput.normalize("www.youtube.com/watch?v=1"))
        assertEquals("https://example.co.uk", UrlInput.normalize("example.co.uk"))
    }

    @Test
    fun `plain words and text with spaces are not turned into links`() {
        assertFalse(UrlInput.isValid("hello"))
        assertFalse(UrlInput.isValid("two words.com"))
        assertFalse(UrlInput.isValid(""))
        assertEquals("hello world", UrlInput.normalize("hello world"))
    }

    @Test
    fun `validity follows normalization`() {
        assertTrue(UrlInput.isValid("youtu.be/abc"))
        assertTrue(UrlInput.isValid("https://a.b/c"))
    }
}
