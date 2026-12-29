package com.kanime.app.ui.screens

import androidx.compose.runtime.produceState
import com.kanime.app.data.api.TmdbApi
import com.kanime.app.data.api.YouTubePreviewApi
import com.kanime.app.data.anilist.target

import com.kanime.app.ui.theme.liquidPanelGlass
import com.kanime.app.ui.theme.liquidControlColor
import com.kanime.app.ui.theme.GlassTone
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ExtensionOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import androidx.compose.foundation.lazy.rememberLazyListState
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.download.AutoDownloadSubscription
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.SmartDownloadCleanup
import com.kanime.app.data.download.SmartDownloadPreferences
import com.kanime.app.data.download.SmartDownloadRequest
import com.kanime.app.data.download.SmartDownloadWorkerScheduler
import com.kanime.app.data.download.selectNextEpisodesToDownload
import com.kanime.app.data.notify.EpisodeAlertPreferences
import com.kanime.app.data.notify.EpisodeAlerts
import com.kanime.app.ui.components.SmartDownloadSheet
import com.kanime.app.data.download.DownloadIds
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.Episode
import com.kanime.app.data.model.MalCharacter
import com.kanime.app.data.model.MalCharacterDetails
import com.kanime.app.data.model.MalLink
import com.kanime.app.data.model.MalPicture
import com.kanime.app.data.model.MalRecommendation
import com.kanime.app.data.model.MalTheme
import com.kanime.app.data.model.MalVideo
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.extension.EXT_PREFIX
import com.kanime.app.data.extension.extensionTitleCandidates
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeDateFormatter
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.EpisodeCard
import com.kanime.app.ui.components.EpisodeActionsSheet
import com.kanime.app.ui.components.EpisodeCountdownChip
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.components.EpisodeDownloadProgressIndicator
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.KanimeMediaIconButton
import com.kanime.app.ui.components.LocalKanimeSnackbar
import com.kanime.app.ui.components.MoviesSection
import com.kanime.app.ui.components.SeasonsSection
import com.kanime.app.ui.components.ShimmerBox
import com.kanime.app.ui.components.rememberSharedShimmerPhase
import com.kanime.app.ui.components.UpcomingEpisodeCountdownCard
import com.kanime.app.ui.player.InlinePlayerSlots
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowHeightSizeClass
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DetailFullBleedBackdrop(
    anime: Anime,
    height: androidx.compose.ui.unit.Dp = 320.dp,
    modifier: Modifier = Modifier
) {
    val bg = MaterialTheme.colorScheme.background
    val request = rememberBoundedImageRequest(
        url = anime.bannerUrl.ifBlank { anime.coverUrl },
        widthDp = 440.dp,
        heightDp = height
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        AsyncImage(
            model = request,
            contentDescription = anime.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to bg.copy(alpha = 0.35f),
                        0.38f to Color.Transparent,
                        0.70f to bg.copy(alpha = 0.78f),
                        1.0f to bg
                    )
                )
        )
    }
}

