package com.kanime.app.ui.screens

import com.kanime.app.ui.components.KanimeChoiceGroup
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.kanime.app.data.download.computeDownloadFraction
import com.kanime.app.data.download.formatDownloadBytes
import com.kanime.app.data.model.Anime
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeCard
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
    showHeaderTitle: Boolean = true
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current
    val downloadsMap by DownloadEngine.downloads.collectAsStateWithLifecycle()
    val pendingIds by DownloadEngine.pendingEpisodeIds.collectAsStateWithLifecycle()

    val downloadEntries = remember(downloadsMap, pendingIds) {
        DownloadEngine.libraryEntries(downloadsMap, pendingIds)
    }

    val watchlistAnime = remember(uiState.savedWatchlist, uiState.watchlistIds) {
        if (uiState.savedWatchlist.isNotEmpty()) {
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
        downloadItems = downloadEntries,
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
            val count = DownloadEngine.retryAllFailed(context, downloadEntries)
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
    onNavigateExplore: () -> Unit,
    onNavigateHome: () -> Unit,
    onNavigateSettings: (() -> Unit)? = null,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current
    val windowSize = LocalWindowSizeClass.current
    val horizontalPad = windowSize.horizontalPadding
    val minCellSize = windowSize.gridMinCellSize

    var localTab by rememberSaveable { mutableStateOf(LibraryTab.SAVED) }
    val activeTab = selectedTab ?: localTab
    fun switchTab(tab: LibraryTab) {
        localTab = tab
        onSelectTab?.invoke(tab)
    }

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var includeStats by remember(showClearHistoryDialog) { mutableStateOf(false) }
    var stats by rememberSaveable { mutableStateOf(false) }
    if (stats && com.kanime.app.BuildConfig.WRAPPED) StatsScreen { stats = false }
    var showClearDownloadsDialog by remember { mutableStateOf(false) }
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
                .fillMaxSize()
                .widthIn(max = KanimeSpacing.maxContentWidth)
                .padding(top = topContentPadding)
        ) {
            if (showHeaderTitle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )

                    if (com.kanime.app.BuildConfig.WRAPPED) {
                        KanimeTextButton(onClick = { stats = true }) { Text("Your stats") }
                    }
                    if (showClearAction) {
                        KanimeTextButton(
                            onClick = {
                                if (activeTab == LibraryTab.HISTORY) {
                                    showClearHistoryDialog = true
                                } else if (activeTab == LibraryTab.DOWNLOADS) {
                                    showClearDownloadsDialog = true
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(KanimeSpacing.md))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanimeChoiceGroup(
                    options = LibraryTab.entries,
                    selectedOption = activeTab,
                    onSelect = ::switchTab,
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    icon = { tab ->
                        when (tab) {
                            LibraryTab.SAVED -> Icons.Default.Bookmark
                            LibraryTab.HISTORY -> Icons.Default.History
                            LibraryTab.DOWNLOADS -> Icons.Default.Download
                        }
                    },
                    iconTint = { tab ->
                        when (tab) {
                            LibraryTab.SAVED -> IconTint.ROSE
                            LibraryTab.HISTORY -> IconTint.INDIGO
                            LibraryTab.DOWNLOADS -> IconTint.GREEN
                        }
                    }
                ) { tab ->
                    when (tab) {
                        LibraryTab.SAVED -> stringResource(R.string.library_saved)
                        LibraryTab.HISTORY -> stringResource(R.string.library_history)
                        LibraryTab.DOWNLOADS -> {
                            val downloads = stringResource(R.string.library_downloads)
                            if (downloadItems.isEmpty()) downloads else "$downloads (${downloadItems.size})"
                        }
                    }
                }

                if (!showHeaderTitle && com.kanime.app.BuildConfig.WRAPPED) {
                    KanimeTextButton(onClick = { stats = true }) { Text("Your stats") }
                }
                if (!showHeaderTitle && showClearAction) {
                    KanimeIconButton(
                        onClick = {
                            if (activeTab == LibraryTab.HISTORY) {
                                showClearHistoryDialog = true
                            } else if (activeTab == LibraryTab.DOWNLOADS) {
                                showClearDownloadsDialog = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KanimeSpacing.md))

            when (activeTab) {
                LibraryTab.SAVED -> {
                    if (watchlistAnime.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = bottomContentPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateView(
                                icon = Icons.Default.BookmarkBorder,
                                title = stringResource(R.string.library_empty_saved_title),
                                actionLabel = stringResource(R.string.library_empty_saved_cta),
                                onAction = onNavigateExplore
                            )
                        }
                    } else {
                        val colorScheme = MaterialTheme.colorScheme
                        val isDark = colorScheme.background.luminance() < 0.5f
                        val badgeBg = if (isDark) {
                            colorScheme.surfaceContainerLowest.copy(alpha = 0.86f)
                        } else {
                            colorScheme.inverseSurface.copy(alpha = 0.84f)
                        }
                        val badgeFg = if (isDark) colorScheme.onSurface else colorScheme.inverseOnSurface

                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = minCellSize),
                            contentPadding = PaddingValues(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = KanimeSpacing.xs,
                                bottom = bottomContentPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(watchlistAnime, key = { it.id }, contentType = { "anime_card" }) { anime ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AnimeCard(
                                        anime = anime,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { onOpenAnime(anime) }
                                    )
                                    if (onRemoveWatchlist != null) {
                                        Surface(
                                            onClick = { onRemoveWatchlist(anime) },
                                            shape = CircleShape,
                                            color = badgeBg,
                                            contentColor = badgeFg,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(KanimeSpacing.sm)
                                                .size(28.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Bookmark,
                                                    contentDescription = stringResource(R.string.cd_remove_watchlist),
                                                    tint = IconTint.ROSE.on(badgeBg),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryTab.HISTORY -> {
                    val watchedKeys by WatchHistoryStore.watchedEpisodeKeysFlow.collectAsStateWithLifecycle()
                    val completedBySeries = remember(watchedKeys) {
                        watchedKeys.groupBy(
                            keySelector = { it.substringBeforeLast(':') },
                            valueTransform = { it.substringAfterLast(':').toIntOrNull() }
                        ).mapValues { (_, numbers) -> episodeRanges(numbers.filterNotNull().sorted()) }
                    }
                    if (historyItems.isEmpty()) {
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
                        val historyColumns = if (windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact) {
                            GridCells.Fixed(1)
                        } else {
                            GridCells.Adaptive(minSize = 330.dp)
                        }
                        LazyVerticalGrid(
                            columns = historyColumns,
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
                                historyItems,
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
                    if (downloadItems.isEmpty()) {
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
                        val totalBytes = remember(downloadItems) {
                            downloadItems.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
                        }
                        val activeCount = remember(downloadItems) {
                            downloadItems.count { it.isActive }
                        }
                        val failedCount = remember(downloadItems) {
                            downloadItems.count { it.isFailed }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad)
                                .padding(bottom = KanimeSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val summary = buildString {
                                append("${downloadItems.size} episode${if (downloadItems.size == 1) "" else "s"}")
                                if (totalBytes > 0L) {
                                    append(" · ${formatDownloadBytes(totalBytes)}")
                                }
                                if (activeCount > 0) {
                                    append(" · $activeCount active")
                                }
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (failedCount > 0) {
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

                        val downloadColumns = if (windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact) {
                            GridCells.Fixed(1)
                        } else {
                            GridCells.Adaptive(minSize = 330.dp)
                        }
                        LazyVerticalGrid(
                            columns = downloadColumns,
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
                                downloadItems,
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
                        Text("Statistics are kept unless selected below. Deletion cannot be undone.")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(includeStats, { includeStats = it })
                            Text("Also delete statistics and stop tracking")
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
    val animatedBarProgress by animateFloatAsState(
        targetValue = resolvedFraction ?: 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 250),
        label = "LibraryDownloadLinearProgress",
    )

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
                    .width(120.dp)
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
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = stringResource(if (entry.isNearlyFinished) R.string.action_replay else R.string.action_resume),
                                tint = IconTint.CORAL.color,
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
                    text = "$progressLabel · ${formatRelativeTime(entry.watchedAtMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = if (entry.isNearlyFinished) 2 else 1,
                    overflow = TextOverflow.Ellipsis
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
