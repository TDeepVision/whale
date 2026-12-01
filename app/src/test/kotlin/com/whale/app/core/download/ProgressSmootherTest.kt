package com.whale.app.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressSmootherTest {
    private val mib = 1024 * 1024L

    private fun line(bytes: Long, total: Long, rate: String, eta: String = "00:05") =
        "[download]  ${bytes * 100 / total}.0% of  ${total / mib}.00MiB at  $rate ETA $eta {$bytes/$total}"

    private fun speedOf(line: String) = Regex("""at ([\d.]+)MiB/s ETA""").find(line)?.groupValues?.get(1)?.toDouble()

    @Test
    fun `speed stays steady while yt-dlp's own number swings`() {
        val smoother = ProgressSmoother()
        val total = 1000 * mib
        val shown = (0..100).mapNotNull { i -> // 40 MiB/s, one line every 100 ms
            speedOf(smoother.smooth(line(i * 4 * mib, total, if (i % 3 == 0) "0.70MiB/s" else "72.90MiB/s"), i * 100L))
                .takeIf { i * 100 >= 1_000 }
        }

        assertEquals(91, shown.size)
        assertTrue("$shown", shown.all { it in 39.0..41.0 })
    }

    @Test
    fun `an unknown rate at the start of a piece is replaced and the eta matches the speed`() {
        val smoother = ProgressSmoother()
        smoother.smooth(line(0, 100 * mib, "1.00MiB/s"), 0)

        assertEquals(
            "[download]  20.0% of  100.00MiB at 10.00MiB/s ETA 00:08",
            smoother.smooth(line(20 * mib, 100 * mib, "Unknown B/s", "Unknown"), 2_000),
        )
    }

    @Test
    fun `a real slowdown shows within the window`() {
        val smoother = ProgressSmoother()
        for (i in 0..50) smoother.smooth(line(i * 4 * mib, 1000 * mib, "40.00MiB/s"), i * 100L)

        val later = smoother.smooth(line(212 * mib, 1000 * mib, "40.00MiB/s"), 9_100L)

        assertTrue(later, speedOf(later)!! < 4.0)
    }

    @Test
    fun `the next stream starts a new measurement`() {
        val smoother = ProgressSmoother()
        smoother.smooth(line(90 * mib, 100 * mib, "40.00MiB/s"), 0)

        val first = smoother.smooth(line(1024, 5 * mib, "1.00MiB/s"), 5_000)
        assertEquals("[download]  0.0% of  5.00MiB at  1.00MiB/s ETA 00:05", first)
    }

    @Test
    fun `lines without an exact size only lose the suffix and other lines are untouched`() {
        val smoother = ProgressSmoother()

        assertEquals(
            "[download]   4.0% of ~  64.00MiB at    4.00MiB/s ETA 00:15 (frag 1/25)",
            smoother.smooth("[download]   4.0% of ~  64.00MiB at    4.00MiB/s ETA 00:15 (frag 1/25) {2684354/NA}", 0),
        )
        assertEquals("[Merger] Merging formats into \"a {1}.mkv\"", smoother.smooth("[Merger] Merging formats into \"a {1}.mkv\"", 0))
        assertEquals("", smoother.smooth("", 0))
    }
}