@Composable
internal fun DetailBackdropCard(
    anime: Anime,
    height: androidx.compose.ui.unit.Dp
) {
    val request = rememberBoundedImageRequest(
        url = anime.bannerUrl.ifBlank { anime.coverUrl },
        widthDp = 420.dp,
        heightDp = height
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(MaterialTheme.shapes.extraLarge)
            .christmasCardFrame(MaterialTheme.shapes.extraLarge, ChristmasCardStyle.Hero)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        AsyncImage(
            model = request,
            contentDescription = anime.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailMetaChips(
    anime: Anime,
    displayEpisodes: List<Episode>
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        if (anime.score > 0.0) {
            Surface(
                color = liquidControlColor(MaterialTheme.colorScheme.tertiaryContainer),
                shape = PillShape,
                modifier = Modifier.liquidPanelGlass(PillShape, GlassTone.Strong)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = IconTint.AMBER.color,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = String.format("%.1f", anime.score),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        if (anime.status.isNotBlank()) {
            Surface(
                color = liquidControlColor(MaterialTheme.colorScheme.secondaryContainer),
                shape = PillShape,
                modifier = Modifier.liquidPanelGlass(PillShape, GlassTone.Normal)
            ) {
                Text(
                    text = anime.status,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        val nextEp = anime.nextAiringEpisode
        val nextAtSec = anime.nextAiringAtSec
        if (nextEp != null && nextAtSec != null &&
            EpisodeCountdownFormatter.shouldShowCountdown(anime, displayEpisodes)
        ) {
            EpisodeCountdownChip(
                episodeNumber = nextEp,
                airingAtSec = nextAtSec
            )
        }

        val epCount = if (anime.episodes > 0) anime.episodes else displayEpisodes.size
        val meta = buildList {
            if (anime.year > 0) add(anime.year.toString())
            if (epCount > 0) add("$epCount Ep")
        }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }

    }
}

@Composable
internal fun DetailLoadingBar(isLoadingDetails: Boolean) {
    if (isLoadingDetails) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(PillShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }

}

@Composable
private fun DetailActionRow(
    isInWatchlist: Boolean,
    sourceAvailability: SourceAvailabilityState,
    activeSourceShortName: String,
    resumeTarget: ResumeTarget?,
    onPlayFirst: () -> Unit,
    onSwitchPlugin: (AnimeSourcePlugin) -> Unit,
    onOpenSourceSheet: () -> Unit,
    onToggleWatchlist: () -> Unit,
    roomy: Boolean = false
) {
    // Primary Action Row: Play / Switch Source + Save
    val recommendedPlugin = (sourceAvailability as? SourceAvailabilityState.Unavailable)
        ?.verifiedAlternatives?.firstOrNull()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val primaryLabel = when (sourceAvailability) {
            is SourceAvailabilityState.Checking -> stringResource(R.string.detail_checking_source, activeSourceShortName)
            is SourceAvailabilityState.Available -> when {
                resumeTarget == null -> stringResource(R.string.detail_start_watching)
                resumeTarget.isContinue -> stringResource(R.string.detail_continue_ep, resumeTarget.episode.episodeNumber)
                else -> stringResource(R.string.detail_play_ep, resumeTarget.episode.episodeNumber)
            }
            is SourceAvailabilityState.Unavailable -> if (recommendedPlugin != null) {
                stringResource(R.string.detail_switch_to, recommendedPlugin.name.removeSuffix(" Extractor").trim())
            } else {
                stringResource(R.string.action_switch_source)
            }
            is SourceAvailabilityState.NoActivePlugin -> stringResource(R.string.detail_select_source)
        }
        val primaryIcon = when (sourceAvailability) {
            is SourceAvailabilityState.Available -> Icons.Default.PlayArrow
            is SourceAvailabilityState.Unavailable -> Icons.Default.SwapHoriz
            is SourceAvailabilityState.NoActivePlugin -> Icons.Default.Extension
            is SourceAvailabilityState.Checking -> null
        }

        KanimeButton(
            text = primaryLabel,
            icon = primaryIcon,
            style = KanimeButtonStyle.Primary,
            enabled = sourceAvailability !is SourceAvailabilityState.Checking,
            onClick = {
                when (sourceAvailability) {
                    is SourceAvailabilityState.Available -> onPlayFirst()
                    is SourceAvailabilityState.Unavailable -> {
                        if (recommendedPlugin != null) onSwitchPlugin(recommendedPlugin)
                        else onOpenSourceSheet()
                    }
                    is SourceAvailabilityState.NoActivePlugin -> onOpenSourceSheet()
                    is SourceAvailabilityState.Checking -> Unit
                }
            },
            modifier = Modifier.weight(1f).let { if (roomy) it.heightIn(min = 52.dp) else it }
        )

        KanimeButton(
            text = stringResource(
                if (roomy) {
                    if (isInWatchlist) R.string.detail_in_watchlist else R.string.detail_add_watchlist
                } else {
                    if (isInWatchlist) R.string.hero_saved else R.string.hero_save
                }
            ),
            icon = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            style = if (isInWatchlist) KanimeButtonStyle.Tonal else KanimeButtonStyle.Outlined,
            onClick = onToggleWatchlist,
            modifier = if (roomy) Modifier.weight(1f).heightIn(min = 52.dp) else Modifier
        )
    }

}

@Composable
internal fun DetailSynopsis(
    anime: Anime,
    isSynopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    collapsedLines: Int = 3
) {
    // Collapsible Synopsis
    if (anime.synopsis.isNotBlank()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = anime.synopsis.trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (isSynopsisExpanded) Int.MAX_VALUE else collapsedLines,
                overflow = TextOverflow.Ellipsis
            )
            KanimeTextButton(
                onClick = onToggleSynopsis,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Text(
                    text = stringResource(if (isSynopsisExpanded) R.string.detail_less else R.string.detail_more),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

}

@Composable
internal fun DetailGenreRow(anime: Anime) {
    // Clean genre pills
    if (anime.genres.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
        ) {
            anime.genres.forEach { genre ->
                Surface(
                    color = liquidControlColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                    shape = PillShape,
                    modifier = Modifier.liquidPanelGlass(PillShape, GlassTone.Normal)
                ) {
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

/** Original stacked hero used by the two-pane (tablet / foldable) layout. */
@Composable
internal fun DetailHeroMetaAndActions(
    anime: Anime,
    displayEpisodes: List<Episode>,
    isInWatchlist: Boolean,
    isLoadingDetails: Boolean,
    isSynopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    sourceAvailability: SourceAvailabilityState,
    activeSourceShortName: String,
    onToggleWatchlist: () -> Unit,
    onOpenSourceSheet: () -> Unit,
    resumeTarget: ResumeTarget?,
    onPlayFirst: () -> Unit,
    onSwitchPlugin: (AnimeSourcePlugin) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
        Text(
            text = anime.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        DetailMetaChips(anime, displayEpisodes)
        DetailLoadingBar(isLoadingDetails)
        DetailActionRow(
            isInWatchlist = isInWatchlist,
            sourceAvailability = sourceAvailability,
            activeSourceShortName = activeSourceShortName,
            resumeTarget = resumeTarget,
            onPlayFirst = onPlayFirst,
            onSwitchPlugin = onSwitchPlugin,
            onOpenSourceSheet = onOpenSourceSheet,
            onToggleWatchlist = onToggleWatchlist
        )
        DetailSynopsis(anime, isSynopsisExpanded, onToggleSynopsis)
        DetailGenreRow(anime)
    }
}

/** Poster-led phone hero: poster beside title / chips, full-width synopsis, actions and genres. */
@Composable
internal fun DetailCompactHero(
    anime: Anime,
    displayEpisodes: List<Episode>,
    isInWatchlist: Boolean,
    isLoadingDetails: Boolean,
    isSynopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    sourceAvailability: SourceAvailabilityState,
    activeSourceShortName: String,
    onToggleWatchlist: () -> Unit,
    onOpenSourceSheet: () -> Unit,
    resumeTarget: ResumeTarget?,
    onPlayFirst: () -> Unit,
    onSwitchPlugin: (AnimeSourcePlugin) -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val coverWidth = if (windowSize.isCompactWidth) 96.dp else 112.dp
    val coverHeight = if (windowSize.isCompactWidth) 144.dp else 168.dp
    val coverRequest = rememberBoundedImageRequest(
        url = anime.coverUrl,
        widthDp = coverWidth,
        heightDp = coverHeight
    )
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (windowSize.isCompactWidth) KanimeSpacing.md else KanimeSpacing.lg),
            verticalAlignment = Alignment.Bottom
        ) {
            AsyncImage(
                model = coverRequest,
                contentDescription = anime.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(coverWidth)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.large)
                    .christmasCardFrame(MaterialTheme.shapes.large, ChristmasCardStyle.Poster)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
            ) {
                Text(
                    text = anime.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                DetailMetaChips(anime, displayEpisodes)
            }
        }
        DetailSynopsis(anime, isSynopsisExpanded, onToggleSynopsis, collapsedLines = 3)
        DetailLoadingBar(isLoadingDetails)
        DetailActionRow(
            isInWatchlist = isInWatchlist,
            sourceAvailability = sourceAvailability,
            activeSourceShortName = activeSourceShortName,
            resumeTarget = resumeTarget,
            onPlayFirst = onPlayFirst,
            onSwitchPlugin = onSwitchPlugin,
            onOpenSourceSheet = onOpenSourceSheet,
            onToggleWatchlist = onToggleWatchlist,
            roomy = true
        )
        DetailGenreRow(anime)
    }
}

@Composable
internal fun OfflineDownloadsBannerBar(
    downloadedCount: Int,
    onViewAllEpisodes: () -> Unit,
    modifier: Modifier = Modifier
) {
    KanimeCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = null,
                        tint = IconTint.GREEN.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(R.string.detail_offline_mode_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = stringResource(R.string.detail_offline_mode_subtitle, downloadedCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onViewAllEpisodes,
                shape = PillShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = stringResource(R.string.detail_view_all_episodes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    maxLines = 1
                )
            }
        }
    }
}
