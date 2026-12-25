package com.whale.app.data.cookies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetscapeCookiesTest {

    private fun cookie(
        domain: String = "example.com",
        includeSubdomains: Boolean = false,
        path: String = "/",
        secure: Boolean = true,
        expiry: Long = 0,
        name: String = "session",
        value: String = "abc",
    ) = NetscapeCookie(domain, includeSubdomains, path, secure, expiry, name, value)

    @Test
    fun `toLine writes host only and domain cookies`() {
        assertEquals("example.com\tFALSE\t/\tTRUE\t0\tsession\tabc", cookie().toLine())
        assertEquals(
            ".example.com\tTRUE\t/\tFALSE\t123\tsession\tabc",
            cookie(domain = ".example.com", includeSubdomains = true, secure = false, expiry = 123).toLine(),
        )
    }

    @Test
    fun `chromium expiry converts to unix seconds`() {
        assertEquals(0L, chromiumExpiryToUnix(0))
        assertEquals(1_655_526_400L, chromiumExpiryToUnix(13_300_000_000_000_000))
    }

    @Test
    fun `netscape file round trips`() {
        val cookies = listOf(
            cookie(),
            cookie(domain = ".example.com", includeSubdomains = true, expiry = 1_700_000_000),
        )
        assertEquals(cookies, parseNetscape(cookies.toNetscapeFile()).getOrThrow())
    }

    @Test
    fun `http only prefix parses as a domain cookie`() {
        val parsed = parseNetscape("#HttpOnly_.x.com\tTRUE\t/\tTRUE\t0\tn\tv").getOrThrow()
        assertEquals(listOf(NetscapeCookie(".x.com", true, "/", true, 0, "n", "v")), parsed)
    }

    @Test
    fun `invalid inputs are rejected`() {
        val samples = listOf(
            "<html><body>no cookies here</body></html>",
            """[{"domain":"example.com"}]""",
            "example.com\tTRUE\t/\tTRUE\t0\tname",
            "example.com\tMAYBE\t/\tTRUE\t0\tname\tvalue",
        )
        samples.forEach { text ->
            val result = parseNetscape(text)
            assertTrue("expected failure for $text", result.isFailure)
            assertTrue(
                result.exceptionOrNull()?.message?.startsWith("Not a Netscape cookies file (line 1)") == true,
            )
        }
    }

    @Test
    fun `a byte order mark is ignored`() {
        assertEquals(listOf(cookie()), parseNetscape("\uFEFF" + listOf(cookie()).toNetscapeFile()).getOrThrow())
        assertTrue(parseNetscape("\uFEFFx.com\tTRUE\t/\tTRUE\t0\tn\tv").isSuccess)
    }

    @Test
    fun `empty input has no cookies`() {
        assertEquals("No cookies found", parseNetscape("").exceptionOrNull()?.message)
        assertEquals("No cookies found", parseNetscape("# comment\n\n").exceptionOrNull()?.message)
    }

    @Test
    fun `merge keeps the last duplicate`() {
        val first = listOf(cookie(value = "old")).toNetscapeFile()
        val second = listOf(cookie(value = "new"), cookie(name = "other")).toNetscapeFile()

        val merged = parseNetscape(mergeCookieFiles(listOf(first, second))).getOrThrow()

        assertEquals(2, merged.size)
        assertEquals("new", merged.first { it.name == "session" }.value)
    }
}
