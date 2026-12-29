package com.kanime.app.data.download

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.StreamKey
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadIndex
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadProgress
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.upstream.ParsingLoadable
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.data.plugin.PluginStream
import com.kanime.app.ui.player.SubtitleOffsetHelper
import com.kanime.app.ui.player.VideoQualitySelector
import com.kanime.app.ui.screens.preferredServerOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Offline download pipeline built on Media3's DownloadManager + SimpleCache.
 *
 * - One shared [SimpleCache] (no eviction: downloads are user-managed) and one shared
 *   [DownloadManager], created lazily and reused by [KanimeDownloadService], the UI and the player.
 * - Holds an unstable [ContentProviderClient] lease + periodic keepalive ping on active source
 *   plugins while downloads are running/queued/retrying so Android 15/16 background network policy
 *   does not revoke DNS/sockets for external plugin loopback proxies (`127.0.0.1:<port>`).
 * - Selects a single HLS video variant (`streamKeys`) rather than downloading every resolution
 *   tier simultaneously, cutting episode size and segment count by ~3x.
 * - Falls back across alternative servers and re-extracts fresh proxy URLs on failure instead of
 *   blindly retrying dead ephemeral loopback ports or broken CDNs.
 */
@OptIn(UnstableApi::class)
object DownloadEngine {
    private const val TAG = "DownloadEngine"
    private const val CACHE_DIR = "offline_media"
    private const val SUB_DIR = "offline_subs"
    private const val MAX_PARALLEL_DOWNLOADS = 1
    private const val MAX_QUEUED_AHEAD = 2
    private const val MIN_RETRY_COUNT = 3
    private const val MAX_STALL_AUTO_RETRIES = 4
    private const val MAX_TOTAL_AUTO_RETRIES = 12
    private const val RETRY_PROGRESS_RESET_BYTES = 256 * 1024L
    private const val REAL_MEDIA_PROGRESS_BYTES = 512 * 1024L
    private const val RETRY_BACKOFF_MS = 3_000L
    private const val RETRY_FAST_FAILOVER_MS = 1_000L
    private const val PROGRESS_POLL_INTERVAL_MS = 350L
    private const val MANIFEST_PROBE_TIMEOUT_MS = 15_000L
    private const val SEGMENT_PROBE_TIMEOUT_MS = 7_000L
    private const val HTTP_CONNECT_TIMEOUT_MS = 25_000
    private const val HTTP_READ_TIMEOUT_MS = 60_000
    private val PERMANENT_OR_AUTH_HTTP_CODES = intArrayOf(401, 403, 404, 410, 429)

    @Volatile
    private var initialized = false
    @Volatile
    private var resumedPendingOnStartup = false
    private lateinit var appContext: Context
    private var cache: SimpleCache? = null
    private var manager: DownloadManager? = null
    private var downloadIndex: DownloadIndex? = null

    /** Referer per stream host, registered at enqueue/playback time for the routed HTTP factory. */
    private val refererByHost = ConcurrentHashMap<String, String>()
    @Volatile
    private var lastActiveReferer: String? = null

    /** Bounded auto-retry and lazy batch queue state (runs off-Main in engineScope). */
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val progressScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private data class RetryState(
        val stallAttempts: Int = 0,
        val totalAttempts: Int = 0,
        val lastFailedBytes: Long = -1L,
        val lastHttpCode: Int? = null,
    )

    private var progressTickerJob: Job? = null
    private val retryStates = ConcurrentHashMap<String, RetryState>()
    private val retryJobs = ConcurrentHashMap<String, Job>()
    private val replacingIds = ConcurrentHashMap.newKeySet<String>()
    private val inFlightSubmissions = ConcurrentHashMap<String, Long>()

    private data class EpisodeSourceContext(
        val pluginId: String,
        val pluginAuthority: String,
        val animeId: String,
        val animeTitle: String,
        val thumbnail: String,
        val episodeId: String,
        val episodeNumber: Int,
        val episodeTitle: String,
        val failedSourceIds: MutableSet<String> = ConcurrentHashMap.newKeySet(),
    )

    private val episodeContexts = ConcurrentHashMap<String, EpisodeSourceContext>()
    private val batchMutex = Mutex()
    private val pendingBatchQueue = ArrayDeque<String>()
    private var batchWorkerJob: Job? = null

    private val _pendingEpisodeIds = MutableStateFlow<Set<String>>(emptySet())

    /** Download ids waiting in the lazy preparation queue or actively extracting stream URLs. */
    val pendingEpisodeIds: StateFlow<Set<String>> = _pendingEpisodeIds.asStateFlow()

    private val _downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

    /** All known downloads (queued, running, completed, failed) keyed by download id. */
    val downloads: StateFlow<Map<String, Download>> = _downloads.asStateFlow()

    @Synchronized
    fun manager(context: Context): DownloadManager {
        ensureInitialized(context)
        return checkNotNull(manager)
    }

    /**
     * Kicks off engine construction (cache, manager, index load) on a background thread at app
     * start so the UI can read download state without ever blocking composition or waiting for
     * the download service to start.
     */
    fun warmUp(context: Context) {
        if (!this::appContext.isInitialized) {
            appContext = context.applicationContext
        }
        if (initialized) return
        Thread({
            runCatching { manager(context) }
                .onFailure { error -> Log.w(TAG, "Download engine warm-up failed", error) }
        }, "KAnime-DownloadWarmUp").apply { isDaemon = true }.start()
    }

    @Synchronized
    private fun ensureInitialized(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        val databaseProvider = StandaloneDatabaseProvider(appContext)
        val mediaCache = SimpleCache(
            File(appContext.filesDir, CACHE_DIR),
            NoOpCacheEvictor(),
            databaseProvider,
        )
        cache = mediaCache
        downloadIndex = androidx.media3.exoplayer.offline.DefaultDownloadIndex(databaseProvider)

        // DownloadManager(Context, DatabaseProvider, Cache, upstreamFactory, Executor) wraps
        // the upstream factory in its own CacheDataSource.Factory writing into mediaCache. Passing
        // raw HTTP upstream avoids stacking two nested CacheDataSources on the same cache.
        val upstream = routedHttpUpstreamFactory()
        val newManager = DownloadManager(
            appContext,
            databaseProvider,
            mediaCache,
            upstream,
            Executors.newFixedThreadPool(MAX_PARALLEL_DOWNLOADS) { runnable ->
                Thread(runnable, "KAnime-Download").apply { isDaemon = false; priority = Thread.NORM_PRIORITY - 1 }
            },
        ).apply {
            maxParallelDownloads = MAX_PARALLEL_DOWNLOADS
            setMinRetryCount(MIN_RETRY_COUNT)
            addListener(engineListener)
        }
        applyWifiOnlyRequirement(newManager, CatalogConfig.downloadWifiOnly)
        manager = newManager

        // Load the full download index off the main thread so the UI and player can consult
        // completed downloads without ever blocking composition.
        Thread({
            refreshFromIndex(newManager)
        }, "KAnime-DownloadIndex").apply { isDaemon = true }.start()

        initialized = true
        Log.i(TAG, "Download engine initialized")
    }

    private fun refreshFromIndex(downloadManager: DownloadManager) {
        runCatching {
            val index = checkNotNull(downloadIndex)
            index.getDownloads().use { cursor ->
                val loaded = LinkedHashMap<String, Download>()
                while (cursor.moveToNext()) {
                    val download = snapshotDownload(cursor.download)
                    loaded[download.request.id] = download
                    registerReferer(
                        download.request.uri.toString(),
                        DownloadedEpisodeMeta.decode(download.request.data.decodeToString())?.referer,
                    )
                }
                _downloads.value = loaded
            }
            syncProgressTicker()
            val hasPending = _downloads.value.values.any { dl ->
                dl.state == Download.STATE_QUEUED ||
                    dl.state == Download.STATE_DOWNLOADING ||
                    dl.state == Download.STATE_RESTARTING
            }
            if (hasPending && !resumedPendingOnStartup) {
                resumedPendingOnStartup = true
                engineScope.launch {
                    reconcileLeases()
                    val started = runCatching {
                        DownloadService.startForeground(appContext, KanimeDownloadService::class.java)
                        true
                    }.getOrElse {
                        runCatching {
                            DownloadService.start(appContext, KanimeDownloadService::class.java)
                            true
                        }.getOrDefault(false)
                    }
                    if (!started) {
                        downloadManager.resumeDownloads()
                    }
                }
            } else {
                scheduleLeaseReconcile()
            }
            SmartDownloadCleanup.onDownloadIndexLoaded()
        }.onFailure { error -> Log.w(TAG, "Could not read the download index", error) }
    }

