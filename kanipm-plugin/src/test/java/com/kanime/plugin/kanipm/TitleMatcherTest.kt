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

    @Test
    fun pickBestMatch_resolvesFairyTailFinalSeriesAcrossAllTitleVariantsWithoutConfusion() {
        val original2009 = AnipmSearchResult(
            id = "489",
            source = "settlar",
            slug = "fairy-tail-489",
            title = "Fairy Tail",
            year = 2009,
            episodeCount = 175,
            subCount = 175,
            dubCount = 175,
            providerTitles = listOf("Fairy Tail", "FAIRY TAIL(フェアリーテイル)")
        )
        val series2 = AnipmSearchResult(
            id = "857",
            source = "settlar",
            slug = "fairy-tail-series-2-857",
            title = "Fairy Tail Series 2",
            year = 2014,
            episodeCount = 102,
            subCount = 102,
            dubCount = 102,
            providerTitles = listOf("Fairy Tail Series 2", "Fairy Tail (2014)")
        )
        val raveOva = AnipmSearchResult(
            id = "18393",
            source = "anilist",
            slug = "18393",
            title = "FAIRY TAIL × RAVE",
            anilistId = 18393,
            year = 2013,
            episodeCount = 1,
            subCount = 1
        )
        val finalSeries = AnipmSearchResult(
            id = "313",
            source = "settlar",
            slug = "fairy-tail-final-series-313",
            title = "Fairy Tail Final Series",
            nativeTitle = "FAIRY TAIL ファイナルシリーズ",
            anilistId = 99749,
            malId = 35972,
            year = 2018,
            episodeCount = 51,
            subCount = 51,
            dubCount = 51,
            providerTitles = listOf(
                "Fairy Tail Final Series",
                "FAIRY TAIL ファイナルシリーズ",
                "Fairy Tail: Final Series",
                "Fairy Tail Final Season",
                "FAIRY TAIL (2018)"
            )
        )
        val candidates = listOf(raveOva, original2009, series2, finalSeries)

        for (query in listOf(
            "Fairy Tail: Final Series",
            "Fairy Tail Final Series",
            "Fairy Tail Final Season",
            "Fairy Tail: Final Season",
            "FAIRY TAIL (2018)",
            "FAIRY TAIL ファイナルシリーズ"
        )) {
            val match = TitleMatcher.pickBestMatch(query, candidates)
            assertNotNull("Expected match for '$query'", match)
            assertEquals("Expected Fairy Tail Final Series for '$query'", "313", match!!.id)
        }

        // Base series query must still resolve original 2009 series, not Final Series or Series 2
        val baseMatch = TitleMatcher.pickBestMatch("Fairy Tail", candidates)
        assertNotNull(baseMatch)
        assertEquals("489", baseMatch!!.id)
    }
}
