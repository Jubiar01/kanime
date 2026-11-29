package com.kanime.app

import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.screens.ExploreSearchHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreSearchHelperTest {

    @Test
    fun rankAnimeSuggestions_prioritizesPrefixAndMatchesAlternateTitles() {
        val base = AnimeRepository.sampleAnimes.first()
        val frieren = base.copy(
            id = "frieren",
            title = "Frieren: Beyond Journey's End",
            englishTitle = "Frieren: Beyond Journey's End",
            romajiTitle = "Sousou no Frieren",
            score = 9.3,
            genres = listOf("Adventure", "Drama", "Fantasy")
        )
        val bleach = base.copy(
            id = "bleach",
            title = "Bleach",
            englishTitle = "Bleach",
            romajiTitle = "Bleach",
            score = 8.1,
            genres = listOf("Action", "Adventure")
        )
        val blueLock = base.copy(
            id = "bluelock",
            title = "Blue Lock",
            englishTitle = "Blue Lock",
            romajiTitle = "Blue Lock",
            score = 8.4,
            genres = listOf("Sports")
        )
        val pool = listOf(bleach, frieren, blueLock)

        // Exact prefix on romaji should match Frieren
        val romajiMatch = ExploreSearchHelper.rankAnimeSuggestions("sousou", pool)
        assertEquals(listOf(frieren), romajiMatch)

        // Word/prefix match for "bl" includes both Bleach and Blue Lock
        val blMatches = ExploreSearchHelper.rankAnimeSuggestions("bl", pool)
        assertEquals(2, blMatches.size)
        assertTrue(blMatches.all { it.id in setOf("bleach", "bluelock") })

        // Typo "friren" still recovers Frieren via bigram similarity
        val typoMatch = ExploreSearchHelper.rankAnimeSuggestions("friren", pool)
        assertTrue("Expected typo suggestion for Frieren, got $typoMatch", typoMatch.any { it.id == "frieren" })
    }

    @Test
    fun buildQuerySuggestions_mergesRecentTitlesAndGenresWithoutDuplicates() {
        val base = AnimeRepository.sampleAnimes.first()
        val sample = base.copy(
            id = "frieren",
            title = "Frieren: Beyond Journey's End",
            englishTitle = "Frieren: Beyond Journey's End",
            genres = listOf("Fantasy", "Drama")
        )
        val suggestions = ExploreSearchHelper.buildQuerySuggestions(
            query = "fri",
            candidates = listOf(sample),
            recentSearches = listOf("Frieren episode 1", "frieren"),
            genres = listOf("All", "Action", "Fantasy")
        )

        assertTrue(suggestions.contains("Frieren episode 1"))
        assertTrue(suggestions.contains("Frieren: Beyond Journey's End"))
        assertFalse(suggestions.any { it.equals("fri", ignoreCase = true) })
        assertEquals(suggestions.map { it.lowercase() }.distinct().size, suggestions.size)
    }

    @Test
    fun findRelatedQueries_suggestsCloseTitlesWhenResultsAreEmpty() {
        val base = AnimeRepository.sampleAnimes.first()
        val solo = base.copy(
            id = "solo",
            title = "Solo Leveling",
            genres = listOf("Action", "Fantasy")
        )
        val related = ExploreSearchHelper.findRelatedQueries(
            query = "solo leveln",
            results = emptyList(),
            pool = listOf(solo)
        )
        assertTrue("Expected Solo Leveling suggestion for typo, got $related", related.contains("Solo Leveling"))
    }
}
