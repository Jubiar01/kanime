package com.kanime.app.ui.screens

import androidx.compose.ui.draw.drawBehind
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalChristmasTheme
import com.kanime.app.ui.components.heroBannerIsImmersive
import com.kanime.app.ui.components.heroBannerExtendsUnderStatusBar
import com.kanime.app.ui.components.HeroStatusBarIcons
import com.kanime.app.ui.components.kanimePressable
import com.kanime.app.ui.components.KanimeCardDefaults
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.HomeSection
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeCard
import com.kanime.app.ui.components.AnimeCardSkeleton
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.HeroBannerCarousel
import com.kanime.app.ui.components.HeroBannerSkeleton
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.components.LocalKanimeSnackbar
import com.kanime.app.ui.components.RevealEpisodeButton
import com.kanime.app.ui.components.SectionHeader
import com.kanime.app.ui.components.rememberSharedShimmerPhase
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel

@Composable
fun HomeScreen(
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    onSeeAllClick: (HomeSection) -> Unit,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    isTabActive: Boolean = true,
    onBannerVisibleChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current

    fun handleToggleWatchlist(animeId: String) {
        val result = viewModel.toggleWatchlistWithUndo(animeId) ?: return
        if (result.isNowSaved) {
            snackbar?.showMessage(
                message = context.getString(R.string.snackbar_saved_watchlist, result.anime.title),
                actionLabel = context.getString(R.string.action_view_library),
                onAction = { viewModel.openSavedWatchlist() }
            )
        } else {
            snackbar?.showMessage(
                message = context.getString(R.string.snackbar_removed_watchlist, result.anime.title),
                actionLabel = context.getString(R.string.action_undo),
                onAction = { viewModel.restoreWatchlistItem(result.anime, result.previousIndex) }
            )
        }
    }

    fun handleRemoveHistory(entry: WatchHistoryEntry) {
        val snapshot = viewModel.removeHistoryItemWithUndo(entry.anime.id) ?: return
        snackbar?.showMessage(
            message = context.getString(R.string.snackbar_removed_history, entry.anime.title),
            actionLabel = context.getString(R.string.action_undo),
            onAction = { viewModel.restoreWatchHistory(snapshot) }
        )
    }

    fun handleRefresh(fromPull: Boolean) {
        viewModel.refreshHome { succeeded ->
            if (!succeeded && fromPull) {
                snackbar?.showMessage(
                    message = context.getString(R.string.snackbar_home_refresh_failed),
                    actionLabel = context.getString(R.string.action_retry),
                    onAction = { handleRefresh(fromPull = false) }
                )
            }
        }
    }

    HomeScreenContent(
        trending = uiState.trendingAnime,
        topAiring = uiState.topAiringAnime,
        seasonal = uiState.seasonalAnime,
        watchHistory = uiState.watchHistory,
        readingShelf = rememberReadingShelf(isTabActive, openSaved = { item ->
            viewModel.openAnimeAtChapter(item.anime, item.target?.chapter)
        }) { viewModel.openPlugins(manga = true) },
        watchlistIds = uiState.watchlistIds,
        isLoading = uiState.isLoadingHome,
        isRefreshing = uiState.isRefreshingHome,
        isOfflineFallback = uiState.homeFeedOffline,
        onRefresh = { handleRefresh(fromPull = true) },
        onRetryClick = { handleRefresh(fromPull = false) },
        onOpenAnime = { viewModel.openAnime(it) },
        onResumeHistory = { viewModel.resumeFromHistory(it) },
        onRemoveHistory = ::handleRemoveHistory,
        onToggleWatchlist = ::handleToggleWatchlist,
        onSeeAllClick = onSeeAllClick,
        onOpenWatchHistory = { viewModel.openWatchHistory() },
        onOpenDownloads = { viewModel.openDownloads() },
        topContentPadding = topContentPadding,
        bottomContentPadding = bottomContentPadding,
        isTabActive = isTabActive,
        onBannerVisibleChange = onBannerVisibleChange
    )
}

