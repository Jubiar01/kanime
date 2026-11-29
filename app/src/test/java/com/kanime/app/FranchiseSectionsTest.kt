package com.kanime.app

import com.kanime.app.data.api.AniListApi
import com.kanime.app.data.api.AnimeCatalogService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FranchiseSectionsTest {

    private fun entry(
        anilistId: Int,
        malId: Int,
        title: String,
        format: String,
        year: Int?
    ) = AniListApi.AniListFranchiseEntry(
        anilistId = anilistId,
        malId = malId,
        title = title,
        cover = "https://example.com/$malId.jpg",
        format = format,
        episodes = if (format == "MOVIE") 1 else 24,
        year = year
    )

    @Test
    fun buildFranchiseSectionsIncludesSeasonsAndSideStoryMovies() {
        val s1 = entry(1, 6702, "Fairy Tail", "TV", 2009)
        val s2 = entry(2, 22043, "Fairy Tail Series 2", "TV", 2014)
        val m1 = entry(10, 12049, "Fairy Tail: Phoenix Priestess", "MOVIE", 2012)
        val m2 = entry(11, 30778, "Fairy Tail: Dragon Cry", "MOVIE", 2017)

        val sections = AnimeCatalogService.buildFranchiseSections(
            currentMalId = 6702,
            franchise = AniListApi.AniListFranchiseResult(
                chain = listOf(s1, s2),
                movies = listOf(m1, m2, m1)
            )
        )

        assertEquals(listOf("Season 1", "Season 2"), sections.seasons.map { it.label })
        assertTrue(sections.seasons.first().isCurrent)
        assertEquals(2, sections.movies.size)
        assertEquals(listOf(12049, 30778), sections.movies.map { it.malId })
        assertEquals("Fairy Tail: Phoenix Priestess", sections.movies[0].label)
        assertFalse(sections.movies[0].isCurrent)
    }

    @Test
    fun buildFranchiseSectionsShowsSingleRelatedMovieForOneSeasonSeries() {
        val tv = entry(100, 44511, "Chainsaw Man", "TV", 2022)
        val movie = entry(101, 57555, "Chainsaw Man – The Movie: Reze Arc", "MOVIE", 2025)

        val sections = AnimeCatalogService.buildFranchiseSections(
            currentMalId = 44511,
            franchise = AniListApi.AniListFranchiseResult(
                chain = listOf(tv),
                movies = listOf(movie)
            )
        )

        assertTrue(sections.seasons.isEmpty())
        assertEquals(1, sections.movies.size)
        assertEquals(57555, sections.movies.single().malId)
        assertFalse(sections.movies.single().isCurrent)
    }

    @Test
    fun buildFranchiseSectionsHidesRedundantSingleSelfMovieAndMarksCurrentInMultiMovie() {
        val standalone = entry(200, 32281, "Your Name.", "MOVIE", 2016)
        val standaloneSections = AnimeCatalogService.buildFranchiseSections(
            currentMalId = 32281,
            franchise = AniListApi.AniListFranchiseResult(
                chain = listOf(standalone),
                movies = listOf(standalone)
            )
        )
        assertTrue(standaloneSections.movies.isEmpty())

        val kizu1 = entry(301, 9260, "Kizumonogatari Part 1", "MOVIE", 2016)
        val kizu2 = entry(302, 31757, "Kizumonogatari Part 2", "MOVIE", 2016)
        val kizuSections = AnimeCatalogService.buildFranchiseSections(
            currentMalId = 9260,
            franchise = AniListApi.AniListFranchiseResult(
                chain = listOf(kizu1, kizu2),
                movies = listOf(kizu1, kizu2)
            )
        )
        assertEquals(2, kizuSections.movies.size)
        assertTrue(kizuSections.movies[0].isCurrent)
        assertFalse(kizuSections.movies[1].isCurrent)
    }
}
