package com.whale.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FormattersTest {
    private val us = Locale.US

    @Test
    fun `bytes pick the right unit`() {
        assertEquals("", formatBytes(null, us))
        assertEquals("", formatBytes(0.0, us))
        assertEquals("512 B", formatBytes(512.0, us))
        assertEquals("1.5 KB", formatBytes(1536.0, us))
        assertEquals("18.90 MB", formatBytes(19_815_000.0, us))
        assertEquals("2.00 GB", formatBytes(2.0 * 1024 * 1024 * 1024, us))
        assertEquals("55.09 م.ب", formatBytes(57_765_000.0, us, listOf("ب", "ك.ب", "م.ب", "ج.ب", "ت.ب")))
    }

    @Test
    fun `duration shows hours only when needed`() {
        assertEquals("", formatDuration(null, us))
        assertEquals("0:05", formatDuration(5, us))
        assertEquals("3:16", formatDuration(196, us))
        assertEquals("1:02:03", formatDuration(3723, us))
    }
}

