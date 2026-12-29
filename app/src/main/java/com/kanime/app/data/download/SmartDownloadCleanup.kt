package com.kanime.app.data.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore

/**
 * Coordinates safe watched-download cleanup and storage-cap reclamation without ever deleting
 * an episode that is currently playing.
 */
@OptIn(UnstableApi::class)
object SmartDownloadCleanup {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activePlaybackKeyProvider: (() -> String?)? = null

    fun init(context: Context, activePlaybackKeyProvider: (() -> String?)? = null) {
        appContext = context.applicationContext
        if (activePlaybackKeyProvider != null) {
            this.activePlaybackKeyProvider = activePlaybackKeyProvider
        }
        SmartDownloadPreferences.init(context.applicationContext)
    }

    fun onDownloadIndexLoaded() {
        val ctx = appContext ?: return
        flushPendingDeletions(ctx, activePlaybackKeyProvider?.invoke())
    }

    internal fun playbackKey(animeId: String, episodeNumber: Int): String = "$animeId:$episodeNumber"

    /**
     * Records completed download(s) for [(animeId, episodeNumber)] as eligible for deferred
     * auto-deletion once playback moves off that episode.
     * Should be called only on real playback transitions into `isWatched`.
     */
    fun onPlaybackEpisodeWatched(animeId: String, episodeNumber: Int) {
        val ctx = appContext ?: return
        if (!CatalogConfig.autoDeleteWatched) return
        markEligibleForAutoDelete(ctx, animeId, episodeNumber)
    }

    /** Flushes any deferred auto-deletions except [activePlaybackKey]. */
    fun onActivePlaybackChanged(activePlaybackKey: String?) {
        val ctx = appContext ?: return
        flushPendingDeletions(ctx, activePlaybackKey)
    }

    fun markEligibleForAutoDelete(context: Context, animeId: String, episodeNumber: Int) {
        SmartDownloadPreferences.init(context)
        if (!CatalogConfig.autoDeleteWatched) return
        val matches = DownloadEngine.downloads.value.values.filter { dl ->
            dl.state == Download.STATE_COMPLETED &&
                DownloadIds.parse(dl.request.id)?.let {
                    it.animeId == animeId && it.episodeNumber == episodeNumber
                } == true
        }.map { it.request.id }
        if (matches.isNotEmpty()) {
            SmartDownloadPreferences.addPendingDeleteIds(matches)
        }
    }

    fun flushPendingDeletions(context: Context, activePlaybackKey: String?): Int {
        SmartDownloadPreferences.init(context)
        if (!CatalogConfig.autoDeleteWatched) {
            return 0
        }
        val pendingIds = SmartDownloadPreferences.pendingDeleteIdsFlow.value
        if (pendingIds.isEmpty()) return 0

        val downloadsMap = DownloadEngine.downloads.value
        val staleIds = pendingIds.filter { id ->
            val dl = downloadsMap[id]
            dl == null || dl.state != Download.STATE_COMPLETED
        }
        if (staleIds.isNotEmpty()) {
            SmartDownloadPreferences.removePendingDeleteIds(staleIds)
        }

        val candidates = pendingIds.mapNotNull { id ->
            val dl = downloadsMap[id]?.takeIf { it.state == Download.STATE_COMPLETED } ?: return@mapNotNull null
            completedRefOf(id, dl)
        }
        if (candidates.isEmpty()) return 0

        val eligible = selectWatchedDownloadsForCleanup(
            completedDownloads = candidates,
            watchedKeys = WatchHistoryStore.watchedEpisodeKeysFlow.value,
            activePlaybackKey = activePlaybackKey,
            keepLastWatched = CatalogConfig.keepLastWatchedDownload,
        )
        // Also drop candidates whose watched flag was manually cleared before exit.
        val unwatchedNow = candidates.filter { ref ->
            "${ref.animeId}:${ref.episodeNumber}" !in WatchHistoryStore.watchedEpisodeKeysFlow.value
        }.map { it.id }
        if (unwatchedNow.isNotEmpty()) {
            SmartDownloadPreferences.removePendingDeleteIds(unwatchedNow)
        }

        eligible.forEach { ref ->
            DownloadEngine.removeDownload(context, ref.id)
        }
        SmartDownloadPreferences.removePendingDeleteIds(eligible.map { it.id })
        return eligible.size
    }

