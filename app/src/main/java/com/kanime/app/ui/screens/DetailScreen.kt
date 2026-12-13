package com.kanime.app.ui.screens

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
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
import com.kanime.app.data.download.DownloadEngine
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
import kotlinx.coroutines.launch

internal sealed interface SourceAvailabilityState {
    data class Checking(val pluginName: String) : SourceAvailabilityState
    data class Available(val pluginName: String, val episodeCount: Int) : SourceAvailabilityState
    data class Unavailable(
        val pluginName: String,
        val reason: String,
        val verifiedAlternatives: List<AnimeSourcePlugin> = emptyList(),
        val otherInstalledPlugins: List<AnimeSourcePlugin> = emptyList()
    ) : SourceAvailabilityState
    data class NoActivePlugin(val message: String) : SourceAvailabilityState
}

private data class CachedPluginLookup(
    val episodes: List<Episode>?,
    val availability: SourceAvailabilityState,
    val checkedTitles: Set<String>
)

private fun openExternalUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

/**
 * Compact download affordance on an episode card: idle icon, live percent while running,
 * a done badge for downloaded episodes and an error tint when the download failed.
 */
@Composable
fun DetailScreen(
    anime: Anime,
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    onBackClick: () -> Unit,
    inlinePlayerSlots: InlinePlayerSlots? = null
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current
    var selectedTab by remember(anime.id) { mutableIntStateOf(0) }
    val isInWatchlist = uiState.watchlistIds.contains(anime.id)
    val coroutineScope = rememberCoroutineScope()

    fun showFeedback(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        if (snackbar != null) {
            snackbar.showMessage(message = message, actionLabel = actionLabel, onAction = onAction)
        } else {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    var pluginEpisodes by remember(anime.id) { mutableStateOf<List<Episode>?>(null) }
    val allPlugins by PluginManager.plugins.collectAsStateWithLifecycle()
    val availablePlugins = remember(allPlugins) { allPlugins.filter { it.isVideoPlugin } }
    val activeSourceId by PluginManager.activeSourceId.collectAsStateWithLifecycle()

    val activePlugin = remember(availablePlugins, activeSourceId) {
        availablePlugins.firstOrNull { it.id == activeSourceId }
            ?: availablePlugins.firstOrNull { it.isInstalled && it.isEnabled }
            ?: availablePlugins.firstOrNull()
    }
    val activeSourceShortName = remember(activePlugin) {
        activePlugin?.name
            ?.removeSuffix(" Extractor")
            ?.trim()
            ?.ifBlank { activePlugin.name }
            ?: "None"
    }

    val pluginLookupCache = remember(anime.id) { mutableMapOf<String, CachedPluginLookup>() }

    // Offline downloads: episode cards reflect per-episode download state live.
    val downloads by DownloadEngine.downloads.collectAsStateWithLifecycle()
    val pendingDownloadIds by DownloadEngine.pendingEpisodeIds.collectAsStateWithLifecycle()
    var deleteConfirmEpisode by remember(anime.id) { mutableStateOf<Int?>(null) }
    val isOfflineDownloadsOnly = uiState.isOfflineDownloadsOnly
    val downloadedEpisodes = remember(downloads, anime.id, anime.episodeList, anime.bannerUrl, anime.coverUrl) {
        DownloadEngine.completedEpisodesForAnime(
            downloadsMap = downloads,
            animeId = anime.id,
            metadataEpisodes = anime.episodeList,
            fallbackThumbnail = anime.bannerUrl.ifBlank { anime.coverUrl },
        )
    }

    fun requestEpisodeDownload(episode: Episode, retrying: Boolean = false) {
        val plugin = activePlugin
        if (plugin == null || !plugin.isInstalled || !plugin.isEnabled) {
            showFeedback(
                message = context.getString(R.string.snackbar_download_no_plugin),
                actionLabel = context.getString(R.string.action_open_plugins),
                onAction = { viewModel.openPlugins() }
            )
            return
        }
        coroutineScope.launch {
            val error = runCatching {
                DownloadEngine.enqueueEpisode(context, plugin, anime, episode)
            }.getOrElse { failure -> failure.message ?: "Download failed" }
            if (error != null) {
                showFeedback(error)
            } else {
                val msg = if (retrying) {
                    context.getString(R.string.snackbar_download_retrying, episode.episodeNumber)
                } else {
                    context.getString(R.string.snackbar_download_started, episode.episodeNumber)
                }
                showFeedback(
                    message = msg,
                    actionLabel = context.getString(R.string.action_view_downloads),
                    onAction = { viewModel.openDownloads() }
                )
            }
        }
    }

    fun handleDownloadTap(episode: Episode, download: Download?) {
        val pending = DownloadEngine.isEpisodePending(pendingDownloadIds, anime.id, episode.episodeNumber)
        when {
            pending && (download == null || download.state == Download.STATE_FAILED) ->
                showFeedback(
                    message = context.getString(R.string.snackbar_download_preparing, episode.episodeNumber),
                    actionLabel = context.getString(R.string.action_view_downloads),
                    onAction = { viewModel.openDownloads() }
                )
            download == null -> requestEpisodeDownload(episode)
            download.state == Download.STATE_COMPLETED -> deleteConfirmEpisode = episode.episodeNumber
            download.state == Download.STATE_FAILED -> requestEpisodeDownload(episode, retrying = true)
            else -> {
                val statusMsg = when (download.state) {
                    Download.STATE_DOWNLOADING, Download.STATE_RESTARTING ->
                        context.getString(
                            R.string.snackbar_download_progress,
                            download.percentDownloaded.toInt().coerceIn(0, 100)
                        )
                    Download.STATE_QUEUED ->
                        if (CatalogConfig.downloadWifiOnly) {
                            context.getString(R.string.snackbar_download_waiting_wifi)
                        } else {
                            context.getString(R.string.snackbar_download_queued)
                        }
                    Download.STATE_STOPPED -> context.getString(R.string.snackbar_download_paused)
                    else -> context.getString(R.string.snackbar_download_pending)
                }
                showFeedback(
                    message = statusMsg,
                    actionLabel = context.getString(R.string.action_view_downloads),
                    onAction = { viewModel.openDownloads() }
                )
            }
        }
    }

    var sourceAvailability by remember(anime.id) {
        mutableStateOf<SourceAvailabilityState>(
            SourceAvailabilityState.Checking(activePlugin?.name ?: "Source")
        )
    }

    var showSourceSheet by remember { mutableStateOf(false) }

    suspend fun fetchPluginEpisodes(forceRefresh: Boolean = false) {
        val currentPlugin = availablePlugins.firstOrNull { it.id == activeSourceId }
            ?: availablePlugins.firstOrNull { it.isInstalled && it.isEnabled }
            ?: availablePlugins.firstOrNull()

        if (currentPlugin == null || !currentPlugin.isInstalled) {
            pluginEpisodes = null
            sourceAvailability = SourceAvailabilityState.NoActivePlugin(
                "${currentPlugin?.name ?: "Source plugin"} is not installed."
            )
            return
        }
        if (!currentPlugin.isEnabled) {
            pluginEpisodes = null
            sourceAvailability = SourceAvailabilityState.NoActivePlugin(
                "${currentPlugin.name} is turned off."
            )
            return
        }

        val titleCandidates = listOfNotNull(
            anime.englishTitle,
            anime.title,
            anime.romajiTitle,
            anime.japaneseTitle
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val titleSet = titleCandidates.toSet()

        if (forceRefresh) {
            pluginLookupCache.remove(currentPlugin.id)
        } else {
            val cached = pluginLookupCache[currentPlugin.id]
            if (cached != null && cached.availability is SourceAvailabilityState.Available) {
                pluginEpisodes = cached.episodes
                sourceAvailability = cached.availability
                return
            }
        }

        pluginEpisodes = null
        sourceAvailability = SourceAvailabilityState.Checking(currentPlugin.name)
        try {
            val authority = currentPlugin.providerAuthority
            val fetchedEpisodes = PluginBridge.resolvePluginEpisodesWithRetry(
                titleCandidates = titleCandidates,
                findSlug = { title -> PluginBridge.findSlug(context, title, authority = authority) },
                getEpisodes = { slug -> PluginBridge.getEpisodes(context, slug, authority = authority) },
                warmUp = { PluginBridge.ping(context, authority = authority) }
            )

            if (fetchedEpisodes.isNotEmpty()) {
                val mapped = fetchedEpisodes.map { ep ->
                    Episode(
                        id = ep.id,
                        episodeNumber = ep.num.toInt(),
                        title = ep.title,
                        duration = anime.duration,
                        thumbnail = anime.bannerUrl.ifBlank { anime.coverUrl },
                        description = "Streamed via ${currentPlugin.name}"
                    )
                }
                val availState = SourceAvailabilityState.Available(
                    pluginName = currentPlugin.name,
                    episodeCount = mapped.size
                )
                pluginEpisodes = mapped
                sourceAvailability = availState
                pluginLookupCache[currentPlugin.id] = CachedPluginLookup(
                    episodes = mapped,
                    availability = availState,
                    checkedTitles = titleSet
                )
            } else {
                val otherInstalled = availablePlugins.filter {
                    it.isInstalled && it.isEnabled && it.id != currentPlugin.id
                }
                val verifiedAlts = mutableListOf<AnimeSourcePlugin>()
                for (alt in otherInstalled) {
                    val altCached = pluginLookupCache[alt.id]
                    if (altCached != null && altCached.availability is SourceAvailabilityState.Available) {
                        verifiedAlts.add(alt)
                        continue
                    }
                    var altFound = false
                    for (candidate in titleCandidates) {
                        val altSlug = PluginBridge.findSlug(context, candidate, authority = alt.providerAuthority)
                        if (altSlug != null) {
                            altFound = true
                            break
                        }
                    }
                    if (altFound) {
                        verifiedAlts.add(alt)
                    }
                }

                val unavailState = SourceAvailabilityState.Unavailable(
                    pluginName = currentPlugin.name,
                    reason = "'${anime.title}' is unavailable on ${currentPlugin.name}.",
                    verifiedAlternatives = verifiedAlts,
                    otherInstalledPlugins = otherInstalled
                )
                pluginEpisodes = null
                sourceAvailability = unavailState
            }
        } catch (e: Exception) {
            e.printStackTrace()
            val otherInstalled = availablePlugins.filter {
                it.isInstalled && it.isEnabled && it.id != currentPlugin.id
            }
            pluginEpisodes = null
            sourceAvailability = SourceAvailabilityState.Unavailable(
                pluginName = currentPlugin.name,
                reason = "Could not load from ${currentPlugin.name}.",
                verifiedAlternatives = emptyList(),
                otherInstalledPlugins = otherInstalled
            )
        }
    }

    LaunchedEffect(
        anime.id,
        isOfflineDownloadsOnly,
        activePlugin?.id,
        activePlugin?.isInstalled,
        activePlugin?.isEnabled,
        anime.title,
        anime.englishTitle,
        anime.romajiTitle,
        anime.japaneseTitle
    ) {
        if (isOfflineDownloadsOnly) return@LaunchedEffect
        fetchPluginEpisodes(forceRefresh = false)
    }

    // Each loader cancels the previous extras job, so the second one waits for the first to finish.
    val latestExtras by rememberUpdatedState(uiState.selectedAnimeExtras)
    LaunchedEffect(selectedTab, anime.id, anime.malId) {
        when (selectedTab) {
            // Details: cast + recommendations
            1 -> {
                viewModel.loadCharactersForSelected()
                withTimeoutOrNull(15_000L) { snapshotFlow { latestExtras.charactersLoaded }.first { it } }
                viewModel.loadMoreForSelected()
            }
            // More Info: media + platforms / links
            2 -> {
                viewModel.loadMediaForSelected()
                withTimeoutOrNull(15_000L) { snapshotFlow { latestExtras.mediaLoaded }.first { it } }
                viewModel.loadMoreForSelected()
            }
        }
    }

    val catalogByNum = remember(anime.episodeList) {
        anime.episodeList.associateBy { it.episodeNumber }
    }
    val onlineEpisodes = remember(pluginEpisodes, catalogByNum) {
        val pluginEps = pluginEpisodes ?: return@remember emptyList()
        pluginEps.map { pEp ->
            val meta = catalogByNum[pEp.episodeNumber]
            if (meta != null) {
                pEp.copy(
                    title = meta.title.ifBlank { pEp.title },
                    thumbnail = meta.thumbnail.ifBlank { pEp.thumbnail },
                    summary = meta.summary ?: pEp.summary,
                    titleJapanese = meta.titleJapanese,
                    aired = meta.aired,
                    isFiller = meta.isFiller,
                    isRecap = meta.isRecap,
                    infoSource = meta.infoSource,
                    thumbnailSource = meta.thumbnailSource
                )
            } else pEp
        }
    }
    val displayEpisodes = remember(isOfflineDownloadsOnly, downloadedEpisodes, onlineEpisodes) {
        if (isOfflineDownloadsOnly) downloadedEpisodes else onlineEpisodes
    }
    val effectiveSourceAvailability = if (isOfflineDownloadsOnly) {
        SourceAvailabilityState.Available(
            pluginName = context.getString(R.string.detail_offline_mode_title),
            episodeCount = downloadedEpisodes.size
        )
    } else {
        sourceAvailability
    }
    val effectiveSourceShortName = if (isOfflineDownloadsOnly) {
        context.getString(R.string.detail_offline_mode_short)
    } else {
        activeSourceShortName
    }
    val downloadedFallbackEpisodes = if (!isOfflineDownloadsOnly &&
        (effectiveSourceAvailability is SourceAvailabilityState.Unavailable ||
            effectiveSourceAvailability is SourceAvailabilityState.NoActivePlugin)
    ) {
        downloadedEpisodes
    } else {
        emptyList()
    }

    fun requestDownloadAllEpisodes() {
        val plugin = activePlugin
        if (plugin == null || !plugin.isInstalled || !plugin.isEnabled) {
            showFeedback(
                message = context.getString(R.string.snackbar_download_no_plugin),
                actionLabel = context.getString(R.string.action_open_plugins),
                onAction = { viewModel.openPlugins() }
            )
            return
        }
        val episodes = displayEpisodes
        if (episodes.isEmpty()) {
            showFeedback(context.getString(R.string.snackbar_download_no_episodes))
            return
        }
        val queuedCount = DownloadEngine.enqueueEpisodes(context, plugin, anime, episodes)
        val msg = when {
            queuedCount == 1 -> context.getString(R.string.snackbar_download_started, episodes.firstOrNull()?.episodeNumber ?: 1)
            queuedCount > 1 -> context.getString(R.string.snackbar_download_batch_started, queuedCount)
            else -> context.getString(R.string.snackbar_download_batch_already)
        }
        showFeedback(
            message = msg,
            actionLabel = context.getString(R.string.action_view_downloads),
            onAction = { viewModel.openDownloads() }
        )
    }

    val animeForPlayback = remember(anime, displayEpisodes) {
        anime.copy(episodeList = displayEpisodes)
    }

    LaunchedEffect(anime.id, displayEpisodes, uiState.playingEpisode?.first?.id) {
        if (displayEpisodes.isNotEmpty() && uiState.playingEpisode?.first?.id == anime.id) {
            viewModel.updatePlayingAnimeEpisodes(animeForPlayback)
        }
    }

    val allEpisodeProgress by WatchHistoryStore.episodeProgressFlow.collectAsStateWithLifecycle()
    val episodeProgress = remember(allEpisodeProgress, anime.id) {
        WatchHistoryStore.progressByEpisode(allEpisodeProgress, anime.id)
    }
    val lastWatchedEpisodeNumber = uiState.watchHistory.firstOrNull { it.anime.id == anime.id }?.episodeNumber
    if (lastWatchedEpisodeNumber == null && episodeProgress.values.any { it.completedWithoutPosition }) {
        LaunchedEffect(anime.id, displayEpisodes) {
            WatchHistoryStore.recoverMissingHistory(anime, displayEpisodes)
        }
    }
    val resumeTarget = remember(displayEpisodes, episodeProgress, lastWatchedEpisodeNumber) {
        computeResumeTarget(displayEpisodes, episodeProgress, lastWatchedEpisodeNumber)
    }

    LaunchedEffect(anime.id, anime.malId, uiState.selectedAnimeExtras.seasonsLoaded) {
        if (!uiState.selectedAnimeExtras.seasonsLoaded) viewModel.loadSeasonsForSelected()
    }

    if (deleteConfirmEpisode != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmEpisode = null },
            title = { Text("Delete downloaded episode?") },
            text = {
                Text("Episode ${deleteConfirmEpisode} will be removed from this device. You can download it again at any time.")
            },
            confirmButton = {
                KanimeTextButton(onClick = {
                    val download = DownloadEngine.findByEpisode(anime.id, deleteConfirmEpisode ?: 0)
                    if (download != null) {
                        DownloadEngine.removeDownload(context, download.request.id)
                        showFeedback(context.getString(R.string.snackbar_download_deleted))
                    }
                    deleteConfirmEpisode = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                KanimeTextButton(onClick = { deleteConfirmEpisode = null }) { Text("Cancel") }
            }
        )
    }

    DetailScreenContent(
        anime = anime,
        displayEpisodes = displayEpisodes,
        isInWatchlist = isInWatchlist,
        isLoadingDetails = uiState.isLoadingDetails,
        isLoadingExtras = uiState.isLoadingExtras,
        extras = uiState.selectedAnimeExtras,
        selectedTab = selectedTab,
        onSelectTab = { selectedTab = it },
        sourceAvailability = effectiveSourceAvailability,
        activeSourceShortName = effectiveSourceShortName,
        availablePlugins = availablePlugins,
        activeSourceId = activeSourceId,
        showSourceSheet = showSourceSheet,
        onShowSourceSheet = { showSourceSheet = it },
        showCharacterSheet = uiState.showCharacterSheet,
        isLoadingCharacter = uiState.isLoadingCharacter,
        selectedCharacter = uiState.selectedCharacter,
        selectedCharacterPictures = uiState.selectedCharacterPictures,
        onBackClick = onBackClick,
        onRefresh = {
            if (isOfflineDownloadsOnly) {
                viewModel.exitOfflineDownloadsMode()
            } else {
                viewModel.refreshSelectedAnime()
                coroutineScope.launch { fetchPluginEpisodes(forceRefresh = true) }
            }
        },
        onToggleWatchlist = {
            val result = viewModel.toggleWatchlistWithUndo(anime.id)
            if (result != null) {
                if (result.isNowSaved) {
                    showFeedback(
                        message = context.getString(R.string.snackbar_saved_watchlist, result.anime.title),
                        actionLabel = context.getString(R.string.action_view_library),
                        onAction = { viewModel.openSavedWatchlist() }
                    )
                } else {
                    showFeedback(
                        message = context.getString(R.string.snackbar_removed_watchlist, result.anime.title),
                        actionLabel = context.getString(R.string.action_undo),
                        onAction = { viewModel.restoreWatchlistItem(result.anime, result.previousIndex) }
                    )
                }
            }
        },
        onPlayEpisode = { ep -> viewModel.playEpisode(animeForPlayback, ep) },
        onOpenHistory = viewModel::openWatchHistory,
        onSwitchPlugin = { plugin ->
            if (!plugin.isInstalled) {
                showFeedback(
                    message = context.getString(R.string.plugins_msg_not_installed, plugin.name),
                    actionLabel = context.getString(R.string.action_open_plugins),
                    onAction = { viewModel.openPlugins() }
                )
            } else if (!plugin.isEnabled) {
                showFeedback(
                    message = context.getString(R.string.plugins_msg_disabled, plugin.name),
                    actionLabel = context.getString(R.string.action_open_plugins),
                    onAction = { viewModel.openPlugins() }
                )
            } else {
                PluginManager.setActiveSource(plugin.id)
                showSourceSheet = false
                showFeedback(context.getString(R.string.plugins_msg_source_switched, plugin.name))
            }
        },
        onOpenCharacter = { viewModel.openCharacter(it) },
        onCloseCharacter = { viewModel.closeCharacter() },
        onOpenAnimeByMalId = { malId, title, image ->
            viewModel.closeCharacter()
            viewModel.openAnimeByMalId(malId, title, image)
        },
        onOpenExternalUrl = { url -> openExternalUrl(context, url) },
        onShare = {
            val link = anime.malId?.let { "https://myanimelist.net/anime/$it" }
            val text = listOfNotNull(anime.title, link).joinToString("\n")
            try {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(send, null))
            } catch (_: Exception) {
            }
        },
        episodeProgress = episodeProgress,
        resumeTarget = resumeTarget,
        downloadForEpisode = { epNumber ->
            // Reading the collected `downloads` state here subscribes episode items to live updates.
            DownloadEngine.pickFromDownloads(downloads, anime.id, epNumber)
        },
        isDownloadPending = { epNumber ->
            DownloadEngine.isEpisodePending(pendingDownloadIds, anime.id, epNumber)
        },
        onDownloadTap = { ep, download -> handleDownloadTap(ep, download) },
        onDownloadAllEpisodes = { requestDownloadAllEpisodes() },
        inlinePlayerSlots = inlinePlayerSlots,
        isOfflineDownloadsOnly = isOfflineDownloadsOnly,
        downloadedFallbackEpisodes = downloadedFallbackEpisodes,
        onViewAllEpisodes = { viewModel.exitOfflineDownloadsMode() },
        onCountdownElapsed = {
            viewModel.refreshNextAiringForSelected()
            coroutineScope.launch { fetchPluginEpisodes(forceRefresh = true) }
        }
    )
}

@Composable
internal fun DetailScreenContent(
    anime: Anime,
    displayEpisodes: List<Episode>,
    isInWatchlist: Boolean,
    isLoadingDetails: Boolean,
    isLoadingExtras: Boolean,
    extras: AnimeExtras,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    sourceAvailability: SourceAvailabilityState,
    activeSourceShortName: String,
    availablePlugins: List<AnimeSourcePlugin>,
    activeSourceId: String,
    showSourceSheet: Boolean,
    onShowSourceSheet: (Boolean) -> Unit,
    showCharacterSheet: Boolean,
    isLoadingCharacter: Boolean,
    selectedCharacter: MalCharacterDetails?,
    selectedCharacterPictures: List<MalPicture>,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onSwitchPlugin: (AnimeSourcePlugin) -> Unit,
    onOpenCharacter: (Int) -> Unit,
    onCloseCharacter: () -> Unit,
    onOpenAnimeByMalId: (Int, String, String?) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onShare: () -> Unit = {},
    onOpenHistory: (() -> Unit)? = null,
    episodeProgress: Map<Int, EpisodeProgress> = emptyMap(),
    resumeTarget: ResumeTarget? = null,
    downloadForEpisode: (Int) -> Download? = { null },
    isDownloadPending: (Int) -> Boolean = { false },
    onDownloadTap: (Episode, Download?) -> Unit = { _, _ -> },
    onDownloadAllEpisodes: () -> Unit = {},
    onCountdownElapsed: () -> Unit = {},
    inlinePlayerSlots: InlinePlayerSlots? = null,
    isOfflineDownloadsOnly: Boolean = false,
    downloadedFallbackEpisodes: List<Episode> = emptyList(),
    onViewAllEpisodes: () -> Unit = {}
) {
    val windowSize = LocalWindowSizeClass.current
    val lowPowerDevice = LocalLowPowerDevice.current
    var isSynopsisExpanded by remember(anime.id) { mutableStateOf(false) }
    val compactListState = rememberLazyListState()
    LaunchedEffect(anime.id) { compactListState.scrollToItem(0) }
    val topBarScrimAlpha = remember(compactListState) {
        derivedStateOf {
            if (compactListState.firstVisibleItemIndex > 0) 0.92f
            else (compactListState.firstVisibleItemScrollOffset / 360f).coerceIn(0f, 0.92f)
        }
    }
    val topBarBgColor = MaterialTheme.colorScheme.background
    val playingEpisodeNumber = inlinePlayerSlots?.playingEpisodeNumber
    var selectedEpisode by remember(anime.id) { mutableStateOf<Episode?>(null) }
    val episodePageSize = if (lowPowerDevice) 40 else 60
    val activeEpisodeIndex = remember(displayEpisodes, playingEpisodeNumber, resumeTarget) {
        val targetEp = playingEpisodeNumber ?: resumeTarget?.episode?.episodeNumber
        if (targetEp != null) displayEpisodes.indexOfFirst { it.episodeNumber == targetEp } else -1
    }
    var episodeWindowLimit by remember(anime.id, displayEpisodes.size, episodePageSize) {
        val initial = if (displayEpisodes.size <= episodePageSize) {
            displayEpisodes.size
        } else {
            val activeFloor = if (activeEpisodeIndex >= 0) activeEpisodeIndex + 20 else episodePageSize
            maxOf(episodePageSize, activeFloor).coerceAtMost(displayEpisodes.size)
        }
        mutableIntStateOf(initial)
    }
    val loadMoreEpisodes: () -> Unit = remember(displayEpisodes.size, episodePageSize) {
        {
            episodeWindowLimit = (episodeWindowLimit + episodePageSize).coerceAtMost(displayEpisodes.size)
        }
    }
    LaunchedEffect(compactListState, displayEpisodes.size, selectedTab, windowSize.useTwoPaneDetail) {
        if (windowSize.useTwoPaneDetail || selectedTab != 0 || displayEpisodes.size <= episodePageSize) return@LaunchedEffect
        snapshotFlow {
            val info = compactListState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to info.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (total > 0 && lastVisible >= total - 6 && episodeWindowLimit < displayEpisodes.size) {
                loadMoreEpisodes()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (windowSize.useTwoPaneDetail) {
            // Two-pane Detail layout for foldables & tablets: Left (player/poster + info) | Right (tabs + episodes)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 64.dp, start = KanimeSpacing.xl, end = KanimeSpacing.xl),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.xl)
            ) {
                Column(
                    modifier = Modifier
                        .weight(if (inlinePlayerSlots != null) 0.44f else 0.42f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                ) {
                    if (inlinePlayerSlots != null) {
                        inlinePlayerSlots.viewport(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(MaterialTheme.shapes.extraLarge)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(bottom = KanimeSpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        if (inlinePlayerSlots != null) {
                            inlinePlayerSlots.controlsBar()
                        } else {
                            DetailBackdropCard(anime = anime, height = 220.dp)
                        }
                        DetailHeroMetaAndActions(
                            anime = anime,
                            displayEpisodes = displayEpisodes,
                            isInWatchlist = isInWatchlist,
                            isLoadingDetails = isLoadingDetails,
                            isSynopsisExpanded = isSynopsisExpanded,
                            onToggleSynopsis = { isSynopsisExpanded = !isSynopsisExpanded },
                            sourceAvailability = sourceAvailability,
                            activeSourceShortName = activeSourceShortName,
                            onToggleWatchlist = onToggleWatchlist,
                            onOpenSourceSheet = { onShowSourceSheet(true) },
                            resumeTarget = resumeTarget,
                            onPlayFirst = { (resumeTarget?.episode ?: displayEpisodes.firstOrNull())?.let(onPlayEpisode) },
                            onSwitchPlugin = onSwitchPlugin
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(if (inlinePlayerSlots != null) 0.56f else 0.58f)
                        .fillMaxHeight()
                ) {
                    DetailTabBar(
                        selectedTab = selectedTab,
                        episodeCount = displayEpisodes.size,
                        onSelectTab = onSelectTab
                    )
                    Spacer(modifier = Modifier.height(KanimeSpacing.md))
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        detailTabItems(
                            selectedTab = selectedTab,
                            anime = anime,
                            displayEpisodes = displayEpisodes,
                            sourceAvailability = sourceAvailability,
                            activeSourceShortName = activeSourceShortName,
                            isLoadingExtras = isLoadingExtras,
                            extras = extras,
                            onPlayEpisode = onPlayEpisode,
                            onEpisodeLongClick = { selectedEpisode = it },
                            onSwitchPlugin = onSwitchPlugin,
                            onOpenSourceSheet = { onShowSourceSheet(true) },
                            onOpenCharacter = onOpenCharacter,
                            onOpenAnimeByMalId = onOpenAnimeByMalId,
                            onOpenExternalUrl = onOpenExternalUrl,
                            episodeProgress = episodeProgress,
                            downloadForEpisode = downloadForEpisode,
                            isDownloadPending = isDownloadPending,
                            onDownloadTap = onDownloadTap,
                            onDownloadAllEpisodes = onDownloadAllEpisodes,
                            onCountdownElapsed = onCountdownElapsed,
                            horizontalPadding = 0.dp,
                            playingEpisodeNumber = playingEpisodeNumber,
                            isOfflineDownloadsOnly = isOfflineDownloadsOnly,
                            downloadedFallbackEpisodes = downloadedFallbackEpisodes,
                            onViewAllEpisodes = onViewAllEpisodes
                        )
                    }
                }
            }
        } else if (inlinePlayerSlots != null && windowSize.isLandscape) {
            // Compact landscape phone inline layout: keep side-by-side 16:9 player + tabs without forcing fullscreen
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = KanimeSpacing.lg, vertical = KanimeSpacing.sm)
            ) {
                val maxVideoHeight = (maxHeight * 0.62f).coerceAtLeast(150.dp)
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.48f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        inlinePlayerSlots.viewport(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxVideoHeight)
                                .aspectRatio(16f / 9f)
                                .clip(MaterialTheme.shapes.large)
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                KanimeIconButton(onClick = onBackClick, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.action_back),
                                        tint = IconTint.GREEN.color
                                    )
                                }
                                Text(
                                    text = anime.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                KanimeIconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.action_refresh),
                                        tint = IconTint.TEAL.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                KanimeIconButton(onClick = onToggleWatchlist, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = stringResource(R.string.cd_watchlist),
                                        tint = if (isInWatchlist) IconTint.ROSE.color else IconTint.INDIGO.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                KanimeIconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = stringResource(R.string.action_share),
                                        tint = IconTint.BLUE.color,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            inlinePlayerSlots.controlsBar()
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.52f)
                            .fillMaxHeight()
                    ) {
                        DetailTabBar(
                            selectedTab = selectedTab,
                            episodeCount = displayEpisodes.size,
                            onSelectTab = onSelectTab
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        val twoPaneListState = rememberLazyListState()
                        LaunchedEffect(twoPaneListState, displayEpisodes.size, selectedTab) {
                            if (selectedTab != 0 || displayEpisodes.size <= episodePageSize) return@LaunchedEffect
                            snapshotFlow {
                                val info = twoPaneListState.layoutInfo
                                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                                lastVisible to info.totalItemsCount
                            }.collect { (lastVisible, total) ->
                                if (total > 0 && lastVisible >= total - 6 && episodeWindowLimit < displayEpisodes.size) {
                                    loadMoreEpisodes()
                                }
                            }
                        }
                        LazyColumn(
                            state = twoPaneListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                        ) {
                            detailTabItems(
                                selectedTab = selectedTab,
                                anime = anime,
                                displayEpisodes = displayEpisodes,
                                sourceAvailability = sourceAvailability,
                                activeSourceShortName = activeSourceShortName,
                                isLoadingExtras = isLoadingExtras,
                                extras = extras,
                                onPlayEpisode = onPlayEpisode,
                                onEpisodeLongClick = { selectedEpisode = it },
                                onSwitchPlugin = onSwitchPlugin,
                                onOpenSourceSheet = { onShowSourceSheet(true) },
                                onOpenCharacter = onOpenCharacter,
                                onOpenAnimeByMalId = onOpenAnimeByMalId,
                                onOpenExternalUrl = onOpenExternalUrl,
                                episodeProgress = episodeProgress,
                                downloadForEpisode = downloadForEpisode,
                                isDownloadPending = isDownloadPending,
                                onDownloadTap = onDownloadTap,
                                onDownloadAllEpisodes = onDownloadAllEpisodes,
                                onCountdownElapsed = onCountdownElapsed,
                                horizontalPadding = 0.dp,
                                playingEpisodeNumber = playingEpisodeNumber,
                                episodeWindowLimit = episodeWindowLimit,
                                onLoadMoreEpisodes = loadMoreEpisodes,
                                isOfflineDownloadsOnly = isOfflineDownloadsOnly,
                                downloadedFallbackEpisodes = downloadedFallbackEpisodes,
                                onViewAllEpisodes = onViewAllEpisodes
                            )
                        }
                    }
                }
            }
        } else if (inlinePlayerSlots != null) {
            // Compact portrait phone inline layout: pinned 16:9 docked player above scrollable details & tabs
            val compactHorizontalPad = windowSize.horizontalPadding
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .statusBarsPadding()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                ) {
                    inlinePlayerSlots.viewport(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )
                }

                LazyColumn(
                    state = compactListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 48.dp)
                ) {
                    item(key = "inline_hero", contentType = "inline_hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = compactHorizontalPad, vertical = KanimeSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                        ) {
                            inlinePlayerSlots.controlsBar()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                KanimeIconButton(onClick = onBackClick, modifier = Modifier.size(38.dp)) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.action_back),
                                        tint = IconTint.GREEN.color
                                    )
                                }
                                Text(
                                    text = anime.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                KanimeIconButton(onClick = onRefresh, modifier = Modifier.size(38.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.action_refresh),
                                        tint = IconTint.TEAL.color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                KanimeIconButton(onClick = onToggleWatchlist, modifier = Modifier.size(38.dp)) {
                                    Icon(
                                        imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = stringResource(R.string.cd_watchlist),
                                        tint = if (isInWatchlist) IconTint.ROSE.color else IconTint.INDIGO.color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                KanimeIconButton(onClick = onShare, modifier = Modifier.size(38.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = stringResource(R.string.action_share),
                                        tint = IconTint.BLUE.color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            DetailMetaChips(anime, displayEpisodes, sourceAvailability, activeSourceShortName, { onShowSourceSheet(true) })
                            DetailLoadingBar(isLoadingDetails)
                            DetailSynopsis(anime, isSynopsisExpanded, { isSynopsisExpanded = !isSynopsisExpanded }, collapsedLines = 2)
                            DetailGenreRow(anime)

                            DetailTabBar(
                                selectedTab = selectedTab,
                                episodeCount = displayEpisodes.size,
                                onSelectTab = onSelectTab
                            )
                        }
                    }

                    detailTabItems(
                        selectedTab = selectedTab,
                        anime = anime,
                        displayEpisodes = displayEpisodes,
                        sourceAvailability = sourceAvailability,
                        activeSourceShortName = activeSourceShortName,
                        isLoadingExtras = isLoadingExtras,
                        extras = extras,
                        onPlayEpisode = onPlayEpisode,
                        onEpisodeLongClick = { selectedEpisode = it },
                        onSwitchPlugin = onSwitchPlugin,
                        onOpenSourceSheet = { onShowSourceSheet(true) },
                        onOpenCharacter = onOpenCharacter,
                        onOpenAnimeByMalId = onOpenAnimeByMalId,
                        onOpenExternalUrl = onOpenExternalUrl,
                        episodeProgress = episodeProgress,
                        downloadForEpisode = downloadForEpisode,
                        isDownloadPending = isDownloadPending,
                        onDownloadTap = onDownloadTap,
                        onDownloadAllEpisodes = onDownloadAllEpisodes,
                        onCountdownElapsed = onCountdownElapsed,
                        horizontalPadding = compactHorizontalPad,
                        playingEpisodeNumber = playingEpisodeNumber,
                        episodeWindowLimit = episodeWindowLimit,
                        onLoadMoreEpisodes = loadMoreEpisodes,
                        isOfflineDownloadsOnly = isOfflineDownloadsOnly,
                        downloadedFallbackEpisodes = downloadedFallbackEpisodes,
                        onViewAllEpisodes = onViewAllEpisodes
                    )
                }
            }
        } else {
            // Single-column Compact phone or short-landscape layout (no active inline player)
            val compactHorizontalPad = windowSize.horizontalPadding
            val compactBackdropHeight = if (windowSize.heightSizeClass == KanimeWindowHeightSizeClass.Compact) 220.dp else 320.dp
            val compactHeroTop = if (windowSize.heightSizeClass == KanimeWindowHeightSizeClass.Compact) 116.dp else 196.dp
            LazyColumn(
                state = compactListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 56.dp)
            ) {
                // Backdrop + poster-led hero + tab bar in one item so the poster can overlap the artwork.
                item(key = "hero", contentType = "hero") {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        DetailFullBleedBackdrop(
                            anime = anime,
                            height = compactBackdropHeight,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = compactHeroTop)
                                .padding(horizontal = compactHorizontalPad),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
                        ) {
                            DetailCompactHero(
                                anime = anime,
                                displayEpisodes = displayEpisodes,
                                isInWatchlist = isInWatchlist,
                                isLoadingDetails = isLoadingDetails,
                                isSynopsisExpanded = isSynopsisExpanded,
                                onToggleSynopsis = { isSynopsisExpanded = !isSynopsisExpanded },
                                sourceAvailability = sourceAvailability,
                                activeSourceShortName = activeSourceShortName,
                                onToggleWatchlist = onToggleWatchlist,
                                onOpenSourceSheet = { onShowSourceSheet(true) },
                                resumeTarget = resumeTarget,
                                onPlayFirst = { (resumeTarget?.episode ?: displayEpisodes.firstOrNull())?.let(onPlayEpisode) },
                                onSwitchPlugin = onSwitchPlugin
                            )

                            DetailTabBar(
                                selectedTab = selectedTab,
                                episodeCount = displayEpisodes.size,
                                onSelectTab = onSelectTab
                            )
                            Spacer(modifier = Modifier.height(KanimeSpacing.xs))
                        }
                    }
                }

                detailTabItems(
                    selectedTab = selectedTab,
                    anime = anime,
                    displayEpisodes = displayEpisodes,
                    sourceAvailability = sourceAvailability,
                    activeSourceShortName = activeSourceShortName,
                    isLoadingExtras = isLoadingExtras,
                    extras = extras,
                    onPlayEpisode = onPlayEpisode,
                    onEpisodeLongClick = { selectedEpisode = it },
                    onSwitchPlugin = onSwitchPlugin,
                    onOpenSourceSheet = { onShowSourceSheet(true) },
                    onOpenCharacter = onOpenCharacter,
                    onOpenAnimeByMalId = onOpenAnimeByMalId,
                    onOpenExternalUrl = onOpenExternalUrl,
                    episodeProgress = episodeProgress,
                    downloadForEpisode = downloadForEpisode,
                    isDownloadPending = isDownloadPending,
                    onDownloadTap = onDownloadTap,
                    onDownloadAllEpisodes = onDownloadAllEpisodes,
                    onCountdownElapsed = onCountdownElapsed,
                    horizontalPadding = compactHorizontalPad,
                    playingEpisodeNumber = playingEpisodeNumber,
                    episodeWindowLimit = episodeWindowLimit,
                    onLoadMoreEpisodes = loadMoreEpisodes,
                    isOfflineDownloadsOnly = isOfflineDownloadsOnly,
                    downloadedFallbackEpisodes = downloadedFallbackEpisodes,
                    onViewAllEpisodes = onViewAllEpisodes
                )
            }
        }

        if (inlinePlayerSlots == null || windowSize.useTwoPaneDetail) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val a = topBarScrimAlpha.value
                        if (a > 0.01f) {
                            drawRect(color = topBarBgColor.copy(alpha = a))
                        }
                    }
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = KanimeSpacing.lg, vertical = KanimeSpacing.sm)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanimeMediaIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBackClick
                )

                Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    KanimeMediaIconButton(
                        icon = Icons.Default.Refresh,
                        iconTint = IconTint.TEAL,
                        contentDescription = stringResource(R.string.action_refresh),
                        onClick = onRefresh
                    )
                    KanimeMediaIconButton(
                        icon = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        iconTint = if (isInWatchlist) IconTint.ROSE else IconTint.INDIGO,
                        contentDescription = stringResource(R.string.cd_watchlist),
                        selected = isInWatchlist,
                        onClick = onToggleWatchlist
                    )
                    KanimeMediaIconButton(
                        icon = Icons.Default.Share,
                        iconTint = IconTint.BLUE,
                        contentDescription = stringResource(R.string.action_share),
                        onClick = onShare
                    )
                }
            }
        }

        selectedEpisode?.let { ep ->
            val number = ep.episodeNumber
            val download = downloadForEpisode(number)
            val canDownload = !isOfflineDownloadsOnly && !isDownloadPending(number) &&
                (download == null || download.state == Download.STATE_FAILED)
            EpisodeActionsSheet(
                animeId = anime.id,
                animeTitle = anime.title,
                number = number,
                title = ep.title,
                progress = episodeProgress[number],
                onSetCompleted = { WatchHistoryStore.setEpisodeCompleted(anime, ep, it) },
                onOpenHistory = onOpenHistory,
                onDismiss = { selectedEpisode = null },
                onPlayback = if (playingEpisodeNumber == number) null else ({ onPlayEpisode(ep) }),
                onDownload = if (canDownload) ({ onDownloadTap(ep, download) }) else null
            )
        }

        KanimeBottomSheet(
            visible = showCharacterSheet,
            onDismiss = onCloseCharacter
        ) {
            CharacterDetailsSheetBody(
                isLoading = isLoadingCharacter,
                character = selectedCharacter,
                pictures = selectedCharacterPictures,
                onDismiss = onCloseCharacter,
                onOpenAnime = onOpenAnimeByMalId
            )
        }

        KanimeBottomSheet(
            visible = showSourceSheet,
            onDismiss = { onShowSourceSheet(false) }
        ) {
            SourcePickerSheetBody(
                availablePlugins = availablePlugins,
                activeSourceId = activeSourceId,
                onSelectPlugin = onSwitchPlugin,
                onDismiss = { onShowSourceSheet(false) }
            )
        }
    }
}

