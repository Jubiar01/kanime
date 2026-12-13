package com.kanime.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.AnimeSeasonEntry
import com.kanime.app.data.model.Episode
import com.kanime.app.data.model.ExploreSort
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeNavItem
import com.kanime.app.ui.components.KanimeNavigationBar
import com.kanime.app.ui.components.KanimeNavigationRail
import com.kanime.app.ui.player.CaptionPosition
import com.kanime.app.ui.player.CaptionStyleSettings
import com.kanime.app.ui.player.CaptionTextSize
import com.kanime.app.ui.player.InlinePlayerControlsBar
import com.kanime.app.ui.player.InlinePlayerSlots
import com.kanime.app.ui.player.InlinePlayerStatus
import com.kanime.app.ui.player.InlinePlayerUiState
import com.kanime.app.ui.player.InlinePlayerViewport
import com.kanime.app.ui.player.KanimeLandscapePlayerScreen
import com.kanime.app.ui.player.KanimeLandscapeUiState
import com.kanime.app.ui.player.KanimePlayerUiState
import com.kanime.app.ui.player.KanimePortraitPlayerScreen
import com.kanime.app.ui.player.LandscapePillOption
import com.kanime.app.ui.player.PlayerEpisodeUiItem
import com.kanime.app.ui.player.PlayerModalSheetShell
import com.kanime.app.ui.player.PlayerSourceSheetContent
import com.kanime.app.ui.player.PlayerSpeedSheetContent
import com.kanime.app.ui.player.PlayerSubtitlesSheetContent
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
        compose.onAllNodesWithText("Play").onFirst().assertExists()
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
        compose.onNodeWithText("Appearance").performClick()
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
        compose.onNode(
            hasText("More") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        ).performClick()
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
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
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
                        onOpenAnimeByMalId = { malId, _, _ -> openedMovieMalId = malId },
                        onOpenExternalUrl = {}
                    )
                }
            }
        }

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Movies"))
        compose.onNodeWithText("Movies").assertExists()
        compose.onNodeWithText("Phoenix Priestess").performScrollTo().performClick()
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
                        onEpisodeSelect = {},
                        onEpisodeCompletionChange = { _, _ -> }
                    )
                }
            }
        }

        compose.onAllNodesWithText("Sousou no Frieren").assertCountEquals(2)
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
        compose.onAllNodesWithText("1.0x").assertCountEquals(2)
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

    @Config(sdk = [35], qualifiers = "en-w390dp-h844dp")
    @Test
    fun detailScreenInlinePlayerRendersAboveTabsOnPortraitPhone() {
        val sample = AnimeRepository.sampleAnimes.first()
        val eps = listOf(
            Episode("1", 1, "Premiere", "24m", sample.bannerUrl),
            Episode("2", 2, "Second Step", "24m", sample.bannerUrl)
        )
        var tab by mutableStateOf(0)
        var fullscreenClicked = false
        var closeClicked = false

        val inlineState = InlinePlayerUiState(
            episodeNumber = 1,
            episodeHeading = "Ep 1 • Premiere",
            animeTitle = sample.title,
            isPlaying = true,
            showControls = true,
            currentPositionMs = 15_000L,
            durationMs = 1_440_000L,
            qualityLabel = "1080p",
            subtitleLabel = "Subtitles",
            audioLabel = "Japanese",
            playbackSpeed = 1.0f,
            hasNextEpisode = true,
            status = InlinePlayerStatus.Ready
        )
        val inlineSlots = InlinePlayerSlots(
            playingEpisodeNumber = 1,
            viewport = { mod ->
                InlinePlayerViewport(
                    state = inlineState,
                    dynamicColor = false,
                    videoSurface = {},
                    onCloseClick = { closeClicked = true },
                    onFullscreenClick = { fullscreenClicked = true },
                    onPipClick = {},
                    onSettingsClick = {},
                    onToggleControls = {},
                    onPlayPauseToggle = {},
                    onRewind10 = {},
                    onForward10 = {},
                    onDoubleTapLeft = {},
                    onDoubleTapRight = {},
                    onSeekTo = {},
                    onRetryClick = {},
                    onSwitchSourceClick = {},
                    onServersClick = {},
                    modifier = mod
                )
            },
            controlsBar = {
                InlinePlayerControlsBar(
                    state = inlineState,
                    onQualityClick = {},
                    onSubtitlesClick = {},
                    onAudioClick = {},
                    onSpeedClick = {},
                    onEnhanceClick = {},
                    onPreviousEpisodeClick = {},
                    onNextEpisodeClick = {}
                )
            }
        )

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    Box(modifier = Modifier.size(width = 390.dp, height = 844.dp)) {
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
                            inlinePlayerSlots = inlineSlots
                        )
                    }
                }
            }
        }

        compose.onAllNodesWithText("Ep 1 • Premiere").assertCountEquals(2)
        compose.onAllNodesWithText("Playing").assertCountEquals(2)
        compose.onNodeWithText("Episodes").assertExists()
        compose.onNodeWithText("Details").performClick()
        assertTrue(tab == 1)
        compose.onNodeWithContentDescription("Fullscreen").performClick()
        assertTrue(fullscreenClicked)
        compose.onNodeWithContentDescription("Close player").performClick()
        assertTrue(closeClicked)
    }

    @Test
    fun detailScreenInlinePlayerStaysNonFullscreenOnLandscapeTabletAndShortLandscape() {
        val sample = AnimeRepository.sampleAnimes.first()
        val eps = listOf(Episode("1", 1, "Premiere", "24m", sample.bannerUrl))
        val inlineState = InlinePlayerUiState(
            episodeNumber = 1,
            episodeHeading = "Ep 1 • Premiere",
            animeTitle = sample.title,
            isPlaying = false,
            showControls = true,
            currentPositionMs = 0L,
            durationMs = 1_440_000L,
            status = InlinePlayerStatus.Ready
        )
        val inlineSlots = InlinePlayerSlots(
            playingEpisodeNumber = 1,
            viewport = { mod ->
                InlinePlayerViewport(
                    state = inlineState,
                    dynamicColor = false,
                    videoSurface = {},
                    onCloseClick = {},
                    onFullscreenClick = {},
                    onPipClick = {},
                    onSettingsClick = {},
                    onToggleControls = {},
                    onPlayPauseToggle = {},
                    onRewind10 = {},
                    onForward10 = {},
                    onDoubleTapLeft = {},
                    onDoubleTapRight = {},
                    onSeekTo = {},
                    onRetryClick = {},
                    onSwitchSourceClick = {},
                    onServersClick = {},
                    modifier = mod
                )
            },
            controlsBar = {
                InlinePlayerControlsBar(
                    state = inlineState,
                    onQualityClick = {},
                    onSubtitlesClick = {},
                    onAudioClick = {},
                    onSpeedClick = {},
                    onEnhanceClick = {},
                    onPreviousEpisodeClick = {},
                    onNextEpisodeClick = {}
                )
            }
        )

        var window by mutableStateOf(tabletWindow)
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides window) {
                    Box(modifier = Modifier.size(width = window.screenWidthDp.dp, height = window.screenHeightDp.dp)) {
                        DetailScreenContent(
                            anime = sample,
                            displayEpisodes = eps,
                            isInWatchlist = false,
                            isLoadingDetails = false,
                            isLoadingExtras = false,
                            extras = AnimeExtras(),
                            selectedTab = 0,
                            onSelectTab = {},
                            sourceAvailability = SourceAvailabilityState.Available("KAnikoto", eps.size),
                            activeSourceShortName = "KAnikoto",
                            availablePlugins = emptyList(),
                            activeSourceId = "kanikoto",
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
                            inlinePlayerSlots = inlineSlots
                        )
                    }
                }
            }
        }

        // Tablet landscape keeps inline two-pane view with Episodes tab visible
        compose.onAllNodesWithText("Ep 1 • Premiere").assertCountEquals(2)
        compose.onNodeWithText("Episodes").assertExists()
        compose.onNodeWithContentDescription("Fullscreen").assertExists()

        // Short landscape phone also stays inline side-by-side without going fullscreen
        window = shortLandscapeWindow
        compose.waitForIdle()
        compose.onAllNodesWithText("Ep 1 • Premiere").assertCountEquals(2)
        compose.onNodeWithText("Episodes").assertExists()
        compose.onNodeWithContentDescription("Fullscreen").assertExists()
    }

    @Test
    fun inlinePlayerViewportRendersLoadingAndErrorInsideBox() {
        var status by mutableStateOf<InlinePlayerStatus>(
            InlinePlayerStatus.Loading("Loading servers via KAnikoto...", "KAnikoto")
        )
        var retried = false
        var switched = false

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                InlinePlayerViewport(
                    state = InlinePlayerUiState(
                        episodeNumber = 3,
                        episodeHeading = "Ep 3 • Trial",
                        animeTitle = "Sample Anime",
                        isPlaying = false,
                        showControls = true,
                        currentPositionMs = 0L,
                        durationMs = 0L,
                        status = status
                    ),
                    dynamicColor = false,
                    videoSurface = {},
                    onCloseClick = {},
                    onFullscreenClick = {},
                    onPipClick = {},
                    onSettingsClick = {},
                    onToggleControls = {},
                    onPlayPauseToggle = {},
                    onRewind10 = {},
                    onForward10 = {},
                    onDoubleTapLeft = {},
                    onDoubleTapRight = {},
                    onSeekTo = {},
                    onRetryClick = { retried = true },
                    onSwitchSourceClick = { switched = true },
                    onServersClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }
        }

        compose.onNodeWithText("Loading servers via KAnikoto...").assertExists()
        compose.onNodeWithText("KAnikoto").assertExists()
        compose.onNodeWithContentDescription("Close player").assertExists()
        compose.onNodeWithContentDescription("Fullscreen").assertExists()

        status = InlinePlayerStatus.Error("No servers available", hasServers = true)
        compose.waitForIdle()
        compose.onNodeWithText("Stream unavailable").assertExists()
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("Switch Source").performClick()
        assertTrue(retried)
        assertTrue(switched)
    }

    @Config(sdk = [35], qualifiers = "en-w844dp-h390dp")
    @Test
    fun landscapeSubtitleSheetShowsTracksAndStyleWithoutClipping() {
        var tab by mutableStateOf(0)
        var subtitlesEnabled by mutableStateOf(true)
        var selectedTrack by mutableStateOf("English")
        var captionStyle by mutableStateOf(CaptionStyleSettings())
        var dismissed = false

        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(
                    modifier = Modifier.size(width = 844.dp, height = 390.dp)
                ) {
                    PlayerModalSheetShell(
                        title = "Subtitles & Captions",
                        subtitle = selectedTrack,
                        icon = Icons.Default.Subtitles,
                        isLandscape = true,
                        fillMaxFractionHeight = true,
                        onDismiss = { dismissed = true },
                        modifier = Modifier.fillMaxSize()
                    ) { isWide ->
                        PlayerSubtitlesSheetContent(
                            isWide = isWide,
                            subtitleSheetTab = tab,
                            onSelectTab = { tab = it },
                            subtitlesEnabled = subtitlesEnabled,
                            onToggleSubtitles = { subtitlesEnabled = it },
                            canUseOpenSub = true,
                            useOpenSubtitle = true,
                            isLoadingOpenSubtitles = false,
                            openSubStatusText = "3 OpenSubtitles tracks ready",
                            onToggleOpenSubtitle = {},
                            hasExternalSubtitles = true,
                            subtitleDelayMs = 0L,
                            subtitleScale = 1.0,
                            isAutoSyncing = false,
                            onShiftDelay = {},
                            onResetDelayAndScale = {},
                            onSyncToLine = {},
                            onAutoSync = {},
                            showHardsubNotice = false,
                            secondaryPool = listOf("English", "Japanese"),
                            secondarySubtitleTrack = null,
                            onSelectSecondaryTrack = {},
                            subOptions = listOf("English", "Spanish", "French", "Off"),
                            selectedSubtitleTrack = selectedTrack,
                            onSelectTrackOption = { selectedTrack = it },
                            captionStyle = captionStyle,
                            onUpdateCaptionStyle = { updater -> captionStyle = updater(captionStyle) }
                        )
                    }
                }
            }
        }

        // In 390dp-tall landscape, both left sync/OpenSub controls AND right tracks are accessible
        compose.onNodeWithText("Use KOpenSubtitle").assertExists()
        compose.onNodeWithText("Subtitle Sync").assertExists()
        compose.onNodeWithText("Spanish").performClick()
        assertTrue(selectedTrack == "Spanish")

        // Style tab keeps pinned live caption preview visible alongside controls
        compose.onNodeWithText("Style").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("This is how your anime captions look.").assertExists()
        compose.onNodeWithText("Large").performScrollTo().performClick()
        compose.onNodeWithText("High").performScrollTo().performClick()
        compose.onNodeWithText("This is how your anime captions look.").assertExists()
        assertTrue(captionStyle.textSize == CaptionTextSize.LARGE)
        assertTrue(captionStyle.position == CaptionPosition.HIGH)

        compose.onNodeWithContentDescription("Close").performClick()
        assertTrue(dismissed)
    }

    @Config(sdk = [35], qualifiers = "en-w844dp-h390dp")
    @Test
    fun landscapeSpeedSheetFitsPresetGridWithoutScrolling() {
        var speed by mutableStateOf(1.0f)

        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(width = 844.dp, height = 390.dp)) {
                    PlayerModalSheetShell(
                        title = "Playback Speed",
                        subtitle = "${speed}x",
                        icon = Icons.Default.Speed,
                        isLandscape = true,
                        onDismiss = {}
                    ) { isWide ->
                        PlayerSpeedSheetContent(
                            isWide = isWide,
                            playbackSpeed = speed,
                            onSelectSpeed = { speed = it }
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("0.5x").assertExists()
        compose.onAllNodesWithText("1.0x").assertCountEquals(2)
        compose.onNodeWithText("1.25x").assertExists()
        compose.onNodeWithText("2.0x").assertExists()
        compose.onNodeWithText("1.5x").performClick()
        assertTrue(speed == 1.5f)
    }

    @Config(sdk = [35], qualifiers = "en-w844dp-h390dp")
    @Test
    fun sourceSheetSupportsSearchClearAndHeaderDismiss() {
        val plugins = listOf(
            AnimeSourcePlugin("kanikoto", "KAnikoto", "com.kanime.kanikoto", "1.0.0", author = "KAnime", description = "Main source", isInstalled = true, isEnabled = true, sourceUrl = "https://example.com", apkFileName = "kanikoto.apk", apkSize = "4 MB"),
            AnimeSourcePlugin("animekai", "AnimeKai", "com.kanime.kai", "1.1.0", author = "KAnime", description = "Backup", isInstalled = true, isEnabled = true, sourceUrl = "https://example.com", apkFileName = "kai.apk", apkSize = "4 MB"),
            AnimeSourcePlugin("pahe", "AnimePahe", "com.kanime.pahe", "1.2.0", author = "KAnime", description = "HD", isInstalled = false, isEnabled = false, sourceUrl = "https://example.com", apkFileName = "pahe.apk", apkSize = "4 MB"),
            AnimeSourcePlugin("gogo", "GogoAnime", "com.kanime.gogo", "1.0.5", author = "KAnime", description = "Mirror", isInstalled = true, isEnabled = false, sourceUrl = "https://example.com", apkFileName = "gogo.apk", apkSize = "4 MB")
        )
        var filterTab by mutableStateOf("All Plugins")
        var query by mutableStateOf("Kai")
        var dismissed = false

        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(width = 844.dp, height = 390.dp)) {
                    PlayerModalSheetShell(
                        title = "Source Plugins",
                        subtitle = "Active: KAnikoto",
                        icon = Icons.Default.Extension,
                        isLandscape = true,
                        fillMaxFractionHeight = true,
                        onDismiss = { dismissed = true }
                    ) { isWide ->
                        PlayerSourceSheetContent(
                            isWide = isWide,
                            availablePlugins = plugins,
                            activeSourceId = "kanikoto",
                            sourceFilterTab = filterTab,
                            onSelectFilterTab = { filterTab = it },
                            searchQuery = query,
                            onSearchQueryChange = { query = it },
                            onSelectPlugin = {}
                        )
                    }
                }
            }
        }

        compose.onNodeWithText("AnimeKai").assertExists()
        compose.onNodeWithText("KAnikoto").assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.waitForIdle()
        assertTrue(query.isEmpty())
        compose.onNodeWithText("KAnikoto").assertExists()

        compose.onNodeWithContentDescription("Close").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun homeScreenShowsContinueWatchingRowAndOfflineEmptyState() {
        val sample = AnimeRepository.sampleAnimes.first()
        val historyEntry = WatchHistoryEntry(
            anime = sample,
            episodeNumber = 3,
            episodeTitle = "Episode 3",
            episodeThumbnail = sample.bannerUrl,
            positionMs = 360_000L,
            durationMs = 1_440_000L,
            watchedAtMs = System.currentTimeMillis()
        )
        var resumedEntry: WatchHistoryEntry? = null
        var openedHistory = false
        var retried = false
        var openedDownloads = false
        var isOfflineEmpty by mutableStateOf(false)

        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    HomeScreenContent(
                        trending = if (isOfflineEmpty) emptyList() else listOf(sample),
                        topAiring = emptyList(),
                        seasonal = emptyList(),
                        watchHistory = if (isOfflineEmpty) emptyList() else listOf(historyEntry),
                        watchlistIds = emptySet(),
                        isLoading = false,
                        onOpenAnime = {},
                        onToggleWatchlist = {},
                        onSeeAllClick = {},
                        onResumeHistory = { resumedEntry = it },
                        onOpenWatchHistory = { openedHistory = true },
                        onRetryClick = { retried = true },
                        onOpenDownloads = { openedDownloads = true }
                    )
                }
            }
        }

        compose.onNodeWithText("Continue Watching").assertExists()
        compose.onNodeWithText("Ep 3").assertExists()
        compose.onNodeWithText("18m left").performClick()
        assertTrue(resumedEntry?.episodeNumber == 3)
        compose.onAllNodesWithText("All").onFirst().performClick()
        assertTrue(openedHistory)

        isOfflineEmpty = true
        compose.waitForIdle()
        compose.onNodeWithText("Unable to load anime").assertExists()
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("Downloads").performClick()
        assertTrue(retried)
        assertTrue(openedDownloads)
    }

    @Test
    fun exploreScreenSortDropdownSelectsSortOption() {
        var selectedSort by mutableStateOf(ExploreSort.POPULAR)
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(LocalWindowSizeClass provides compactPhoneWindow) {
                    ExploreScreenContent(
                        searchQuery = "",
                        selectedGenre = "All",
                        selectedStatus = "All",
                        selectedSort = selectedSort,
                        onSelectSort = { selectedSort = it },
                        genres = AnimeRepository.genres,
                        displayList = AnimeRepository.sampleAnimes,
                        isLoading = false,
                        onQueryChange = {},
                        onSelectGenre = {},
                        onSelectStatus = {},
                        onOpenAnime = {}
                    )
                }
            }
        }

        compose.onNodeWithText("Popular").performClick()
        compose.onNodeWithText("Trending").performClick()
        assertTrue(selectedSort == ExploreSort.TRENDING)
    }
}
