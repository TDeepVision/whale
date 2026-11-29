package com.whale.app.core.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomCommandTest {
    private val env = DownloadEnvironment(
        stagingDir = "/stage",
        tempDir = "/tmp",
        cacheDir = "/ytcache",
        cookiesFile = "/cookies.txt",
        archiveFile = "/archive.txt",
        configFile = "/crop.conf",
        av1HardwareDecoding = false,
    )

    @Test
    fun `quoted arguments are grouped without their quotes`() {
        val args = YtDlpCommandBuilder.splitCommandLine(
            """-f "bv*+ba/b" -o '%(title)s.%(ext)s' --no-mtime""",
        )

        assertEquals(
            listOf("-f", "bv*+ba/b", "-o", "%(title)s.%(ext)s", "--no-mtime"),
            args,
        )
    }

    @Test
    fun `lines that start with a comment are ignored`() {
        val args = YtDlpCommandBuilder.splitCommandLine(
            "# first line\n  # indented comment\n-f best\n--no-mtime",
        )

        assertEquals(listOf("-f", "best", "--no-mtime"), args)
    }

    @Test
    fun `a leading program name is dropped`() {
        assertEquals(listOf("-f", "best"), YtDlpCommandBuilder.splitCommandLine("yt-dlp -f best"))
        assertEquals(listOf("-f", "best"), YtDlpCommandBuilder.splitCommandLine("yt_dlp -f best"))
        assertEquals(listOf("-f", "best"), YtDlpCommandBuilder.splitCommandLine("youtube-dl -f best"))
    }

    @Test
    fun `a backslash escapes the next character`() {
        assertEquals(listOf("a b"), YtDlpCommandBuilder.splitCommandLine("""a\ b"""))
    }

    @Test
    fun `an empty or comment-only template fails the plan with a readable message`() {
        listOf("", "   \n\t", "# only a comment\n\n").forEach { template ->
            val result = YtDlpCommandBuilder.customCommandPlan("https://example.com/v", template, env)

            assertTrue(result.isFailure)
            assertEquals(
                "The custom command template is empty. Edit it in Settings > Custom command.",
                result.exceptionOrNull()?.message,
            )
        }
    }

    @Test
    fun `the plan appends staging, temporary paths and the cache`() {
        val args = YtDlpCommandBuilder
            .customCommandPlan("https://example.com/v", "-f bv*+ba/b", env)
            .getOrThrow()

        assertEquals(
            listOf("-f", "bv*+ba/b", "-P", "/stage", "-P", "temp:/tmp", "--cache-dir", "/ytcache"),
            args,
        )
    }

    @Test
    fun `a template with its own path option keeps it and still gets the temporary path`() {
        val explicit = YtDlpCommandBuilder
            .customCommandPlan("https://example.com/v", "-P /custom -f best", env)
            .getOrThrow()

        assertFalse("/stage" in explicit)
        assertEquals(listOf("/custom", "temp:/tmp"), explicit.valuesAfter("-P"))
        assertEquals("/ytcache", explicit[explicit.indexOf("--cache-dir") + 1])

        val longForm = YtDlpCommandBuilder
            .customCommandPlan("https://example.com/v", "--paths=/custom -f best", env)
            .getOrThrow()

        assertFalse("/stage" in longForm)
        assertTrue("temp:/tmp" in longForm)
    }

    private fun List<String>.valuesAfter(flag: String): List<String> =
        withIndex().filter { it.value == flag }.mapNotNull { getOrNull(it.index + 1) }
}
