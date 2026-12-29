package com.kanime.app.data.download

import androidx.media3.exoplayer.offline.Download
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.model.Episode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure, unit-testable rules and models for Smart Downloads:
 * - Next-N unwatched selection with optional filler/recap filtering
 * - Storage cap budgeting with conservative fallback episode sizing
 * - Deferred watched-download cleanup that never touches active playback
 * - Opt-in per-series airing auto-download subscriptions and retry queue entries
 */

const val SMART_DOWNLOAD_DEFAULT_NEXT_COUNT = 5
const val SMART_DOWNLOAD_DEFAULT_AUTO_LIMIT = 3
const val SMART_DOWNLOAD_MIN_ESTIMATE_BYTES = 250L * 1024L * 1024L
const val SMART_DOWNLOAD_DEFAULT_ESTIMATE_BYTES = 350L * 1024L * 1024L
const val SMART_DOWNLOAD_MAX_ESTIMATE_BYTES = 600L * 1024L * 1024L
const val SMART_DOWNLOAD_MAX_PENDING_AUTO = 50
const val SMART_DOWNLOAD_MAX_AUTO_ATTEMPTS = 8
const val SMART_DOWNLOAD_AUTO_TTL_MS = 48L * 60L * 60L * 1000L

val SMART_DOWNLOAD_STORAGE_PRESETS_MB: List<Int> = listOf(0, 2048, 5120, 10240, 20480)
val SMART_DOWNLOAD_NEXT_COUNT_PRESETS: List<Int> = listOf(3, 5, 10)
val SMART_DOWNLOAD_AUTO_LIMIT_PRESETS: List<Int> = listOf(1, 3, 5)

data class SmartDownloadRequest(
    val count: Int? = SMART_DOWNLOAD_DEFAULT_NEXT_COUNT,
    val skipWatched: Boolean = true,
    val skipFiller: Boolean = false,
    val skipRecap: Boolean = false,
)

data class SmartDownloadSelection(
    val episodes: List<Episode>,
    val skippedWatched: Int = 0,
    val skippedFiller: Int = 0,
    val skippedRecap: Int = 0,
    val skippedAlreadyDownloaded: Int = 0,
)

data class CompletedDownloadRef(
    val id: String,
    val animeId: String,
    val episodeNumber: Int,
    val bytesDownloaded: Long,
)

data class SmartDownloadStorageSummary(
    val totalBytes: Long,
    val watchedBytes: Long,
    val watchedCount: Int,
    val activeBytes: Long,
    val maxBytes: Long?,
) {
    val usageFraction: Float?
        get() = maxBytes?.takeIf { it > 0L }?.let { cap ->
            (totalBytes.toDouble() / cap.toDouble()).toFloat().coerceIn(0f, 1f)
        }

    val isNearLimit: Boolean
        get() = (usageFraction ?: 0f) >= 0.90f

    val isOverLimit: Boolean
        get() = maxBytes?.let { it > 0L && totalBytes >= it } == true
}

data class AutoDownloadSubscription(
    val animeId: String,
    val malId: Int?,
    val title: String,
    val pluginId: String,
    val coverUrl: String,
    val enabledAtMs: Long,
) {
    fun encode(): JSONObject = JSONObject().apply {
        put("animeId", animeId)
        if (malId != null && malId > 0) put("malId", malId)
        put("title", title)
        put("pluginId", pluginId)
        put("coverUrl", coverUrl)
        put("enabledAtMs", enabledAtMs)
    }

    companion object {
        fun decode(obj: JSONObject): AutoDownloadSubscription? {
            val animeId = obj.optString("animeId").trim()
            val pluginId = obj.optString("pluginId").trim()
            if (animeId.isEmpty() || pluginId.isEmpty()) return null
            val malId = obj.optInt("malId", 0).takeIf { it > 0 }
            return AutoDownloadSubscription(
                animeId = animeId,
                malId = malId,
                title = obj.optString("title").ifBlank { animeId },
                pluginId = pluginId,
                coverUrl = obj.optString("coverUrl"),
                enabledAtMs = obj.optLong("enabledAtMs", 0L),
            )
        }
    }
}

