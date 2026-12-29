package com.kanime.app.ui.screens

import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.DownloadLibraryEntry
import com.kanime.app.data.download.SmartDownloadCleanup
import com.kanime.app.data.download.computeDownloadFraction
import com.kanime.app.data.download.computeStorageSummary
import com.kanime.app.data.download.formatDownloadBytes
import com.kanime.app.data.model.Anime
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.EpisodeDownloadProgressIndicatorContent
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.components.LocalKanimeSnackbar
import com.kanime.app.ui.components.RevealEpisodeButton
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.ui.viewmodel.LibraryTab
import com.kanime.app.ui.viewmodel.NavTab

@Composable
fun WatchlistScreen(
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true,
    onToggleTheme: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current
    // Warm tabs remain composed. Decode metadata and sort transfers only for the visible list.
    val showDownloads = uiState.currentTab == NavTab.WATCHLIST && uiState.selectedLibraryTab == LibraryTab.DOWNLOADS
    val downloadEntries: List<DownloadLibraryEntry>? = if (showDownloads) {
        DownloadEngine.libraryEntriesFlow.collectAsStateWithLifecycle(initialValue = null).value
    } else emptyList()
    val watchedEpisodeKeys: Set<String> = if (showDownloads) {
        WatchHistoryStore.watchedEpisodeKeysFlow.collectAsStateWithLifecycle().value
    } else emptySet()
    val downloadMaxStorageMb: Int = if (showDownloads) {
        CatalogConfig.downloadMaxStorageMbFlow.collectAsStateWithLifecycle().value
    } else 0

    val watchlistAnime = remember(uiState.savedWatchlist, uiState.watchlistIds) {
        if (uiState.savedWatchlist.isNotEmpty() || uiState.watchlistIds.isEmpty()) {
            uiState.savedWatchlist
        } else {
            viewModel.allAnime.filter { uiState.watchlistIds.contains(it.id) }
        }
    }

    fun showToastOrSnackbar(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        if (snackbar != null) {
            snackbar.showMessage(message = message, actionLabel = actionLabel, onAction = onAction)
        } else {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    WatchlistScreenContent(
        watchlistAnime = watchlistAnime,
        historyItems = uiState.watchHistory,
        downloadItems = downloadEntries.orEmpty(),
        downloadsLoading = downloadEntries == null,
        watchedEpisodeKeys = watchedEpisodeKeys,
        maxStorageMb = downloadMaxStorageMb,
        onClearWatchedDownloads = {
            val activeKey = uiState.playingEpisode?.let { (anime, ep) ->
                SmartDownloadCleanup.playbackKey(anime.id, ep.episodeNumber)
            }
            val (deletedCount, freedBytes) = SmartDownloadCleanup.deleteWatchedDownloads(
                context = context,
                activePlaybackKey = activeKey,
                keepLastWatched = false,
            )
            if (deletedCount > 0) {
                showToastOrSnackbar(
                    context.getString(
                        R.string.library_cleared_watched_toast,
                        deletedCount,
                        formatDownloadBytes(freedBytes),
                    )
                )
            }
        },
        onToggleTheme = onToggleTheme,
        selectedTab = uiState.selectedLibraryTab,
        onSelectTab = { viewModel.selectLibraryTab(it) },
        onOpenAnime = { viewModel.openAnime(it) },
        onRemoveWatchlist = { anime ->
            val result = viewModel.toggleWatchlistWithUndo(anime.id)
            if (result != null && !result.isNowSaved) {
                showToastOrSnackbar(
                    message = context.getString(R.string.snackbar_removed_watchlist, result.anime.title),
                    actionLabel = context.getString(R.string.action_undo),
                    onAction = { viewModel.restoreWatchlistItem(result.anime, result.previousIndex) }
                )
            }
        },
        onResumeHistory = { viewModel.resumeFromHistory(it) },
        onRemoveHistory = { animeId ->
            val snapshot = viewModel.removeHistoryItemWithUndo(animeId)
            val removedTitle = snapshot?.entries?.firstOrNull()?.anime?.title
            if (snapshot != null && !removedTitle.isNullOrBlank()) {
                showToastOrSnackbar(
                    message = context.getString(R.string.snackbar_removed_history, removedTitle),
                    actionLabel = context.getString(R.string.action_undo),
                    onAction = { viewModel.restoreWatchHistory(snapshot) }
                )
            }
        },
        onClearHistory = {
            val snapshot = viewModel.clearWatchHistoryWithUndo()
            if (snapshot != null) {
                showToastOrSnackbar(
                    message = context.getString(R.string.snackbar_cleared_history),
                    actionLabel = context.getString(R.string.action_undo),
                    onAction = { viewModel.restoreWatchHistory(snapshot) }
                )
            }
        },
        onPlayDownload = { entry ->
            viewModel.playDownloadedEpisode(
                animeId = entry.animeId,
                animeTitle = entry.animeTitle,
                thumbnail = entry.thumbnail,
                episodeNumber = entry.episodeNumber,
                episodeTitle = entry.episodeTitle,
                episodeId = entry.episodeId,
            )
        },
        onOpenDownloadAnime = { entry ->
            viewModel.openAnimeFromDownload(
                animeId = entry.animeId,
                animeTitle = entry.animeTitle,
                thumbnail = entry.thumbnail,
            )
        },
        onRetryDownload = { entry ->
            DownloadEngine.retryDownload(context, entry)
            showToastOrSnackbar(context.getString(R.string.snackbar_download_retrying, entry.episodeNumber))
        },
        onRetryFailedDownloads = {
            val count = DownloadEngine.retryAllFailed(context, downloadEntries.orEmpty())
            if (count > 0) {
                val msg = if (count == 1) {
                    context.getString(R.string.snackbar_download_retrying, 1)
                } else {
                    context.getString(R.string.snackbar_download_retrying_batch, count)
                }
                showToastOrSnackbar(msg)
            }
        },
        onRemoveDownload = { entry ->
            DownloadEngine.removeDownload(context, entry.id)
            showToastOrSnackbar(context.getString(R.string.snackbar_download_deleted))
        },
        onClearDownloads = {
            DownloadEngine.clearAllDownloads(context)
            showToastOrSnackbar(context.getString(R.string.snackbar_download_deleted))
        },
        onNavigateExplore = { viewModel.selectTab(NavTab.EXPLORE) },
        onNavigateHome = { viewModel.selectTab(NavTab.HOME) },
        onNavigateSettings = { viewModel.selectTab(NavTab.SETTINGS) },
        topContentPadding = topContentPadding,
        bottomContentPadding = bottomContentPadding,
        showHeaderTitle = showHeaderTitle
    )
}

@Composable
internal fun WatchlistScreenContent(
    watchlistAnime: List<Anime>,
    historyItems: List<WatchHistoryEntry>,
    downloadItems: List<DownloadLibraryEntry> = emptyList(),
    selectedTab: LibraryTab? = null,
    onSelectTab: ((LibraryTab) -> Unit)? = null,
    onOpenAnime: (Anime) -> Unit,
    onRemoveWatchlist: ((Anime) -> Unit)? = null,
    onResumeHistory: (WatchHistoryEntry) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayDownload: (DownloadLibraryEntry) -> Unit = {},
    onOpenDownloadAnime: (DownloadLibraryEntry) -> Unit = {},
    onRetryDownload: (DownloadLibraryEntry) -> Unit = {},
    onRetryFailedDownloads: () -> Unit = {},
    onRemoveDownload: (DownloadLibraryEntry) -> Unit = {},
    onClearDownloads: () -> Unit = {},
    watchedEpisodeKeys: Set<String> = emptySet(),
    maxStorageMb: Int = 0,
    onClearWatchedDownloads: () -> Unit = {},
    onNavigateExplore: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateSettings: (() -> Unit)? = null,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true,
    downloadsLoading: Boolean = false,
    onToggleTheme: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current
    val windowSize = LocalWindowSizeClass.current
    val horizontalPad = windowSize.horizontalPadding

    var localTab by rememberSaveable { mutableStateOf(LibraryTab.SAVED) }
    val activeTab = selectedTab ?: localTab
    fun switchTab(tab: LibraryTab) {
        localTab = tab
        onSelectTab?.invoke(tab)
    }

    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(activeTab) { mutableStateOf(LibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
    val query = search.trim()
    val filtered = query.isNotEmpty() || filter != LibraryFilter.ALL
    // Switching sections or clearing a search returns to the previous browsing position.
    val savedGrid = rememberLazyGridState()
    val historyGrid = rememberLazyGridState()
    val downloadGrid = rememberLazyGridState()
    val grid = if (filtered) {
        key(activeTab, query, filter) { rememberLazyGridState() }
    } else when (activeTab) {
        LibraryTab.SAVED -> savedGrid
        LibraryTab.HISTORY -> historyGrid
        LibraryTab.DOWNLOADS -> downloadGrid
    }

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var includeStats by remember(showClearHistoryDialog) { mutableStateOf(false) }
    var stats by rememberSaveable { mutableStateOf(false) }
    if (stats && com.kanime.app.BuildConfig.WRAPPED) StatsScreen { stats = false }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }
    var showClearWatchedDialog by remember { mutableStateOf(false) }
    var deleteDownloadTarget by remember { mutableStateOf<DownloadLibraryEntry?>(null) }

    val showClearAction = when (activeTab) {
        LibraryTab.HISTORY -> historyItems.isNotEmpty()
        LibraryTab.DOWNLOADS -> downloadItems.isNotEmpty()
        LibraryTab.SAVED -> false
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = KanimeSpacing.maxContentWidth)
                .fillMaxSize()
                .padding(top = topContentPadding)
        ) {
            LibraryHeader(
                modifier = Modifier.padding(horizontal = horizontalPad),
                showTitle = showHeaderTitle,
                search = search,
                onSearch = { search = it },
                filter = filter,
                onFilter = { filter = it },
                activeTab = activeTab,
                onSelectTab = ::switchTab,
                onToggleTheme = onToggleTheme,
                onWrapped = { stats = true },
                onClear = if (showClearAction && !filtered) {
                    {
                        if (activeTab == LibraryTab.HISTORY) showClearHistoryDialog = true
                        else showClearDownloadsDialog = true
                    }
                } else null
            )
            Spacer(Modifier.height(KanimeSpacing.sm))

            @Composable
            fun NoMatches() {
                Box(Modifier.fillMaxSize().padding(bottom = bottomContentPadding), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Default.Search,
                        title = "No matching titles",
                        actionLabel = if (filter == LibraryFilter.ALL) "Clear search" else "Reset filters",
                        onAction = {
                            search = ""
                            filter = LibraryFilter.ALL
                        }
                    )
                }
            }

            when (activeTab) {
                LibraryTab.SAVED -> {
                    val ordered = remember(watchlistAnime, sort) { sort.order(watchlistAnime) }
                    val results = remember(ordered, query, filter) {
                        savedLibraryResults(ordered, query, filter)
                    }
                    val resume = remember(historyItems, filtered) {
                        if (filtered) null else latestResumableEpisode(historyItems)
                    }
                    if (results.isEmpty() && filtered) {
                        NoMatches()
                    } else {
                        SavedLibraryGrid(
                            titles = results,
                            resume = resume,
                            sort = sort,
                            onSort = { sort = it },
                            state = grid,
                            horizontalPad = horizontalPad,
                            bottomPad = bottomContentPadding,
                            onOpen = onOpenAnime,
                            onRemove = onRemoveWatchlist,
                            onResume = onResumeHistory,
                            onExplore = onNavigateExplore
                        )
                    }
                }

                LibraryTab.HISTORY -> {
                    val historyResults = remember(historyItems, query, filter) {
                        if (!filtered) historyItems else historyItems.filter { entry ->
                            entry.anime.matchesLibraryQuery(query) && when (filter) {
                                LibraryFilter.IN_PROGRESS -> !entry.isNearlyFinished
                                LibraryFilter.WATCHED -> entry.isNearlyFinished
                                else -> true
                            }
                        }
                    }
                    if (filtered && historyResults.isEmpty()) {
                        NoMatches()
                    } else if (historyItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = bottomContentPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateView(
                                icon = Icons.Default.History,
                                title = stringResource(R.string.library_empty_history_title),
                                actionLabel = stringResource(R.string.library_empty_history_cta),
                                onAction = onNavigateHome
                            )
                        }
                    } else {
                        val watchedKeys by WatchHistoryStore.watchedEpisodeKeysFlow.collectAsStateWithLifecycle()
                        val completedBySeries = remember(watchedKeys) {
                            watchedKeys.groupBy(
                                keySelector = { it.substringBeforeLast(':') },
                                valueTransform = { it.substringAfterLast(':').toIntOrNull() }
                            ).mapValues { (_, numbers) -> episodeRanges(numbers.filterNotNull().sorted()) }
                        }
                        val historyColumns = if (windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact) {
                            GridCells.Fixed(1)
                        } else {
                            GridCells.Adaptive(minSize = 330.dp)
                        }
                        LazyVerticalGrid(
                            columns = historyColumns,
                            state = grid,
                            contentPadding = PaddingValues(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = KanimeSpacing.xs,
                                bottom = bottomContentPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                historyResults,
                                key = { "${it.anime.id}_${it.episodeNumber}" },
                                contentType = { "history_card" }
                            ) { entry ->
                                WatchHistoryCard(
                                    entry = entry,
                                    completedEpisodes = completedBySeries[entry.anime.id].orEmpty(),
                                    onResumeClick = { onResumeHistory(entry) },
                                    onDetailsClick = { onOpenAnime(entry.anime) },
                                    onRemoveClick = { onRemoveHistory(entry.anime.id) }
                                )
                            }
                        }
                    }
                }

                LibraryTab.DOWNLOADS -> {
                    val downloadResults = remember(downloadItems, query, filter) {
                        if (!filtered) downloadItems else downloadItems.filter { entry ->
                            entry.animeTitle.contains(query, ignoreCase = true) && when (filter) {
                                LibraryFilter.DOWNLOADED -> entry.isCompleted
                                LibraryFilter.ACTIVE -> entry.isActive
                                LibraryFilter.FAILED -> entry.isFailed
                                else -> true
                            }
                        }
                    }
                    if (downloadsLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (filtered && downloadResults.isEmpty()) {
                        NoMatches()
                    } else if (downloadItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = bottomContentPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateView(
                                icon = Icons.Default.DownloadForOffline,
                                title = stringResource(R.string.library_empty_downloads_title),
                                actionLabel = stringResource(R.string.library_empty_downloads_cta),
                                onAction = onNavigateExplore
                            )
                        }
                    } else {
                        val storageSummary = remember(downloadResults, watchedEpisodeKeys, maxStorageMb) {
                            computeStorageSummary(downloadResults, watchedEpisodeKeys, maxStorageMb)
                        }
                        val (activeCount, failedCount) = remember(downloadResults) {
                            var active = 0
                            var failed = 0
                            for (entry in downloadResults) {
                                if (entry.isActive) active++
                                if (entry.isFailed) failed++
                            }
                            active to failed
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad)
                                .padding(bottom = KanimeSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val summary = buildString {
                                    append("${downloadResults.size} episode${if (downloadResults.size == 1) "" else "s"}")
                                    val capBytes = storageSummary.maxBytes
                                    if (capBytes != null && capBytes > 0L) {
                                        append(
                                            " · " + stringResource(
                                                R.string.library_storage_usage,
                                                formatDownloadBytes(storageSummary.totalBytes),
                                                formatDownloadBytes(capBytes),
                                            )
                                        )
                                    } else if (storageSummary.totalBytes > 0L) {
                                        append(" · ${formatDownloadBytes(storageSummary.totalBytes)}")
                                    }
                                    if (activeCount > 0) {
                                        append(" · $activeCount active")
                                    }
                                }
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (storageSummary.isOverLimit) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (storageSummary.watchedCount > 0 && !filtered) {
                                        KanimeTextButton(
                                            onClick = { showClearWatchedDialog = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.library_clear_watched_downloads,
                                                    storageSummary.watchedCount,
                                                ),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                    if (failedCount > 0 && !filtered) {
                                        KanimeTextButton(
                                            onClick = onRetryFailedDownloads,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = null,
                                                tint = IconTint.TEAL.color,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "${stringResource(R.string.library_retry_failed)} ($failedCount)",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                            storageSummary.usageFraction?.let { fraction ->
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = if (storageSummary.isNearLimit) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    strokeCap = StrokeCap.Round,
                                )
                            }
                        }

                        val downloadColumns = if (windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact) {
                            GridCells.Fixed(1)
                        } else {
                            GridCells.Adaptive(minSize = 330.dp)
                        }
                        LazyVerticalGrid(
                            columns = downloadColumns,
                            state = grid,
                            contentPadding = PaddingValues(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = KanimeSpacing.xs,
                                bottom = bottomContentPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                downloadResults,
                                key = { it.id },
                                contentType = { "download_card" }
                            ) { entry ->
                                DownloadedEpisodeCard(
                                    entry = entry,
                                    onCardClick = {
                                        when {
                                            entry.isCompleted -> onPlayDownload(entry)
                                            entry.isFailed -> onRetryDownload(entry)
                                            else -> onOpenDownloadAnime(entry)
                                        }
                                    },
                                    onIndicatorClick = {
                                        fun showDownloadStatus(
                                            msg: String,
                                            actionLabel: String? = null,
                                            onAction: (() -> Unit)? = null
                                        ) {
                                            if (snackbar != null) {
                                                snackbar.showMessage(msg, actionLabel = actionLabel, onAction = onAction)
                                            } else {
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        when {
                                            entry.isCompleted -> onPlayDownload(entry)
                                            entry.isFailed -> onRetryDownload(entry)
                                            entry.isPreparing -> showDownloadStatus(
                                                context.getString(R.string.snackbar_download_preparing, entry.episodeNumber)
                                            )
                                            entry.state == Download.STATE_DOWNLOADING ||
                                                entry.state == Download.STATE_RESTARTING -> showDownloadStatus(
                                                context.getString(
                                                    R.string.snackbar_download_progress,
                                                    entry.percentDownloaded.toInt().coerceIn(0, 100)
                                                )
                                            )
                                            entry.state == Download.STATE_QUEUED -> {
                                                if (CatalogConfig.downloadWifiOnly) {
                                                    showDownloadStatus(
                                                        msg = context.getString(R.string.snackbar_download_waiting_wifi),
                                                        actionLabel = if (onNavigateSettings != null) {
                                                            context.getString(R.string.nav_settings)
                                                        } else null,
                                                        onAction = onNavigateSettings
                                                    )
                                                } else {
                                                    showDownloadStatus(context.getString(R.string.snackbar_download_queued))
                                                }
                                            }
                                            else -> onOpenDownloadAnime(entry)
                                        }
                                    },
                                    onDetailsClick = { onOpenDownloadAnime(entry) },
                                    onRemoveClick = {
                                        if (entry.isCompleted) {
                                            deleteDownloadTarget = entry
                                        } else {
                                            onRemoveDownload(entry)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.library_clear_history_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.library_clear_history_body))
                    if (com.kanime.app.BuildConfig.WRAPPED) {
                        Text(stringResource(R.string.ui_statistics_are_kept_unless_selected_belo))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(includeStats, { includeStats = it })
                            Text(stringResource(R.string.ui_also_delete_statistics_and_stop_tracking))
                        }
                    }
                }
            },
            confirmButton = {
                KanimeFilledButton(onClick = {
                    if (includeStats) com.kanime.app.data.stats.ActivityRepository.delete()
                    onClearHistory()
                    showClearHistoryDialog = false
                }) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showClearWatchedDialog) {
        val watchedSummary = remember(downloadItems, watchedEpisodeKeys, maxStorageMb) {
            computeStorageSummary(downloadItems, watchedEpisodeKeys, maxStorageMb)
        }
        AlertDialog(
            onDismissRequest = { showClearWatchedDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.library_clear_watched_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.library_clear_watched_body,
                        watchedSummary.watchedCount,
                        formatDownloadBytes(watchedSummary.watchedBytes),
                    )
                )
            },
            confirmButton = {
                KanimeFilledButton(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        onClearWatchedDownloads()
                        showClearWatchedDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { showClearWatchedDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showClearDownloadsDialog) {
        val totalBytes = downloadItems.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
        AlertDialog(
            onDismissRequest = { showClearDownloadsDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.library_clear_downloads_title)) },
            text = { Text(stringResource(R.string.library_clear_downloads_body, formatDownloadBytes(totalBytes))) },
            confirmButton = {
                KanimeFilledButton(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        onClearDownloads()
                        showClearDownloadsDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { showClearDownloadsDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deleteDownloadTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteDownloadTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.library_delete_download_title)) },
            text = { Text(stringResource(R.string.library_delete_download_body, target.animeTitle, target.episodeNumber)) },
            confirmButton = {
                KanimeFilledButton(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    onClick = {
                        onRemoveDownload(target)
                        deleteDownloadTarget = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { deleteDownloadTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DownloadedEpisodeCard(
    entry: DownloadLibraryEntry,
    onCardClick: () -> Unit,
    onIndicatorClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val resolvedFraction = computeDownloadFraction(
        percentDownloaded = entry.percentDownloaded,
        bytesDownloaded = entry.bytesDownloaded,
        contentLength = entry.contentLength,
    )
    val validPct = resolvedFraction?.let { (it * 100f).coerceIn(0f, 100f) } ?: -1f

    KanimeCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onCardClick
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(KanimeSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.small)
                        .background(colorScheme.surfaceContainerHighest)
                ) {
                    if (LocalEpisodeSpoilers.current.hides(entry.animeId, entry.episodeNumber)) {
                        RevealEpisodeButton(entry.animeId, entry.episodeNumber, Modifier.align(Alignment.Center))
                    } else {
                        val thumbRequest = rememberBoundedImageRequest(
                            url = entry.thumbnail,
                            widthDp = 116.dp,
                            heightDp = 66.dp
                        )
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (entry.isCompleted) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(32.dp),
                                shape = CircleShape,
                                color = colorScheme.primary.copy(alpha = 0.92f),
                                contentColor = colorScheme.onPrimary
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.action_play),
                                        tint = IconTint.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        shape = PillShape,
                        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                        contentColor = colorScheme.onSurface
                    ) {
                        Text(
                            text = stringResource(R.string.episode_label, entry.episodeNumber),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(KanimeSpacing.md))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = entry.animeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val cleanEpTitle = entry.episodeTitle.trim()
                    val epSubtitle = if (
                        cleanEpTitle.isNotBlank() &&
                        !cleanEpTitle.equals("Episode ${entry.episodeNumber}", ignoreCase = true)
                    ) {
                        cleanEpTitle
                    } else {
                        stringResource(R.string.episode_number, entry.episodeNumber)
                    }
                    Text(
                        text = epSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val (statusText, statusColor) = when {
                        entry.state == Download.STATE_COMPLETED -> {
                            val sizePart = formatDownloadBytes(entry.bytesDownloaded)
                            val subPart = if (entry.subtitleCount > 0) {
                                " · ${entry.subtitleCount} sub${if (entry.subtitleCount == 1) "" else "s"}"
                            } else ""
                            "$sizePart$subPart" to colorScheme.primary
                        }
                        entry.state == Download.STATE_DOWNLOADING -> {
                            val pctText = if (validPct >= 0f) "${validPct.toInt().coerceIn(0, 100)}%" else "…"
                            val sizeText = formatDownloadBytes(entry.bytesDownloaded)
                            val totalText = if (entry.contentLength > 0L) " / ${formatDownloadBytes(entry.contentLength)}" else ""
                            "Downloading · $pctText · $sizeText$totalText" to colorScheme.primary
                        }
                        entry.state == Download.STATE_RESTARTING -> {
                            "Resuming…" to colorScheme.primary
                        }
                        entry.state == Download.STATE_QUEUED -> {
                            val waitLabel = if (CatalogConfig.downloadWifiOnly) "Waiting for Wi-Fi…" else "Queued"
                            val pctSuffix = if (validPct >= 1f) " · ${validPct.toInt()}%" else ""
                            "$waitLabel$pctSuffix" to colorScheme.onSurfaceVariant
                        }
                        entry.isPreparing -> {
                            "Preparing…" to colorScheme.primary
                        }
                        entry.state == Download.STATE_FAILED -> {
                            "Failed · Tap to retry" to colorScheme.error
                        }
                        entry.state == Download.STATE_STOPPED -> {
                            val pctSuffix = if (validPct >= 1f) " · ${validPct.toInt()}%" else ""
                            "Paused$pctSuffix" to colorScheme.onSurfaceVariant
                        }
                        else -> "Pending" to colorScheme.onSurfaceVariant
                    }

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(KanimeSpacing.sm))

                EpisodeDownloadProgressIndicatorContent(
                    state = entry.state,
                    percentDownloaded = entry.percentDownloaded,
                    bytesDownloaded = entry.bytesDownloaded,
                    contentLength = entry.contentLength,
                    isPreparing = entry.isPreparing,
                    onClick = onIndicatorClick,
                    size = 42.dp,
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    KanimeIconButton(
                        onClick = onRemoveClick,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_delete_download),
                            tint = IconTint.CORAL.color,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    KanimeIconButton(
                        onClick = onDetailsClick,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.action_details),
                            tint = IconTint.BLUE.color,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (entry.isActive || entry.state == Download.STATE_STOPPED) {
                if (validPct >= 1f) {
                    val animatedBarProgress by animateFloatAsState(
                        targetValue = resolvedFraction ?: 0f,
                        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 250),
                        label = "LibraryDownloadLinearProgress",
                    )
                    LinearProgressIndicator(
                        progress = { animatedBarProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = if (entry.state == Download.STATE_DOWNLOADING) colorScheme.primary else colorScheme.primary.copy(alpha = 0.6f),
                        trackColor = colorScheme.primary.copy(alpha = 0.14f),
                        strokeCap = StrokeCap.Butt,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = colorScheme.primary,
                        trackColor = colorScheme.primary.copy(alpha = 0.14f),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchHistoryCard(
    entry: WatchHistoryEntry,
    completedEpisodes: String,
    onResumeClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    KanimeCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onResumeClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(KanimeSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(if (LocalWindowSizeClass.current.screenWidthDp < 360) 96.dp else 116.dp)
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.small)
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                if (LocalEpisodeSpoilers.current.hides(entry.anime.id, entry.episodeNumber)) {
                    RevealEpisodeButton(entry.anime.id, entry.episodeNumber, Modifier.align(Alignment.Center))
                } else {
                    val thumbRequest = rememberBoundedImageRequest(
                        url = entry.episodeThumbnail.ifBlank { entry.anime.bannerUrl.ifBlank { entry.anime.coverUrl } },
                        widthDp = 120.dp,
                        heightDp = 68.dp
                    )
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(32.dp),
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                        contentColor = colorScheme.onSurface
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (entry.isNearlyFinished) Icons.Default.Replay else Icons.Default.PlayArrow,
                                contentDescription = stringResource(if (entry.isNearlyFinished) R.string.action_replay else R.string.action_resume),
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    shape = PillShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                    contentColor = colorScheme.onSurface
                ) {
                    Text(
                        text = stringResource(R.string.episode_label, entry.episodeNumber),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                if (entry.durationMs > 0L || entry.manuallyCompleted) {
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

            Spacer(modifier = Modifier.width(KanimeSpacing.md))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = entry.anime.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val completion = if (completedEpisodes.isNotBlank()) {
                    stringResource(R.string.history_completed_episodes, completedEpisodes)
                } else null
                val progressLabel = when {
                    entry.isNearlyFinished && completion != null -> completion
                    entry.isNearlyFinished -> stringResource(R.string.history_completed)
                    entry.positionMs > 0L && entry.durationMs > 0L ->
                        "${formatDurationMs(entry.positionMs)} / ${formatDurationMs(entry.durationMs)}"
                    entry.positionMs > 0L -> formatDurationMs(entry.positionMs)
                    else -> stringResource(R.string.history_started)
                }
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    maxLines = if (entry.isNearlyFinished) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatRelativeTime(entry.watchedAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (!entry.isNearlyFinished && completion != null) {
                    Text(
                        text = completion,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                KanimeIconButton(
                    onClick = onRemoveClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_remove_history),
                        tint = IconTint.CORAL.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
                KanimeIconButton(
                    onClick = onDetailsClick,
                    modifier = Modifier.size(36.dp)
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
}

private fun episodeRanges(numbers: List<Int>): String = buildString {
    var i = 0
    while (i < numbers.size) {
        if (isNotEmpty()) append(", ")
        val start = numbers[i]
        append(start)
        while (i < numbers.lastIndex && numbers[i + 1] == numbers[i] + 1) i++
        if (numbers[i] != start) append("–").append(numbers[i])
        i++
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%02d:%02d", mins, secs)
}

private fun formatRelativeTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Now"
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Now"
        diffSec < 3600L -> "${diffSec / 60L}m"
        diffSec < 86400L -> "${diffSec / 3600L}h"
        diffSec < 172800L -> "1d"
        else -> "${diffSec / 86400L}d"
    }
}

@Preview(name = "Library Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Library Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Library Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Preview(name = "Library Dark Foldable", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.FOLDABLE)
@Composable
private fun WatchlistScreenPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            WatchlistScreenContent(
                watchlistAnime = AnimeRepository.sampleAnimes,
                historyItems = emptyList(),
                downloadItems = emptyList(),
                onOpenAnime = {},
                onResumeHistory = {},
                onRemoveHistory = {},
                onClearHistory = {},
                onNavigateExplore = {},
                onNavigateHome = {}
            )
        }
    }
}