    private val engineListener = object : DownloadManager.Listener {
        override fun onInitialized(downloadManager: DownloadManager) {
            refreshFromIndex(downloadManager)
        }

        override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) {
            val id = download.request.id
            inFlightSubmissions.remove(id)
            _downloads.value = _downloads.value + (id to snapshotDownload(download))
            syncProgressTicker()

            when (download.state) {
                Download.STATE_FAILED -> {
                    val httpCode = extractHttpResponseCode(finalException)
                    if (finalException != null) {
                        Log.w(
                            TAG,
                            "Download failed for $id (bytes=${download.bytesDownloaded}, httpCode=$httpCode)",
                            finalException,
                        )
                    }
                    val prev = retryStates[id]
                    val bytesNow = download.bytesDownloaded
                    val madeProgress = prev != null &&
                        prev.lastFailedBytes >= 0L &&
                        bytesNow - prev.lastFailedBytes >= RETRY_PROGRESS_RESET_BYTES
                    val nextStallAttempts = if (madeProgress) 1 else (prev?.stallAttempts ?: 0) + 1
                    val nextTotalAttempts = (prev?.totalAttempts ?: 0) + 1
                    retryStates[id] = RetryState(
                        stallAttempts = nextStallAttempts,
                        totalAttempts = nextTotalAttempts,
                        lastFailedBytes = maxOf(prev?.lastFailedBytes ?: -1L, bytesNow),
                        lastHttpCode = httpCode,
                    )
                    if (nextStallAttempts <= MAX_STALL_AUTO_RETRIES &&
                        nextTotalAttempts <= MAX_TOTAL_AUTO_RETRIES
                    ) {
                        val isAuthOrMissing = httpCode != null && httpCode in PERMANENT_OR_AUTH_HTTP_CODES
                        retryJobs[id]?.cancel()
                        retryJobs[id] = engineScope.launch {
                            // Keep the plugin bound during retry backoff so Android does not freeze it.
                            reconcileLeases()
                            val backoffMs = if (isAuthOrMissing) {
                                RETRY_FAST_FAILOVER_MS
                            } else {
                                RETRY_BACKOFF_MS * nextStallAttempts.coerceAtMost(3)
                            }
                            delay(backoffMs)
                            Log.i(
                                TAG,
                                "Auto-retry stall=#$nextStallAttempts total=#$nextTotalAttempts (bytes=$bytesNow, http=$httpCode) for $id",
                            )
                            retryFailedDownload(
                                failedDownload = download,
                                attemptNumber = nextStallAttempts,
                                lastHttpCode = httpCode,
                                forceBlacklistCurrentServer = isAuthOrMissing,
                            )
                        }
                    } else {
                        scheduleLeaseReconcile()
                    }
                }
                Download.STATE_COMPLETED -> {
                    retryStates.remove(id)
                    retryJobs.remove(id)?.cancel()
                    episodeContexts.remove(id)
                    scheduleLeaseReconcile()
                }
                else -> scheduleLeaseReconcile()
            }
        }