@Composable
private fun DetailFullBleedBackdrop(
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
private fun DetailBackdropCard(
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
private fun DetailMetaChips(
    anime: Anime,
    displayEpisodes: List<Episode>,
    sourceAvailability: SourceAvailabilityState,
    activeSourceShortName: String,
    onOpenSourceSheet: () -> Unit
) {
    // Concise wrapping metadata pills: Score (tertiary), Status, Countdown, Year · Episodes, Source chip.
    // Items are centred on each line: the clickable source chip reserves a 48dp touch target while the
    // static pills and the "Year · Ep" text are ~26dp, so with the default top alignment the source chip
    // sat visibly lower and the plain text visibly higher than the pills.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        if (anime.score > 0.0) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = PillShape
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
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = PillShape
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

        // Compact Source Availability Chip
        val isUnavailable = sourceAvailability is SourceAvailabilityState.Unavailable ||
            sourceAvailability is SourceAvailabilityState.NoActivePlugin
        val sourceBg = if (isUnavailable) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }
        val sourceFg = if (isUnavailable) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
        Surface(
            onClick = onOpenSourceSheet,
            color = sourceBg,
            shape = PillShape
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (sourceAvailability is SourceAvailabilityState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.6.dp,
                        color = sourceFg
                    )
                } else {
                    Icon(
                        imageVector = if (isUnavailable) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isUnavailable) MaterialTheme.colorScheme.error else IconTint.GREEN.color,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = activeSourceShortName,
                    style = MaterialTheme.typography.labelMedium,
                    color = sourceFg
                )
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = stringResource(R.string.detail_choose_source),
                    tint = IconTint.TEAL.color,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }

}

