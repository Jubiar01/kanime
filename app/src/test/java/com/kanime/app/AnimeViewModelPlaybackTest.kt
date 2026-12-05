package com.kanime.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.ui.viewmodel.NavTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class AnimeViewModelPlaybackTest {

    private lateinit var viewModel: AnimeViewModel

    private val animeA = Anime(
        id = "anime_a",
        title = "Anime A",
        japaneseTitle = "",
        synopsis = "Synopsis",
        score = 8.5,
        episodes = 12,
        duration = "24m",
        status = "Completed",
        season = "Spring",
        year = 2024,
        genres = listOf("Action"),
        studio = "Studio A",
        coverUrl = "",
        bannerUrl = "",
        isDetailsLoaded = true,
        episodeList = listOf(
            Episode("ep1", 1, "Episode 1", "24m", ""),
            Episode("ep2", 2, "Episode 2", "24m", "")
        )
    )

    private val animeB = animeA.copy(id = "anime_b", title = "Anime B")

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CatalogConfig.init(context)
        WatchHistoryStore.init(context)
        WatchHistoryStore.clearHistory()
        viewModel = AnimeViewModel()
    }

    @Test
    fun playEpisodeStartsInlineAndOnlyEntersFullscreenExplicitly() {
        viewModel.openAnime(animeA)
        viewModel.playEpisode(animeA, animeA.episodeList[0])

        var state = viewModel.uiState.value
        assertEquals(animeA.id, state.playingEpisode?.first?.id)
        assertEquals(1, state.playingEpisode?.second?.episodeNumber)
        assertFalse(state.isPlayerFullscreen)

        viewModel.setPlayerFullscreen(true)
        assertTrue(viewModel.uiState.value.isPlayerFullscreen)

        // Switching episodes while already in fullscreen preserves fullscreen mode
        viewModel.playEpisode(animeA, animeA.episodeList[1])
        state = viewModel.uiState.value
        assertEquals(2, state.playingEpisode?.second?.episodeNumber)
        assertTrue(state.isPlayerFullscreen)

        viewModel.setPlayerFullscreen(false)
        assertFalse(viewModel.uiState.value.isPlayerFullscreen)
        assertEquals(2, viewModel.uiState.value.playingEpisode?.second?.episodeNumber)

        viewModel.closePlayer()
        assertNull(viewModel.uiState.value.playingEpisode)
        assertFalse(viewModel.uiState.value.isPlayerFullscreen)
    }

    @Test
    fun resumeFromHistoryOpensDetailScreenInlineWithoutFullscreen() {
        val entry = WatchHistoryEntry(
            anime = animeA,
            episodeNumber = 2,
            episodeTitle = "Episode 2",
            episodeThumbnail = "",
            positionMs = 45_000L,
            durationMs = 1_440_000L,
            watchedAtMs = System.currentTimeMillis()
        )

        viewModel.resumeFromHistory(entry)
        val state = viewModel.uiState.value
        assertEquals(animeA.id, state.selectedAnime?.id)
        assertEquals(animeA.id, state.playingEpisode?.first?.id)
        assertEquals(2, state.playingEpisode?.second?.episodeNumber)
        assertEquals(45_000L, state.playingInitialPositionMs)
        assertFalse(state.isPlayerFullscreen)
    }

    @Test
    fun navigatingAwayClearsActiveInlinePlayer() {
        viewModel.openAnime(animeA)
        viewModel.playEpisode(animeA, animeA.episodeList[0])
        assertEquals(animeA.id, viewModel.uiState.value.playingEpisode?.first?.id)

        // Refreshing/re-opening the same anime keeps playback active
        viewModel.openAnime(animeA)
        assertEquals(animeA.id, viewModel.uiState.value.playingEpisode?.first?.id)

        // Opening a different anime stops the previous anime's player
        viewModel.openAnime(animeB)
        assertNull(viewModel.uiState.value.playingEpisode)
        assertFalse(viewModel.uiState.value.isPlayerFullscreen)

        viewModel.playEpisode(animeB, animeB.episodeList[0])
        viewModel.selectTab(NavTab.WATCHLIST)
        assertNull(viewModel.uiState.value.playingEpisode)
        assertFalse(viewModel.uiState.value.isPlayerFullscreen)
    }
}