data class PendingAutoDownload(
    val animeId: String,
    val malId: Int,
    val episodeNumber: Int,
    val title: String,
    val pluginId: String,
    val coverUrl: String,
    val discoveredAtMs: Long,
    val attempts: Int = 0,
) {
    val key: String get() = "$animeId:$episodeNumber"

    fun isExpired(nowMs: Long): Boolean =
        attempts >= SMART_DOWNLOAD_MAX_AUTO_ATTEMPTS ||
            (discoveredAtMs > 0L && nowMs - discoveredAtMs >= SMART_DOWNLOAD_AUTO_TTL_MS)

    fun encode(): JSONObject = JSONObject().apply {
        put("animeId", animeId)
        put("malId", malId)
        put("episodeNumber", episodeNumber)
        put("title", title)
        put("pluginId", pluginId)
        put("coverUrl", coverUrl)
        put("discoveredAtMs", discoveredAtMs)
        put("attempts", attempts)
    }

    companion object {
        fun decode(obj: JSONObject): PendingAutoDownload? {
            val animeId = obj.optString("animeId").trim()
            val pluginId = obj.optString("pluginId").trim()
            val ep = obj.optInt("episodeNumber", 0)
            val malId = obj.optInt("malId", 0)
            if (animeId.isEmpty() || pluginId.isEmpty() || ep <= 0 || malId <= 0) return null
            return PendingAutoDownload(
                animeId = animeId,
                malId = malId,
                episodeNumber = ep,
                title = obj.optString("title").ifBlank { animeId },
                pluginId = pluginId,
                coverUrl = obj.optString("coverUrl"),
                discoveredAtMs = obj.optLong("discoveredAtMs", 0L),
                attempts = obj.optInt("attempts", 0).coerceAtLeast(0),
            )
        }
    }
}

internal fun encodeSubscriptionsJson(map: Map<String, AutoDownloadSubscription>): String =
    JSONArray().apply { map.values.forEach { put(it.encode()) } }.toString()

internal fun decodeSubscriptionsJson(raw: String?): Map<String, AutoDownloadSubscription> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
        val arr = JSONArray(raw)
        val out = LinkedHashMap<String, AutoDownloadSubscription>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i)?.let(AutoDownloadSubscription::decode) ?: continue
            out[item.animeId] = item
        }
        out
    }.getOrDefault(emptyMap())
}

internal fun encodePendingAutoJson(items: List<PendingAutoDownload>): String =
    JSONArray().apply { items.forEach { put(it.encode()) } }.toString()

internal fun decodePendingAutoJson(raw: String?): List<PendingAutoDownload> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let(PendingAutoDownload::decode)?.let(::add)
            }
        }
    }.getOrDefault(emptyList())
}

private fun isAlreadyPresentDownloadState(state: Int?): Boolean =
    state == Download.STATE_COMPLETED ||
        state == Download.STATE_DOWNLOADING ||
        state == Download.STATE_QUEUED ||
        state == Download.STATE_RESTARTING

/**
 * Selects episodes to enqueue according to [request], starting after [startAfterEpisode] when
 * provided (otherwise from the earliest matching episode). Already completed, active, queued,
 * restarting, or pending episodes are always skipped.
 */
fun selectNextEpisodesToDownload(
    episodes: List<Episode>,
    episodeProgress: Map<Int, EpisodeProgress>,
    existingDownloadStates: Map<Int, Int>,
    pendingEpisodeNumbers: Set<Int> = emptySet(),
    request: SmartDownloadRequest,
    startAfterEpisode: Int? = null,
): SmartDownloadSelection {
    val ordered = episodes.sortedBy { it.episodeNumber }
    val candidates = if (startAfterEpisode != null && startAfterEpisode > 0) {
        val after = ordered.filter { it.episodeNumber > startAfterEpisode }
        after.ifEmpty { ordered }
    } else {
        ordered
    }

    val chosen = mutableListOf<Episode>()
    var skippedWatched = 0
    var skippedFiller = 0
    var skippedRecap = 0
    var skippedAlreadyDownloaded = 0
    val maxCount = request.count?.coerceAtLeast(1)

    for (ep in candidates) {
        if (maxCount != null && chosen.size >= maxCount) break

        if (ep.episodeNumber in pendingEpisodeNumbers ||
            isAlreadyPresentDownloadState(existingDownloadStates[ep.episodeNumber])
        ) {
            skippedAlreadyDownloaded++
            continue
        }
        if (request.skipWatched && episodeProgress[ep.episodeNumber]?.isWatched == true) {
            skippedWatched++
            continue
        }
        if (request.skipFiller && ep.isFiller) {
            skippedFiller++
            continue
        }
        if (request.skipRecap && ep.isRecap) {
            skippedRecap++
            continue
        }
        chosen.add(ep)
    }

    return SmartDownloadSelection(
        episodes = chosen,
        skippedWatched = skippedWatched,
        skippedFiller = skippedFiller,
        skippedRecap = skippedRecap,
        skippedAlreadyDownloaded = skippedAlreadyDownloaded,
    )
}