@Composable
internal fun HomeScreenContent(
    trending: List<Anime>,
    topAiring: List<Anime>,
    seasonal: List<Anime>,
    watchlistIds: Set<String>,
    onOpenAnime: (Anime) -> Unit,
    onToggleWatchlist: (String) -> Unit,
    onSeeAllClick: (HomeSection) -> Unit,
    watchHistory: List<WatchHistoryEntry> = emptyList(),
    isLoading: Boolean = false,
    isRefreshing: Boolean = false,
    isOfflineFallback: Boolean = false,
    onRefresh: () -> Unit = {},
    onRetryClick: () -> Unit = onRefresh,
    onResumeHistory: (WatchHistoryEntry) -> Unit = {},
    onRemoveHistory: (WatchHistoryEntry) -> Unit = {},
    onOpenWatchHistory: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    isTabActive: Boolean = true,
    readingShelf: ReadingShelf? = null,
    onBannerVisibleChange: (Boolean) -> Unit = {}
) {
    val windowSize = LocalWindowSizeClass.current
    val horizontalPad = windowSize.horizontalPadding
    val cardWidth = windowSize.cardWidth

    val heroItems = remember(seasonal, trending) {
        val base = if (seasonal.isNotEmpty()) seasonal else trending
        base.take(10)
    }
    val hasAniList = (LocalLists.current?.account?.collectAsStateWithLifecycle()?.value?.viewer ?: 0) > 0

    val continueItems = remember(watchHistory) {
        watchHistory
            .filterNot { it.isNearlyFinished && it.anime.episodes > 0 && it.episodeNumber >= it.anime.episodes }
            .take(15)
    }

    val hasAnyCatalog = heroItems.isNotEmpty() || trending.isNotEmpty() || topAiring.isNotEmpty() || seasonal.isNotEmpty()
    val pullRefreshState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val christmasTheme = LocalChristmasTheme.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusTopPx = with(density) { statusTop.roundToPx() }
    val heroUnderStatusBar = (heroItems.isNotEmpty() || isLoading) &&
        !isOfflineFallback &&
        heroBannerExtendsUnderStatusBar(windowSize, christmasTheme)
    val hasHero = heroItems.isNotEmpty() || isLoading
    val listTopPadding = when {
        heroUnderStatusBar -> 0.dp
        hasHero && !windowSize.useNavigationRail -> statusTop + KanimeSpacing.sm
        else -> topContentPadding
    }
    val toolbarThresholdPx = with(density) { (statusTop + 64.dp).roundToPx() }
    val bannerVisible by remember(listState, hasHero, toolbarThresholdPx) {
        derivedStateOf {
            if (!hasHero) {
                false
            } else {
                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "hero_carousel" }
                info != null && info.offset + info.size > toolbarThresholdPx
            }
        }
    }
    LaunchedEffect(bannerVisible) { onBannerVisibleChange(bannerVisible) }
    val heroStatusInset = if (heroUnderStatusBar) statusTop else 0.dp
    val atTop by remember(listState, heroUnderStatusBar, statusTopPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset <= (if (heroUnderStatusBar) statusTopPx else 0)
        }
    }
    val showStatusScrim = !windowSize.useNavigationRail && !atTop
    val statusScrimAlpha = if (LocalReducedMotion.current) null else animateFloatAsState(
        targetValue = if (showStatusScrim) 1f else 0f,
        animationSpec = tween(160),
        label = "HomeStatusScrim"
    )
    HeroStatusBarIcons(enabled = heroUnderStatusBar && isTabActive && atTop)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullRefreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (heroUnderStatusBar) statusTop + 8.dp else listTopPadding)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KanimeSpacing.maxContentWidth),
                contentPadding = PaddingValues(top = listTopPadding, bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
            ) {
                if (!isLoading && !hasAnyCatalog && readingShelf == null) {
                    item(key = "home_offline_empty", contentType = "offline_empty") {
                        Box(
                            modifier = Modifier
                                .fillParentMaxSize()
                                .padding(bottom = bottomContentPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                            ) {
                                EmptyStateView(
                                    icon = Icons.Default.WifiOff,
                                    title = stringResource(R.string.home_empty_title),
                                    actionLabel = stringResource(R.string.action_retry),
                                    onAction = onRetryClick
                                )
                                KanimeButton(
                                    text = stringResource(R.string.home_go_downloads),
                                    icon = Icons.Default.DownloadForOffline,
                                    style = KanimeButtonStyle.Tonal,
                                    onClick = onOpenDownloads
                                )
                            }
                        }
                    }
                } else {
                    if (isOfflineFallback || (!isLoading && !hasAnyCatalog)) {
                        item(key = "home_offline_banner", contentType = "status_banner") {
                            HomeOfflineBanner(
                                onRetryClick = onRetryClick,
                                onOpenDownloads = onOpenDownloads,
                                modifier = Modifier.padding(horizontal = horizontalPad)
                            )
                        }
                    }

                    item(key = "hero_carousel", contentType = "hero") {
                        Box {
                            if (heroItems.isEmpty() && isLoading) {
                                val heroImmersive = heroBannerIsImmersive(windowSize, LocalChristmasTheme.current)
                                Box(modifier = Modifier.padding(horizontal = if (heroImmersive) 0.dp else horizontalPad)) {
                                    HeroBannerSkeleton(statusBarInset = heroStatusInset)
                                }
                            } else if (heroItems.isNotEmpty()) {
                                HeroBannerCarousel(
                                    animes = heroItems,
                                    watchlistIds = watchlistIds,
                                    onWatchClick = onOpenAnime,
                                    onToggleWatchlist = onToggleWatchlist,
                                    isActive = isTabActive && readingShelf?.readerOpen != true,
                                    statusBarInset = heroStatusInset
                                )
                            }
                            // Scrolls with the banner; the top bar takes over once it is gone.
                            if (hasAniList) Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = heroStatusInset + 8.dp, end = horizontalPad),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                            ) {
                                AniListProfileButton()
                            }
                        }
                    }

                    if (continueItems.isNotEmpty()) {
                        item(key = "row_continue_watching", contentType = "continue_row") {
                            ContinueWatchingSection(
                                items = continueItems,
                                horizontalPad = horizontalPad,
                                cardWidth = if (windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact) {
                                    212.dp
                                } else {
                                    244.dp
                                },
                                onResumeHistory = onResumeHistory,
                                onOpenAnime = onOpenAnime,
                                onRemoveHistory = onRemoveHistory,
                                onSeeAllClick = onOpenWatchHistory
                            )
                        }
                    }

                    if (readingShelf != null) {
                        item(key = "row_continue_reading", contentType = "reading_row") {
                            ContinueReadingSection(readingShelf, horizontalPad)
                        }
                    }

                    if (hasAniList) item("anilist_home") {
                        ListHome(continueItems, readingShelf, horizontalPad)
                    }

                    if (trending.isNotEmpty() || isLoading) {
                        item(key = "row_trending", contentType = "anime_row") {
                            AnimeHorizontalSection(
                                title = stringResource(R.string.home_trending),
                                animes = trending,
                                isLoading = isLoading,
                                cardWidth = cardWidth,
                                horizontalPad = horizontalPad,
                                onAnimeClick = onOpenAnime,
                                onActionClick = { onSeeAllClick(HomeSection.TRENDING) }
                            )
                        }
                    }

                    if (topAiring.isNotEmpty() || isLoading) {
                        item(key = "row_airing", contentType = "anime_row") {
                            AnimeHorizontalSection(
                                title = stringResource(R.string.home_top_airing),
                                animes = topAiring,
                                isLoading = isLoading,
                                cardWidth = cardWidth,
                                horizontalPad = horizontalPad,
                                onAnimeClick = onOpenAnime,
                                onActionClick = { onSeeAllClick(HomeSection.TOP_AIRING) }
                            )
                        }
                    }

                    if (seasonal.isNotEmpty() || isLoading) {
                        item(key = "row_seasonal", contentType = "anime_row") {
                            AnimeHorizontalSection(
                                title = stringResource(R.string.home_seasonal),
                                animes = seasonal,
                                isLoading = isLoading,
                                cardWidth = cardWidth,
                                horizontalPad = horizontalPad,
                                onAnimeClick = onOpenAnime,
                                onActionClick = { onSeeAllClick(HomeSection.SEASONAL) }
                            )
                        }
                    }
                }
            }

            if (statusTop > 0.dp && (statusScrimAlpha != null || showStatusScrim)) {
                val scrim = MaterialTheme.colorScheme.background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusTop)
                        .align(Alignment.TopCenter)
                        .drawBehind {
                            val alpha = statusScrimAlpha?.value ?: 1f
                            if (alpha > 0f) drawRect(scrim, alpha = 0.94f * alpha)
                        }
                )
            }
        }
    }
}

