package com.whale.app.domain.model

/** SponsorBlock segment types yt-dlp can cut out of a video (`--sponsorblock-remove`). */
enum class SponsorBlockCategory(val id: String) {
    Sponsor("sponsor"),
    Intro("intro"),
    Outro("outro"),
    SelfPromo("selfpromo"),
    Preview("preview"),
    Filler("filler"),
    Interaction("interaction"),
    MusicOffTopic("music_offtopic"),
    Hook("hook"),
}

object SponsorBlockCategories {
    /** yt-dlp's "default": every removable category except filler. */
    val DEFAULT: Set<SponsorBlockCategory> = SponsorBlockCategory.entries.toSet() - SponsorBlockCategory.Filler

    /**
     * Reads a stored value such as "default", "all" or "sponsor,intro". Unknown words and
     * exclusions ("-filler") are handled the way yt-dlp does. An empty result falls back to the default.
     */
    fun parse(value: String): Set<SponsorBlockCategory> {
        val selected = linkedSetOf<SponsorBlockCategory>()
        value.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach { token ->
            val exclude = token.startsWith("-")
            val word = token.removePrefix("-")
            val affected = when (word) {
                "all" -> SponsorBlockCategory.entries.toSet()
                "default" -> DEFAULT
                else -> SponsorBlockCategory.entries.filter { it.id == word }.toSet()
            }
            if (exclude) selected -= affected else selected += affected
        }
        return selected.ifEmpty { DEFAULT }
    }

    /** The value to store: "default" when it matches yt-dlp's default, otherwise an explicit list. */
    fun toValue(categories: Set<SponsorBlockCategory>): String = when {
        categories.isEmpty() || categories == DEFAULT -> DownloadSettings.DEFAULT_SPONSORBLOCK_CATEGORIES
        else -> SponsorBlockCategory.entries.filter { it in categories }.joinToString(",") { it.id }
    }
}