@Composable
private fun DetailLoadingBar(isLoadingDetails: Boolean) {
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
private fun DetailSynopsis(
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
private fun DetailGenreRow(anime: Anime) {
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
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = PillShape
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
private fun DetailHeroMetaAndActions(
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

        DetailMetaChips(anime, displayEpisodes, sourceAvailability, activeSourceShortName, onOpenSourceSheet)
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
private fun DetailCompactHero(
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
                DetailMetaChips(anime, displayEpisodes, sourceAvailability, activeSourceShortName, onOpenSourceSheet)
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
private fun DetailTabBar(
    selectedTab: Int,
    @Suppress("UNUSED_PARAMETER") episodeCount: Int,
    onSelectTab: (Int) -> Unit
) {
    val labels = listOf(
        stringResource(R.string.detail_tab_episodes),
        stringResource(R.string.detail_tab_details),
        stringResource(R.string.detail_tab_more_info)
    )

    PrimaryTabRow(
        selectedTabIndex = selectedTab.coerceIn(0, labels.lastIndex),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.primary,
        divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)) }
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = selectedTab == idx
            Tab(
                selected = selected,
                onClick = { onSelectTab(idx) },
                text = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailSourceSelectorBar(
    activeSourceShortName: String,
    sourceAvailability: SourceAvailabilityState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentBg = MaterialTheme.colorScheme.primaryContainer
    val accentFg = MaterialTheme.colorScheme.onPrimaryContainer

    KanimeCard(
        onClick = onClick,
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
                color = accentBg,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (sourceAvailability is SourceAvailabilityState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accentFg
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = null,
                            tint = IconTint.TEAL.color,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(R.string.detail_plugin_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = activeSourceShortName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = PillShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = IconTint.INDIGO.color,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.detail_switch_plugin),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineDownloadsBannerBar(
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

private fun LazyListScope.detailTabItems(
    selectedTab: Int,
    anime: Anime,
    displayEpisodes: List<Episode>,
    sourceAvailability: SourceAvailabilityState,
    activeSourceShortName: String,
    isLoadingExtras: Boolean,
    extras: AnimeExtras,
    onPlayEpisode: (Episode) -> Unit,
    onEpisodeLongClick: (Episode) -> Unit,
    onSwitchPlugin: (AnimeSourcePlugin) -> Unit,
    onOpenSourceSheet: () -> Unit,
    onOpenCharacter: (Int) -> Unit,
    onOpenAnimeByMalId: (Int, String, String?) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    episodeProgress: Map<Int, EpisodeProgress>,
    downloadForEpisode: (Int) -> Download? = { null },
    isDownloadPending: (Int) -> Boolean = { false },
    onDownloadTap: (Episode, Download?) -> Unit = { _, _ -> },
    onDownloadAllEpisodes: () -> Unit = {},
    onCountdownElapsed: () -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    playingEpisodeNumber: Int? = null,
    episodeWindowLimit: Int = displayEpisodes.size,
    onLoadMoreEpisodes: () -> Unit = {},
    isOfflineDownloadsOnly: Boolean = false,
    downloadedFallbackEpisodes: List<Episode> = emptyList(),
    onViewAllEpisodes: () -> Unit = {}
) {
    // Tab 0: Episodes
    if (selectedTab == 0) {
        if (isOfflineDownloadsOnly) {
            item(key = "offline_downloads_banner", contentType = "offline_banner") {
                OfflineDownloadsBannerBar(
                    downloadedCount = displayEpisodes.size,
                    onViewAllEpisodes = onViewAllEpisodes,
                    modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
                )
            }
        } else if (sourceAvailability is SourceAvailabilityState.Checking ||
            sourceAvailability is SourceAvailabilityState.Available
        ) {
            item(key = "plugin_selector_bar", contentType = "plugin_selector_bar") {
                DetailSourceSelectorBar(
                    activeSourceShortName = activeSourceShortName,
                    sourceAvailability = sourceAvailability,
                    onClick = onOpenSourceSheet,
                    modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
                )
            }
        }
        val nextEp = anime.nextAiringEpisode
        val nextAtSec = anime.nextAiringAtSec
        if (nextEp != null && nextAtSec != null &&
            EpisodeCountdownFormatter.shouldShowCountdown(anime, displayEpisodes)
        ) {
            item(key = "upcoming_episode_countdown_${nextEp}_${nextAtSec}", contentType = "upcoming_countdown") {
                val upcomingMeta = remember(anime.episodeList, nextEp) {
                    anime.episodeList.firstOrNull { it.episodeNumber == nextEp }
                }
                val fallbackThumb = remember(anime.bannerUrl, anime.coverUrl) {
                    anime.bannerUrl.ifBlank { anime.coverUrl }
                }
                Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)) {
                    UpcomingEpisodeCountdownCard(
                        episodeNumber = nextEp,
                        airingAtSec = nextAtSec,
                        animeTitle = anime.title,
                        thumbnailUrl = upcomingMeta?.thumbnail?.takeIf { it.isNotBlank() } ?: fallbackThumb,
                        coverUrl = anime.coverUrl,
                        episodeTitle = upcomingMeta?.title,
                        episodeSummary = upcomingMeta?.summary,
                        totalEpisodes = anime.episodes.takeIf { it > 0 },
                        duration = anime.duration,
                        studio = anime.studio,
                        isUpcomingSeries = AnimeDateFormatter.isUpcomingStatus(anime.status),
                        onCountdownElapsed = onCountdownElapsed
                    )
                }
            }
        }
        when (sourceAvailability) {
            is SourceAvailabilityState.Checking -> {
                items(4, key = { "ep_skel_$it" }, contentType = { "ep_skeleton" }) {
                    val sharedPhase = rememberSharedShimmerPhase()
                    Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 6.dp)) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp),
                            shape = MaterialTheme.shapes.medium,
                            phaseState = sharedPhase
                        )
                    }
                }
            }

            is SourceAvailabilityState.Available -> {
                if (isOfflineDownloadsOnly && displayEpisodes.isEmpty()) {
                    item(key = "offline_downloads_empty") {
                        EmptyStateView(
                            icon = Icons.Default.DownloadDone,
                            title = stringResource(R.string.detail_offline_empty),
                            actionLabel = stringResource(R.string.detail_view_all_episodes),
                            onAction = onViewAllEpisodes
                        )
                    }
                }
                val windowedEpisodes = if (displayEpisodes.size <= episodeWindowLimit) {
                    displayEpisodes
                } else {
                    displayEpisodes.subList(0, episodeWindowLimit.coerceAtLeast(1))
                }
                if (displayEpisodes.size >= 2 && !isOfflineDownloadsOnly) {
                    item(key = "download_all_episodes", contentType = "download_all") {
                        // Reactive: reads the download state per episode, so the button hides
                        // itself the moment every episode has finished downloading.
                        val allDownloaded = displayEpisodes.all { episode ->
                            downloadForEpisode(episode.episodeNumber)?.state == Download.STATE_COMPLETED
                        }
                        if (!allDownloaded) {
                            Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 2.dp)) {
                                KanimeButton(
                                    text = "Download all episodes",
                                    icon = Icons.Default.Download,
                                    style = KanimeButtonStyle.Outlined,
                                    onClick = onDownloadAllEpisodes,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                items(windowedEpisodes, key = { "${it.id}_${it.episodeNumber}" }, contentType = { "episode_card" }) { episode ->
                    Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 5.dp)) {
                        val episodeDownload = downloadForEpisode(episode.episodeNumber)
                        val episodePending = isDownloadPending(episode.episodeNumber)
                        EpisodeCard(
                            episode = episode,
                            animeId = anime.id,
                            onClick = { onPlayEpisode(episode) },
                            onLongClick = { onEpisodeLongClick(episode) },
                            progress = episodeProgress[episode.episodeNumber],
                            isPlaying = playingEpisodeNumber == episode.episodeNumber,
                            download = episodeDownload,
                            isDownloadPending = episodePending,
                            trailingAction = {
                                EpisodeDownloadProgressIndicator(
                                    download = episodeDownload,
                                    isPreparing = episodePending,
                                    onClick = { onDownloadTap(episode, episodeDownload) }
                                )
                            }
                        )
                    }
                }
                if (windowedEpisodes.size < displayEpisodes.size) {
                    val remaining = displayEpisodes.size - windowedEpisodes.size
                    item(key = "load_more_episodes", contentType = "load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPadding, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            KanimeButton(
                                text = "Show more episodes ($remaining left)",
                                style = KanimeButtonStyle.Outlined,
                                onClick = onLoadMoreEpisodes,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            is SourceAvailabilityState.Unavailable -> {
                if (downloadedFallbackEpisodes.isNotEmpty()) {
                    item(key = "offline_fallback_header") {
                        Text(
                            text = stringResource(R.string.detail_downloaded_on_device, downloadedFallbackEpisodes.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
                        )
                    }
                    items(
                        downloadedFallbackEpisodes,
                        key = { "offline_${it.id}_${it.episodeNumber}" },
                        contentType = { "episode_card" }
                    ) { episode ->
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 5.dp)) {
                            val episodeDownload = downloadForEpisode(episode.episodeNumber)
                            EpisodeCard(
                                episode = episode,
                                animeId = anime.id,
                                onClick = { onPlayEpisode(episode) },
                                onLongClick = { onEpisodeLongClick(episode) },
                                progress = episodeProgress[episode.episodeNumber],
                                isPlaying = playingEpisodeNumber == episode.episodeNumber,
                                download = episodeDownload,
                                isDownloadPending = false,
                                trailingAction = {
                                    EpisodeDownloadProgressIndicator(
                                        download = episodeDownload,
                                        isPreparing = false,
                                        onClick = { onDownloadTap(episode, episodeDownload) }
                                    )
                                }
                            )
                        }
                    }
                }
                item(key = "source_unavailable") {
                    KanimeCard(modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 8.dp)) {
                        Column(
                            modifier = Modifier.padding(KanimeSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                        ) {
                            Text(
                                text = stringResource(R.string.detail_source_unavailable, sourceAvailability.pluginName),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            val alts = sourceAvailability.verifiedAlternatives.ifEmpty {
                                sourceAvailability.otherInstalledPlugins
                            }
                            alts.forEach { alt ->
                                KanimeButton(
                                    text = stringResource(R.string.detail_switch_to, alt.name),
                                    icon = Icons.Default.SwapHoriz,
                                    style = KanimeButtonStyle.Primary,
                                    onClick = { onSwitchPlugin(alt) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            KanimeButton(
                                text = stringResource(R.string.detail_choose_source),
                                icon = Icons.Default.Extension,
                                style = KanimeButtonStyle.Outlined,
                                onClick = onOpenSourceSheet,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            is SourceAvailabilityState.NoActivePlugin -> {
                if (downloadedFallbackEpisodes.isNotEmpty()) {
                    item(key = "offline_fallback_header_noplugin") {
                        Text(
                            text = stringResource(R.string.detail_downloaded_on_device, downloadedFallbackEpisodes.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 4.dp)
                        )
                    }
                    items(
                        downloadedFallbackEpisodes,
                        key = { "offline_np_${it.id}_${it.episodeNumber}" },
                        contentType = { "episode_card" }
                    ) { episode ->
                        Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 5.dp)) {
                            val episodeDownload = downloadForEpisode(episode.episodeNumber)
                            EpisodeCard(
                                episode = episode,
                                animeId = anime.id,
                                onClick = { onPlayEpisode(episode) },
                                onLongClick = { onEpisodeLongClick(episode) },
                                progress = episodeProgress[episode.episodeNumber],
                                isPlaying = playingEpisodeNumber == episode.episodeNumber,
                                download = episodeDownload,
                                isDownloadPending = false,
                                trailingAction = {
                                    EpisodeDownloadProgressIndicator(
                                        download = episodeDownload,
                                        isPreparing = false,
                                        onClick = { onDownloadTap(episode, episodeDownload) }
                                    )
                                }
                            )
                        }
                    }
                }
                item(key = "no_plugin") {
                    EmptyStateView(
                        icon = Icons.Default.ExtensionOff,
                        title = stringResource(R.string.detail_no_plugin_title),
                        actionLabel = stringResource(R.string.detail_choose_source),
                        onAction = onOpenSourceSheet
                    )
                }
            }
        }
    }

    // Tab 1: Details — seasons, movies, cast, recommendations
    if (selectedTab == 1) {
        // Seasons row (franchise chain) — only when the anime actually has other seasons / chain entries
        if (extras.seasons.size > 1) {
            item(key = "seasons_row", contentType = "seasons_row") {
                SeasonsSection(
                    seasons = extras.seasons,
                    onSelect = { season ->
                        if (!season.isCurrent) onOpenAnimeByMalId(season.malId, season.title, season.coverUrl)
                    },
                    horizontalPadding = horizontalPadding
                )
            }
        }
        // Movies row — related anime movies across the franchise
        if (extras.movies.isNotEmpty()) {
            item(key = "movies_row", contentType = "movies_row") {
                MoviesSection(
                    movies = extras.movies,
                    onSelect = { movie ->
                        if (!movie.isCurrent) onOpenAnimeByMalId(movie.malId, movie.title, movie.coverUrl)
                    },
                    horizontalPadding = horizontalPadding
                )
            }
        }
        if (isLoadingExtras && !extras.charactersLoaded) {
            items(4, key = { "char_skel_$it" }, contentType = { "char_skeleton" }) {
                val sharedPhase = rememberSharedShimmerPhase()
                Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 6.dp)) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp),
                        shape = MaterialTheme.shapes.medium,
                        phaseState = sharedPhase
                    )
                }
            }
        } else if (extras.characters.isEmpty()) {
            item(key = "cast_empty", contentType = "empty_state") {
                EmptyStateView(
                    icon = Icons.Default.VisibilityOff,
                    title = stringResource(R.string.detail_cast_empty)
                )
            }
        } else {
            items(extras.characters, key = { it.characterId ?: it.name.hashCode() }, contentType = { "character_row" }) { character ->
                Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 5.dp)) {
                    CharacterRowCard(
                        character = character,
                        onClick = { character.characterId?.let(onOpenCharacter) }
                    )
                }
            }
        }
    
        if (extras.recommendations.isNotEmpty()) {
            item(key = "info_recs") {
                Column(modifier = Modifier.padding(vertical = KanimeSpacing.md)) {
                    Text(
                        text = stringResource(R.string.detail_recommendations),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = horizontalPadding)
                    )
                    Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        items(extras.recommendations, key = { it.animeId }) { rec ->
                            RecommendationCard(
                                rec = rec,
                                onClick = { onOpenAnimeByMalId(rec.animeId, rec.title, rec.image) }
                            )
                        }
                    }
                }
            }
        }
    }

    // Tab 2: More Info — info card, media, platforms / links
    if (selectedTab == 2) {
        item(key = "info_card") {
            DetailInfoSection(
                anime = anime,
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = KanimeSpacing.sm)
            )
        }


        if (isLoadingExtras && !extras.mediaLoaded) {
            item {
                Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 12.dp)) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        shape = MaterialTheme.shapes.large
                    )
                }
            }
        } else {
            val allVideos = extras.videos.trailers + extras.videos.musicVideos
            if (allVideos.isNotEmpty()) {
                item(key = "media_videos") {
                    Column(modifier = Modifier.padding(vertical = KanimeSpacing.sm)) {
                        Text(
                            text = stringResource(R.string.detail_trailers),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPadding)
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPadding),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                        ) {
                            items(allVideos, key = { it.embedUrl }) { video ->
                                VideoCard(
                                    video = video,
                                    onClick = {
                                        val url = video.youtubeId?.let { "https://www.youtube.com/watch?v=$it" }
                                            ?: video.embedUrl
                                        onOpenExternalUrl(url)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (extras.themes.opening.isNotEmpty() || extras.themes.ending.isNotEmpty()) {
                item(key = "media_themes") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding, vertical = KanimeSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        if (extras.themes.opening.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.detail_openings),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            extras.themes.opening.forEach { theme ->
                                ThemeSongCard("OP ${theme.number}", theme, onOpenExternalUrl)
                            }
                        }
                        if (extras.themes.ending.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                            Text(
                                text = stringResource(R.string.detail_endings),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            extras.themes.ending.forEach { theme ->
                                ThemeSongCard("ED ${theme.number}", theme, onOpenExternalUrl)
                            }
                        }
                    }
                }
            }

            if (extras.pictures.isNotEmpty()) {
                item(key = "media_gallery") {
                    Column(modifier = Modifier.padding(vertical = KanimeSpacing.sm)) {
                        Text(
                            text = stringResource(R.string.detail_gallery),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = horizontalPadding)
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPadding),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                        ) {
                            items(extras.pictures, key = { it.image }) { pic ->
                                val picRequest = rememberBoundedImageRequest(
                                    url = pic.image,
                                    widthDp = 126.dp,
                                    heightDp = 189.dp
                                )
                                AsyncImage(
                                    model = picRequest,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .width(126.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(MaterialTheme.shapes.medium)
                                        .christmasCardFrame(MaterialTheme.shapes.medium, ChristmasCardStyle.Poster)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable { onOpenExternalUrl(pic.image) },
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }
            }

            if (allVideos.isEmpty() && extras.themes.opening.isEmpty() && extras.themes.ending.isEmpty() && extras.pictures.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.MusicNote,
                        title = stringResource(R.string.detail_media_empty)
                    )
                }
            }
        }
    
        val platforms = extras.streamingPlatforms.ifEmpty { anime.streamingPlatforms }
        if (platforms.isNotEmpty()) {
            item(key = "info_platforms") {
                LinkChipSection(
                    title = stringResource(R.string.detail_platforms),
                    links = platforms,
                    onLinkClick = { onOpenExternalUrl(it.url) },
                    horizontalPadding = horizontalPadding
                )
            }
        }

        if (extras.externalLinks.isNotEmpty()) {
            item(key = "info_links") {
                LinkChipSection(
                    title = stringResource(R.string.detail_links),
                    links = extras.externalLinks,
                    onLinkClick = { onOpenExternalUrl(it.url) },
                    horizontalPadding = horizontalPadding
                )
            }
        }

    }

}

@Composable
private fun DetailInfoSection(
    anime: Anime,
    modifier: Modifier = Modifier
) {
    var showTechnicalDetails by remember(anime.id) { mutableStateOf(false) }

    KanimeCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(KanimeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InfoRow("Studio", anime.studio)
            anime.type?.let { InfoRow("Format", it) }
            InfoRow("Season", if (anime.year > 0) "${anime.season} ${anime.year}" else anime.season)
            InfoRow("Episodes", if (anime.episodes > 0) "${anime.episodes}" else "—")
            InfoRow("Duration", anime.duration)
            anime.rank?.let { InfoRow("Rank", "#$it") }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable { showTechnicalDetails = !showTechnicalDetails },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.detail_more_details),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (showTechnicalDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = IconTint.INDIGO.color
                )
            }

            AnimatedVisibility(visible = showTechnicalDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    anime.source?.let { InfoRow("Source", it) }
                    anime.aired?.let { InfoRow("Aired", it) }
                    anime.rating?.let { InfoRow("Rating", it) }
                    anime.popularity?.let { InfoRow("Popularity", "#$it") }
                    anime.members?.let { InfoRow("Members", "%,d".format(it)) }
                    anime.malId?.let { InfoRow("MAL", it.toString()) }
                    anime.anilistId?.let { InfoRow("AniList", it.toString()) }
                }
            }
        }
    }
}

