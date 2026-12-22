package com.kanime.app.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.RemovedHistorySnapshot
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.Episode
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.EpisodeActionsSheet
import com.kanime.app.ui.components.EpisodeSpoilers
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.player.KanimePlayerUiState
import com.kanime.app.ui.player.KanimePortraitPlayerScreen
import com.kanime.app.ui.player.PlayerEpisodeUiItem
import com.kanime.app.ui.screens.DetailScreenArgs
import com.kanime.app.ui.screens.DetailScreenContent
import com.kanime.app.ui.screens.SourceAvailabilityState
import com.kanime.app.ui.screens.WatchlistScreenContent
import com.kanime.app.ui.screens.computeResumeTarget
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.viewmodel.LibraryTab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1000dp")
class EpisodeActionsTest {
    @get:Rule val compose = createComposeRule()
    private val first = Episode("a", 1, "First chapter", "24m", "")
    private val second = Episode("b", 2, "Next chapter", "24m", "")
    private val anime = AnimeRepository.sampleAnimes.first().copy(
        id = "episode-actions", episodeList = listOf(first, second)
    )

    @Before
    @After
    fun resetHistory() {
        WatchHistoryStore.clearHistory()
    }

    @Test
    fun detailLongPressChangesOnlyTheChosenEpisodeAndTapStillPlays() {
        var played: Episode? = null
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                val allProgress by WatchHistoryStore.episodeProgressFlow.collectAsState()
                DetailScreenContent(
                    DetailScreenArgs(
                        anime = anime, displayEpisodes = anime.episodeList,
                        isInWatchlist = false, isLoadingDetails = false, isLoadingExtras = false,
                        extras = AnimeExtras(), selectedTab = 0, onSelectTab = {},
                        sourceAvailability = SourceAvailabilityState.Available("Test", 2),
                        activeSourceShortName = "Test", availablePlugins = emptyList(), activeSourceId = "",
                        showSourceSheet = false, onShowSourceSheet = {}, showCharacterSheet = false,
                        isLoadingCharacter = false, selectedCharacter = null, selectedCharacterPictures = emptyList(),
                        onBackClick = {}, onRefresh = {}, onToggleWatchlist = {}, onPlayEpisode = { played = it },
                        onSwitchPlugin = {}, onOpenCharacter = {}, onCloseCharacter = {},
                        onOpenAnimeByMalId = { _, _, _ -> }, onOpenExternalUrl = {},
                        episodeProgress = WatchHistoryStore.progressByEpisode(allProgress, anime.id)
                    )
                )
            }
        }
        compose.onNodeWithText(first.title).performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Copy episode info").assertExists()
        compose.onNodeWithText("Mark as completed").performClick()
        compose.onNodeWithContentDescription("Watched").assertExists()
        assertEquals(null, played)
        val progress = WatchHistoryStore.progressByEpisode(WatchHistoryStore.episodeProgressFlow.value, anime.id)
        assertEquals(setOf(1), progress.keys)
        val entry = WatchHistoryStore.historyFlow.value.single()
        assertEquals(first.title, entry.episodeTitle)
        assertTrue(entry.isNearlyFinished)
        assertEquals(second, computeResumeTarget(anime.episodeList, progress, entry.episodeNumber)?.episode)
        compose.onNodeWithText(first.title).performTouchInput { longClick() }
        compose.onNodeWithText("Mark as unwatched").performClick()
        compose.onNodeWithContentDescription("Watched").assertDoesNotExist()
        assertTrue(WatchHistoryStore.historyFlow.value.isEmpty())
        compose.onNodeWithText(first.title).performClick()
        assertEquals(first, played)
    }

    @Test
    fun openingDetailsRecoversMarksSavedBeforeLibraryIntegration() {
        val keys = setOf(WatchHistoryStore.positionKey(anime.id, second.episodeNumber))
        WatchHistoryStore.restoreHistory(RemovedHistorySnapshot(emptyList(), emptyMap(), keys))
        assertTrue(WatchHistoryStore.historyFlow.value.isEmpty())
        WatchHistoryStore.recoverMissingHistory(anime, anime.episodeList)
        WatchHistoryStore.recoverMissingHistory(anime, anime.episodeList)
        val saved = WatchHistoryStore.encodeHistory(WatchHistoryStore.historyFlow.value)
        val recovered = WatchHistoryStore.decodeHistory(saved).single()
        assertEquals(second.episodeNumber, recovered.episodeNumber)
        assertEquals(second.title, recovered.episodeTitle)
        assertTrue(recovered.manuallyCompleted)
        WatchHistoryStore.removeHistoryItem(anime.id)
        WatchHistoryStore.recoverMissingHistory(anime, anime.episodeList)
        assertTrue(WatchHistoryStore.historyFlow.value.isEmpty())
    }

    @Test
    fun libraryShowsManualCompletionsAndKeepsTheOtherEpisodesResumePoint() {
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                val history by WatchHistoryStore.historyFlow.collectAsState()
                WatchlistScreenContent(
                    watchlistAnime = emptyList(), historyItems = history, selectedTab = LibraryTab.HISTORY,
                    onOpenAnime = {}, onResumeHistory = {}, onRemoveHistory = {}, onClearHistory = {},
                    onNavigateExplore = {}, onNavigateHome = {}
                )
            }
        }
        compose.runOnIdle { WatchHistoryStore.setEpisodeCompleted(anime, first, true) }
        compose.onNodeWithText(anime.title).assertExists()
        compose.onNodeWithText("Completed · Ep 1", substring = true).assertExists()
        compose.runOnIdle { WatchHistoryStore.setEpisodeCompleted(anime, second, true) }
        compose.onNodeWithText("Completed · Ep 1–2", substring = true).assertExists()
        compose.runOnIdle { WatchHistoryStore.setEpisodeCompleted(anime, second, false) }
        assertEquals(1, WatchHistoryStore.historyFlow.value.single().episodeNumber)
        compose.runOnIdle {
            WatchHistoryStore.recordProgress(anime, first, 90_000, 1_440_000, isPlaybackStart = true)
            WatchHistoryStore.setEpisodeCompleted(anime, second, true)
        }
        compose.onNodeWithText("01:30 / 24:00", substring = true).assertExists()
        compose.onNodeWithText("Completed · Ep 1–2").assertExists()
        assertEquals(90_000L, WatchHistoryStore.historyFlow.value.single().positionMs)
        assertEquals(90_000L, WatchHistoryStore.getResumePositionMs(anime.id, 1))
    }

    @Test
    fun hiddenTitleIsExcludedFromMenuAndClipboard() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalEpisodeSpoilers provides EpisodeSpoilers(enabled = true)) {
                    EpisodeActionsSheet(
                        animeId = anime.id, animeTitle = anime.title, number = 2, title = second.title,
                        progress = null, onSetCompleted = {}, onDismiss = {}, onPlayback = {}
                    )
                }
            }
        }
        compose.onNodeWithText(second.title).assertDoesNotExist()
        compose.onNodeWithText("Reveal").assertExists()
        compose.onNodeWithText("Copy episode info").performClick()
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        assertEquals("${anime.title} · Episode 2", clip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun playerLongPressDoesNotSwitchOrPauseAndSurvivesFinalSave() {
        val ep = PlayerEpisodeUiItem("a", 1, first.title, "24m", "", "")
        WatchHistoryStore.recordProgress(anime, first, 90_000, 1_440_000, isPlaybackStart = true)
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                KanimePortraitPlayerScreen(
                    state = KanimePlayerUiState(
                        animeId = anime.id, animeTitle = anime.title, animePosterUrl = "", rating = "",
                        currentEpisode = ep, episodes = listOf(ep), isPlaying = true, showControls = false,
                        currentPositionMs = 90_000, durationMs = 1_440_000
                    ),
                    videoSurface = {}, onBack = {}, onCastClick = {}, onSettingsClick = {},
                    onFullscreenClick = {}, onToggleControls = {}, onPlayPauseToggle = { error("Paused") },
                    onRewind10 = {}, onForward10 = {}, onSeekTo = {}, onQualityClick = {},
                    onSubtitlesClick = {}, onSpeedClick = {}, onNextEpisodeClick = {},
                    onEpisodeSelect = { error("Selected episode") },
                    onEpisodeCompletionChange = { number, completed ->
                        WatchHistoryStore.setEpisodeCompleted(anime, anime.episodeList.single { it.episodeNumber == number }, completed)
                    }
                )
            }
        }
        compose.onNodeWithContentDescription("Play episode 1").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Clear progress").assertExists()
        compose.onNodeWithText("Mark as completed").performClick()
        compose.runOnIdle { WatchHistoryStore.recordProgress(anime, first, 100_000, 1_440_000) }
        compose.onNodeWithContentDescription("Watched").assertExists()
        assertEquals(0L, WatchHistoryStore.getResumePositionMs(anime.id, 1))
        val history = WatchHistoryStore.encodeHistory(WatchHistoryStore.historyFlow.value)
        assertTrue(WatchHistoryStore.decodeHistory(history).single().isNearlyFinished)
        compose.runOnIdle {
            WatchHistoryStore.recordProgress(anime, first, 0, 0, isPlaybackStart = true)
            WatchHistoryStore.recordProgress(anime, first, 60_000, 1_440_000)
        }
        assertEquals(60_000L, WatchHistoryStore.getResumePositionMs(anime.id, 1))
        compose.onNodeWithContentDescription("Play episode 1").performTouchInput { longClick() }
        compose.onNodeWithText("Clear progress").performClick()
        compose.runOnIdle { WatchHistoryStore.recordProgress(anime, first, 61_000, 1_440_000) }
        assertEquals(0L, WatchHistoryStore.getResumePositionMs(anime.id, 1))
        assertTrue(WatchHistoryStore.historyFlow.value.isEmpty())
    }
}