        override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
            val id = download.request.id
            inFlightSubmissions.remove(id)
            _downloads.value = _downloads.value - id
            syncProgressTicker()
            if (id !in replacingIds) {
                _pendingEpisodeIds.value = _pendingEpisodeIds.value - id
                retryStates.remove(id)
                retryJobs.remove(id)?.cancel()
                runCatching {
                    if (this@DownloadEngine::appContext.isInitialized) {
                        File(appContext.filesDir, "$SUB_DIR/${sanitizeDownloadId(id)}").deleteRecursively()
                    }
                }
            } else {
                replacingIds.remove(id)
            }
            scheduleLeaseReconcile()
        }

        override fun onIdle(downloadManager: DownloadManager) {
            syncProgressTicker()
            scheduleLeaseReconcile()
        }
    }

    /**
     * Media3 mutates [DownloadProgress] fields in place without firing `onDownloadChanged`
     * per segment, and [Download] uses reference equality. Snapshotting into a fresh [Download]
     * instance while active transfers run ensures Compose [StateFlow] observers receive live
     * percentage and byte-count updates without manual screen refresh.
     */
    private fun snapshotDownload(dl: Download): Download {
        val progressCopy = DownloadProgress().apply {
            bytesDownloaded = dl.bytesDownloaded
            percentDownloaded = dl.percentDownloaded
        }
        return Download(
            dl.request,
            dl.state,
            dl.startTimeMs,
            dl.updateTimeMs,
            dl.contentLength,
            dl.stopReason,
            dl.failureReason,
            progressCopy,
        )
    }

    private fun hasActiveProgressTarget(map: Map<String, Download>): Boolean =
        map.values.any { isActiveDownloadState(it.state) }

    private fun syncProgressTicker() {
        progressScope.launch {
            if (hasActiveProgressTarget(_downloads.value)) {
                if (progressTickerJob?.isActive != true) {
                    progressTickerJob = progressScope.launch { runProgressPollLoop() }
                }
            } else {
                progressTickerJob?.cancel()
                progressTickerJob = null
            }
        }
    }

    private suspend fun runProgressPollLoop() {
        while (true) {
            val live = manager?.currentDownloads.orEmpty()
            val currentMap = _downloads.value
            var nextMap: LinkedHashMap<String, Download>? = null

            for (dl in live) {
                val prev = currentMap[dl.request.id]
                val curBytes = dl.bytesDownloaded
                val curPct = dl.percentDownloaded
                val changed = prev == null ||
                    prev.state != dl.state ||
                    prev.bytesDownloaded != curBytes ||
                    prev.contentLength != dl.contentLength ||
                    (curPct != prev.percentDownloaded && !(curPct.isNaN() && prev.percentDownloaded.isNaN()))
                if (changed) {
                    if (nextMap == null) nextMap = LinkedHashMap(currentMap)
                    nextMap[dl.request.id] = snapshotDownload(dl)
                }
            }

            if (nextMap != null) {
                _downloads.value = nextMap
            }
            val checkMap = nextMap ?: currentMap
            if (!hasActiveProgressTarget(checkMap)) break
            delay(PROGRESS_POLL_INTERVAL_MS)
        }
        progressTickerJob = null
    }

    internal fun onServiceDestroyed() {
        scheduleLeaseReconcile()
    }

    private fun scheduleLeaseReconcile() {
        engineScope.launch { reconcileLeases() }
    }

    private suspend fun reconcileLeases() {
        if (!this::appContext.isInitialized) return
        val pluginsById = PluginManager.sources.value.filter { it.isVideoPlugin }.associateBy { it.id }
        val needed = HashSet<String>()

        fun authorityFor(id: String, download: Download?): String? {
            episodeContexts[id]?.pluginAuthority?.takeIf { it.isNotBlank() }?.let { return it }
            download?.let { decodeMeta(it)?.pluginAuthority?.takeIf { a -> a.isNotBlank() } }?.let { return it }
            val pluginId = DownloadIds.parse(id)?.pluginId ?: return null
            return pluginsById[pluginId]?.providerAuthority?.takeIf { it.isNotBlank() }
        }

        val currentDownloads = _downloads.value
        for ((id, dl) in currentDownloads) {
            if (dl.state == Download.STATE_QUEUED ||
                dl.state == Download.STATE_DOWNLOADING ||
                dl.state == Download.STATE_RESTARTING
            ) {
                authorityFor(id, dl)?.let { needed.add(it) }
            }
        }
        for (id in retryJobs.keys) {
            if (retryJobs[id]?.isActive == true) {
                authorityFor(id, currentDownloads[id])?.let { needed.add(it) }
            }
        }
        for (id in _pendingEpisodeIds.value) {
            authorityFor(id, currentDownloads[id])?.let { needed.add(it) }
        }
        for (id in inFlightSubmissions.keys) {
            authorityFor(id, currentDownloads[id])?.let { needed.add(it) }
        }

        PluginBridge.setOwnerLeases(appContext, PluginBridge.LEASE_OWNER_DOWNLOAD, needed)
    }

    private suspend fun ensurePluginLease(authority: String) {
        if (authority.isBlank() || !this::appContext.isInitialized) return
        PluginBridge.acquireOwnerLease(appContext, PluginBridge.LEASE_OWNER_DOWNLOAD, authority)
    }

    /** Applies the Wi-Fi-only preference to the manager's network requirements. */
    fun applyWifiOnlyRequirement(downloadManager: DownloadManager, wifiOnly: Boolean) {
        downloadManager.setRequirements(Requirements(downloadRequirementFlags(wifiOnly)))
    }

    fun applyWifiOnlyRequirement(context: Context, wifiOnly: Boolean) {
        applyWifiOnlyRequirement(manager(context), wifiOnly)
    }

    fun registerReferer(streamUrl: String, referer: String?) {
        val host = runCatching { URI(streamUrl).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (referer.isNullOrBlank()) {
            lastActiveReferer = null
            // Explicitly record headerless hosts so refererFor() never borrows an unrelated server's referer.
            if (host.isNotBlank() && !isLoopbackHost(host)) {
                refererByHost[host] = ""
            }
        } else {
            lastActiveReferer = referer
            if (host.isNotBlank() && !isLoopbackHost(host)) {
                refererByHost[host] = referer
            }
        }
    }

    fun isEpisodePending(pendingIds: Set<String>, animeId: String, episodeNumber: Int): Boolean =
        pendingIds.any { id ->
            DownloadIds.parse(id)?.let { it.animeId == animeId && it.episodeNumber == episodeNumber } == true
        }

    /**
     * Resolves a playable stream for [episode] on [plugin], prefetches subtitle sidecars to local
     * storage and enqueues the download through [KanimeDownloadService].
     * Returns a user-facing error message, or null on success.
     */
    suspend fun enqueueEpisode(
        context: Context,
        plugin: AnimeSourcePlugin,
        anime: Anime,
        episode: Episode,
        servers: List<PluginServer> = emptyList(),
    ): String? = withContext(Dispatchers.IO) {
        if (!plugin.isVideoPlugin) return@withContext "A video source is required."
        manager(context)
        val id = downloadId(plugin.id, anime.id, episode.episodeNumber)
        retryStates.remove(id)
        retryJobs.remove(id)?.cancel()
        inFlightSubmissions.remove(id)

        val sourceCtx = EpisodeSourceContext(
            pluginId = plugin.id,
            pluginAuthority = plugin.providerAuthority,
            animeId = anime.id,
            animeTitle = anime.title,
            thumbnail = anime.coverUrl.ifBlank { anime.bannerUrl },
            episodeId = episode.id,
            episodeNumber = episode.episodeNumber,
            episodeTitle = episode.title,
        )
        episodeContexts[id] = sourceCtx
        _pendingEpisodeIds.value = _pendingEpisodeIds.value + id
        ensurePluginLease(plugin.providerAuthority)

        try {
            resolveAndSubmitEpisode(sourceCtx, initialServers = servers)
        } finally {
            _pendingEpisodeIds.value = _pendingEpisodeIds.value - id
            reconcileLeases()
        }
    }

    /**
     * Enqueues multiple episodes onto a backpressure-paced background queue so "Download all
     * episodes" does not extract 20+ streams upfront (which overflows bounded plugin proxies like
     * `StreamProxy` MAX_ENTRIES=24 or expires signed CDN URLs before they reach the queue head).
     * Returns the number of episodes newly queued.
     */
    fun enqueueEpisodes(
        context: Context,
        plugin: AnimeSourcePlugin,
        anime: Anime,
        episodes: List<Episode>,
    ): Int {
        if (!plugin.isVideoPlugin) return 0
        manager(context)
        val toQueue = mutableListOf<String>()
        val existingMap = _downloads.value
        val alreadyPending = _pendingEpisodeIds.value

        for (episode in episodes) {
            val id = downloadId(plugin.id, anime.id, episode.episodeNumber)
            val existing = findEpisodeDownloads(existingMap, anime.id, episode.episodeNumber)
            val alreadyActive = existing.any {
                it.state in intArrayOf(
                    Download.STATE_COMPLETED,
                    Download.STATE_DOWNLOADING,
                    Download.STATE_QUEUED,
                    Download.STATE_RESTARTING,
                )
            }
            if (alreadyActive || id in alreadyPending) continue

            retryStates.remove(id)
            retryJobs.remove(id)?.cancel()
            inFlightSubmissions.remove(id)
            episodeContexts[id] = EpisodeSourceContext(
                pluginId = plugin.id,
                pluginAuthority = plugin.providerAuthority,
                animeId = anime.id,
                animeTitle = anime.title,
                thumbnail = anime.coverUrl.ifBlank { anime.bannerUrl },
                episodeId = episode.id,
                episodeNumber = episode.episodeNumber,
                episodeTitle = episode.title,
            )
            toQueue.add(id)
        }

        if (toQueue.isEmpty()) return 0

        _pendingEpisodeIds.value = _pendingEpisodeIds.value + toQueue
        engineScope.launch {
            batchMutex.withLock {
                toQueue.forEach { id ->
                    if (id !in pendingBatchQueue) {
                        pendingBatchQueue.addLast(id)
                    }
                }
                if (batchWorkerJob?.isActive != true) {
                    batchWorkerJob = engineScope.launch { processBatchQueue() }
                }
            }
        }
        return toQueue.size
    }

    private suspend fun processBatchQueue() {
        while (true) {
            val nextId = batchMutex.withLock { pendingBatchQueue.removeFirstOrNull() } ?: break
            val sourceCtx = episodeContexts[nextId]
            if (sourceCtx == null || nextId !in _pendingEpisodeIds.value) {
                _pendingEpisodeIds.value = _pendingEpisodeIds.value - nextId
                continue
            }

            ensurePluginLease(sourceCtx.pluginAuthority)

            // Wait while Media3 already has enough active + queued + retrying + in-flight items
            // so proxies and CDN tokens stay fresh when each episode starts transferring.
            while (activeQueuedCount() >= MAX_QUEUED_AHEAD) {
                ensurePluginLease(sourceCtx.pluginAuthority)
                delay(800L)
            }

            try {
                val error = resolveAndSubmitEpisode(sourceCtx, initialServers = emptyList())
                if (error != null) {
                    Log.w(TAG, "Batch enqueue skipped $nextId: $error")
                } else {
                    // Brief yield so DownloadService materializes the queued entry cleanly.
                    delay(200L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Batch enqueue failed for $nextId", e)
            } finally {
                _pendingEpisodeIds.value = _pendingEpisodeIds.value - nextId
            }
        }
        reconcileLeases()
    }

    private fun activeQueuedCount(): Int {
        val now = System.currentTimeMillis()
        inFlightSubmissions.entries.removeIf { (_, submittedAt) -> now - submittedAt > 15_000L }
        val activeIds = HashSet<String>()
        for (dl in _downloads.value.values) {
            if (dl.state == Download.STATE_DOWNLOADING ||
                dl.state == Download.STATE_QUEUED ||
                dl.state == Download.STATE_RESTARTING
            ) {
                activeIds.add(dl.request.id)
            }
        }
        for ((id, job) in retryJobs) {
            if (job.isActive) activeIds.add(id)
        }
        activeIds.addAll(inFlightSubmissions.keys)
        return activeIds.size
    }

    internal fun extractHttpResponseCode(error: Throwable?): Int? {
        var cur: Throwable? = error
        var depth = 0
        while (cur != null && depth++ < 8) {
            if (cur is HttpDataSource.InvalidResponseCodeException) {
                return cur.responseCode
            }
            cur = cur.cause
        }
        return null
    }

    internal fun shouldResumeSameRequestOnRetry(
        attemptNumber: Int,
        bytesDownloaded: Long,
        httpCode: Int?,
        hasValidStreamKeys: Boolean,
    ): Boolean {
        if (attemptNumber > 1 || !hasValidStreamKeys) return false
        if (httpCode != null && httpCode in PERMANENT_OR_AUTH_HTTP_CODES) return false
        return bytesDownloaded >= REAL_MEDIA_PROGRESS_BYTES
    }

    private suspend fun retryFailedDownload(
        failedDownload: Download,
        attemptNumber: Int = 1,
        lastHttpCode: Int? = retryStates[failedDownload.request.id]?.lastHttpCode,
        forceBlacklistCurrentServer: Boolean = false,
    ) {
        val id = failedDownload.request.id
        val meta = decodeMeta(failedDownload)
        val existingCtx = episodeContexts[id]

        val resolvedCtx = when {
            existingCtx != null -> existingCtx
            meta != null && !meta.episodeId.isNullOrBlank() -> {
                val authority = meta.pluginAuthority
                    ?: PluginManager.sources.value.firstOrNull { it.isVideoPlugin && it.id == meta.pluginId }?.providerAuthority
                    ?: ""
                if (authority.isNotBlank()) {
                    EpisodeSourceContext(
                        pluginId = meta.pluginId,
                        pluginAuthority = authority,
                        animeId = meta.animeId,
                        animeTitle = meta.animeTitle,
                        thumbnail = meta.thumbnail,
                        episodeId = meta.episodeId,
                        episodeNumber = meta.episodeNumber,
                        episodeTitle = meta.episodeTitle,
                    ).also { episodeContexts[id] = it }
                } else {
                    null
                }
            }
            else -> null
        }

        val authority = resolvedCtx?.pluginAuthority ?: meta?.pluginAuthority
        if (!authority.isNullOrBlank()) {
            ensurePluginLease(authority)
        }

        // Resume the existing request directly ONLY when genuine media progress (>= 512 KB, not a
        // ~26 KB manifest-only failure) was made and the failure wasn't 401/403/404/410/429.
        val hasValidStreamKeys =
            failedDownload.request.mimeType != "application/x-mpegURL" ||
                failedDownload.request.streamKeys.isNotEmpty()
        if (shouldResumeSameRequestOnRetry(
                attemptNumber = attemptNumber,
                bytesDownloaded = failedDownload.bytesDownloaded,
                httpCode = lastHttpCode,
                hasValidStreamKeys = hasValidStreamKeys,
            ) && probeManifestReachable(failedDownload.request.uri.toString(), meta?.referer)
        ) {
            registerReferer(failedDownload.request.uri.toString(), meta?.referer)
            // Invalidate only the cached manifest URI so Media3 re-reads fresh segment tokens
            // while keeping all already-downloaded .ts/.m4s segments in SimpleCache.
            runCatching { cache?.removeResource(failedDownload.request.uri.toString()) }
            submitDownloadRequest(failedDownload.request, replaceExistingId = null)
            return
        }

        if (resolvedCtx != null) {
            val shouldBlacklist = forceBlacklistCurrentServer ||
                attemptNumber >= 2 ||
                (lastHttpCode != null && lastHttpCode in PERMANENT_OR_AUTH_HTTP_CODES) ||
                failedDownload.bytesDownloaded < REAL_MEDIA_PROGRESS_BYTES
            if (shouldBlacklist) {
                meta?.serverSourceId?.takeIf { it.isNotBlank() }?.let { resolvedCtx.failedSourceIds.add(it) }
            }
            val err = resolveAndSubmitEpisode(
                sourceCtx = resolvedCtx,
                initialServers = emptyList(),
                preferredSourceId = if (!shouldBlacklist) meta?.serverSourceId else null,
            )
            if (err == null) return
            Log.w(TAG, "Re-extract retry failed for $id: $err")
            reconcileLeases()
            return
        }

        // Fallback only for direct non-loopback requests with no episode source context.
        val uri = failedDownload.request.uri
        if (uri.host != "127.0.0.1" && uri.host != "localhost") {
            submitDownloadRequest(failedDownload.request, replaceExistingId = null)
        } else {
            reconcileLeases()
        }
    }

    private fun probeManifestReachable(url: String, referer: String?): Boolean = runCatching {
        val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", CatalogConfig.DESKTOP_USER_AGENT)
            if (!referer.isNullOrBlank() && SubtitleOffsetHelper.shouldAttachStreamReferer(url)) {
                setRequestProperty("Referer", referer)
                setRequestProperty("Origin", referer.trimEnd('/'))
            }
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) return@runCatching false
            val snippet = ByteArray(512)
            val read = conn.inputStream.use { it.read(snippet) }.coerceAtLeast(0)
            val head = String(snippet, 0, read, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
            !head.startsWith("<!doctype") && !head.startsWith("<html")
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)

    private suspend fun resolveAndSubmitEpisode(
        sourceCtx: EpisodeSourceContext,
        initialServers: List<PluginServer>,
        preferredSourceId: String? = null,
    ): String? {
        val authority = sourceCtx.pluginAuthority
        ensurePluginLease(authority)

        val servers = initialServers.ifEmpty {
            if (sourceCtx.episodeId.isBlank()) emptyList()
            else PluginBridge.getServers(appContext, sourceCtx.episodeId, authority = authority)
        }
        if (servers.isEmpty()) return "No streaming servers available to download."

        val audioType = AnimePlaybackPrefsStore.get(sourceCtx.animeId)?.audioType ?: "sub"
        val baseSorted = servers.sortedWith(preferredServerOrder(audioType))
        val sorted = if (!preferredSourceId.isNullOrBlank()) {
            val preferred = baseSorted.filter { it.sourceId == preferredSourceId }
            val rest = baseSorted.filter { it.sourceId != preferredSourceId }
            preferred + rest
        } else {
            baseSorted
        }
        var candidates = sorted.filter { it.sourceId !in sourceCtx.failedSourceIds }
        if (candidates.isEmpty()) {
            sourceCtx.failedSourceIds.clear()
            candidates = sorted
        }

        val id = downloadId(sourceCtx.pluginId, sourceCtx.animeId, sourceCtx.episodeNumber)
        var chosenServer: PluginServer? = null
        var chosenStream: PluginStream? = null
        var chosenUrl: String? = null
        var chosenMime: String? = null
        var chosenKeys: List<StreamKey> = emptyList()
        var nonIframeCandidate: Pair<PluginServer, PluginStream>? = null

        for (srv in candidates) {
            val stream = extractStreamWithWarmRetry(authority, srv) ?: continue
            val candidateUrl = stream.m3u8?.takeIf { it.isNotBlank() } ?: stream.embedUrl
            if (candidateUrl.isBlank()) continue

            if (stream.m3u8.isNullOrBlank()) {
                if (nonIframeCandidate == null && !stream.type.equals("iframe", ignoreCase = true)) {
                    nonIframeCandidate = srv to stream
                }
                continue
            }

            val mime = inferStreamMimeType(candidateUrl, stream.type)
            registerReferer(candidateUrl, stream.referer)

            if (mime == "application/x-mpegURL") {
                when (val probe = inspectHlsStreamKeys(candidateUrl)) {
                    is HlsProbeResult.Ok -> {
                        chosenServer = srv
                        chosenStream = stream
                        chosenUrl = candidateUrl
                        chosenMime = mime
                        chosenKeys = probe.streamKeys
                        break
                    }
                    is HlsProbeResult.Failed -> {
                        Log.w(TAG, "Skipping broken HLS manifest from ${srv.name}: ${probe.reason}")
                        sourceCtx.failedSourceIds.add(srv.sourceId)
                        continue
                    }
                }
            } else {
                chosenServer = srv
                chosenStream = stream
                chosenUrl = candidateUrl
                chosenMime = mime
                chosenKeys = emptyList()
                break
            }
        }

        if (chosenStream == null && nonIframeCandidate != null) {
            val (srv, stream) = nonIframeCandidate
            val fallbackUrl = stream.m3u8?.takeIf { it.isNotBlank() } ?: stream.embedUrl
            if (fallbackUrl.isNotBlank()) {
                chosenServer = srv
                chosenStream = stream
                chosenUrl = fallbackUrl
                chosenMime = inferStreamMimeType(fallbackUrl, stream.type)
                registerReferer(fallbackUrl, stream.referer)
            }
        }

        val stream = chosenStream ?: return "Could not extract a playable stream for episode ${sourceCtx.episodeNumber}."
        val server = chosenServer ?: candidates.first()
        val streamUrl = chosenUrl ?: return "The stream has no downloadable media URL."

        val existing = _downloads.value[id]
        val parsedUri = Uri.parse(streamUrl)
        // Remove+replace before prefetching subtitles only when URI changes or missing StreamKeys
        // need to be locked in. Keeping matching failed/stopped rows lets Media3 resume cached segments.
        val needsReplace = existing != null && (
            existing.request.uri != parsedUri ||
                (existing.request.streamKeys.isEmpty() && chosenKeys.isNotEmpty())
            )
        if (needsReplace) {
            removeExistingBeforeResubmit(id)
        } else if (existing != null && existing.state == Download.STATE_FAILED) {
            // Drop any stale cached manifest so Media3 re-fetches fresh segment URLs on retry.
            runCatching { cache?.removeResource(streamUrl) }
        }

        val sidecars = prefetchSubtitleSidecars(id, stream)
        val meta = DownloadedEpisodeMeta(
            pluginId = sourceCtx.pluginId,
            animeId = sourceCtx.animeId,
            animeTitle = sourceCtx.animeTitle,
            episodeNumber = sourceCtx.episodeNumber,
            episodeTitle = sourceCtx.episodeTitle,
            thumbnail = sourceCtx.thumbnail,
            referer = stream.referer,
            subtitles = sidecars,
            pluginAuthority = authority,
            episodeId = sourceCtx.episodeId.takeIf { it.isNotBlank() },
            serverSourceId = server.sourceId,
        )

        // NOTE: customCacheKey must stay null for HLS/DASH/SS downloads; Media3 keys by URI.
        val request = DownloadRequest.Builder(id, parsedUri)
            .setMimeType(chosenMime)
            .setStreamKeys(chosenKeys)
            .setData(meta.encode().toByteArray())
            .build()

        submitDownloadRequest(request, replaceExistingId = null)
        return null
    }

    private sealed interface HlsProbeResult {
        data class Ok(val streamKeys: List<StreamKey>) : HlsProbeResult
        data class Failed(val reason: String) : HlsProbeResult
    }

    private suspend fun inspectHlsStreamKeys(streamUrl: String): HlsProbeResult {
        val result = withTimeoutOrNull(MANIFEST_PROBE_TIMEOUT_MS) {
            runCatching {
                val upstreamFactory = routedHttpUpstreamFactory()
                val ds = upstreamFactory.createDataSource()
                val playlist = try {
                    ParsingLoadable.load(
                        ds,
                        HlsPlaylistParser(),
                        Uri.parse(streamUrl),
                        C.DATA_TYPE_MANIFEST,
                    )
                } finally {
                    runCatching { ds.close() }
                }
                when (playlist) {
                    is HlsMultivariantPlaylist -> {
                        val variants = playlist.variants.mapIndexed { idx, v ->
                            HlsVariantDescriptor(
                                index = idx,
                                width = v.format.width,
                                height = v.format.height,
                                bitrate = v.format.bitrate,
                                audioGroupId = v.audioGroupId,
                            )
                        }
                        val audios = playlist.audios.mapIndexed { idx, r ->
                            HlsAudioRenditionDescriptor(
                                index = idx,
                                groupId = r.groupId,
                                isDefault = (r.format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0,
                            )
                        }
                        val selected = selectBestHlsStreamKeyIndices(
                            variants = variants,
                            audioRenditions = audios,
                            preferredMaxHeight = VideoQualitySelector.DEFAULT_TARGET_HEIGHT,
                        ).map { StreamKey(it.first, it.second) }

                        // Verify the chosen variant playlist and its first segment are readable before
                        // handing off to DownloadManager so 403/429 CDNs fail over immediately to mirrors.
                        val variantIdx = selected.firstOrNull {
                            it.groupIndex == HlsMultivariantPlaylist.GROUP_INDEX_VARIANT
                        }?.streamIndex ?: 0
                        val variantUrl = playlist.variants.getOrNull(variantIdx)?.url
                        if (variantUrl != null) {
                            val variantDs = upstreamFactory.createDataSource()
                            val mediaPlaylist = try {
                                ParsingLoadable.load(
                                    variantDs,
                                    HlsPlaylistParser(playlist, null),
                                    variantUrl,
                                    C.DATA_TYPE_MANIFEST,
                                )
                            } finally {
                                runCatching { variantDs.close() }
                            }
                            if (mediaPlaylist is HlsMediaPlaylist) {
                                probeFirstMediaPlaylistSegment(upstreamFactory, mediaPlaylist)
                            }
                        }
                        HlsProbeResult.Ok(selected)
                    }
                    is HlsMediaPlaylist -> {
                        probeFirstMediaPlaylistSegment(upstreamFactory, playlist)
                        HlsProbeResult.Ok(emptyList())
                    }
                    else -> HlsProbeResult.Ok(emptyList())
                }
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                HlsProbeResult.Failed(err.message ?: err::class.java.simpleName)
            }
        }
        return result ?: HlsProbeResult.Failed("Manifest request timed out")
    }

    private suspend fun probeFirstMediaPlaylistSegment(
        upstreamFactory: DataSource.Factory,
        mediaPlaylist: HlsMediaPlaylist,
    ) {
        val firstSeg = mediaPlaylist.segments.firstOrNull() ?: return
        val rawSegUrl = firstSeg.initializationSegment?.url ?: firstSeg.url
        val resolvedUri = runCatching {
            val base = mediaPlaylist.baseUri
            if (rawSegUrl.startsWith("http://", ignoreCase = true) ||
                rawSegUrl.startsWith("https://", ignoreCase = true)
            ) {
                Uri.parse(rawSegUrl)
            } else {
                Uri.parse(URI(base).resolve(rawSegUrl).toString())
            }
        }.getOrNull() ?: return

        val ok = withTimeoutOrNull(SEGMENT_PROBE_TIMEOUT_MS) {
            val segDs = upstreamFactory.createDataSource()
            try {
                segDs.open(DataSpec.Builder().setUri(resolvedUri).setFlags(DataSpec.FLAG_ALLOW_GZIP).build())
                val probeBuf = ByteArray(64)
                val read = segDs.read(probeBuf, 0, probeBuf.size)
                if (read > 0) {
                    val prefix = String(probeBuf, 0, read, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
                    if (prefix.startsWith("<!doctype") || prefix.startsWith("<html") || prefix.startsWith("<?xml")) {
                        throw IllegalStateException("Segment CDN returned HTML challenge")
                    }
                }
                true
            } finally {
                runCatching { segDs.close() }
            }
        }
        if (ok != true) {
            throw IllegalStateException("Segment probe timed out")
        }
    }

    private fun prefetchSubtitleSidecars(downloadId: String, stream: PluginStream): List<DownloadedSubtitleFile> {
        val sidecars = mutableListOf<DownloadedSubtitleFile>()
        val subDir = File(appContext.filesDir, "$SUB_DIR/${sanitizeDownloadId(downloadId)}")
        val subCandidates = stream.subtitles.filter { sub ->
            val path = sub.url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            sub.url.isNotBlank() && !path.endsWith(".m3u8") &&
                !sub.lang.contains("thumbnail", true) && !sub.lang.contains("chapter", true)
        }.take(2)
        if (subCandidates.isEmpty()) return sidecars
        subDir.mkdirs()
        for ((index, sub) in subCandidates.withIndex()) {
            val raw = runCatching {
                SubtitleOffsetHelper.fetchRawSubtitleText(sub.url, stream.referer)
            }.getOrNull() ?: continue
            val format = SubtitleOffsetHelper.detectSubtitleFormat(raw, sub.url)
            val target = File(subDir, "track$index.${format.ext}")
            val wrote = runCatching {
                target.writeText(SubtitleOffsetHelper.normalizeOverlappingCues(raw, format), Charsets.UTF_8)
                true
            }.getOrDefault(false)
            if (wrote) {
                sidecars.add(
                    DownloadedSubtitleFile(
                        lang = sub.lang,
                        langCode = sub.langCode,
                        localPath = target.absolutePath,
                    )
                )
            }
        }
        return sidecars
    }

    private suspend fun removeExistingBeforeResubmit(existingId: String) {
        replacingIds.add(existingId)
        val removedViaService = runCatching {
            DownloadService.sendRemoveDownload(
                appContext,
                KanimeDownloadService::class.java,
                existingId,
                true,
            )
            true
        }.getOrDefault(false)
        if (!removedViaService) {
            manager(appContext).removeDownload(existingId)
        }
        // Wait until DownloadManager finishes deleting the old index row (and cached
        // segments) so addDownload does not enter mergeRequest(REMOVING -> RESTARTING)
        // where old empty streamKeys would wipe the new variant StreamKeys.
        val cleared = withTimeoutOrNull(4_000L) {
            _downloads.first { !it.containsKey(existingId) }
        }
        if (cleared == null) {
            replacingIds.remove(existingId)
        }
    }

    private suspend fun submitDownloadRequest(request: DownloadRequest, replaceExistingId: String?) {
        val preferForeground = true
        if (replaceExistingId != null) {
            removeExistingBeforeResubmit(replaceExistingId)
        }

        inFlightSubmissions[request.id] = System.currentTimeMillis()
        val sentViaService = runCatching {
            DownloadService.sendAddDownload(
                appContext,
                KanimeDownloadService::class.java,
                request,
                preferForeground,
            )
            true
        }.getOrElse { error ->
            Log.w(TAG, "DownloadService command fallback to in-process manager: ${error.message}")
            false
        }

        if (!sentViaService) {
            val mgr = manager(appContext)
            mgr.addDownload(request)
            mgr.resumeDownloads()
        }
    }

    private suspend fun extractStreamWithWarmRetry(authority: String, srv: PluginServer): PluginStream? {
        val first = PluginBridge.getStream(appContext, srv.sourceId, authority = authority)
        if (first != null && !first.m3u8.isNullOrBlank()) return first
        // One warm-up + retry: a cold plugin process must not make the download skip the server.
        PluginBridge.ping(appContext, authority = authority)
        delay(250L)
        return PluginBridge.getStream(appContext, srv.sourceId, authority = authority) ?: first
    }

    private fun downloadId(pluginId: String, animeId: String, episodeNumber: Int): String =
        DownloadIds.forEpisode(pluginId, animeId, episodeNumber)

    /** The most relevant download for an episode in any state, regardless of plugin. */
    fun findByEpisode(animeId: String, episodeNumber: Int): Download? {
        ensureInitializedIfNeeded()
        val matches = findEpisodeDownloads(_downloads.value, animeId, episodeNumber)
        if (matches.isNotEmpty()) return pickMostRelevant(matches)
        if (_downloads.value.isEmpty()) {
            synchronized(this) {
                manager?.let { existing -> if (_downloads.value.isEmpty()) refreshFromIndex(existing) }
            }
            return pickMostRelevant(findEpisodeDownloads(_downloads.value, animeId, episodeNumber))
        }
        return null
    }

    /**
     * Pure pick from a provided download-state snapshot. UI call sites pass the Compose-collected
     * [DownloadEngine.downloads] map so episode cards recompose live as states change.
     */
    fun pickFromDownloads(
        state: Map<String, Download>,
        animeId: String,
        episodeNumber: Int,
    ): Download? = pickMostRelevant(findEpisodeDownloads(state, animeId, episodeNumber))

    private fun findEpisodeDownloads(
        state: Map<String, Download>,
        animeId: String,
        episodeNumber: Int,
    ): List<Download> =
        state.values.filter { download ->
            DownloadIds.parse(download.request.id)?.let {
                it.animeId == animeId && it.episodeNumber == episodeNumber
            } == true
        }

    private fun downloadPriority(download: Download): Int = when (download.state) {
        Download.STATE_COMPLETED -> 0
        Download.STATE_DOWNLOADING -> 1
        Download.STATE_QUEUED -> 2
        Download.STATE_RESTARTING -> 3
        Download.STATE_STOPPED -> 4
        else -> 5
    }

    private fun pickMostRelevant(matches: List<Download>): Download? =
        matches.minByOrNull(::downloadPriority)

    /** Parse each download once per snapshot, sharing the single-episode source preference. */
    internal fun downloadsByEpisode(state: Map<String, Download>, animeId: String): Map<Int, Download> {
        if (state.isEmpty()) return emptyMap()
        val result = mutableMapOf<Int, Download>()
        for (download in state.values) {
            val id = DownloadIds.parse(download.request.id) ?: continue
            if (id.animeId != animeId) continue
            val previous = result[id.episodeNumber]
            if (previous == null || downloadPriority(download) < downloadPriority(previous)) {
                result[id.episodeNumber] = download
            }
        }
        return result
    }

    /** The completed download for an episode, regardless of which plugin produced it. */
    fun findCompleted(animeId: String, episodeNumber: Int): Download? {
        ensureInitializedIfNeeded()
        val known = findEpisodeDownloads(_downloads.value, animeId, episodeNumber).firstOrNull {
            it.state == Download.STATE_COMPLETED
        }
        if (known != null) return known
        if (_downloads.value.isEmpty()) {
            synchronized(this) {
                manager?.let { existing -> if (_downloads.value.isEmpty()) refreshFromIndex(existing) }
            }
            return findEpisodeDownloads(_downloads.value, animeId, episodeNumber).firstOrNull {
                it.state == Download.STATE_COMPLETED
            }
        }
        return null
    }

    fun decodeMeta(download: Download): DownloadedEpisodeMeta? =
        DownloadedEpisodeMeta.decode(download.request.data.decodeToString())

    data class CompletedEpisodeRecord(
        val episodeNumber: Int,
        val episodeId: String?,
        val title: String,
        val thumbnail: String,
    )

    /**
     * Pure helper returning sorted [Episode] entries strictly for completed downloads in
     * [completed], enriching matching episode numbers from [metadataEpisodes] without
     * exposing un-downloaded episodes.
     */
    fun mergeCompletedEpisodes(
        completed: List<CompletedEpisodeRecord>,
        metadataEpisodes: List<Episode> = emptyList(),
        fallbackThumbnail: String = "",
    ): List<Episode> {
        if (completed.isEmpty()) return emptyList()
        val metaByNum = metadataEpisodes.associateBy { it.episodeNumber }
        val deduped = LinkedHashMap<Int, CompletedEpisodeRecord>()
        for (record in completed) {
            val prev = deduped[record.episodeNumber]
            if (prev == null || (prev.episodeId.isNullOrBlank() && !record.episodeId.isNullOrBlank())) {
                deduped[record.episodeNumber] = record
            }
        }
        return deduped.values
            .sortedBy { it.episodeNumber }
            .map { rec ->
                val meta = metaByNum[rec.episodeNumber]
                val resolvedThumb = rec.thumbnail.ifBlank { fallbackThumbnail }
                if (meta != null) {
                    meta.copy(
                        id = meta.id.ifBlank { rec.episodeId.orEmpty() },
                        title = meta.title.ifBlank { rec.title.ifBlank { "Episode ${rec.episodeNumber}" } },
                        thumbnail = meta.thumbnail.ifBlank { resolvedThumb },
                    )
                } else {
                    Episode(
                        id = rec.episodeId.orEmpty(),
                        episodeNumber = rec.episodeNumber,
                        title = rec.title.ifBlank { "Episode ${rec.episodeNumber}" },
                        duration = "",
                        thumbnail = resolvedThumb,
                    )
                }
            }
    }

    /** Returns sorted [Episode] entries restricted strictly to completed downloads for [animeId]. */
    fun completedEpisodesForAnime(
        downloadsMap: Map<String, Download>,
        animeId: String,
        metadataEpisodes: List<Episode> = emptyList(),
        fallbackThumbnail: String = "",
    ): List<Episode> {
        val records = downloadsMap.entries.mapNotNull { (id, dl) ->
            if (dl.state != Download.STATE_COMPLETED) return@mapNotNull null
            val meta = decodeMeta(dl)
            val parsed = DownloadIds.parse(id)
            val dlAnimeId = meta?.animeId?.ifBlank { null } ?: parsed?.animeId ?: return@mapNotNull null
            if (dlAnimeId != animeId) return@mapNotNull null
            val epNum = meta?.episodeNumber?.takeIf { it > 0 } ?: parsed?.episodeNumber ?: return@mapNotNull null
            CompletedEpisodeRecord(
                episodeNumber = epNum,
                episodeId = meta?.episodeId,
                title = meta?.episodeTitle.orEmpty(),
                thumbnail = meta?.thumbnail.orEmpty(),
            )
        }
        return mergeCompletedEpisodes(
            completed = records,
            metadataEpisodes = metadataEpisodes,
            fallbackThumbnail = fallbackThumbnail,
        )
    }

    /** Count only transfers that contribute to the badge. Legacy IDs may need a metadata lookup. */
    internal fun libraryBadgeState(downloadsMap: Map<String, Download>, pendingIds: Set<String>): DownloadBadgeState {
        var active = pendingIds.count { it !in downloadsMap && episodeContexts.containsKey(it) }
        var failed = 0
        for ((id, download) in downloadsMap) {
            val preparingOrActive = id in pendingIds || isActiveDownloadState(download.state)
            if (!preparingOrActive && download.state != Download.STATE_FAILED) continue
            if (DownloadIds.parse(id) == null) {
                val meta = decodeMeta(download) ?: continue
                if (meta.pluginId.isBlank() || meta.animeId.isBlank()) continue
            }
            if (preparingOrActive) active++ else failed++
        }
        return DownloadBadgeState(active, failed)
    }

    // The previous snapshot belongs to this collector and is released when the tab closes.
    internal val libraryEntriesFlow = flow<List<DownloadLibraryEntry>> {
        var previous = emptyList<DownloadLibraryEntry>()
        emitAll(combine(downloads, pendingEpisodeIds) { snapshot, pending ->
            previous = refreshLibraryProgress(previous, snapshot, pending) ?: libraryEntries(snapshot, pending)
            previous
        })
    }.flowOn(Dispatchers.Default)

    /** The 350 ms progress poll keeps request identities. Rebuild on membership, metadata or state changes. */
    internal fun refreshLibraryProgress(
        previous: List<DownloadLibraryEntry>,
        snapshot: Map<String, Download>,
        pending: Set<String>
    ): List<DownloadLibraryEntry>? {
        if (previous.size != snapshot.size + pending.count { it !in snapshot }) return null
        var changed: MutableList<DownloadLibraryEntry>? = null
        previous.forEachIndexed { index, entry ->
            val current = snapshot[entry.id]
            if (current == null) {
                // A batch can have many items still waiting for a Media3 request.
                if (entry.download != null || entry.id !in pending || !episodeContexts.containsKey(entry.id)) return null
                return@forEachIndexed
            }
            if (entry.isPreparing != (entry.id in pending)) return null
            if (entry.download === current) return@forEachIndexed
            if (entry.state != current.state || entry.download?.request !== current.request) return null
            val rows = changed ?: previous.toMutableList().also { changed = it }
            rows[index] = entry.copy(
                bytesDownloaded = current.bytesDownloaded,
                contentLength = current.contentLength,
                percentDownloaded = current.percentDownloaded,
                updateTimeMs = current.updateTimeMs,
                download = current
            )
        }
        return changed ?: previous
    }

    /** Builds sorted Library download items combining Media3 index entries and pending queue items. */
    fun libraryEntries(
        downloadsMap: Map<String, Download>,
        pendingIds: Set<String>,
    ): List<DownloadLibraryEntry> {
        val entries = ArrayList<DownloadLibraryEntry>(downloadsMap.size + pendingIds.size)
        for ((id, dl) in downloadsMap) {
            val meta = decodeMeta(dl)
            val parsed = DownloadIds.parse(id)
            val pluginId = meta?.pluginId?.ifBlank { null } ?: parsed?.pluginId ?: continue
            val animeId = meta?.animeId?.ifBlank { null } ?: parsed?.animeId ?: continue
            val epNum = meta?.episodeNumber?.takeIf { it > 0 } ?: parsed?.episodeNumber ?: 0
            entries.add(
                DownloadLibraryEntry(
                    id = id,
                    pluginId = pluginId,
                    animeId = animeId,
                    animeTitle = meta?.animeTitle?.ifBlank { null } ?: animeId,
                    episodeNumber = epNum,
                    episodeTitle = meta?.episodeTitle.orEmpty(),
                    thumbnail = meta?.thumbnail.orEmpty(),
                    episodeId = meta?.episodeId,
                    state = dl.state,
                    isPreparing = id in pendingIds,
                    bytesDownloaded = dl.bytesDownloaded,
                    contentLength = dl.contentLength,
                    percentDownloaded = dl.percentDownloaded,
                    updateTimeMs = dl.updateTimeMs,
                    subtitleCount = meta?.subtitles?.size ?: 0,
                    download = dl,
                )
            )
        }
        for (pendingId in pendingIds) {
            if (downloadsMap.containsKey(pendingId)) continue
            val ctx = episodeContexts[pendingId] ?: continue
            entries.add(
                DownloadLibraryEntry(
                    id = pendingId,
                    pluginId = ctx.pluginId,
                    animeId = ctx.animeId,
                    animeTitle = ctx.animeTitle,
                    episodeNumber = ctx.episodeNumber,
                    episodeTitle = ctx.episodeTitle,
                    thumbnail = ctx.thumbnail,
                    episodeId = ctx.episodeId.takeIf { it.isNotBlank() },
                    state = null,
                    isPreparing = true,
                    bytesDownloaded = 0L,
                    contentLength = -1L,
                    percentDownloaded = -1f,
                    updateTimeMs = System.currentTimeMillis(),
                    subtitleCount = 0,
                    download = null,
                )
            )
        }
        return sortDownloadEntries(entries)
    }

    /** Manually retries a failed or stopped episode download (including legacy entries). */
    fun retryDownload(context: Context, entry: DownloadLibraryEntry) {
        manager(context)
        val id = entry.id
        retryStates.remove(id)
        retryJobs.remove(id)?.cancel()
        inFlightSubmissions.remove(id)
        episodeContexts[id]?.failedSourceIds?.clear()

        engineScope.launch {
            val existingDl = entry.download ?: _downloads.value[id]
            val meta = existingDl?.let { decodeMeta(it) }
            if (existingDl != null && !meta?.episodeId.isNullOrBlank()) {
                val forceNextMirror = existingDl.bytesDownloaded < REAL_MEDIA_PROGRESS_BYTES
                retryFailedDownload(
                    failedDownload = existingDl,
                    attemptNumber = 1,
                    lastHttpCode = retryStates[id]?.lastHttpCode,
                    forceBlacklistCurrentServer = forceNextMirror,
                )
                return@launch
            }
            val plugin = PluginManager.sources.value.firstOrNull { it.isVideoPlugin && it.id == entry.pluginId }
            if (plugin != null && plugin.isInstalled && plugin.isEnabled) {
                var epId = meta?.episodeId ?: entry.episodeId
                if (epId.isNullOrBlank()) {
                    val eps = PluginBridge.resolvePluginEpisodesWithRetry(
                        titleCandidates = listOf(entry.animeTitle),
                        findSlug = { title -> PluginBridge.findSlug(appContext, title, authority = plugin.providerAuthority) },
                        getEpisodes = { slug -> PluginBridge.getEpisodes(appContext, slug, authority = plugin.providerAuthority) },
                        warmUp = { PluginBridge.ping(appContext, authority = plugin.providerAuthority) },
                    )
                    epId = eps.firstOrNull { it.num.toInt() == entry.episodeNumber }?.id
                }
                if (!epId.isNullOrBlank()) {
                    val animeObj = Anime(
                        id = entry.animeId,
                        title = entry.animeTitle,
                        japaneseTitle = "",
                        synopsis = "",
                        score = 0.0,
                        episodes = entry.episodeNumber,
                        duration = "",
                        status = "",
                        season = "",
                        year = 0,
                        genres = emptyList(),
                        studio = "",
                        coverUrl = entry.thumbnail,
                        bannerUrl = entry.thumbnail,
                    )
                    val epObj = Episode(
                        id = epId,
                        episodeNumber = entry.episodeNumber,
                        title = entry.episodeTitle.ifBlank { "Episode ${entry.episodeNumber}" },
                        duration = "",
                        thumbnail = entry.thumbnail,
                    )
                    enqueueEpisode(appContext, plugin, animeObj, epObj)
                    return@launch
                }
            }
            if (existingDl != null) {
                retryFailedDownload(existingDl)
            }
        }
    }

    /** Retries all currently failed downloads in [entries]. */
    fun retryAllFailed(context: Context, entries: List<DownloadLibraryEntry>): Int {
        val failed = entries.filter { it.isFailed }
        failed.forEach { retryDownload(context, it) }
        return failed.size
    }

    /** Total bytes currently stored across all known downloads. */
    fun totalStoredBytes(): Long =
        _downloads.value.values.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }

    /** Cancels and deletes all downloads and subtitle sidecars on this device. */
    fun clearAllDownloads(context: Context) {
        if (!this::appContext.isInitialized) {
            appContext = context.applicationContext
        }
        val currentIds = (_downloads.value.keys + _pendingEpisodeIds.value).toSet()
        _pendingEpisodeIds.value = emptySet()
        SmartDownloadPreferences.removePendingDeleteIds(currentIds)
        batchWorkerJob?.cancel()
        engineScope.launch {
            batchMutex.withLock { pendingBatchQueue.clear() }
        }
        currentIds.forEach { id ->
            retryStates.remove(id)
            retryJobs.remove(id)?.cancel()
            episodeContexts.remove(id)
            inFlightSubmissions.remove(id)
        }
        runCatching {
            File(appContext.filesDir, SUB_DIR).deleteRecursively()
        }
        val sent = runCatching {
            DownloadService.sendRemoveAllDownloads(
                appContext,
                KanimeDownloadService::class.java,
                true,
            )
            true
        }.getOrDefault(false)
        if (!sent) {
            manager?.removeAllDownloads()
        }
    }

    /** Removes a download and its subtitle sidecars. */
    fun removeDownload(context: Context, downloadId: String) {
        if (!this::appContext.isInitialized) {
            appContext = context.applicationContext
        }
        _pendingEpisodeIds.value = _pendingEpisodeIds.value - downloadId
        SmartDownloadPreferences.removePendingDeleteIds(listOf(downloadId))
        inFlightSubmissions.remove(downloadId)
        retryStates.remove(downloadId)
        retryJobs.remove(downloadId)?.cancel()
        episodeContexts.remove(downloadId)
        engineScope.launch {
            batchMutex.withLock { pendingBatchQueue.remove(downloadId) }
        }
        runCatching {
            File(context.filesDir, "$SUB_DIR/${sanitizeDownloadId(downloadId)}").deleteRecursively()
        }
        val sent = runCatching {
            DownloadService.sendRemoveDownload(
                context,
                KanimeDownloadService::class.java,
                downloadId,
                true,
            )
            true
        }.getOrDefault(false)
        if (!sent) {
            manager?.removeDownload(downloadId)
        }
    }

    /**
     * Data source factory for playing back downloaded episodes: serves cached streams from the
     * shared [SimpleCache] while supporting local `file://` subtitle sidecars and routed HTTP
     * headers for any non-cached fallback reads.
     */
    fun playbackDataSourceFactory(streamUrl: String, referer: String?): DataSource.Factory {
        ensureInitializedIfNeeded()
        registerReferer(streamUrl, referer)
        val mediaCache = checkNotNull(cache)
        val upstreamWithFiles = DefaultDataSource.Factory(appContext, routedHttpUpstreamFactory())
        return CacheDataSource.Factory()
            .setCache(mediaCache)
            .setUpstreamDataSourceFactory(upstreamWithFiles)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun ensureInitializedIfNeeded() {
        if (!initialized && this::appContext.isInitialized) {
            warmUp(appContext)
        }
    }

    /**
     * Host-aware HTTP upstream: stream CDN hosts receive the registered referer/origin pair,
     * subtitle hosts receive clean headers — mirroring the player's routing decisions.
     */
    private fun routedHttpUpstreamFactory(): DataSource.Factory {
        // In Media3 1.11 per-request HTTP headers ride on the DataSpec, so the routing factory
        // rewrites the DataSpec with the host's referer/origin before opening.
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(CatalogConfig.DESKTOP_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(HTTP_CONNECT_TIMEOUT_MS)
            .setReadTimeoutMs(HTTP_READ_TIMEOUT_MS)

        return DataSource.Factory {
            val httpDs = httpFactory.createDataSource()
            object : DataSource {
                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    httpDs.addTransferListener(transferListener)
                }

                override fun open(dataSpec: DataSpec): Long {
                    val url = dataSpec.uri.toString()
                    val effectiveSpec = if (SubtitleOffsetHelper.shouldAttachStreamReferer(url)) {
                        val referer = refererFor(url)
                        val hasReferer = dataSpec.httpRequestHeaders.keys.any {
                            it.equals("Referer", ignoreCase = true)
                        }
                        if (referer != null && !hasReferer) {
                            val merged = LinkedHashMap<String, String>(dataSpec.httpRequestHeaders.size + 2).apply {
                                putAll(dataSpec.httpRequestHeaders)
                                put("Referer", referer)
                                put("Origin", referer.trimEnd('/'))
                            }
                            dataSpec.buildUpon()
                                .setHttpRequestHeaders(merged)
                                .build()
                        } else {
                            dataSpec
                        }
                    } else {
                        dataSpec
                    }
                    return httpDs.open(effectiveSpec)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = httpDs.read(buffer, offset, length)
                override fun getUri(): Uri? = httpDs.uri
                override fun getResponseHeaders(): Map<String, List<String>> = httpDs.responseHeaders
                override fun close() = httpDs.close()
            }
        }
    }

    private fun isLoopbackHost(host: String): Boolean =
        host == "127.0.0.1" || host == "localhost" || host == "::1"

    private fun refererFor(url: String): String? {
        val host = runCatching { URI(url).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (host.isBlank() || isLoopbackHost(host)) return null
        refererByHost[host]?.let { registered ->
            return registered.takeIf { it.isNotBlank() }
        }
        // Sub-domains of a registered host inherit its referer (variant playlists & CDNs).
        refererByHost.entries.firstOrNull { (registered, ref) ->
            ref.isNotBlank() && (host.endsWith(".$registered") || registered.endsWith(".$host"))
        }?.let { return it.value }
        return lastActiveReferer?.takeIf { it.isNotBlank() }
            ?: refererByHost.values.lastOrNull { it.isNotBlank() }
    }
}
