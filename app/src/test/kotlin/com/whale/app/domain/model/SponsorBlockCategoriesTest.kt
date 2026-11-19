package com.whale.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SponsorBlockCategoriesTest {
    private val all = SponsorBlockCategory.entries.toSet()

    @Test
    fun `default means everything except filler`() {
        assertEquals(all - SponsorBlockCategory.Filler, SponsorBlockCategories.parse("default"))
    }

    @Test
    fun `all and exclusions follow yt-dlp`() {
        assertEquals(all, SponsorBlockCategories.parse("all"))
        assertEquals(all - SponsorBlockCategory.Preview, SponsorBlockCategories.parse("all,-preview"))
    }

    @Test
    fun `explicit lists ignore unknown words and spaces`() {
        assertEquals(
            setOf(SponsorBlockCategory.Sponsor, SponsorBlockCategory.Intro),
            SponsorBlockCategories.parse(" sponsor , intro, bogus "),
        )
    }

    @Test
    fun `empty or unusable input falls back to the default`() {
        assertEquals(SponsorBlockCategories.DEFAULT, SponsorBlockCategories.parse(""))
        assertEquals(SponsorBlockCategories.DEFAULT, SponsorBlockCategories.parse("bogus"))
        assertEquals(SponsorBlockCategories.DEFAULT, SponsorBlockCategories.parse("sponsor,-sponsor"))
    }

    @Test
    fun `storing the default keeps the word default`() {
        assertEquals("default", SponsorBlockCategories.toValue(SponsorBlockCategories.DEFAULT))
        assertEquals("default", SponsorBlockCategories.toValue(emptySet()))
    }

    @Test
    fun `storing a custom set writes ids in a stable order`() {
        val value = SponsorBlockCategories.toValue(setOf(SponsorBlockCategory.Outro, SponsorBlockCategory.Sponsor))
        assertEquals("sponsor,outro", value)
        assertEquals(setOf(SponsorBlockCategory.Outro, SponsorBlockCategory.Sponsor), SponsorBlockCategories.parse(value))
    }
}
