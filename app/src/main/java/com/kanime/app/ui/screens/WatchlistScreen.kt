package com.kanime.app.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeCard
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.components.RevealEpisodeButton
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.ui.viewmodel.NavTab

private enum class WatchlistTab {
    SAVED, HISTORY
}

@Composable
fun WatchlistScreen(
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true
) {
    val watchlistAnime = remember(uiState.savedWatchlist, uiState.watchlistIds) {
        if (uiState.savedWatchlist.isNotEmpty()) {
            uiState.savedWatchlist
        } else {
            viewModel.allAnime.filter { uiState.watchlistIds.contains(it.id) }
        }
    }

    WatchlistScreenContent(
        watchlistAnime = watchlistAnime,
        historyItems = uiState.watchHistory,
        onOpenAnime = { viewModel.openAnime(it) },
        onResumeHistory = { viewModel.resumeFromHistory(it) },
        onRemoveHistory = { viewModel.removeHistoryItem(it) },
        onClearHistory = { viewModel.clearWatchHistory() },
        onNavigateExplore = { viewModel.selectTab(NavTab.EXPLORE) },
        onNavigateHome = { viewModel.selectTab(NavTab.HOME) },
        topContentPadding = topContentPadding,
        bottomContentPadding = bottomContentPadding,
        showHeaderTitle = showHeaderTitle
    )
}

@Composable
internal fun WatchlistScreenContent(
    watchlistAnime: List<Anime>,
    historyItems: List<WatchHistoryEntry>,
    onOpenAnime: (Anime) -> Unit,
    onResumeHistory: (WatchHistoryEntry) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onNavigateExplore: () -> Unit,
    onNavigateHome: () -> Unit,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true
) {
    val windowSize = LocalWindowSizeClass.current
    val horizontalPad = windowSize.horizontalPadding
    val minCellSize = windowSize.gridMinCellSize

    var activeTab by remember { mutableStateOf(WatchlistTab.SAVED) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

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
                        modifier = Modifier.semantics { heading() }
                    )

                    if (activeTab == WatchlistTab.HISTORY && historyItems.isNotEmpty()) {
                        TextButton(onClick = { showClearHistoryDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = null,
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
                Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    KanimeFilterChip(
                        label = stringResource(R.string.library_saved),
                        leadingIcon = Icons.Default.Bookmark,
                        selected = activeTab == WatchlistTab.SAVED,
                        onClick = { activeTab = WatchlistTab.SAVED }
                    )
                    KanimeFilterChip(
                        label = stringResource(R.string.library_history),
                        leadingIcon = Icons.Default.History,
                        selected = activeTab == WatchlistTab.HISTORY,
                        onClick = { activeTab = WatchlistTab.HISTORY }
                    )
                }

                if (!showHeaderTitle && activeTab == WatchlistTab.HISTORY && historyItems.isNotEmpty()) {
                    IconButton(onClick = { showClearHistoryDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KanimeSpacing.md))

            when (activeTab) {
                WatchlistTab.SAVED -> {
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
                                AnimeCard(
                                    anime = anime,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onOpenAnime(anime) }
                                )
                            }
                        }
                    }
                }

                WatchlistTab.HISTORY -> {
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
                                    onResumeClick = { onResumeHistory(entry) },
                                    onDetailsClick = { onOpenAnime(entry.anime) },
                                    onRemoveClick = { onRemoveHistory(entry.anime.id) }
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
            text = { Text(stringResource(R.string.library_clear_history_body)) },
            confirmButton = {
                Button(onClick = {
                    onClearHistory()
                    showClearHistoryDialog = false
                }) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun WatchHistoryCard(
    entry: WatchHistoryEntry,
    onResumeClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onResumeClick)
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
                                contentDescription = stringResource(R.string.action_resume),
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

                val progressLabel = when {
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onRemoveClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_remove_history),
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDetailsClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.action_details),
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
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