/**
 * Selects completed downloads eligible for deletion:
 * - Only entries whose `"<animeId>:<episodeNumber>"` appears in [watchedKeys]
 * - Never [activePlaybackKey] (so credits/endings never stall mid-playback)
 * - When [keepLastWatched] is true, keeps the highest watched episode number per series
 */
fun selectWatchedDownloadsForCleanup(
    completedDownloads: List<CompletedDownloadRef>,
    watchedKeys: Set<String>,
    activePlaybackKey: String?,
    keepLastWatched: Boolean,
): List<CompletedDownloadRef> {
    if (completedDownloads.isEmpty() || watchedKeys.isEmpty()) return emptyList()

    val highestWatchedByAnime = if (keepLastWatched) {
        val map = HashMap<String, Int>()
        for (key in watchedKeys) {
            val sep = key.lastIndexOf(':')
            if (sep <= 0 || sep >= key.lastIndex) continue
            val animeId = key.substring(0, sep)
            val epNum = key.substring(sep + 1).toIntOrNull() ?: continue
            val prev = map[animeId]
            if (prev == null || epNum > prev) map[animeId] = epNum
        }
        map
    } else {
        emptyMap()
    }

    return completedDownloads.filter { ref ->
        val key = "${ref.animeId}:${ref.episodeNumber}"
        if (key !in watchedKeys) return@filter false
        if (activePlaybackKey != null && key == activePlaybackKey) return@filter false
        if (keepLastWatched && highestWatchedByAnime[ref.animeId] == ref.episodeNumber) {
            return@filter false
        }
        true
    }.sortedWith(compareBy<CompletedDownloadRef> { it.animeId }.thenBy { it.episodeNumber })
}

/** Estimates per-episode size from existing completed downloads, clamped to safe bounds. */
fun estimateEpisodeSizeBytes(completedByteSizes: List<Long>): Long {
    val valid = completedByteSizes.filter { it >= 10L * 1024L * 1024L }
    if (valid.isEmpty()) return SMART_DOWNLOAD_DEFAULT_ESTIMATE_BYTES
    val avg = valid.average().toLong()
    return avg.coerceIn(SMART_DOWNLOAD_MIN_ESTIMATE_BYTES, SMART_DOWNLOAD_MAX_ESTIMATE_BYTES)
}

fun computeStorageSummary(
    entries: List<DownloadLibraryEntry>,
    watchedKeys: Set<String>,
    maxStorageMb: Int,
): SmartDownloadStorageSummary {
    var total = 0L
    var watchedBytes = 0L
    var watchedCount = 0
    var activeBytes = 0L
    for (entry in entries) {
        val bytes = entry.bytesDownloaded.coerceAtLeast(0L)
        total += bytes
        if (entry.isActive) activeBytes += bytes
        if (entry.isCompleted && "${entry.animeId}:${entry.episodeNumber}" in watchedKeys) {
            watchedBytes += bytes
            watchedCount++
        }
    }
    val maxBytes = if (maxStorageMb > 0) maxStorageMb.toLong() * 1024L * 1024L else null
    return SmartDownloadStorageSummary(
        totalBytes = total,
        watchedBytes = watchedBytes,
        watchedCount = watchedCount,
        activeBytes = activeBytes,
        maxBytes = maxBytes,
    )
}

fun canQueueWithinStorageCap(
    currentBytes: Long,
    maxStorageMb: Int,
    estimatedNextBytes: Long,
): Boolean {
    if (maxStorageMb <= 0) return true
    val capBytes = maxStorageMb.toLong() * 1024L * 1024L
    return currentBytes.coerceAtLeast(0L) + estimatedNextBytes.coerceAtLeast(0L) <= capBytes
}
