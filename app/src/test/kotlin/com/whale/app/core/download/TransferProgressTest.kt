package com.whale.app.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferProgressTest {
    private val mb = 1_048_576L

    @Test
    fun `video and audio add up and updates are limited to four a second`() {
        val progress = TransferProgress(listOf(null, 20 * mb))
        assertEquals(0f, progress.update(0, 0, null, 0, 0)!!.percent)
        assertNull(progress.update(0, 40 * mb, 80 * mb, 4 * mb, 100))
        assertNull(progress.update(1, 10 * mb, 20 * mb, mb, 200))
        val shown = progress.update(1, 10 * mb, 20 * mb, mb, 260)!!
        assertEquals(50f, shown.percent)
        assertTrue(shown.line, shown.line.startsWith("50.00 MB / 100.00 MB • 5.00 MB/s"))
        assertEquals(50 * mb, progress.downloaded)
        assertEquals(100 * mb, progress.total)
    }

    @Test
    fun `the phase tells connecting, resuming, downloading and a lost connection apart`() {
        val fresh = TransferProgress(listOf(100 * mb))
        assertEquals(DownloadPhase.Connecting, fresh.update(0, 0, 100 * mb, 0, 0)!!.phase)
        assertEquals(DownloadPhase.Downloading, fresh.update(0, mb, 100 * mb, mb, 300)!!.phase)
        assertEquals(DownloadPhase.Downloading, fresh.update(0, mb, 100 * mb, 0, 3_000)!!.phase)
        assertEquals(DownloadPhase.Reconnecting, fresh.update(0, mb, 100 * mb, 0, 3_400)!!.phase)
        assertEquals(DownloadPhase.Downloading, fresh.update(0, 2 * mb, 100 * mb, mb, 3_700)!!.phase)

        val resumed = TransferProgress(listOf(100 * mb))
        assertEquals(DownloadPhase.Resuming, resumed.update(0, 40 * mb, 100 * mb, 0, 0)!!.phase)
        assertEquals(DownloadPhase.Downloading, resumed.update(0, 41 * mb, 100 * mb, mb, 300)!!.phase)
    }

    @Test
    fun `the remaining time stays steady while the speed swings`() {
        val progress = TransferProgress(listOf(1_000 * mb))
        val seconds = (1..80).mapNotNull { i ->
            // 10 MB/s on average, swinging between 6 and 14.
            val speed = (if (i % 2 == 0) 6 else 14) * mb
            val line = progress.update(0, i * 10 * mb / 4, 1_000 * mb, speed, i * 250L)!!.line
            line.substringAfter("ETA ", "").takeIf { it.isNotEmpty() }?.split(':')?.let { (m, s) -> m.toInt() * 60 + s.toInt() }
        }
        assertTrue("no guess in the first two seconds", seconds.size in 70..73)
        val jumps = seconds.zipWithNext { a, b -> kotlin.math.abs(a - b) }
        assertTrue("$seconds", jumps.max() <= 4)
        assertTrue("$seconds", seconds.last() in 70..90)
    }
}
