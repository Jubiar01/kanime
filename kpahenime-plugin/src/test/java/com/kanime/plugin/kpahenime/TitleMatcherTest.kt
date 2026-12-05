package com.kanime.plugin.kpahenime

import com.kanime.plugin.kpahenime.models.PahenimeSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleMatcherTest {

    @Test
    fun buildSearchQueries_generatesSeasonPartAndColonVariants() {
        val queries = TitleMatcher.buildSearchQueries("Jujutsu Kaisen Season 2: Shibuya Incident", limit = 20)
        assertTrue(queries.contains("Jujutsu Kaisen Season 2: Shibuya Incident"))
        assertTrue(queries.any { it.contains("2nd Season", ignoreCase = true) })
        assertTrue(queries.any { it.equals("Jujutsu Kaisen Season 2", ignoreCase = true) })
    }

    @Test
    fun pickBestMatch_rejectsWrongSeasonAndSpinoffs() {
        val s1 = PahenimeSearchResult(
            id = "uuid-s1",
            title = "Attack on Titan",
            episodeCount = 25
        )
        val juniorHigh = PahenimeSearchResult(
            id = "uuid-jh",
            title = "Attack on Titan: Junior High",
            episodeCount = 12
        )
        val s2 = PahenimeSearchResult(
            id = "uuid-s2",
            title = "Attack on Titan Season 2",
            episodeCount = 12
        )

        val match1 = TitleMatcher.pickBestMatch("Attack on Titan", listOf(juniorHigh, s2, s1))
        assertNotNull(match1)
        assertEquals("uuid-s1", match1!!.id)

        val match2 = TitleMatcher.pickBestMatch("Attack on Titan 2nd Season", listOf(s1, juniorHigh, s2))
        assertNotNull(match2)
        assertEquals("uuid-s2", match2!!.id)

        assertNull(TitleMatcher.pickBestMatch("Attack on Titan Movie", listOf(s1, s2)))
    }

    @Test
    fun pickBestMatch_resolvesAliasesFinalSeriesAndYearDisambiguatedEntries() {
        val fairy2009 = PahenimeSearchResult(
            id = "uuid-2009",
            title = "Fairy Tail",
            year = 2009,
            episodeCount = 175
        )
        val fairyFinal = PahenimeSearchResult(
            id = "uuid-2018",
            title = "Fairy Tail Final Series",
            englishTitle = "Fairy Tail Final Season",
            nativeTitle = "FAIRY TAIL ファイナルシリーズ",
            romajiTitle = "FAIRY TAIL (2018)",
            year = 2018,
            episodeCount = 51
        )
        val candidates = listOf(fairy2009, fairyFinal)

        for (query in listOf(
            "Fairy Tail: Final Series",
            "Fairy Tail Final Season",
            "FAIRY TAIL (2018)",
            "FAIRY TAIL ファイナルシリーズ"
        )) {
            val match = TitleMatcher.pickBestMatch(query, candidates)
            assertNotNull("Expected match for $query", match)
            assertEquals("uuid-2018", match!!.id)
        }

        val base = TitleMatcher.pickBestMatch("Fairy Tail", candidates)
        assertNotNull(base)
        assertEquals("uuid-2009", base!!.id)
    }
}
