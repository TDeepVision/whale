package com.whale.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTextTest {
    @Test
    fun `download line becomes a short summary`() {
        assertEquals(
            "11.4% • 59.01MiB • 27.68KiB/s • ETA 32:27",
            ProgressText.format("[download]  11.4% of   59.01MiB at   27.68KiB/s ETA 32:27"),
        )
    }

    @Test
    fun `approximate sizes and a missing eta are handled`() {
        assertEquals("50.0% • 1.20GiB • 3.00MiB/s", ProgressText.format("[download]  50.0% of ~   1.20GiB at    3.00MiB/s"))
    }

    @Test
    fun `unknown speed and eta are dropped`() {
        assertEquals("0.1% • 10.00MiB", ProgressText.format("[download]   0.1% of   10.00MiB at  Unknown B/s ETA Unknown"))
    }

    @Test
    fun `other lines pass through`() {
        assertEquals("[Merger] Merging formats", ProgressText.format("[Merger] Merging formats"))
        assertEquals("", ProgressText.format(""))
    }

    @Test
    fun `isolate wraps and leaves empty text alone`() {
        assertEquals("\u2066a\u2069", "a".isolateLtr())
        assertEquals("", "".isolateLtr())
    }
}
