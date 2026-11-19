package com.whale.app.domain.model

/** Cleans up what the user typed or pasted into the link field. */
object UrlInput {
    private val HAS_SCHEME = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN = Regex("^(www\\.)?[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}(/\\S*)?$", RegexOption.IGNORE_CASE)

    /** Trims, and adds https:// to links pasted without a scheme such as "youtu.be/abc". */
    fun normalize(raw: String): String {
        val text = raw.trim()
        return if (!HAS_SCHEME.matches(text) && BARE_DOMAIN.matches(text)) "https://$text" else text
    }

    fun isValid(raw: String): Boolean = HAS_SCHEME.matches(normalize(raw))
}
