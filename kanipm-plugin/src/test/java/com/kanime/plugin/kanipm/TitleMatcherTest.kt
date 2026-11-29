package com.kanime.plugin.kanipm

import com.kanime.plugin.kanipm.models.AnipmSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleMatcherTest {

    @Test
    fun buildSearchQueries_generatesSeasonAndColonVariants() {
        val queries = TitleMatcher.buildSearchQueries("Jujutsu Kaisen Season 2: Shibuya Incident", limit = 12)
        assertTrue(queries.contains("Jujutsu Kaisen Season 2: Shibuya Incident"))
        assertTrue(queries.any { it.contains("2nd Season", ignoreCase = true) })
        assertTrue(queries.any { it.equals("Jujutsu Kaisen Season 2", ignoreCase = true) })
    }

    @Test
    fun pickBestMatch_rejectsWrongSeasonAndSpinoffs() {
        val s1 = AnipmSearchResult(
            id = "1631",
            source = "settlar",
            slug = "attack-on-titan-bgaoa",
            title = "Attack on Titan",
            episodeCount = 25,
            subCount = 25
        )
        val juniorHigh = AnipmSearchResult(
            id = "2916",
            source = "settlar",
            slug = "attack-on-titan-junior-high-fct6w",
            title = "Attack on Titan: Junior High",
            episodeCount = 12,
            subCount = 12
        )
        val s2 = AnipmSearchResult(
            id = "1385",
            source = "settlar",
            slug = "attack-on-titan-season-2-0rtbh",
            title = "Attack on Titan Season 2",
            episodeCount = 12,
            subCount = 12
        )

        val match1 = TitleMatcher.pickBestMatch("Attack on Titan", listOf(juniorHigh, s2, s1))
        assertNotNull(match1)
        assertEquals("1631", match1!!.id)

        val match2 = TitleMatcher.pickBestMatch("Attack on Titan 2nd Season", listOf(s1, juniorHigh, s2))
        assertNotNull(match2)
        assertEquals("1385", match2!!.id)

        val noMovieMatch = TitleMatcher.pickBestMatch("Attack on Titan Movie", listOf(s1, s2))
        assertNull(noMovieMatch)
    }

    @Test
    fun pickBestMatch_usesProviderTitlesAndPrefersPopulatedEntries() {
        val emptyAlias = AnipmSearchResult(
            id = "9999",
            source = "settlar",
            slug = "frieren-empty",
            title = "Frieren: Beyond Journey’s End",
            episodeCount = 0,
            subCount = 0,
            dubCount = 0
        )
        val populated = AnipmSearchResult(
            id = "6351",
            source = "settlar",
            slug = "frieren-beyond-journey-s-end-c6fbj",
            title = "Frieren: Beyond Journey’s End",
            nativeTitle = "葬送のフリーレン",
            episodeCount = 28,
            subCount = 28,
            dubCount = 28,
            providerTitles = listOf("Sousou no Frieren", "Frieren at the Funeral")
        )

        val match = TitleMatcher.pickBestMatch("Sousou no Frieren", listOf(emptyAlias, populated))
        assertNotNull(match)
        assertEquals("6351", match!!.id)
    }
}
