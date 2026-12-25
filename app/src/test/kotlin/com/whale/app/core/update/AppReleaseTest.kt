package com.whale.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseTest {
    private val base = "https://github.com/TDeepVision/whale/releases"
    private val allAbis = listOf("arm64-v8a", "armeabi-v7a", "universal", "x86", "x86_64")
    private val arm64Phone = listOf("arm64-v8a", "armeabi-v7a", "armeabi")

    private fun release(vararg names: String, page: String = "$base/tag/v1.0.1") =
        AppRelease("v1.0.1", page, assets = names.map { AppRelease.Asset(it, "$base/download/v1.0.1/$it") })

    private fun AppRelease.pick(vararg abis: String) = downloadUrl(abis.toList()).substringAfterLast('/')

    @Test
    fun `GitHub's answer is read`() {
        val release = AppRelease.parse(
            """{"url":"https://api.github.com/x","html_url":"$base/tag/v1.0.1","id":1,"author":{"login":"TDeepVision"},
               "tag_name":"v1.0.1","name":"Whale v1.0.1","draft":false,"prerelease":false,"body":"**Fixes**\r\n- One",
               "assets":[{"id":2,"name":"Whale-arm64-v8a-release.apk","label":null,"state":"uploaded","size":68120405,
               "digest":"sha256:ab","browser_download_url":"$base/download/v1.0.1/Whale-arm64-v8a-release.apk"}]}""",
        )

        assertEquals(
            AppUpdate("1.0.1", "Fixes\n• One", "$base/download/v1.0.1/Whale-arm64-v8a-release.apk"),
            release.asUpdateOf("1.0.0", arm64Phone),
        )
    }

    @Test
    fun `a release without notes and files leads to its page`() {
        val release = AppRelease.parse("""{"tag_name":"v2.0.0","html_url":"$base/tag/v2.0.0","body":null}""")

        assertEquals(AppUpdate("2.0.0", "", "$base/tag/v2.0.0"), release.asUpdateOf("1.0.0", arm64Phone))
    }

    @Test
    fun `other answers are refused`() {
        listOf("", "<html>", "[]", """{"message":"API rate limit exceeded"}""").forEach {
            assertThrows(it, IllegalArgumentException::class.java) { AppRelease.parse(it) }
        }
        assertThrows(IllegalArgumentException::class.java) { AppRelease("nightly", base).asUpdateOf("1.0.0", arm64Phone) }
    }

    @Test
    fun `only a newer release is an update`() {
        assertNull(release().asUpdateOf("1.0.1", arm64Phone))
        assertNull(release().asUpdateOf("1.1.0", arm64Phone))
        assertEquals("1.0.1", release().asUpdateOf("0.1.0", arm64Phone)?.version)
    }

    @Test
    fun `every ABI gets its own APK`() {
        for (prefix in listOf("Whale", "app")) {
            val release = release(*allAbis.map { "$prefix-$it-release.apk" }.toTypedArray())

            assertEquals("$prefix-arm64-v8a-release.apk", release.pick(*arm64Phone.toTypedArray()))
            assertEquals("$prefix-armeabi-v7a-release.apk", release.pick("armeabi-v7a", "armeabi"))
            assertEquals("$prefix-x86_64-release.apk", release.pick("x86_64", "x86", "arm64-v8a"))
            assertEquals("$prefix-x86-release.apk", release.pick("x86"))
            assertEquals("$prefix-universal-release.apk", release.pick("riscv64"))
            assertEquals("$prefix-universal-release.apk", release.pick())
        }
    }

    @Test
    fun `the new name wins over the old one, and universal over a slower ABI`() {
        assertEquals("Whale-arm64-v8a-release.apk", release("app-arm64-v8a-release.apk", "Whale-arm64-v8a-release.apk").pick("arm64-v8a"))
        assertEquals("app-arm64-v8a-release.apk", release("Whale-universal-release.apk", "app-arm64-v8a-release.apk").pick("arm64-v8a"))
        assertEquals("Whale-universal-release.apk", release("Whale-armeabi-v7a-release.apk", "Whale-universal-release.apk").pick(*arm64Phone.toTypedArray()))
        assertEquals("Whale-armeabi-v7a-release.apk", release("Whale-armeabi-v7a-release.apk").pick(*arm64Phone.toTypedArray()))
    }

    @Test
    fun `without a fitting APK the release page opens`() {
        assertEquals("$base/tag/v1.0.1", release("Whale-x86-release.apk", "sources.zip").downloadUrl(arm64Phone))
    }

    @Test
    fun `links that lead elsewhere are never opened`() {
        val name = "Whale-arm64-v8a-release.apk"
        listOf(
            "http://github.com/TDeepVision/whale/releases/download/v1.0.1/$name",
            "https://github.com.evil.example/TDeepVision/whale/releases/$name",
            "https://github.com/someone/whale/releases/download/v1.0.1/$name",
        ).forEach { url ->
            assertEquals("$base/tag/v1.0.1", release().copy(assets = listOf(AppRelease.Asset(name, url))).downloadUrl(arm64Phone))
            assertEquals("$base/latest", release(page = url).downloadUrl(arm64Phone))
        }
    }

    @Test
    fun `notes become short plain text`() {
        val notes = """
            Whale 1.1 is **faster**.

            ## Highlights
            - Uses `yt-dlp`, see [the docs](https://example.com/a).
            | X | 1.9 s |
            ```
            0123  file.apk
            ```
            * Done
        """.trimIndent()

        assertEquals("Whale 1.1 is faster.\nHighlights\n• Uses yt-dlp, see the docs.\n• Done", summarizeNotes(notes))
        assertEquals("", summarizeNotes(" \n\n"))

        val many = summarizeNotes((1..30).joinToString("\n") { "- Item $it" })
        assertTrue(many, many.endsWith("• Item 8\n…"))
        val long = summarizeNotes("x".repeat(5_000))
        assertTrue(long.length <= 601 && long.endsWith("…"))
        assertFalse(summarizeNotes("Short").endsWith("…"))
    }
}