@Composable
private fun HomeOfflineBanner(
    onRetryClick: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    KanimeCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = KanimeSpacing.md, vertical = KanimeSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Default.WifiOff,
                contentDescription = null,
                tint = IconTint.CORAL.color,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.home_offline_cached),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            KanimeTextButton(
                onClick = onOpenDownloads,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_go_downloads),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            KanimeTextButton(
                onClick = onRetryClick,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.action_retry),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingSection(
    items: List<WatchHistoryEntry>,
    horizontalPad: Dp,
    cardWidth: Dp,
    onResumeHistory: (WatchHistoryEntry) -> Unit,
    onOpenAnime: (Anime) -> Unit,
    onRemoveHistory: (WatchHistoryEntry) -> Unit,
    onSeeAllClick: () -> Unit
) {
    Column {
        SectionHeader(
            title = stringResource(R.string.home_continue_watching),
            actionLabel = stringResource(R.string.action_see_all),
            onActionClick = onSeeAllClick,
            modifier = Modifier.padding(horizontal = (horizontalPad - KanimeSpacing.lg).coerceAtLeast(0.dp))
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.xs))
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
        ) {
            items(
                items = items,
                key = { "cw_${it.anime.id}_${it.episodeNumber}" },
                contentType = { "continue_card" }
            ) { entry ->
                ContinueWatchingCard(
                    entry = entry,
                    modifier = Modifier.width(cardWidth),
                    onClick = { onResumeHistory(entry) },
                    onDetailsClick = { onOpenAnime(entry.anime) },
                    onRemoveClick = { onRemoveHistory(entry) }
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val spoilers = LocalEpisodeSpoilers.current
    val isHidden = spoilers.hides(entry.anime.id, entry.episodeNumber)

    val cardShape = KanimeCardDefaults.shape()
    Column(
        modifier = modifier
            .kanimePressable(onClick = onClick, role = Role.Button, pressedScale = 0.975f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(cardShape)
                .christmasCardFrame(cardShape)
                .background(colorScheme.surfaceContainerHigh)
        ) {
            if (isHidden) {
                RevealEpisodeButton(
                    animeId = entry.anime.id,
                    number = entry.episodeNumber,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                val thumbRequest = rememberBoundedImageRequest(
                    url = entry.episodeThumbnail.ifBlank { entry.anime.bannerUrl.ifBlank { entry.anime.coverUrl } },
                    widthDp = 244.dp,
                    heightDp = 138.dp
                )
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = entry.anime.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp),
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.90f),
                    contentColor = colorScheme.onSurface
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.action_resume),
                            tint = IconTint.CORAL.color,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(KanimeSpacing.sm),
                shape = PillShape,
                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                contentColor = colorScheme.onSurface
            ) {
                Text(
                    text = stringResource(R.string.episode_label, entry.episodeNumber),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            Surface(
                onClick = onRemoveClick,
                shape = CircleShape,
                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                contentColor = colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(KanimeSpacing.sm)
                    .size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_remove_history),
                        tint = IconTint.CORAL.color,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (entry.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(colorScheme.surfaceContainerLowest.copy(alpha = 0.45f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(entry.progressFraction.coerceIn(0.04f, 1f))
                            .fillMaxHeight()
                            .background(colorScheme.primary)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, top = KanimeSpacing.sm, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = entry.anime.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val progressSubtitle = when {
                    entry.isNearlyFinished -> stringResource(R.string.history_completed)
                    entry.durationMs > 0L && entry.positionMs > 0L -> {
                        val minsLeft = ((entry.durationMs - entry.positionMs) / 60_000L).toInt().coerceAtLeast(1)
                        stringResource(R.string.episode_minutes_left, minsLeft)
                    }
                    else -> stringResource(R.string.history_started)
                }
                Text(
                    text = progressSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            KanimeIconButton(
                onClick = onDetailsClick,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.action_details),
                    tint = IconTint.BLUE.color,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AnimeHorizontalSection(
    title: String,
    animes: List<Anime>,
    isLoading: Boolean,
    cardWidth: Dp,
    horizontalPad: Dp,
    onAnimeClick: (Anime) -> Unit,
    onActionClick: () -> Unit
) {
    Column {
        SectionHeader(
            title = title,
            onActionClick = onActionClick,
            modifier = Modifier.padding(horizontal = (horizontalPad - KanimeSpacing.lg).coerceAtLeast(0.dp))
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.xs))
        if (animes.isEmpty() && isLoading) {
            val sharedShimmer = rememberSharedShimmerPhase()
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
            ) {
                items(4, contentType = { "skeleton" }) {
                    AnimeCardSkeleton(
                        modifier = Modifier.width(cardWidth),
                        phaseState = sharedShimmer
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
            ) {
                items(animes, key = { it.id }, contentType = { "anime_card" }) { anime ->
                    AnimeCard(
                        anime = anime,
                        modifier = Modifier.width(cardWidth),
                        onClick = { onAnimeClick(anime) }
                    )
                }
            }
        }
    }
}

@Preview(name = "Home Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Home Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Home Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Preview(name = "Home Dark Foldable", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.FOLDABLE)
@Composable
private fun HomeScreenPreview() {
    val samples = AnimeRepository.sampleAnimes
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HomeScreenContent(
                trending = samples,
                topAiring = samples,
                seasonal = samples,
                watchlistIds = setOf(samples.first().id),
                onOpenAnime = {},
                onToggleWatchlist = {},
                onSeeAllClick = {}
            )
        }
    }
}