@Composable
private fun SourcePickerSheetBody(
    availablePlugins: List<AnimeSourcePlugin>,
    activeSourceId: String,
    onSelectPlugin: (AnimeSourcePlugin) -> Unit,
    onDismiss: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var filterInstalled by remember { mutableStateOf(false) }

    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp.coerceAtLeast(320) * 0.78f).dp
    val displayed = remember(availablePlugins, query, filterInstalled) {
        availablePlugins.filter { p ->
            val matchesQuery = query.isBlank() ||
                p.name.contains(query, ignoreCase = true) ||
                p.description.contains(query, ignoreCase = true)
            val matchesFilter = !filterInstalled || p.isInstalled
            matchesQuery && matchesFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxSheetHeight)
            .padding(horizontal = KanimeSpacing.lg)
    ) {
        KanimeBottomSheetHeader(
            title = stringResource(R.string.detail_source_sheet_title),
            subtitle = "${displayed.size} ${if (displayed.size == 1) "source" else "sources"}",
            icon = Icons.Default.Extension,
            onCloseClick = onDismiss
        )

        Spacer(modifier = Modifier.height(KanimeSpacing.md))

        Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
            KanimeFilterChip(
                label = stringResource(R.string.filter_all),
                selected = !filterInstalled,
                onClick = { filterInstalled = false }
            )
            KanimeFilterChip(
                label = stringResource(R.string.plugins_active),
                selected = filterInstalled,
                onClick = { filterInstalled = true }
            )
        }

        Spacer(modifier = Modifier.height(KanimeSpacing.md))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp),
            shape = PillShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = IconTint.TEAL.color,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.detail_source_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    KanimeIconButton(
                        onClick = { query = "" },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = IconTint.CORAL.color,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(KanimeSpacing.md))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            items(displayed, key = { it.id }) { plugin ->
                val isActive = activeSourceId == plugin.id
                Surface(
                    onClick = { onSelectPlugin(plugin) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        width = if (isActive) 1.dp else 0.8.dp,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = plugin.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (plugin.isInstalled) "v${plugin.version}" else stringResource(R.string.plugins_not_installed),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                } else if (!plugin.isInstalled) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = IconTint.GREEN.color,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterRowCard(
    character: MalCharacter,
    onClick: () -> Unit
) {
    val jpVa = character.voiceActors.firstOrNull { it.language.equals("Japanese", ignoreCase = true) }
        ?: character.voiceActors.firstOrNull()

    KanimeCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val charImgRequest = rememberBoundedImageRequest(
                    url = character.image,
                    widthDp = 48.dp,
                    heightDp = 48.dp
                )
                AsyncImage(
                    model = charImgRequest,
                    contentDescription = character.name,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    character.role?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (jpVa != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = jpVa.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp)
                        )
                        jpVa.language?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!jpVa.image.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val vaImgRequest = rememberBoundedImageRequest(
                            url = jpVa.image,
                            widthDp = 38.dp,
                            heightDp = 38.dp
                        )
                        AsyncImage(
                            model = vaImgRequest,
                            contentDescription = jpVa.name,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterDetailsSheetBody(
    isLoading: Boolean,
    character: MalCharacterDetails?,
    pictures: List<MalPicture>,
    onDismiss: () -> Unit,
    onOpenAnime: (Int, String, String?) -> Unit
) {
    var showSpoilers by remember(character?.characterId) { mutableStateOf(false) }

    val maxCharacterHeight = (LocalConfiguration.current.screenHeightDp.coerceAtLeast(320) * 0.82f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxCharacterHeight)
    ) {
        KanimeBottomSheetHeader(
            title = character?.name ?: stringResource(R.string.detail_character_title),
            subtitle = character?.nameKanji?.takeIf { it.isNotBlank() },
            icon = Icons.Default.Person,
            onCloseClick = onDismiss,
            modifier = Modifier.padding(horizontal = KanimeSpacing.lg)
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))

        if (isLoading || character == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(KanimeSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        if (!character.image.isNullOrBlank()) {
                            val portraitRequest = rememberBoundedImageRequest(
                                url = character.image,
                                widthDp = 72.dp,
                                heightDp = 72.dp
                            )
                            AsyncImage(
                                model = portraitRequest,
                                contentDescription = character.name,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            character.nameKanji?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            character.favorites?.let {
                                Text(
                                    text = "%,d favorites".format(it),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (!character.about.isNullOrBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_biography),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = character.about,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (character.spoilers.isNotEmpty()) {
                    item {
                        KanimeButton(
                            text = if (showSpoilers) {
                                stringResource(R.string.detail_spoilers_hide)
                            } else {
                                stringResource(R.string.detail_spoilers_show, character.spoilers.size)
                            },
                            icon = if (showSpoilers) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            style = KanimeButtonStyle.Tonal,
                            onClick = { showSpoilers = !showSpoilers }
                        )
                        if (showSpoilers) {
                            Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                            character.spoilers.forEach { spoiler ->
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .christmasCardFrame(MaterialTheme.shapes.small)
                                ) {
                                    Text(
                                        text = spoiler,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (pictures.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_gallery),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                            items(pictures, key = { it.image }) { pic ->
                                val picRequest = rememberBoundedImageRequest(
                                    url = pic.image,
                                    widthDp = 92.dp,
                                    heightDp = 138.dp
                                )
                                AsyncImage(
                                    model = picRequest,
                                    contentDescription = character.name,
                                    modifier = Modifier
                                        .width(92.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(MaterialTheme.shapes.small)
                                        .christmasCardFrame(MaterialTheme.shapes.small, ChristmasCardStyle.Poster)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }

                if (character.voiceActors.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_voice_actors),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            character.voiceActors.take(10).forEach { va ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                        .christmasCardFrame(MaterialTheme.shapes.small)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!va.image.isNullOrBlank()) {
                                            val vaRequest = rememberBoundedImageRequest(
                                                url = va.image,
                                                widthDp = 36.dp,
                                                heightDp = 36.dp
                                            )
                                            AsyncImage(
                                                model = vaRequest,
                                                contentDescription = va.name,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                        Column {
                                            Text(va.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                            va.language?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (character.animeography.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_animeography),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            character.animeography.take(12).forEach { entry ->
                                Surface(
                                    onClick = {
                                        entry.animeId?.let { onOpenAnime(it, entry.title, entry.image) }
                                    },
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                        .christmasCardFrame(MaterialTheme.shapes.small)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!entry.image.isNullOrBlank()) {
                                            val entryRequest = rememberBoundedImageRequest(
                                                url = entry.image,
                                                widthDp = 38.dp,
                                                heightDp = 57.dp
                                            )
                                            AsyncImage(
                                                model = entryRequest,
                                                contentDescription = entry.title,
                                                modifier = Modifier
                                                    .width(38.dp)
                                                    .aspectRatio(2f / 3f)
                                                    .clip(MaterialTheme.shapes.extraSmall),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            entry.role?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = IconTint.GREEN.color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSongCard(
    prefix: String,
    theme: MalTheme,
    onSpotifyClick: (String) -> Unit
) {
    KanimeCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$prefix · ${theme.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (theme.artist.isNotBlank()) {
                    Text(
                        text = theme.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!theme.spotifyUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                KanimeIconButton(onClick = { onSpotifyClick(theme.spotifyUrl) }) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "Listen",
                        tint = IconTint.VIOLET.color
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoCard(
    video: MalVideo,
    onClick: () -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val cardWidth = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> if (windowSize.isCompactWidth) 180.dp else 208.dp
        KanimeWindowWidthSizeClass.Medium -> 228.dp
        KanimeWindowWidthSizeClass.Expanded -> 248.dp
    }
    val containerShape = remember {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    }
    val thumbUrl = video.youtubeId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
    val thumbRequest = rememberBoundedImageRequest(
        url = thumbUrl,
        widthDp = cardWidth,
        heightDp = cardWidth * (9f / 16f)
    )
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(containerShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium)
                .christmasCardFrame(MaterialTheme.shapes.medium, ChristmasCardStyle.Poster)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = video.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        tint = IconTint.CORAL.color,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        Text(
            text = video.songTitle ?: video.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 6.dp)
        )
    }
}

@Composable
private fun LinkChipSection(
    title: String,
    links: List<MalLink>,
    onLinkClick: (MalLink) -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = KanimeSpacing.sm)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPadding)
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding)
        ) {
            links.forEach { link ->
                KanimeFilterChip(
                    label = link.name,
                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    selected = false,
                    onClick = { onLinkClick(link) }
                )
            }
        }
    }
}

@Composable
private fun RecommendationCard(
    rec: MalRecommendation,
    onClick: () -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val cardWidth = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> if (windowSize.isCompactWidth) 118.dp else 132.dp
        KanimeWindowWidthSizeClass.Medium -> 146.dp
        KanimeWindowWidthSizeClass.Expanded -> 160.dp
    }
    val containerShape = remember {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    }
    val recRequest = rememberBoundedImageRequest(
        url = rec.image,
        widthDp = cardWidth,
        heightDp = cardWidth * 1.5f
    )
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(containerShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.medium)
                .christmasCardFrame(MaterialTheme.shapes.medium, ChristmasCardStyle.Poster)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = recRequest,
                contentDescription = rec.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        Text(
            text = rec.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(name = "Detail Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Detail Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Detail Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Preview(name = "Detail Dark Foldable", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.FOLDABLE)
@Composable
private fun DetailScreenPreview() {
    val sample = AnimeRepository.sampleAnimes.first()
    val eps = listOf(
        Episode("1", 1, "The Journey's End", "24m", sample.bannerUrl),
        Episode("2", 2, "It Didn't Have to Be Magic", "24m", sample.bannerUrl)
    )
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            DetailScreenContent(
                anime = sample,
                displayEpisodes = eps,
                isInWatchlist = true,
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
                onOpenExternalUrl = {}
            )
        }
    }
}


/** What the main Play button should start: [isContinue] = resume a half-watched episode. */
internal data class ResumeTarget(
    val episode: Episode,
    val isContinue: Boolean
)

/**
 * Picks the episode the Play button should open, from what the viewer watched last:
 *  - half-watched episode -> "Continue Ep N"
 *  - finished episode -> the next unwatched one
 *  - manually marked episodes without recent playback -> the first unwatched one
 *  - started but barely -> that same episode ("Play Ep N")
 * Returns null when nothing was watched yet (button keeps its default "Play Ep 1").
 */
internal fun computeResumeTarget(
    episodes: List<Episode>,
    progress: Map<Int, EpisodeProgress>,
    lastEpisodeNumber: Int?
): ResumeTarget? {
    if (lastEpisodeNumber == null) {
        if (episodes.none { progress[it.episodeNumber]?.isWatched == true }) return null
        return episodes.firstOrNull { progress[it.episodeNumber]?.isWatched != true }
            ?.let { ResumeTarget(it, isContinue = progress[it.episodeNumber]?.isInProgress == true) }
    }
    val last = episodes.firstOrNull { it.episodeNumber == lastEpisodeNumber } ?: return null
    val p = progress[last.episodeNumber]
    if (p != null && p.isWatched) {
        val next = episodes
            .filter { it.episodeNumber > last.episodeNumber && progress[it.episodeNumber]?.isWatched != true }
            .minByOrNull { it.episodeNumber }
        return next?.let { ResumeTarget(it, isContinue = progress[it.episodeNumber]?.isInProgress == true) }
    }
    return ResumeTarget(last, isContinue = p != null && p.positionMs >= 3_000L)
}
