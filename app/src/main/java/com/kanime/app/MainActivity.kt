package com.kanime.app

import com.kanime.app.ui.theme.PlayerGlassTheme
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.CatalogDiskCache
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.crash.CrashHandler
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.DownloadBadgeState
import com.kanime.app.data.model.HomeSection
import com.kanime.app.data.notify.EpisodeAlertPreferences
import com.kanime.app.data.notify.EpisodeAlerts
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.data.watchtogether.WatchTogetherPrefsStore
import com.kanime.app.ui.components.KanimeNavItem
import com.kanime.app.ui.components.KanimeNavigationBar
import com.kanime.app.ui.components.KanimeBrandIcon
import com.kanime.app.ui.components.KanimeNavigationRail
import com.kanime.app.ui.components.KanimeSnackbarController
import com.kanime.app.ui.components.KanimeSnackbarHost
import com.kanime.app.ui.components.KanimeTopAppBar
import com.kanime.app.ui.components.LocalKanimeSnackbar
import com.kanime.app.ui.components.ProvideEpisodeSpoilers
import com.kanime.app.ui.player.InlinePlayerSlots
import com.kanime.app.ui.screens.DetailScreen
import com.kanime.app.ui.screens.ExploreScreen
import com.kanime.app.ui.screens.HomeScreen
import com.kanime.app.ui.screens.MainUpdatePopupHost
import com.kanime.app.ui.screens.OnboardingScreen
import com.kanime.app.ui.screens.AniListWelcome
import com.kanime.app.ui.screens.PlayerSessionHost
import com.kanime.app.ui.screens.PluginsScreen
import com.kanime.app.ui.screens.ScheduleScreen
import com.kanime.app.ui.screens.SettingsScreen
import com.kanime.app.ui.screens.WatchlistScreen
import com.kanime.app.ui.screens.isNetworkAvailable
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeImageLoader
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBackdrop
import androidx.compose.ui.graphics.Color
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.OnboardingPreferences
import com.kanime.app.ui.theme.SnowfallOverlay
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.ui.viewmodel.NavTab
import com.kanime.app.ui.viewmodel.ScheduleViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: AnimeViewModel by viewModels()
    private val scheduleViewModel: ScheduleViewModel by viewModels()

    private val _isInPipMode = MutableStateFlow(false)
    val isInPipModeFlow: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    @Volatile
    var onUserLeaveHintPipHandler: (() -> Unit)? = null

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            lifecycleScope.launch {
                PluginManager.checkPluginStatusAsync(applicationContext, force = true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.kanime.app.data.anilist.AniListAccount.init(applicationContext)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        KanimeImageLoader.init(applicationContext)
        ThemePreferences.init(applicationContext)
        OnboardingPreferences.init(applicationContext)
        CatalogConfig.init(applicationContext)
        CatalogDiskCache.init(applicationContext)
        EpisodeAlertPreferences.init(applicationContext)
        // Persist + surface crashes from inside the app (popup on next launch + Settings →
        // Diagnostics), no adb needed.
        CrashHandler.install(applicationContext)
        com.kanime.app.data.stats.ActivityRepository.init(applicationContext)
        com.kanime.app.data.download.SmartDownloadCleanup.init(applicationContext) {
            viewModel.uiState.value.playingEpisode?.let { (anime, episode) ->
                com.kanime.app.data.download.SmartDownloadCleanup.playbackKey(anime.id, episode.episodeNumber)
            }
        }
        DownloadEngine.warmUp(applicationContext)
        // Hydrate large JSON history/prefs caches off the main thread so cold start reaches first frame faster.
        lifecycleScope.launch(Dispatchers.IO) {
            WatchHistoryStore.init(applicationContext)
            AnimePlaybackPrefsStore.init(applicationContext)
            WatchTogetherPrefsStore.init(applicationContext)
        }
        if (EpisodeAlertPreferences.isEnabled() ||
            com.kanime.app.data.download.SmartDownloadPreferences.subscriptionsFlow.value.isNotEmpty()
        ) {
            EpisodeAlerts.schedule(applicationContext)
        }
        handleNotificationIntent(intent)

        lifecycleScope.launch {
            PluginManager.checkPluginStatusAsync(applicationContext, force = true)
            val authorities = PluginManager.plugins.value
                .filter { it.isVideoPlugin && it.isInstalled && it.isEnabled && it.providerAuthority.isNotBlank() }
                .map { it.providerAuthority }
            PluginBridge.warmUpAuthorities(applicationContext, authorities)
        }

        val packageFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            this,
            packageChangeReceiver,
            packageFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isInPipMode by isInPipModeFlow.collectAsStateWithLifecycle()
            val themeMode by ThemePreferences.themeModeFlow.collectAsStateWithLifecycle()
            val dynamicColor by ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle()
            val onboardingCompleted by OnboardingPreferences.isCompletedFlow.collectAsStateWithLifecycle()
            val accountStepFinished by OnboardingPreferences.accountStepFinished.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()

            // Crash popup: surface a crash from a previous run so the user can read, copy or
            // share the report without adb.
            var crashReportFile by remember { mutableStateOf<java.io.File?>(null) }
            var crashReportText by remember { mutableStateOf("") }
            LaunchedEffect(Unit) {
                val report = withContext(Dispatchers.IO) {
                    CrashHandler.latestUnseenReport(applicationContext)
                } ?: return@LaunchedEffect
                crashReportText = withContext(Dispatchers.IO) { CrashHandler.fullReportText(report) }
                crashReportFile = report
            }
            crashReportFile?.let { report ->
                CrashReportDialog(
                    report = report,
                    reportText = crashReportText,
                    onDismiss = {
                        crashReportFile = null
                        CrashHandler.markSeen(applicationContext)
                    }
                )
            }

            val resolvedDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            KAnimeTheme(
                darkTheme = resolvedDarkTheme,
                dynamicColor = dynamicColor
            ) {
                if (!onboardingCompleted && !accountStepFinished) {
                    AniListWelcome(onContinue = OnboardingPreferences::finishAccountStep)
                } else if (!onboardingCompleted) {
                    OnboardingScreen(
                        onFinished = { OnboardingPreferences.markCompleted(applicationContext) }
                    )
                } else {
                    ProvideEpisodeSpoilers {
                        KAnimeApp(
                            viewModel = viewModel,
                            scheduleViewModel = scheduleViewModel,
                            uiState = uiState,
                            isDarkTheme = resolvedDarkTheme,
                            dynamicColor = dynamicColor,
                            isInPipMode = isInPipMode
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val malId = intent?.getIntExtra(EpisodeAlerts.EXTRA_OPEN_MAL_ID, 0) ?: 0
        if (malId <= 0) return
        val title = intent?.getStringExtra(EpisodeAlerts.EXTRA_OPEN_TITLE).orEmpty().ifBlank { "Anime" }
        val cover = intent?.getStringExtra(EpisodeAlerts.EXTRA_OPEN_COVER)
        intent?.removeExtra(EpisodeAlerts.EXTRA_OPEN_MAL_ID)
        viewModel.openAnimeByMalId(malId, title, cover)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _isInPipMode.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S) {
            onUserLeaveHintPipHandler?.invoke()
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            _isInPipMode.value = isInPictureInPictureMode
        }
        lifecycleScope.launch {
            PluginManager.checkPluginStatusAsync(applicationContext)
            if (OnboardingPreferences.isCompletedFlow.value && isNetworkAvailable(applicationContext)) {
                PluginManager.autoCheckUpdatesOnStartup(applicationContext)
            }
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(packageChangeReceiver)
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

/** Keep visited tabs composed for scroll state, but never draw two destinations together. */
@Composable
internal fun WarmTabHost(
    currentTab: NavTab,
    tabContent: @Composable (tab: NavTab, isSelected: Boolean) -> Unit
) {
    val lowPower = LocalLowPowerDevice.current
    val visited = remember { mutableStateSetOf<NavTab>() }
    SideEffect {
        if (lowPower && currentTab != NavTab.HOME) {
            visited.removeAll { it != NavTab.HOME && it != currentTab }
        }
        visited.add(currentTab)
    }

    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            NavTab.entries.forEach { tab ->
                val selected = tab == currentTab
                if (selected || tab in visited) {
                    key(tab) {
                        Box(
                            Modifier.fillMaxSize()
                                .layoutId(tab)
                                .then(if (selected) Modifier else Modifier.clearAndSetSemantics {})
                        ) {
                            tabContent(tab, selected)
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        // Capture the destination in the measure policy. Mutating a remembered slot
        // doesn't invalidate measurement when switching back to an already visited tab.
        val active = measurables.first { it.layoutId == currentTab }.measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            active.placeRelative(0, 0)
        }
    }
}

private data class ShellContentPadding(
    val barTop: Dp,
    val barlessTop: Dp,
    val bottom: Dp
) {
    fun topFor(tab: NavTab): Dp =
        if (tab == NavTab.EXPLORE || tab == NavTab.WATCHLIST) barlessTop else barTop
}

@Composable
fun KAnimeApp(
    viewModel: AnimeViewModel,
    scheduleViewModel: ScheduleViewModel = viewModel(),
    uiState: AnimeUiState,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = ThemePreferences.DEFAULT_DYNAMIC_COLOR,
    isInPipMode: Boolean = false
) {
    val context = LocalContext.current
    val autoPlayNext by CatalogConfig.autoPlayNextFlow.collectAsStateWithLifecycle()
    val partyNotice by remember(viewModel) {
        viewModel.watchTogetherState.map { it.latestNotice }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val playing = uiState.playingEpisode
    val snackbarCoroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarController = remember(snackbarHostState, snackbarCoroutineScope) {
        KanimeSnackbarController(snackbarHostState, snackbarCoroutineScope)
    }

    LaunchedEffect(partyNotice?.id) {
        val notice = partyNotice ?: return@LaunchedEffect
        snackbarController.showMessage(notice.message)
    }

    LaunchedEffect(Unit) {
        if (isNetworkAvailable(context)) {
            PluginManager.autoCheckUpdatesOnStartup(context)
        }
    }

    val appShellContent = remember(viewModel, scheduleViewModel, snackbarHostState, snackbarController) {
        movableContentOf { currentState: AnimeUiState, dark: Boolean, inlineSlots: InlinePlayerSlots? ->
            AppContentShell(
                viewModel = viewModel,
                scheduleViewModel = scheduleViewModel,
                uiState = currentState,
                isDarkTheme = dark,
                inlinePlayerSlots = inlineSlots,
                snackbarHostState = snackbarHostState,
                snackbarController = snackbarController
            )
        }
    }

    CompositionLocalProvider(
        LocalKanimeSnackbar provides snackbarController,
        com.kanime.app.ui.screens.LocalOpenExtensions provides remember(viewModel) {
            { manga: Boolean -> viewModel.openPlugins(manga, extensions = true) }
        }
    ) {
        if (playing != null) {
            val anime = playing.first
            val currentEp = playing.second
            val playerDownloads by DownloadEngine.downloads.collectAsStateWithLifecycle()
            val sortedEps = remember(anime.id, anime.episodeList, uiState.isOfflineDownloadsOnly, playerDownloads) {
                if (uiState.isOfflineDownloadsOnly) {
                    DownloadEngine.completedEpisodesForAnime(
                        downloadsMap = playerDownloads,
                        animeId = anime.id,
                        metadataEpisodes = anime.episodeList,
                        fallbackThumbnail = anime.bannerUrl.ifBlank { anime.coverUrl },
                    ).ifEmpty { anime.episodeList.sortedBy { it.episodeNumber } }
                } else {
                    anime.episodeList.sortedBy { it.episodeNumber }
                }
            }
            val nextEp = sortedEps.firstOrNull { it.episodeNumber > currentEp.episodeNumber }
            val prevEp = sortedEps.lastOrNull { it.episodeNumber < currentEp.episodeNumber }

            fun handlePlayerEpisodeSelection(targetEp: com.kanime.app.data.model.Episode) {
                if (viewModel.watchTogetherState.value.isSessionActive) {
                    viewModel.watchTogether.onLocalEpisodeSelected(anime.id, targetEp.episodeNumber)
                    if (viewModel.watchTogetherState.value.isHost) {
                        viewModel.playEpisode(anime, targetEp, startPositionMs = 0L)
                    }
                } else {
                    viewModel.playEpisode(anime, targetEp)
                }
            }

            PlayerSessionHost(
                anime = anime,
                episode = currentEp,
                initialPositionMs = uiState.playingInitialPositionMs,
                isFullscreen = uiState.isPlayerFullscreen,
                appDarkTheme = isDarkTheme,
                dynamicColor = dynamicColor,
                autoPlayNext = autoPlayNext,
                isInPipMode = isInPipMode,
                canRenderInlineInDetail = uiState.selectedAnime?.id == anime.id,
                onSetFullscreen = { viewModel.setPlayerFullscreen(it) },
                onToggleAutoPlayNext = { viewModel.setAutoPlayNext(it) },
                onSaveProgress = { posMs, durMs -> viewModel.saveWatchProgress(anime, currentEp, posMs, durMs) },
                onOpenHistory = viewModel::openWatchHistory,
                onDismiss = { viewModel.closePlayer() },
                onNextEpisode = if (nextEp != null) {
                    { handlePlayerEpisodeSelection(nextEp) }
                } else null,
                onPreviousEpisode = if (prevEp != null) {
                    { handlePlayerEpisodeSelection(prevEp) }
                } else null,
                onSelectEpisode = { ep -> handlePlayerEpisodeSelection(ep) },
                watchTogetherController = viewModel.watchTogether,
                onWatchTogetherSwitchEpisode = { targetAnimeId, targetEpNumber, targetPosMs ->
                    viewModel.applyWatchTogetherEpisodeSwitch(targetAnimeId, targetEpNumber, targetPosMs)
                },
                snackbarHostState = snackbarHostState
            ) { inlineSlots ->
                appShellContent(uiState, isDarkTheme, inlineSlots)
            }
        } else {
            // Snowfall lives above the app shell but below nothing else; it is skipped entirely while
            // a playback session is active so flakes never drift across the video surface.
            Box(modifier = Modifier.fillMaxSize()) {
                appShellContent(uiState, isDarkTheme, null)
                SnowfallOverlay(
                    modifier = Modifier.matchParentSize(),
                    isDarkTheme = isDarkTheme
                )
            }
        }
    }

    MainUpdatePopupHost(visible = !isInPipMode && !uiState.showPluginsScreen && !uiState.isPlayerFullscreen)
}

@Composable
private fun AppContentShell(
    viewModel: AnimeViewModel,
    scheduleViewModel: ScheduleViewModel,
    uiState: AnimeUiState,
    isDarkTheme: Boolean,
    inlinePlayerSlots: InlinePlayerSlots?,
    snackbarHostState: SnackbarHostState,
    snackbarController: KanimeSnackbarController
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val windowSize = LocalWindowSizeClass.current

    // Progress updates do not need to rebuild the shell or sort the entire offline library.
    val downloadBadgeState by remember {
        combine(DownloadEngine.downloads, DownloadEngine.pendingEpisodeIds) { downloads, pending ->
            DownloadEngine.libraryBadgeState(downloads, pending)
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = DownloadBadgeState())

    val plugins by PluginManager.plugins.collectAsStateWithLifecycle()
    val lastFetchedCatalog by PluginManager.lastFetchedCatalogFlow.collectAsStateWithLifecycle()
    val configVersion by PluginManager.pluginConfigVersionFlow.collectAsStateWithLifecycle()
    val settingsBadgeCount = remember(plugins, lastFetchedCatalog, configVersion) {
        val pluginUpdates = plugins.count { it.hasUpdate }
        val catalogUpdate = if (
            lastFetchedCatalog?.catalogUpdateAvailable == true &&
            (lastFetchedCatalog?.newVersion ?: 0) > configVersion
        ) 1 else 0
        pluginUpdates + catalogUpdate
    }

    BackHandler(enabled = uiState.showPluginsScreen) {
        viewModel.closePlugins()
    }
    BackHandler(enabled = !uiState.showPluginsScreen && uiState.selectedAnime != null && uiState.playingEpisode == null) {
        viewModel.closeAnime()
    }

    val onSeeAllExplore = remember(viewModel) { { section: HomeSection -> viewModel.openExploreSection(section) } }
    var homeBannerVisible by remember { mutableStateOf(true) }

    CompositionLocalProvider(LocalKanimeSnackbar provides snackbarController) {
        com.kanime.app.ui.screens.AniListHost(viewModel, uiState.selectedAnime?.id) {
            KAnimeShell(
                currentTab = uiState.currentTab,
                showChrome = uiState.selectedAnime == null && !uiState.showPluginsScreen,
                isDarkTheme = isDarkTheme,
                reducedMotion = reducedMotion,
                libraryBadgeCount = downloadBadgeState.badgeCount,
                libraryBadgeIsError = downloadBadgeState.isError,
                settingsBadgeCount = settingsBadgeCount,
                snackbarHostState = snackbarHostState,
                showSnackbarOnNoChrome = uiState.selectedAnime != null && !uiState.isPlayerFullscreen,
                homeBannerVisible = homeBannerVisible,
                onSelectTab = remember(viewModel) { { tab -> viewModel.selectTab(tab) } },
                onToggleTheme = { ThemePreferences.cycleThemeMode(context, isDarkTheme) }
            ) { shellPadding ->
                val selected = uiState.selectedAnime
                var detailTab by rememberSaveable(selected?.id) {
                    mutableStateOf(if (selected != null && uiState.continuationChapter != null) 1 else 0)
                }
                if (uiState.showPluginsScreen) {
                    PluginsScreen(
                        onBackClick = { viewModel.closePlugins() },
                        openManga = uiState.openMangaPlugins,
                        openExtensions = uiState.openExtensions
                    )
                } else if (selected != null) {
                    PlayerGlassTheme {
                        DetailScreen(
                            anime = selected,
                            selectedTab = detailTab,
                            onSelectTab = { tab ->
                                if (tab != 1 && uiState.continuationChapter != null) viewModel.requestChapter(null)
                                detailTab = tab
                            },
                            viewModel = viewModel,
                            uiState = uiState,
                            onBackClick = { viewModel.closeAnime() },
                            inlinePlayerSlots = inlinePlayerSlots
                        )
                    }
                } else {
                    val showInlineHeader = windowSize.useNavigationRail
                    WarmTabHost(currentTab = uiState.currentTab) { tab, isTabActive ->
                        val topPad = shellPadding.topFor(tab)
                        val bottomPad = shellPadding.bottom
                        when (tab) {
                            NavTab.HOME -> HomeScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                topContentPadding = topPad,
                                bottomContentPadding = bottomPad,
                                onSeeAllClick = onSeeAllExplore,
                                isTabActive = isTabActive,
                                onBannerVisibleChange = { homeBannerVisible = it }
                            )
                            NavTab.EXPLORE -> ExploreScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                topContentPadding = topPad,
                                bottomContentPadding = bottomPad
                            )
                            NavTab.SCHEDULE -> ScheduleScreen(
                                animeViewModel = viewModel,
                                scheduleViewModel = scheduleViewModel,
                                topContentPadding = topPad,
                                bottomContentPadding = bottomPad,
                                showHeaderTitle = showInlineHeader,
                                isTabActive = isTabActive
                            )
                            NavTab.WATCHLIST -> WatchlistScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                topContentPadding = topPad,
                                bottomContentPadding = bottomPad,
                                onToggleTheme = if (windowSize.useNavigationRail) null else {
                                    { ThemePreferences.cycleThemeMode(context, isDarkTheme) }
                                }
                            )
                            NavTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                uiState = uiState,
                                topContentPadding = topPad,
                                bottomContentPadding = bottomPad,
                                showHeaderTitle = showInlineHeader
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KAnimeShell(
    currentTab: NavTab,
    showChrome: Boolean,
    isDarkTheme: Boolean,
    reducedMotion: Boolean = false,
    libraryBadgeCount: Int = 0,
    libraryBadgeIsError: Boolean = false,
    settingsBadgeCount: Int = 0,
    snackbarHostState: SnackbarHostState? = null,
    showSnackbarOnNoChrome: Boolean = false,
    homeBannerVisible: Boolean = true,
    onSelectTab: (NavTab) -> Unit,
    onToggleTheme: () -> Unit,
    content: @Composable (shellPadding: ShellContentPadding) -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val homeLabel = stringResource(R.string.nav_home)
    val exploreLabel = stringResource(R.string.nav_explore)
    val scheduleLabel = stringResource(R.string.nav_schedule)
    val libraryLabel = stringResource(R.string.nav_watchlist)
    val settingsLabel = stringResource(R.string.nav_settings)

    val navItems = remember(
        homeLabel,
        exploreLabel,
        scheduleLabel,
        libraryLabel,
        settingsLabel,
        libraryBadgeCount,
        libraryBadgeIsError,
        settingsBadgeCount
    ) {
        listOf(
            KanimeNavItem(NavTab.HOME.name, homeLabel, Icons.Filled.Home, Icons.Outlined.Home, iconTint = IconTint.GREEN),
            KanimeNavItem(NavTab.EXPLORE.name, exploreLabel, Icons.Filled.Explore, Icons.Outlined.Explore, iconTint = IconTint.TEAL),
            KanimeNavItem(NavTab.SCHEDULE.name, scheduleLabel, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth, iconTint = IconTint.AMBER),
            KanimeNavItem(
                id = NavTab.WATCHLIST.name,
                label = libraryLabel,
                selectedIcon = Icons.Filled.Bookmark,
                unselectedIcon = Icons.Outlined.BookmarkBorder,
                iconTint = IconTint.ROSE,
                badgeCount = libraryBadgeCount,
                isBadgeError = libraryBadgeIsError
            ),
            KanimeNavItem(
                id = NavTab.SETTINGS.name,
                label = settingsLabel,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                iconTint = IconTint.INDIGO,
                badgeCount = settingsBadgeCount
            )
        )
    }

    val useRail = windowSize.useNavigationRail
    val background = if (LocalGlassTheme.current) Color.Transparent else MaterialTheme.colorScheme.background

    Surface(
        color = background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxSize().glassBackdrop()
    ) {
        if (!showChrome) {
            Box(modifier = Modifier.fillMaxSize()) {
                content(ShellContentPadding(0.dp, 0.dp, 0.dp))
                if (showSnackbarOnNoChrome && snackbarHostState != null) {
                    KanimeSnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                    )
                }
            }
        } else if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
            ) {
                KanimeNavigationRail(
                    items = navItems,
                    selectedId = currentTab.name,
                    onSelect = { id -> onSelectTab(NavTab.valueOf(id)) },
                    header = {
                        KanimeBrandIcon(
                            Modifier.padding(top = KanimeSpacing.sm, bottom = KanimeSpacing.md).size(36.dp)
                        )
                    },
                    footer = {
                        KanimeIconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = stringResource(R.string.action_toggle_theme),
                                tint = if (isDarkTheme) IconTint.AMBER.color else IconTint.INDIGO.color,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                ) {
                    content(ShellContentPadding(KanimeSpacing.sm, KanimeSpacing.sm, KanimeSpacing.lg))
                    if (snackbarHostState != null) {
                        KanimeSnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                        )
                    }
                }
            }
        } else {
            val showTopBar = currentTab != NavTab.EXPLORE && currentTab != NavTab.WATCHLIST &&
                (currentTab != NavTab.HOME || !homeBannerVisible)
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val barTopPad = statusTop + 64.dp + KanimeSpacing.xs
            val exploreTopPad = statusTop + KanimeSpacing.sm

            Scaffold(
                containerColor = background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    if (snackbarHostState != null) {
                        KanimeSnackbarHost(hostState = snackbarHostState)
                    }
                },
                bottomBar = {
                    KanimeNavigationBar(
                        items = navItems,
                        selectedId = currentTab.name,
                        onSelect = { id -> onSelectTab(NavTab.valueOf(id)) }
                    )
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize()) {
                    content(
                        ShellContentPadding(
                            barTop = barTopPad,
                            barlessTop = exploreTopPad,
                            bottom = innerPadding.calculateBottomPadding() + KanimeSpacing.md
                        )
                    )

                    AnimatedVisibility(
                        visible = showTopBar,
                        enter = fadeIn(if (reducedMotion) snap() else tween(110)),
                        exit = fadeOut(if (reducedMotion) snap() else tween(90)),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        KanimeTopAppBar(
                            title = {
                                when (currentTab) {
                                    NavTab.HOME -> BrandWordmark()
                                    NavTab.SCHEDULE -> Text(
                                        text = scheduleLabel,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    NavTab.SETTINGS -> Text(
                                        text = settingsLabel,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    NavTab.EXPLORE, NavTab.WATCHLIST -> Unit
                                }
                            },
                            actions = {
                                KanimeIconButton(onClick = onToggleTheme) {
                                    Icon(
                                        imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = stringResource(R.string.action_toggle_theme),
                                        tint = if (isDarkTheme) IconTint.AMBER.color else IconTint.INDIGO.color
                                    )
                                }
                                if (currentTab == NavTab.HOME) {
                                    com.kanime.app.ui.screens.AniListProfileButton()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandWordmark() {
    Text(
        text = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Black
                )
            ) {
                append("K")
            }
            withStyle(
                SpanStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append("Anime")
            }
        },
        style = MaterialTheme.typography.titleLarge
    )
}

@Preview(name = "Shell Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Shell Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Shell Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Preview(name = "Shell Dark Foldable", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.FOLDABLE)
@Composable
private fun KAnimeShellPreview() {
    KAnimeTheme(animateTransition = false) {
        KAnimeShell(
            currentTab = NavTab.HOME,
            showChrome = true,
            isDarkTheme = isSystemInDarkTheme(),
            onSelectTab = {},
            onToggleTheme = {}
        ) { shellPad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = shellPad.barTop, bottom = shellPad.bottom),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "KAnime",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

/**
 * Popup shown at launch after an uncaught crash: the full report is readable in-place and can
 * be copied or shared without adb. Dismissing acknowledges it until the next crash.
 */
@Composable
private fun CrashReportDialog(
    report: java.io.File,
    reportText: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "KAnime crashed last time", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "You can copy or share the report below to help debug the problem.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(10.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = reportText,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                lineHeight = 12.sp
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            KanimeTextButton(onClick = {
                if (CrashHandler.copyToClipboard(context, report)) {
                    Toast.makeText(context, "Crash report copied to clipboard", Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            }) { Text("Copy report") }
        },
        dismissButton = {
            Row {
                KanimeTextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            CrashHandler.shareIntent(context, report)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    onDismiss()
                }) { Text("Share") }
                KanimeTextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    )
}
