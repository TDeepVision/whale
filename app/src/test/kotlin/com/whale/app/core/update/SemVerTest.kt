package com.whale.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {
    private fun v(text: String) = requireNotNull(SemVer.parse(text)) { text }

    @Test
    fun `versions are ordered by number, not by text`() {
        val ordered = listOf("0.1.0", "1.0.0", "v1.0.1", "1.2.0", "v1.10.0", "2.0.0", "10.0.0")

        ordered.zipWithNext().forEach { (older, newer) -> assertTrue("$newer > $older", v(newer) > v(older)) }
        assertEquals(ordered, ordered.shuffled().sortedBy(::v))
    }

    @Test
    fun `the prefix and build metadata do not count`() {
        assertEquals(0, v("v1.0.0").compareTo(v("1.0.0")))
        assertEquals(0, v(" V1.0.0+build.5 ").compareTo(v("1.0.0")))
    }

    @Test
    fun `pre-releases follow the order of the specification`() {
        val ordered = listOf(
            "1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta",
            "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0",
        )

        ordered.zipWithNext().forEach { (older, newer) -> assertTrue("$newer > $older", v(newer) > v(older)) }
    }

    @Test
    fun `other text is not a version`() {
        listOf("", "v", "1", "1.0", "1.0.0.0", "latest", "1.0.x", "1.0.0-", "99999999999999999999.0.0").forEach {
            assertNull(it, SemVer.parse(it))
        }
    }
}
