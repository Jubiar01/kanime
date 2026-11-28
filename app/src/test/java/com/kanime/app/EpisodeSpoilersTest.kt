package com.kanime.app

import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.Episode
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.EpisodeSpoilers
import com.kanime.app.ui.screens.toPlayerEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeSpoilersTest {
    private val anime = AnimeRepository.sampleAnimes.first()
    private val episode = Episode("plugin-id", 8, "Plot twist", "24m", "episode-still", summary = "A surprise.")

    @Test
    fun manualRevealIsScopedToTheSeriesAndEpisodeAcrossSources() {
        val visible = setOf(WatchHistoryStore.positionKey(anime.id, 8))
        val spoilers = EpisodeSpoilers(enabled = true, visibleEpisodes = visible)
        val revealed = episode.copy(id = "another-plugin-id").toPlayerEpisode(anime, "24m", spoilers)
        assertEquals(episode.title, revealed.title)
        assertEquals(episode.thumbnail, revealed.thumbnailUrl)
        assertTrue(spoilers.hides(anime.id, 9))
        val hidden = episode.toPlayerEpisode(anime.copy(id = "other-series"), "24m", spoilers)
        assertTrue(hidden.hidden)
        assertEquals("", hidden.title)
        assertEquals("", hidden.thumbnailUrl)
        assertEquals(8, hidden.number)
        assertFalse(episode.toPlayerEpisode(anime, "24m", EpisodeSpoilers()).hidden)
    }

    @Test
    fun completionSurvivesReplayAndAnOutgoingSaveCannotExposeTheNextEpisode() {
        val next = episode.copy(episodeNumber = 9)
        WatchHistoryStore.clearHistory()
        try {
            WatchHistoryStore.recordProgress(anime, episode, 120_000, 1_440_000)
            assertTrue(WatchHistoryStore.watchedEpisodeKeysFlow.value.isEmpty())
            WatchHistoryStore.recordProgress(anime, next, 0, 0)
            WatchHistoryStore.recordProgress(anime, episode, 1_440_000, 1_440_000, updateRecentHistory = false)
            assertEquals(9, WatchHistoryStore.historyFlow.value.single().episodeNumber)
            WatchHistoryStore.recordProgress(anime, episode, 5_000, 1_440_000)
            assertEquals(setOf(WatchHistoryStore.positionKey(anime.id, 8)), WatchHistoryStore.watchedEpisodeKeysFlow.value)
            assertEquals(5_000L, WatchHistoryStore.getResumePositionMs(anime.id, 8))
            WatchHistoryStore.removeHistoryItem(anime.id)
            assertTrue(WatchHistoryStore.watchedEpisodeKeysFlow.value.isEmpty())
        } finally {
            WatchHistoryStore.clearHistory()
        }
    }

    @Test
    fun startingAShortEpisodeDoesNotRevealIt() {
        assertFalse(EpisodeProgress(0, 75_000).isWatched)
        assertFalse(EpisodeProgress(1_000, 91_000).isWatched)
        assertTrue(EpisodeProgress(45_000, 45_000).isWatched)
    }
}
