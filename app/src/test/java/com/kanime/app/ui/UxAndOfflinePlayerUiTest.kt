package com.kanime.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.Episode
import com.kanime.app.data.model.ExploreSort
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.player.PlayerStreamsSheetContent
import com.kanime.app.ui.screens.DetailScreenArgs
import com.kanime.app.ui.screens.DetailScreenContent
import com.kanime.app.ui.screens.ExploreScreenContent
import com.kanime.app.ui.screens.HomeScreenContent
import com.kanime.app.ui.screens.SourceAvailabilityState
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeWindowHeightSizeClass
import com.kanime.app.ui.theme.KanimeWindowSize
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class UxAndOfflinePlayerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val phoneWindowSize = KanimeWindowSize(
        widthSizeClass = KanimeWindowWidthSizeClass.Compact,
        heightSizeClass = KanimeWindowHeightSizeClass.Medium,
        screenWidthDp = 411,
        screenHeightDp = 891,
        isLandscape = false,
    )

    private val tabletWindowSize = KanimeWindowSize(
        widthSizeClass = KanimeWindowWidthSizeClass.Expanded,
        heightSizeClass = KanimeWindowHeightSizeClass.Medium,
        screenWidthDp = 1024,
        screenHeightDp = 768,
        isLandscape = true,
    )

    @Test
    fun homeOfflineEmptyStateShowsDownloadsAction() {
        var downloadsClicked = false

        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides phoneWindowSize) {
                    HomeScreenContent(
                        trending = emptyList(),
                        topAiring = emptyList(),
                        seasonal = emptyList(),
                        watchlistIds = emptySet(),
                        watchHistory = emptyList(),
                        isLoading = false,
                        isOfflineFallback = true,
                        onOpenAnime = {},
                        onToggleWatchlist = {},
                        onSeeAllClick = {},
                        onOpenDownloads = { downloadsClicked = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Unable to load anime").assertIsDisplayed()
        composeRule.onNodeWithText("Downloads").performClick()
        assertTrue(downloadsClicked)
    }

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-mdpi")
    fun homeWithFeedAndWatchHistoryDisplaysContinueWatchingSection() {
        val sample = AnimeRepository.sampleAnimes.first()
        val history = listOf(
            WatchHistoryEntry(
                anime = sample,
                episodeNumber = 1,
                episodeTitle = "Ep 1",
                episodeThumbnail = sample.coverUrl,
                positionMs = 120_000L,
                durationMs = 1_440_000L,
                watchedAtMs = System.currentTimeMillis(),
            )
        )

        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides phoneWindowSize) {
                    HomeScreenContent(
                        trending = listOf(sample),
                        topAiring = listOf(sample),
                        seasonal = listOf(sample),
                        watchlistIds = emptySet(),
                        watchHistory = history,
                        isLoading = false,
                        isOfflineFallback = true,
                        onOpenAnime = {},
                        onToggleWatchlist = {},
                        onSeeAllClick = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Offline — showing cached catalog").assertIsDisplayed()
        composeRule.onNodeWithText("Continue Watching").assertIsDisplayed()
    }

    @Test
    fun exploreSortDropdownUpdatesSortSelection() {
        var selectedSort = ExploreSort.POPULAR
        val sample = AnimeRepository.sampleAnimes.take(2)

        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides phoneWindowSize) {
                    ExploreScreenContent(
                        searchQuery = "",
                        selectedGenre = "All",
                        selectedStatus = "All",
                        genres = listOf("All", "Action"),
                        displayList = sample,
                        isLoading = false,
                        onQueryChange = {},
                        onSelectGenre = {},
                        onSelectStatus = {},
                        onOpenAnime = {},
                        selectedSort = selectedSort,
                        onSelectSort = { selectedSort = it },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Popular").performClick()
        composeRule.onNodeWithText("Top Rated").performClick()
        assertEquals(ExploreSort.TOP_RATED, selectedSort)
    }

    @Test
    fun detailOfflineDownloadsBannerAndOfflineStreamsSheetHideOnlineNoise() {
        val sample = AnimeRepository.sampleAnimes.first()
        val downloadedOnlyEps = listOf(
            Episode(id = "d1", episodeNumber = 3, title = "Offline Ep 3", duration = "24m", thumbnail = sample.coverUrl),
            Episode(id = "d2", episodeNumber = 5, title = "Offline Ep 5", duration = "24m", thumbnail = sample.coverUrl),
        )
        var viewAllClicked = false

        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides tabletWindowSize) {
                    Box(modifier = Modifier.size(width = 1024.dp, height = 768.dp)) {
                        DetailScreenContent(
                            DetailScreenArgs(
                                anime = sample.copy(episodeList = downloadedOnlyEps),
                                displayEpisodes = downloadedOnlyEps,
                                isInWatchlist = false,
                                isLoadingDetails = false,
                                isLoadingExtras = false,
                                extras = AnimeExtras(),
                                selectedTab = 0,
                                onSelectTab = {},
                                sourceAvailability = SourceAvailabilityState.Available("Offline downloads", downloadedOnlyEps.size),
                                activeSourceShortName = "Offline",
                                availablePlugins = emptyList<AnimeSourcePlugin>(),
                                activeSourceId = "",
                                showSourceSheet = false,
                                onShowSourceSheet = {},
                                showCharacterSheet = false,
                                isLoadingCharacter = false,
                                selectedCharacter = null,
                                selectedCharacterPictures = emptyList(),
                                onBackClick = {},
                                onRefresh = {},
                                onToggleWatchlist = {},
                                onPlayEpisode = {},
                                onSwitchPlugin = {},
                                onOpenCharacter = {},
                                onCloseCharacter = {},
                                onOpenAnimeByMalId = { _, _, _ -> },
                                onOpenExternalUrl = {},
                                isOfflineDownloadsOnly = true,
                                onViewAllEpisodes = { viewAllClicked = true },
                            )
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Offline downloads").assertIsDisplayed()
        composeRule.onNodeWithText("Showing 2 downloaded episode(s) on this device").assertIsDisplayed()
        composeRule.onNodeWithText("Download all episodes").assertDoesNotExist()
        composeRule.onNodeWithText("All episodes").performClick()
        assertTrue(viewAllClicked)
    }

    @Test
    fun playerStreamsSheetInOfflineModeShowsStorageCardInsteadOfPlaceholderServers() {
        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                PlayerStreamsSheetContent(
                    autoSelectStream = true,
                    onAutoSelectStreamChange = {},
                    availableServers = emptyList(),
                    selectedServer = null,
                    selectedAudioType = "sub",
                    activeVideoShortLabel = "1080p",
                    onSelectServer = {},
                    isOfflinePlayback = true,
                )
            }
        }

        composeRule.onNodeWithText("Playing from offline storage").assertIsDisplayed()
        composeRule.onNodeWithText("Cached on device · 1080p").assertIsDisplayed()
        composeRule.onNodeWithText("Auto select stream").assertDoesNotExist()
        composeRule.onNodeWithText("HD-1").assertDoesNotExist()
        composeRule.onNodeWithText("Vidstream-2").assertDoesNotExist()
    }
}
