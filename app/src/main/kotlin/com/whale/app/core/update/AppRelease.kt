package com.whale.app.core.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A newer version of whale. [url] is the APK for this device, or the release page when none fits. */
data class AppUpdate(val version: String, val notes: String, val url: String)

/** The parts whale reads of GitHub's "latest release" answer. */
@Serializable
data class AppRelease(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val pageUrl: String,
    @SerialName("body") val notes: String? = null,
    val assets: List<Asset> = emptyList(),
) {
    @Serializable
    data class Asset(val name: String, @SerialName("browser_download_url") val url: String)

    /** This release as an update of [current], or `null` when it is not newer. */
    fun asUpdateOf(current: String, abis: List<String>): AppUpdate? {
        val latest = requireNotNull(SemVer.parse(tag)) { "Not a version: $tag" }
        val installed = requireNotNull(SemVer.parse(current)) { "Not a version: $current" }
        if (latest <= installed) return null
        return AppUpdate(tag.trim().removePrefix("v"), summarizeNotes(notes.orEmpty()), downloadUrl(abis))
    }

    /** The device's own ABI first, then the universal APK, then the slower ABIs it also runs. */
    fun downloadUrl(abis: List<String>): String {
        val names = (abis.take(1) + "universal" + abis.drop(1)).flatMap { abi -> APK_PREFIXES.map { "$it-$abi-release.apk" } }
        val apk = names.firstNotNullOfOrNull { name -> assets.find { it.name.equals(name, ignoreCase = true) && isOwnRelease(it.url) } }
        return apk?.url ?: pageUrl.takeIf(::isOwnRelease) ?: "${RELEASES_URL}latest"
    }

    companion object {
        /** Links from the answer are opened only when they lead here. */
        private const val RELEASES_URL = "https://github.com/TDeepVision/whale/releases/"

        /** Releases up to 1.0.0 were first published as `app-…`. */
        private val APK_PREFIXES = listOf("Whale", "app")
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        /** Throws [IllegalArgumentException] when [text] is not a release. */
        fun parse(text: String): AppRelease = json.decodeFromString(text)

        private fun isOwnRelease(url: String) = url.startsWith(RELEASES_URL)
    }
}

private const val MAX_NOTE_LINES = 8
private const val MAX_NOTE_LENGTH = 600
private val LINK = Regex("""\[([^\]]*)]\([^)]*\)""")
private val HEADING = Regex("^#+\\s*")
private val BULLET = Regex("^[-*+]\\s+")

/** The first lines of the Markdown [notes] as plain text, without tables and code blocks. */
internal fun summarizeNotes(notes: String): String {
    var inCode = false
    val lines = notes.lineSequence().map { it.trim() }.filter { line ->
        val fence = line.startsWith("```")
        if (fence) inCode = !inCode
        !fence && !inCode && line.isNotEmpty() && !line.startsWith("|")
    }.map { line ->
        line.replace(LINK, "$1").replace(HEADING, "").replace(BULLET, "• ").replace("**", "").replace("`", "")
    }.toList()
    val text = lines.take(MAX_NOTE_LINES).joinToString("\n")
    return when {
        text.length > MAX_NOTE_LENGTH -> text.take(MAX_NOTE_LENGTH).trimEnd() + "…"
        lines.size > MAX_NOTE_LINES -> "$text\n…"
        else -> text
    }
}
