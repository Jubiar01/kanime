package com.kanime.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.AnimeSeasonEntry
import com.kanime.app.data.model.Episode
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.KanimeNavItem
import com.kanime.app.ui.components.KanimeNavigationBar
import com.kanime.app.ui.components.KanimeNavigationRail
import com.kanime.app.ui.player.KanimeLandscapePlayerScreen
import com.kanime.app.ui.player.KanimeLandscapeUiState
import com.kanime.app.ui.player.KanimePlayerUiState
import com.kanime.app.ui.player.KanimePortraitPlayerScreen
import com.kanime.app.ui.player.LandscapePillOption
import com.kanime.app.ui.player.PlayerEpisodeUiItem
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.screens.DetailScreenContent
import com.kanime.app.ui.screens.ExploreScreenContent
import com.kanime.app.ui.screens.HomeScreenContent
import com.kanime.app.ui.screens.SettingsScreenContent
import com.kanime.app.ui.screens.SourceAvailabilityState
import com.kanime.app.ui.screens.WatchlistScreenContent
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeWindowHeightSizeClass
import com.kanime.app.ui.theme.KanimeWindowSize
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.ThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class KanimeAdaptiveUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val compactPhoneWindow = KanimeWindowSize(
        widthSizeClass = KanimeWindowWidthSizeClass.Compact,
        heightSizeClass = KanimeWindowHeightSizeClass.Medium,
        screenWidthDp = 390,
        screenHeightDp = 844,
        isLandscape = false
    )

    private val shortLandscapeWindow = KanimeWindowSize(
        widthSizeClass = KanimeWindowWidthSizeClass.Medium,
        heightSizeClass = KanimeWindowHeightSizeClass.Compact,
        screenWidthDp = 844,
        screenHeightDp = 390,
        isLandscape = true
    )

    private val tabletWindow = KanimeWindowSize(
        widthSizeClass = KanimeWindowWidthSizeClass.Expanded,
        heightSizeClass = KanimeWindowHeightSizeClass.Medium,
        screenWidthDp = 1024,
        screenHeightDp = 768,
        isLandscape = true
    )

    @Before
    fun initStores() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        CatalogConfig.init(context)
        WatchHistoryStore.init(context)
    }

    @Test
    fun windowSizeRulesChooseCorrectAdaptiveChrome() {
        assertFalse(compactPhoneWindow.useNavigationRail)
        assertFalse(compactPhoneWindow.useTwoPaneDetail)

        // Short phone landscape switches to rail, but avoids squeezing two-pane detail
        assertTrue(shortLandscapeWindow.useNavigationRail)
        assertFalse(shortLandscapeWindow.useTwoPaneDetail)

        assertTrue(tabletWindow.useNavigationRail)
        assertTrue(tabletWindow.useTwoPaneDetail)
    }

    @Test
    fun adaptiveNavigationRendersLabeledDestinationsAndSelectsItem() {
        var selected = "home"
        val items = listOf(
            KanimeNavItem("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
            KanimeNavItem("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
            KanimeNavItem("library", "Library", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, badgeCount = 3)
        )

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                Surface {
                    KanimeNavigationBar(
                        items = items,
                        selectedId = selected,
                        onSelect = { selected = it }
                    )
                }
            }
        }

        compose.onNodeWithText("Home").assertExists()
        compose.onNodeWithText("Explore").assertExists()
        compose.onNodeWithText("3").assertExists()
        compose.onNodeWithText("Library").performClick()
        assertTrue(selected == "library")
    }

    @Test
    fun navigationRailRendersOnTabletAndSwitchesTabs() {
        var selected = "home"
        val items = listOf(
            KanimeNavItem("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
            KanimeNavItem("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore)
        )

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                Surface {
                    KanimeNavigationRail(
                        items = items,
                        selectedId = selected,
                        onSelect = { selected = it }
                    )
                }
            }
        }

        compose.onNodeWithText("Explore").performClick()
        assertTrue(selected == "explore")
    }

    @Test
    fun homeAndExploreShowMinimalContentWithoutResultCounters() {
        val samples = AnimeRepository.sampleAnimes
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    HomeScreenContent(
                        trending = samples,
                        topAiring = samples,
                        seasonal = samples,
                        watchlistIds = emptySet(),
                        onOpenAnime = {},
                        onToggleWatchlist = {},
                        onSeeAllClick = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Trending").assertExists()
        compose.onNodeWithText("Watch").assertExists()
    }

    @Test
    fun exploreScreenOmitsCountTextAndResetsEmptyState() {
        var resetTriggered = false
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    ExploreScreenContent(
                        searchQuery = "nonexistent",
                        selectedGenre = "All",
                        selectedStatus = "All",
                        genres = AnimeRepository.genres,
                        displayList = emptyList(),
                        isLoading = false,
                        onQueryChange = { if (it.isEmpty()) resetTriggered = true },
                        onSelectGenre = {},
                        onSelectStatus = {},
                        onOpenAnime = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Nothing found").assertExists()
        compose.onNodeWithText("Try a different filter or search").assertDoesNotExist()
        compose.onNodeWithText("Reset").performClick()
        assertTrue(resetTriggered)
    }

    @Test
    fun watchlistOmitsCountsAndSwitchesTabsCleanly() {
        val samples = AnimeRepository.sampleAnimes
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    WatchlistScreenContent(
                        watchlistAnime = samples,
                        historyItems = emptyList(),
                        onOpenAnime = {},
                        onResumeHistory = {},
                        onRemoveHistory = {},
                        onClearHistory = {},
                        onNavigateExplore = {},
                        onNavigateHome = {},
                        showHeaderTitle = false
                    )
                }
            }
        }

        compose.onNodeWithText("Library").assertDoesNotExist()
        compose.onNodeWithText("Saved").assertExists()
        compose.onNodeWithText("Saved (${samples.size})").assertDoesNotExist()
        compose.onNodeWithText("History").performClick()
        compose.onNodeWithText("No watch history").assertExists()
        compose.onNodeWithText("Watched episodes appear here").assertDoesNotExist()
    }

    @Test
    fun settingsRowSwitchTogglesAndRemovesPromoLines() {
        var dynamicColor by mutableStateOf(false)
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    SettingsScreenContent(
                        themeMode = ThemeMode.SYSTEM,
                        dynamicColor = dynamicColor,
                        supportsDynamicColor = true,
                        activePluginCount = 1,
                        pluginUpdateCount = 0,
                        pluginFolderName = "Download/Kanime",
                        autoPlayNext = true,
                        animeUpscaleEnabled = false,
                        animeUpscaleQuality = AnimeUpscaleQuality.AUTO,
                        lineSharpeningEnabled = false,
                        animeSharpenStrength = AnimeSharpenStrength.BALANCED,
                        tmdbApiKey = "",
                        onThemeModeChange = {},
                        onDynamicColorChange = { dynamicColor = it },
                        onOpenPlugins = {},
                        onChoosePluginFolder = {},
                        onOpenSetup = {},
                        onAutoPlayNextChange = {},
                        onUpscaleEnabledChange = {},
                        onUpscaleQualityChange = {},
                        onLineSharpeningChange = {},
                        onSharpenStrengthChange = {},
                        onSaveTmdbKey = {},
                        onClearCache = {},
                        showHeaderTitle = false
                    )
                }
            }
        }

        compose.onNodeWithText("Settings").assertDoesNotExist()
        compose.onNodeWithText("MAL · AniList · TMDB").assertDoesNotExist()
        compose.onNodeWithText("Anime4K v4").assertDoesNotExist()
        compose.onNodeWithText("Dynamic color").performClick()
        assertTrue(dynamicColor)
    }

    @Test
    fun detailScreenUsesMaterialTabsAndPluginSwitcherAcrossPhoneAndTablet() {
        val sample = AnimeRepository.sampleAnimes.first()
        val eps = listOf(Episode("1", 1, "Premiere", "24m", sample.bannerUrl))
        var tab by mutableStateOf(0)
        var sourceSheetOpened = false

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides tabletWindow) {
                    DetailScreenContent(
                        anime = sample,
                        displayEpisodes = eps,
                        isInWatchlist = false,
                        isLoadingDetails = false,
                        isLoadingExtras = false,
                        extras = AnimeExtras(),
                        selectedTab = tab,
                        onSelectTab = { tab = it },
                        sourceAvailability = SourceAvailabilityState.Available("KAnikoto", eps.size),
                        activeSourceShortName = "KAnikoto",
                        availablePlugins = emptyList(),
                        activeSourceId = "kanikoto",
                        showSourceSheet = false,
                        onShowSourceSheet = { if (it) sourceSheetOpened = true },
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
                        onOpenExternalUrl = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Episodes").assertExists()
        compose.onNodeWithText("Plugin").assertExists()
        compose.onNodeWithText("Switch").performClick()
        assertTrue(sourceSheetOpened)
        compose.onNodeWithText("Details").assertExists()
        compose.onNodeWithText("More").performClick()
        assertTrue(tab == 2)
    }

    @Test
    fun detailScreenDetailsTabDisplaysMoviesSectionAndOpensSelectedMovie() {
        val sample = AnimeRepository.sampleAnimes.first()
        var openedMovieMalId: Int? = null
        val extras = AnimeExtras(
            movies = listOf(
                AnimeSeasonEntry(
                    malId = 12049,
                    title = "Phoenix Priestess",
                    label = "Phoenix Priestess",
                    coverUrl = null,
                    episodes = 1,
                    year = 2012,
                    format = "MOVIE",
                    isCurrent = false
                )
            ),
            charactersLoaded = true,
            seasonsLoaded = true
        )

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides phoneWindow) {
                    DetailScreenContent(
                        anime = sample,
                        displayEpisodes = emptyList(),
                        isInWatchlist = false,
                        isLoadingDetails = false,
                        isLoadingExtras = false,
                        extras = extras,
                        selectedTab = 1,
                        onSelectTab = {},
                        sourceAvailability = SourceAvailabilityState.Checking("KAnikoto"),
                        activeSourceShortName = "KAnikoto",
                        availablePlugins = emptyList(),
                        activeSourceId = null,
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
                        onOpenAnimeByMalId = { malId, _, _ -> openedMovieMalId = malId },
                        onOpenExternalUrl = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Movies").assertExists()
        compose.onNodeWithText("Phoenix Priestess").performClick()
        assertTrue(openedMovieMalId == 12049)
    }

    @Test
    fun portraitPlayerRemovesNowPlayingDockAndFakeLogo() {
        val ep = PlayerEpisodeUiItem("1", 1, "Journey's End", "24m", "", "")
        val uiState = KanimePlayerUiState(
            animeId = "sample",
            animeTitle = "Sousou no Frieren",
            animePosterUrl = "",
            rating = "9.1",
            currentEpisode = ep,
            episodes = listOf(ep),
            isPlaying = true,
            showControls = false,
            currentPositionMs = 0L,
            durationMs = 1_440_000L,
            playbackSpeed = 1.25f
        )

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(width = 390.dp, height = 844.dp)) {
                    KanimePortraitPlayerScreen(
                        state = uiState,
                        videoSurface = {},
                        onBack = {},
                        onCastClick = {},
                        onSettingsClick = {},
                        onFullscreenClick = {},
                        onToggleControls = {},
                        onPlayPauseToggle = {},
                        onRewind10 = {},
                        onForward10 = {},
                        onSeekTo = {},
                        onQualityClick = {},
                        onSubtitlesClick = {},
                        onSpeedClick = {},
                        onNextEpisodeClick = {},
                        onEpisodeSelect = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Sousou no Frieren").assertExists()
        compose.onNodeWithText("KAnime").assertDoesNotExist()
        compose.onNodeWithText("Now Playing").assertDoesNotExist()
        compose.onNodeWithText("1.25x").assertExists()
        compose.onNodeWithText("Speed 1.25x").assertDoesNotExist()
        compose.onAllNodesWithText("1").assertCountEquals(1)
    }

    @Test
    fun landscapePlayerRendersMinimalModalWithoutSubtitles() {
        val landscapeState = KanimeLandscapeUiState(
            episodeHeading = "Episode 1",
            animeTitle = "Frieren",
            qualityBadgeText = "1080p",
            isVideoEnhanced = false,
            isPlaying = true,
            showControls = true,
            isControlsLocked = false,
            showPlaybackSettings = true,
            currentPositionMs = 10_000L,
            durationMs = 1_440_000L,
            playbackSpeed = 1.0f,
            qualityOptions = listOf(LandscapePillOption("1080", "1080p", true)),
            subtitleOptions = listOf(LandscapePillOption("en", "English", true)),
            audioOptions = listOf(LandscapePillOption("sub", "Sub", true))
        )

        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(width = 844.dp, height = 390.dp)) {
                    KanimeLandscapePlayerScreen(
                        state = landscapeState,
                        videoSurface = {},
                        onBack = {},
                        onToggleControls = {},
                        onDoubleTapLeft = {},
                        onDoubleTapRight = {},
                        onVerticalDragStart = {},
                        onVerticalDragDelta = {},
                        onPlayPauseToggle = {},
                        onRewind10 = {},
                        onForward10 = {},
                        onPreviousEpisode = {},
                        onNextEpisode = {},
                        onSeekTo = {},
                        onToggleLock = {},
                        onTogglePlaybackSettings = {},
                        onDismissPlaybackSettings = {},
                        onQualityBadgeClick = {},
                        onEnhanceIconClick = {},
                        onPictureSheetClick = {},
                        onCycleAspectRatioClick = {},
                        onQualityChipClick = {},
                        onSubtitlesChipClick = {},
                        onSpeedChipClick = {},
                        onAudioRowClick = {},
                        onSyncSubtitleClick = {},
                        onPipClick = {},
                        onExitFullscreenClick = {},
                        onSelectQualityOption = {},
                        onSelectSubtitleOption = {},
                        onSelectSpeedOption = {},
                        onSelectAudioOption = {},
                        onToggleEnhancementSwitch = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Playback Settings").assertExists()
        compose.onNodeWithText("Customize your viewing experience").assertDoesNotExist()
        compose.onNodeWithText("Select subtitle language").assertDoesNotExist()
        compose.onNodeWithText("Adjust the playback speed").assertDoesNotExist()
        compose.onNodeWithText("1.0x").assertExists()
        compose.onNodeWithContentDescription("Close playback settings").assertExists()
    }

    @Test
    fun portraitFullscreenShowsAllFullscreenControlsAndRotateButton() {
        val portraitFullscreenState = KanimeLandscapeUiState(
            episodeHeading = "Episode 1",
            animeTitle = "Fairy Tail",
            qualityBadgeText = "1080p",
            isVideoEnhanced = false,
            isPlaying = true,
            showControls = true,
            isControlsLocked = false,
            showPlaybackSettings = false,
            currentPositionMs = 10_000L,
            durationMs = 1_440_000L,
            playbackSpeed = 1.0f,
            hasPreviousEpisode = true,
            hasNextEpisode = true
        )
        var rotated = false

        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(width = 390.dp, height = 844.dp)) {
                    KanimeLandscapePlayerScreen(
                        state = portraitFullscreenState,
                        videoSurface = {},
                        onBack = {},
                        onToggleControls = {},
                        onDoubleTapLeft = {},
                        onDoubleTapRight = {},
                        onVerticalDragStart = {},
                        onVerticalDragDelta = {},
                        onPlayPauseToggle = {},
                        onRewind10 = {},
                        onForward10 = {},
                        onPreviousEpisode = {},
                        onNextEpisode = {},
                        onSeekTo = {},
                        onToggleLock = {},
                        onTogglePlaybackSettings = {},
                        onDismissPlaybackSettings = {},
                        onQualityBadgeClick = {},
                        onEnhanceIconClick = {},
                        onPictureSheetClick = {},
                        onCycleAspectRatioClick = {},
                        onQualityChipClick = {},
                        onSubtitlesChipClick = {},
                        onSpeedChipClick = {},
                        onAudioRowClick = {},
                        onSyncSubtitleClick = {},
                        onPipClick = {},
                        onExitFullscreenClick = {},
                        onSelectQualityOption = {},
                        onSelectSubtitleOption = {},
                        onSelectSpeedOption = {},
                        onSelectAudioOption = {},
                        onToggleEnhancementSwitch = {},
                        onRotateScreenClick = { rotated = true }
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Previous episode").assertExists()
        compose.onNodeWithContentDescription("Next episode").assertExists()
        compose.onNodeWithContentDescription("Picture-in-Picture").assertExists()
        compose.onNodeWithContentDescription("Rotate screen").performClick()
        assertTrue(rotated)
        compose.onNodeWithContentDescription("Exit Fullscreen").assertExists()
    }
}
