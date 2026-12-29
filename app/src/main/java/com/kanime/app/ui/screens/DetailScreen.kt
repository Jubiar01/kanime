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
    val episodes: List<Episode>,
    val availability: SourceAvailabilityState.Available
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
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    onBackClick: () -> Unit,
    inlinePlayerSlots: InlinePlayerSlots? = null
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current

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

    val allPlugins by PluginManager.sources.collectAsStateWithLifecycle()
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
    var pluginEpisodes by remember(anime.id, activePlugin?.id) { mutableStateOf<List<Episode>?>(null) }
    var refreshRequest by remember(anime.id) { mutableIntStateOf(0) }

    fun refreshPlugin() {
        activePlugin?.let { pluginLookupCache.remove(it.id) }
        refreshRequest++
    }

    // Offline downloads: episode cards reflect per-episode download state live.
    val downloads by DownloadEngine.downloads.collectAsStateWithLifecycle()
    val pendingDownloadIds by DownloadEngine.pendingEpisodeIds.collectAsStateWithLifecycle()
    var deleteConfirmEpisode by remember(anime.id) { mutableStateOf<Int?>(null) }
    val isOfflineDownloadsOnly = uiState.isOfflineDownloadsOnly
    val downloadsByEpisode = remember(downloads, anime.id) {
        DownloadEngine.downloadsByEpisode(downloads, anime.id)
    }
    val pendingNumbers = remember(pendingDownloadIds, anime.id) {
        pendingDownloadIds.mapNotNullTo(mutableSetOf()) { id ->
            DownloadIds.parse(id)?.takeIf { it.animeId == anime.id }?.episodeNumber
        }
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
        val pending = episode.episodeNumber in pendingNumbers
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

    var sourceAvailability by remember(anime.id, activePlugin?.id) {
        mutableStateOf<SourceAvailabilityState>(
            SourceAvailabilityState.Checking(activePlugin?.name ?: "Source")
        )
    }

    var showSourceSheet by remember(anime.id) { mutableStateOf(false) }

    suspend fun fetchPluginEpisodes() {
        val currentPlugin = activePlugin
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

        pluginLookupCache[currentPlugin.id]?.let { cached ->
            pluginEpisodes = cached.episodes
            sourceAvailability = cached.availability
            return
        }

        val titleCandidates = listOfNotNull(
            anime.englishTitle, anime.title, anime.romajiTitle, anime.japaneseTitle
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct()

        pluginEpisodes = null
        sourceAvailability = SourceAvailabilityState.Checking(currentPlugin.name)
        try {
            val authority = currentPlugin.providerAuthority
            var extensionFailure: String? = null
            val fetchedEpisodes = PluginBridge.resolvePluginEpisodesWithRetry(
                titleCandidates = extensionTitleCandidates(authority, anime.anilistId, titleCandidates),
                findSlug = { title -> PluginBridge.findSlug(context, title, authority) { extensionFailure = it } },
                getEpisodes = { slug -> PluginBridge.getEpisodes(context, slug, authority) { extensionFailure = it } },
                warmUp = { PluginBridge.ping(context, authority = authority) },
                retryDelaysMs = if (authority.startsWith(EXT_PREFIX)) emptyList() else listOf(450L, 900L)
            )

            if (fetchedEpisodes.isNotEmpty()) {
                val mapped = fetchedEpisodes.map { ep ->
                    Episode(
                        id = ep.id,
                        episodeNumber = ep.num.toInt(),
                        isSpecial = ep.num <= 0 || ep.num % 1.0 != 0.0,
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
                    availability = availState
                )
            } else {
                val otherInstalled = availablePlugins.filter {
                    it.isInstalled && it.isEnabled && it.id != currentPlugin.id
                }
                val verifiedAlts = mutableListOf<AnimeSourcePlugin>()
                for (alt in otherInstalled) {
                    if (alt.id in pluginLookupCache) {
                        verifiedAlts.add(alt)
                        continue
                    }
                    // Keep other installed sources selectable without searching every language
                    // in every installed extension factory on a single failed lookup.
                    if (alt.id.startsWith(EXT_PREFIX)) continue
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
                    reason = extensionFailure ?: "'${anime.title}' is unavailable on ${currentPlugin.name}.",
                    verifiedAlternatives = verifiedAlts,
                    otherInstalledPlugins = otherInstalled
                )
                pluginEpisodes = null
                sourceAvailability = unavailState
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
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
        refreshRequest,
        activePlugin?.id,
        activePlugin?.isInstalled,
        activePlugin?.isEnabled,
        anime.title,
        anime.englishTitle,
        anime.romajiTitle,
        anime.japaneseTitle
    ) {
        if (isOfflineDownloadsOnly) return@LaunchedEffect
        fetchPluginEpisodes()
    }

    // Each loader cancels the previous extras job, so the second one waits for the first to finish.
    val latestExtras by rememberUpdatedState(uiState.selectedAnimeExtras)
    LaunchedEffect(selectedTab, anime.id, anime.malId) {
        when (selectedTab) {
            // Details: cast + recommendations
            2 -> {
                viewModel.loadCharactersForSelected()
                withTimeoutOrNull(15_000L) { snapshotFlow { latestExtras.charactersLoaded }.first { it } }
                viewModel.loadMoreForSelected()
            }
            // More Info: media + platforms / links
            3 -> {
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
    val needsOfflineEpisodes = isOfflineDownloadsOnly ||
        sourceAvailability is SourceAvailabilityState.Unavailable ||
        sourceAvailability is SourceAvailabilityState.NoActivePlugin
    val downloadedEpisodes = if (needsOfflineEpisodes) {
        remember(downloads, anime.id, anime.episodeList, anime.bannerUrl, anime.coverUrl) {
            DownloadEngine.completedEpisodesForAnime(
                downloadsMap = downloads,
                animeId = anime.id,
                metadataEpisodes = anime.episodeList,
                fallbackThumbnail = anime.bannerUrl.ifBlank { anime.coverUrl }
            )
        }
    } else emptyList()
    val displayEpisodes = if (isOfflineDownloadsOnly) downloadedEpisodes else onlineEpisodes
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
    val downloadedFallbackEpisodes = if (isOfflineDownloadsOnly) emptyList() else downloadedEpisodes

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

    val defaultNextCount by SmartDownloadPreferences.defaultNextCountFlow.collectAsStateWithLifecycle()
    val smartSubscriptions by SmartDownloadPreferences.subscriptionsFlow.collectAsStateWithLifecycle()
    val downloadMaxStorageMb by CatalogConfig.downloadMaxStorageMbFlow.collectAsStateWithLifecycle()
    val downloadWifiOnly by CatalogConfig.downloadWifiOnlyFlow.collectAsStateWithLifecycle()
    val skipFillerDefault by CatalogConfig.skipFillerDownloadsFlow.collectAsStateWithLifecycle()
    val skipRecapDefault by CatalogConfig.skipRecapDownloadsFlow.collectAsStateWithLifecycle()
    var showSmartDownloadSheet by remember(anime.id) { mutableStateOf(false) }

    val existingDownloadStates = remember(downloadsByEpisode) {
        downloadsByEpisode.mapValues { it.value.state }
    }
    val startAfterEpisodeForSmart = resumeTarget?.episode?.episodeNumber?.minus(1)?.takeIf { it > 0 }
    val quickSmartRequest = remember(defaultNextCount, skipFillerDefault, skipRecapDefault) {
        SmartDownloadRequest(
            count = defaultNextCount,
            skipWatched = true,
            skipFiller = skipFillerDefault,
            skipRecap = skipRecapDefault,
        )
    }
    val quickSmartSelection = remember(
        displayEpisodes,
        episodeProgress,
        existingDownloadStates,
        pendingNumbers,
        quickSmartRequest,
        startAfterEpisodeForSmart,
    ) {
        selectNextEpisodesToDownload(
            episodes = displayEpisodes,
            episodeProgress = episodeProgress,
            existingDownloadStates = existingDownloadStates,
            pendingEpisodeNumbers = pendingNumbers,
            request = quickSmartRequest,
            startAfterEpisode = startAfterEpisodeForSmart,
        )
    }
    val quickDownloadLabel = remember(quickSmartSelection.episodes.size, defaultNextCount) {
        when {
            quickSmartSelection.episodes.isEmpty() -> null
            quickSmartSelection.episodes.size == 1 ->
                context.getString(R.string.smart_download_queue_single, quickSmartSelection.episodes.first().episodeNumber)
            else ->
                context.getString(R.string.smart_download_button_next_n, quickSmartSelection.episodes.size)
        }
    }
    val isOngoingAnime = remember(anime.status) {
        anime.status.contains("airing", ignoreCase = true) ||
            anime.status.equals("RELEASING", ignoreCase = true)
    }
    val canAutoDownload = isOngoingAnime &&
        anime.malId != null &&
        activePlugin != null &&
        activePlugin.isVideoPlugin &&
        activePlugin.isInstalled &&
        activePlugin.isEnabled
    val autoDownloadEnabled = smartSubscriptions.containsKey(anime.id)

    fun requestSmartDownload(request: SmartDownloadRequest) {
        val plugin = activePlugin
        if (plugin == null || !plugin.isInstalled || !plugin.isEnabled) {
            showFeedback(
                message = context.getString(R.string.snackbar_download_no_plugin),
                actionLabel = context.getString(R.string.action_open_plugins),
                onAction = { viewModel.openPlugins() }
            )
            return
        }
        if (displayEpisodes.isEmpty()) {
            showFeedback(context.getString(R.string.snackbar_download_no_episodes))
            return
        }
        val selection = selectNextEpisodesToDownload(
            episodes = displayEpisodes,
            episodeProgress = episodeProgress,
            existingDownloadStates = existingDownloadStates,
            pendingEpisodeNumbers = pendingNumbers,
            request = request,
            startAfterEpisode = if (request.skipWatched) startAfterEpisodeForSmart else null,
        )
        if (selection.episodes.isEmpty()) {
            showFeedback(context.getString(R.string.snackbar_download_batch_already))
            return
        }
        val queuedCount = DownloadEngine.enqueueEpisodes(context, plugin, anime, selection.episodes)
        val skippedMetaCount = selection.skippedFiller + selection.skippedRecap
        val baseMsg = when {
            queuedCount == 1 -> context.getString(
                R.string.snackbar_download_started,
                selection.episodes.firstOrNull()?.episodeNumber ?: 1
            )
            queuedCount > 1 -> context.getString(R.string.snackbar_download_batch_started, queuedCount)
            else -> context.getString(R.string.snackbar_download_batch_already)
        }
        val msg = if (queuedCount > 0 && skippedMetaCount > 0) {
            baseMsg + context.getString(R.string.smart_download_skipped_suffix, skippedMetaCount)
        } else {
            baseMsg
        }
        showFeedback(
            message = msg,
            actionLabel = context.getString(R.string.action_view_downloads),
            onAction = { viewModel.openDownloads() }
        )
    }

    fun requestDownloadAllEpisodes() {
        if (quickSmartSelection.episodes.isNotEmpty()) {
            requestSmartDownload(quickSmartRequest)
        } else {
            showSmartDownloadSheet = true
        }
    }

    val animeForPlayback = remember(anime, displayEpisodes) {
        anime.copy(episodeList = displayEpisodes)
    }

    LaunchedEffect(anime.id, displayEpisodes, uiState.playingEpisode?.first?.id) {
        if (displayEpisodes.isNotEmpty() && uiState.playingEpisode?.first?.id == anime.id) {
            viewModel.updatePlayingAnimeEpisodes(animeForPlayback)
        }
    }

    LaunchedEffect(anime.id, anime.malId, uiState.selectedAnimeExtras.seasonsLoaded) {
        if (!uiState.selectedAnimeExtras.seasonsLoaded) viewModel.loadSeasonsForSelected()
    }

    if (deleteConfirmEpisode != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmEpisode = null },
            title = { Text(stringResource(R.string.library_delete_download_title)) },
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
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                KanimeTextButton(onClick = { deleteConfirmEpisode = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    SmartDownloadSheet(
        visible = showSmartDownloadSheet,
        animeTitle = anime.title,
        episodes = displayEpisodes,
        episodeProgress = episodeProgress,
        existingDownloadStates = existingDownloadStates,
        pendingEpisodeNumbers = pendingNumbers,
        startAfterEpisode = startAfterEpisodeForSmart,
        totalStoredBytes = remember(downloads, showSmartDownloadSheet) {
            downloads.values.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
        },
        maxStorageMb = downloadMaxStorageMb,
        estimatedEpisodeBytes = remember(downloads, showSmartDownloadSheet) {
            SmartDownloadCleanup.estimateNextEpisodeBytes(downloads)
        },
        downloadWifiOnly = downloadWifiOnly,
        canAutoDownload = canAutoDownload,
        autoDownloadEnabled = autoDownloadEnabled,
        onAutoDownloadToggle = { enabled ->
            SmartDownloadPreferences.init(context)
            val plugin = activePlugin
            if (enabled && plugin != null && plugin.isVideoPlugin) {
                SmartDownloadPreferences.setSubscription(
                    AutoDownloadSubscription(
                        animeId = anime.id,
                        malId = anime.malId,
                        title = anime.title,
                        pluginId = plugin.id,
                        coverUrl = anime.coverUrl.ifBlank { anime.bannerUrl },
                        enabledAtMs = System.currentTimeMillis(),
                    )
                )
                EpisodeAlertPreferences.init(context)
                if (EpisodeAlertPreferences.lastCheckSec() <= 0L) {
                    EpisodeAlertPreferences.setLastCheckSec(System.currentTimeMillis() / 1000L)
                }
                EpisodeAlerts.schedule(context)
                showFeedback(context.getString(R.string.smart_download_auto_enabled_toast, anime.title))
            } else {
                SmartDownloadPreferences.removeSubscription(anime.id)
                EpisodeAlerts.cancelIfUnused(context)
                if (SmartDownloadPreferences.pendingAutoFlow.value.isEmpty()) {
                    SmartDownloadWorkerScheduler.cancelAll(context)
                }
                showFeedback(context.getString(R.string.smart_download_auto_disabled_toast, anime.title))
            }
        },
        onConfirmQueue = { request -> requestSmartDownload(request) },
        onDismiss = { showSmartDownloadSheet = false },
    )

    val inParty by remember(viewModel) {
        viewModel.watchTogetherState.map {
            it.isSessionActive || it.phase is com.kanime.app.data.watchtogether.WatchTogetherPhase.Joining
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.watchTogetherState.value.let {
        it.isSessionActive || it.phase is com.kanime.app.data.watchtogether.WatchTogetherPhase.Joining
    })
    DetailScreenContent(
        DetailScreenArgs(
            anime = anime,
            allowContinuation = uiState.playingEpisode == null && !inParty,
            requestedChapter = uiState.continuationChapter,
            requestChapter = viewModel::requestChapter,
            displayEpisodes = displayEpisodes,
            isInWatchlist = isInWatchlist,
            isLoadingDetails = uiState.isLoadingDetails,
            isLoadingExtras = uiState.isLoadingExtras,
            extras = uiState.selectedAnimeExtras,
            selectedTab = selectedTab,
            onSelectTab = onSelectTab,
            onManageManga = { viewModel.openPlugins(manga = true) },
            sourceAvailability = effectiveSourceAvailability,
            activeSourceShortName = effectiveSourceShortName,
            availablePlugins = availablePlugins,
            activeSourceId = activePlugin?.id.orEmpty(),
            showSourceSheet = showSourceSheet,
            onManagePlugins = {
                showSourceSheet = false
                viewModel.openPlugins()
            },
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
                    refreshPlugin()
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
            downloadForEpisode = { downloadsByEpisode[it] },
            isDownloadPending = { it in pendingNumbers },
            onDownloadTap = { ep, download -> handleDownloadTap(ep, download) },
            onDownloadAllEpisodes = { requestDownloadAllEpisodes() },
            quickDownloadLabel = quickDownloadLabel,
            onOpenSmartDownloadSheet = { showSmartDownloadSheet = true },
            inlinePlayerSlots = inlinePlayerSlots,
            isOfflineDownloadsOnly = isOfflineDownloadsOnly,
            downloadedFallbackEpisodes = downloadedFallbackEpisodes,
            onViewAllEpisodes = { viewModel.exitOfflineDownloadsMode() },
            onCountdownElapsed = {
                viewModel.refreshNextAiringForSelected()
                refreshPlugin()
            }
        )
    )
}

internal class DetailScreenArgs(
    val anime: Anime,
    val displayEpisodes: List<Episode>,
    val isInWatchlist: Boolean,
    val isLoadingDetails: Boolean,
    val isLoadingExtras: Boolean,
    val extras: AnimeExtras,
    val selectedTab: Int,
    val onSelectTab: (Int) -> Unit,
    val sourceAvailability: SourceAvailabilityState,
    val activeSourceShortName: String,
    val availablePlugins: List<AnimeSourcePlugin>,
    val activeSourceId: String,
    val showSourceSheet: Boolean,
    val onShowSourceSheet: (Boolean) -> Unit,
    val showCharacterSheet: Boolean,
    val isLoadingCharacter: Boolean,
    val selectedCharacter: MalCharacterDetails?,
    val selectedCharacterPictures: List<MalPicture>,
    val onBackClick: () -> Unit,
    val onRefresh: () -> Unit,
    val onToggleWatchlist: () -> Unit,
    val onPlayEpisode: (Episode) -> Unit,
    val onSwitchPlugin: (AnimeSourcePlugin) -> Unit,
    val onOpenCharacter: (Int) -> Unit,
    val onCloseCharacter: () -> Unit,
    val onOpenAnimeByMalId: (Int, String, String?) -> Unit,
    val onOpenExternalUrl: (String) -> Unit,
    val onShare: () -> Unit = {},
    val onOpenHistory: (() -> Unit)? = null,
    val episodeProgress: Map<Int, EpisodeProgress> = emptyMap(),
    val resumeTarget: ResumeTarget? = null,
    val downloadForEpisode: (Int) -> Download? = { null },
    val isDownloadPending: (Int) -> Boolean = { false },
    val onDownloadTap: (Episode, Download?) -> Unit = { _, _ -> },
    val onDownloadAllEpisodes: () -> Unit = {},
    val quickDownloadLabel: String? = null,
    val onOpenSmartDownloadSheet: (() -> Unit)? = null,
    val onCountdownElapsed: () -> Unit = {},
    val inlinePlayerSlots: InlinePlayerSlots? = null,
    val isOfflineDownloadsOnly: Boolean = false,
    val downloadedFallbackEpisodes: List<Episode> = emptyList(),
    val onViewAllEpisodes: () -> Unit = {},
    val onManageManga: () -> Unit = {},
    val onManagePlugins: () -> Unit = {},
    val requestedChapter: String? = null,
    val allowContinuation: Boolean = true,
    val requestChapter: (String?) -> Unit = {}
)

@Composable
internal fun DetailScreenContent(args: DetailScreenArgs) {
    with(args) {
        val windowSize = LocalWindowSizeClass.current
        val lowPowerDevice = LocalLowPowerDevice.current
        var isSynopsisExpanded by remember(anime.id) { mutableStateOf(false) }
        val compactListState = rememberLazyListState()
        val splitPane = windowSize.useTwoPaneDetail || (inlinePlayerSlots != null && windowSize.isLandscape)
        val episodeListState = if (splitPane) rememberLazyListState() else compactListState
        LaunchedEffect(anime.id, splitPane) { episodeListState.scrollToItem(0) }
        val topBarScrimAlpha = remember(compactListState) {
            derivedStateOf {
                if (compactListState.firstVisibleItemIndex > 0) 0.92f
                else (compactListState.firstVisibleItemScrollOffset / 360f).coerceIn(0f, 0.92f)
            }
        }
        val topBarBgColor = MaterialTheme.colorScheme.background
        var mangaRefresh by remember(anime.id) { mutableIntStateOf(0) }
        val refreshTab: () -> Unit = if (selectedTab == 1 && !isOfflineDownloadsOnly) {
            { mangaRefresh++ }
        } else onRefresh
        val mangaItems = storyItems(anime, displayEpisodes, selectedTab, requestedChapter, requestChapter,
            onSelectTab, allowContinuation && inlinePlayerSlots == null) { pending ->
            key(mangaRefresh) {
                mangaTabItems(anime, isOfflineDownloadsOnly, onViewAllEpisodes, onManageManga, mangaRefresh > 0,
                    pending = pending, consume = { requestChapter(null) }) {
                    inlinePlayerSlots?.pauseForReading?.invoke()
                }
            }
        }
        val trackingEpisodes = when (sourceAvailability) {
            is SourceAvailabilityState.Available -> displayEpisodes
            is SourceAvailabilityState.Checking -> emptyList()
            else -> downloadedFallbackEpisodes
        }
        val aniList = rememberAniListProgress(anime.target(), trackingEpisodes)
        val playTarget = aniList?.playTarget(resumeTarget, episodeProgress) ?: resumeTarget
        val playingEpisodeNumber = inlinePlayerSlots?.playingEpisodeNumber
        var selectedEpisode by remember(anime.id) { mutableStateOf<Episode?>(null) }
        val episodePageSize = if (lowPowerDevice) 40 else 60
        val activeEpisodeIndex = remember(displayEpisodes, playingEpisodeNumber, playTarget) {
            val targetEp = playingEpisodeNumber ?: playTarget?.episode?.episodeNumber
            if (targetEp != null) displayEpisodes.indexOfFirst { it.episodeNumber == targetEp } else -1
        }
        var episodeWindowLimit by remember(anime.id, activeSourceId, displayEpisodes.size, episodePageSize) {
            val initial = if (displayEpisodes.size <= episodePageSize) {
                displayEpisodes.size
            } else {
                val activeFloor = if (activeEpisodeIndex >= 0) activeEpisodeIndex + 20 else episodePageSize
                maxOf(episodePageSize, activeFloor).coerceAtMost(displayEpisodes.size)
            }
            mutableIntStateOf(initial)
        }
        // AniList may finish restoring after the initial episode window is created.
        LaunchedEffect(activeEpisodeIndex, displayEpisodes.size) {
            if (activeEpisodeIndex >= episodeWindowLimit) {
                episodeWindowLimit = (activeEpisodeIndex + 20).coerceAtMost(displayEpisodes.size)
            }
        }
        val loadMoreEpisodes: () -> Unit = remember(anime.id, activeSourceId, displayEpisodes.size, episodePageSize) {
            {
                episodeWindowLimit = (episodeWindowLimit + episodePageSize).coerceAtMost(displayEpisodes.size)
            }
        }
        // Only observe the list that is on screen, and emit on crossing the prefetch threshold.
        LaunchedEffect(episodeListState, selectedTab, loadMoreEpisodes) {
            if (selectedTab != 0 || displayEpisodes.size <= episodePageSize) return@LaunchedEffect
            snapshotFlow {
                val info = episodeListState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                last >= 0 && last >= info.totalItemsCount - 6
            }.collect { nearEnd ->
                if (nearEnd && episodeWindowLimit < displayEpisodes.size) loadMoreEpisodes()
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
                                resumeTarget = playTarget,
                                onPlayFirst = { (playTarget?.episode ?: displayEpisodes.firstOrNull())?.let(onPlayEpisode) },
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
                            onSelectTab = onSelectTab
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.md))
                        LazyColumn(
                            state = episodeListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                        ) {
                            detailTabItems(
                                mangaItems = mangaItems,
                                aniList = aniList,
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
                                quickDownloadLabel = quickDownloadLabel,
                                onOpenSmartDownloadSheet = onOpenSmartDownloadSheet,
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
                                    KanimeIconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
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
                                    KanimeIconButton(onClick = refreshTab, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = stringResource(R.string.action_refresh),
                                            tint = IconTint.TEAL.color,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    KanimeIconButton(onClick = onToggleWatchlist, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = stringResource(R.string.cd_watchlist),
                                            tint = if (isInWatchlist) IconTint.ROSE.color else IconTint.INDIGO.color,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    KanimeIconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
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
                                onSelectTab = onSelectTab
                            )
                            Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                            LazyColumn(
                                state = episodeListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 32.dp),
                                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                            ) {
                                detailTabItems(
                                    mangaItems = mangaItems,
                                    aniList = aniList,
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
                                    quickDownloadLabel = quickDownloadLabel,
                                    onOpenSmartDownloadSheet = onOpenSmartDownloadSheet,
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
                                    KanimeIconButton(onClick = onBackClick, modifier = Modifier.size(48.dp)) {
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
                                    KanimeIconButton(onClick = refreshTab, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = stringResource(R.string.action_refresh),
                                            tint = IconTint.TEAL.color,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    KanimeIconButton(onClick = onToggleWatchlist, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = stringResource(R.string.cd_watchlist),
                                            tint = if (isInWatchlist) IconTint.ROSE.color else IconTint.INDIGO.color,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    KanimeIconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = stringResource(R.string.action_share),
                                            tint = IconTint.BLUE.color,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                DetailMetaChips(anime, displayEpisodes)
                                DetailLoadingBar(isLoadingDetails)
                                DetailSynopsis(anime, isSynopsisExpanded, { isSynopsisExpanded = !isSynopsisExpanded }, collapsedLines = 2)
                                DetailGenreRow(anime)

                                DetailTabBar(
                                    selectedTab = selectedTab,
                                    onSelectTab = onSelectTab
                                )
                            }
                        }

                        detailTabItems(
                            mangaItems = mangaItems,
                            aniList = aniList,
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
                            quickDownloadLabel = quickDownloadLabel,
                            onOpenSmartDownloadSheet = onOpenSmartDownloadSheet,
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
                                    resumeTarget = playTarget,
                                    onPlayFirst = { (playTarget?.episode ?: displayEpisodes.firstOrNull())?.let(onPlayEpisode) },
                                    onSwitchPlugin = onSwitchPlugin
                                )

                                DetailTabBar(
                                    selectedTab = selectedTab,
                                    onSelectTab = onSelectTab
                                )
                                Spacer(modifier = Modifier.height(KanimeSpacing.xs))
                            }
                        }
                    }

                    detailTabItems(
                        mangaItems = mangaItems,
                        aniList = aniList,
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
                        quickDownloadLabel = quickDownloadLabel,
                        onOpenSmartDownloadSheet = onOpenSmartDownloadSheet,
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
                            onClick = refreshTab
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
                visible = showSourceSheet && !isOfflineDownloadsOnly,
                onDismiss = { onShowSourceSheet(false) }
            ) {
                SourcePickerSheetBody(
                    availablePlugins = availablePlugins,
                    activeSourceId = activeSourceId,
                    sourceAvailability = sourceAvailability,
                    onManagePlugins = onManagePlugins,
                    onSelectPlugin = onSwitchPlugin,
                    onDismiss = { onShowSourceSheet(false) }
                )
            }
        }
    }
}

private fun LazyListScope.detailTabItems(
    mangaItems: LazyListScope.() -> Unit,
    aniList: AniListEpisodeProgress?,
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
    quickDownloadLabel: String? = null,
    onOpenSmartDownloadSheet: (() -> Unit)? = null,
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
        if (com.kanime.app.data.anilist.accountsEnabled) item("anilist_tracking") {
            val target = anime.target()
            val padding = Modifier.padding(horizontal = horizontalPadding)
            val vm = LocalLists.current
            if (aniList == null || vm == null) {
                AniListChip(target, padding)
            } else {
                val media = aniList.entry.media
                AniListProgressCard(
                    tracking = aniList,
                    checking = sourceAvailability is SourceAvailabilityState.Checking,
                    offline = isOfflineDownloadsOnly,
                    playing = playingEpisodeNumber,
                    onPlay = onPlayEpisode,
                    onEdit = { vm.open(ListPage.Edit(media, aniList.pending)) },
                    onExtras = { vm.open(ListPage.Detail(media)) },
                    onRematch = { vm.open(ListPage.Find(target.copy(id = null, mal = null))) },
                    onChangeSource = if (isOfflineDownloadsOnly) onViewAllEpisodes else onOpenSourceSheet,
                    modifier = padding
                )
            }
        }
        mangaItems()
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
                val context = LocalContext.current
                val previewId by produceState<String?>(null, anime.title, nextEp, nextAtSec) {
                    val titles = listOfNotNull(anime.title, anime.englishTitle, anime.romajiTitle)
                    value = TmdbApi.getNextEpisodePreview(titles, nextAtSec)?.youtubeId
                        ?: YouTubePreviewApi.findPreview(titles, anime.japaneseTitle, nextEp)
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
                        onCountdownElapsed = onCountdownElapsed,
                        onWatchPreview = previewId?.let { id ->
                            {
                                openExternalUrl(context, "https://www.youtube.com/watch?v=$id")
                            }
                        }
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = horizontalPadding, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                KanimeButton(
                                    text = quickDownloadLabel ?: "Download all episodes",
                                    icon = Icons.Default.Download,
                                    style = KanimeButtonStyle.Outlined,
                                    onClick = onDownloadAllEpisodes,
                                    modifier = Modifier.weight(1f)
                                )
                                if (onOpenSmartDownloadSheet != null) {
                                    KanimeIconButton(onClick = onOpenSmartDownloadSheet) {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = stringResource(R.string.smart_download_options_cd)
                                        )
                                    }
                                }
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

    if (selectedTab == 1) mangaItems()

    // Tab 2: Details — seasons, movies, cast, recommendations
    if (selectedTab == 2) {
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

    // Tab 3: More Info — info card, media, platforms / links
    if (selectedTab == 3) {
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
                DetailScreenArgs(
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
            )
        }
    }
}


/** [isContinue] labels a local resume or the next episode of a series in progress. */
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