    /**
     * Manual "Clear watched downloads" action from the Library Downloads tab.
     * Deletes every completed watched download except [activePlaybackKey].
     * Returns `(deletedCount, freedBytes)`.
     */
    fun deleteWatchedDownloads(
        context: Context,
        activePlaybackKey: String?,
        keepLastWatched: Boolean = false,
    ): Pair<Int, Long> {
        val refs = allCompletedRefs(DownloadEngine.downloads.value)
        val eligible = selectWatchedDownloadsForCleanup(
            completedDownloads = refs,
            watchedKeys = WatchHistoryStore.watchedEpisodeKeysFlow.value,
            activePlaybackKey = activePlaybackKey,
            keepLastWatched = keepLastWatched,
        )
        var freed = 0L
        eligible.forEach { ref ->
            freed += ref.bytesDownloaded.coerceAtLeast(0L)
            DownloadEngine.removeDownload(context, ref.id)
        }
        SmartDownloadPreferences.removePendingDeleteIds(eligible.map { it.id })
        return eligible.size to freed
    }

    /**
     * Ensures [neededBytes] fits within `CatalogConfig.downloadMaxStorageMb` for automatic
     * downloads by reclaiming already-watched downloads (only when `autoDeleteWatched` is on).
     * Never removes active or unwatched episodes.
     */
    fun reclaimSpaceForAutoDownload(
        context: Context,
        neededBytes: Long,
        activePlaybackKey: String?,
    ): Boolean {
        val maxMb = CatalogConfig.downloadMaxStorageMb
        if (maxMb <= 0) return true
        val downloadsMap = DownloadEngine.downloads.value
        var usedBytes = downloadsMap.values.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
        if (canQueueWithinStorageCap(usedBytes, maxMb, neededBytes)) return true
        if (!CatalogConfig.autoDeleteWatched) return false

        val eligible = selectWatchedDownloadsForCleanup(
            completedDownloads = allCompletedRefs(downloadsMap),
            watchedKeys = WatchHistoryStore.watchedEpisodeKeysFlow.value,
            activePlaybackKey = activePlaybackKey,
            keepLastWatched = CatalogConfig.keepLastWatchedDownload,
        )
        val capBytes = maxMb.toLong() * 1024L * 1024L
        for (ref in eligible) {
            if (usedBytes + neededBytes <= capBytes) break
            DownloadEngine.removeDownload(context, ref.id)
            SmartDownloadPreferences.removePendingDeleteIds(listOf(ref.id))
            usedBytes = (usedBytes - ref.bytesDownloaded.coerceAtLeast(0L)).coerceAtLeast(0L)
        }
        return canQueueWithinStorageCap(usedBytes, maxMb, neededBytes)
    }

    fun estimateNextEpisodeBytes(downloadsMap: Map<String, Download> = DownloadEngine.downloads.value): Long {
        val sizes = downloadsMap.values
            .filter { it.state == Download.STATE_COMPLETED && it.bytesDownloaded > 0L }
            .map { it.bytesDownloaded }
        return estimateEpisodeSizeBytes(sizes)
    }

    internal fun allCompletedRefs(downloadsMap: Map<String, Download>): List<CompletedDownloadRef> =
        downloadsMap.entries.mapNotNull { (id, dl) ->
            if (dl.state != Download.STATE_COMPLETED) return@mapNotNull null
            completedRefOf(id, dl)
        }

    private fun completedRefOf(id: String, dl: Download): CompletedDownloadRef? {
        val parsed = DownloadIds.parse(id)
        val meta = DownloadEngine.decodeMeta(dl)
        val animeId = meta?.animeId?.ifBlank { null } ?: parsed?.animeId ?: return null
        val epNum = meta?.episodeNumber?.takeIf { it > 0 } ?: parsed?.episodeNumber ?: return null
        return CompletedDownloadRef(
            id = id,
            animeId = animeId,
            episodeNumber = epNum,
            bytesDownloaded = dl.bytesDownloaded.coerceAtLeast(0L),
        )
    }
}
