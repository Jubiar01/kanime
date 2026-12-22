package com.kanime.app.data.download

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure, unit-testable building blocks for the offline download pipeline: stable download ids,
 * the metadata blob stored inside each Media3 [androidx.media3.exoplayer.offline.DownloadRequest],
 * stream mime detection, and download-manager requirement flags.
 */

/** Stable identifiers for episode downloads, safe to round-trip through the download index. */
object DownloadIds {
    private const val PREFIX = "dl"
    private const val SEPARATOR = "|"

    fun forEpisode(pluginId: String, animeId: String, episodeNumber: Int): String =
        "$PREFIX$SEPARATOR${pluginId.trim()}$SEPARATOR${animeId.trim()}$SEPARATOR$episodeNumber"

    fun parse(id: String): ParsedDownloadId? = runCatching {
        val parts = id.split(SEPARATOR)
        require(parts.size == 4 && parts[0] == PREFIX)
        val number = parts[3].toInt()
        require(parts[1].isNotBlank() && parts[2].isNotBlank())
        ParsedDownloadId(pluginId = parts[1], animeId = parts[2], episodeNumber = number)
    }.getOrNull()
}

data class ParsedDownloadId(val pluginId: String, val animeId: String, val episodeNumber: Int)

data class DownloadedSubtitleFile(
    val lang: String,
    val langCode: String?,
    val localPath: String,
)

data class DownloadedEpisodeMeta(
    val pluginId: String,
    val animeId: String,
    val animeTitle: String,
    val episodeNumber: Int,
    val episodeTitle: String,
    val thumbnail: String,
    val referer: String?,
    val subtitles: List<DownloadedSubtitleFile>,
    val pluginAuthority: String? = null,
    val episodeId: String? = null,
    val serverSourceId: String? = null,
) {
    fun encode(): String {
        val obj = JSONObject()
            .put("pluginId", pluginId)
            .put("animeId", animeId)
            .put("animeTitle", animeTitle)
            .put("episodeNumber", episodeNumber)
            .put("episodeTitle", episodeTitle)
            .put("thumbnail", thumbnail)
        referer?.let { obj.put("referer", it) }
        pluginAuthority?.takeIf { it.isNotBlank() }?.let { obj.put("pluginAuthority", it) }
        episodeId?.takeIf { it.isNotBlank() }?.let { obj.put("episodeId", it) }
        serverSourceId?.takeIf { it.isNotBlank() }?.let { obj.put("serverSourceId", it) }
        if (subtitles.isNotEmpty()) {
            val arr = JSONArray()
            subtitles.forEach { sub ->
                arr.put(
                    JSONObject()
                        .put("lang", sub.lang)
                        .put("langCode", sub.langCode.orEmpty())
                        .put("localPath", sub.localPath)
                )
            }
            obj.put("subtitles", arr)
        }
        return obj.toString()
    }

    companion object {
        fun decode(raw: String?): DownloadedEpisodeMeta? = runCatching {
            if (raw.isNullOrBlank()) return null
            val obj = JSONObject(raw)
            val subs = mutableListOf<DownloadedSubtitleFile>()
            val arr = obj.optJSONArray("subtitles")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val entry = arr.optJSONObject(i) ?: continue
                    val path = entry.optString("localPath")
                    if (path.isBlank()) continue
                    subs.add(
                        DownloadedSubtitleFile(
                            lang = entry.optString("lang").ifBlank { "Subtitles" },
                            langCode = entry.optString("langCode").takeIf { it.isNotBlank() },
                            localPath = path,
                        )
                    )
                }
            }
            DownloadedEpisodeMeta(
                pluginId = obj.optString("pluginId"),
                animeId = obj.optString("animeId"),
                animeTitle = obj.optString("animeTitle"),
                episodeNumber = obj.optInt("episodeNumber", 0),
                episodeTitle = obj.optString("episodeTitle"),
                thumbnail = obj.optString("thumbnail"),
                referer = obj.optString("referer").takeIf { it.isNotBlank() },
                subtitles = subs,
                pluginAuthority = obj.optString("pluginAuthority").takeIf { it.isNotBlank() },
                episodeId = obj.optString("episodeId").takeIf { it.isNotBlank() },
                serverSourceId = obj.optString("serverSourceId").takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }
}

/** Pure descriptor of a variant entry in an HLS multivariant playlist for stream selection. */
data class HlsVariantDescriptor(
    val index: Int,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val audioGroupId: String? = null,
)

/** Pure descriptor of an audio rendition entry in an HLS multivariant playlist. */
data class HlsAudioRenditionDescriptor(
    val index: Int,
    val groupId: String?,
    val isDefault: Boolean = false,
)

private const val GROUP_INDEX_VARIANT = 0
private const val GROUP_INDEX_AUDIO = 1

/**
 * Picks a single preferred HLS video variant (capping at [preferredMaxHeight] when available so
 * downloads don't pull every resolution ladder 1080p+720p+480p at 3x size) plus its matching
 * demuxed audio rendition indices as `(groupIndex, trackIndex)` pairs for Media3 [StreamKey].
 */
fun selectBestHlsStreamKeyIndices(
    variants: List<HlsVariantDescriptor>,
    audioRenditions: List<HlsAudioRenditionDescriptor> = emptyList(),
    preferredMaxHeight: Int = 1080,
): List<Pair<Int, Int>> {
    if (variants.size <= 1) return emptyList()

    fun effectiveHeight(v: HlsVariantDescriptor): Int = when {
        v.height > 0 -> v.height
        v.width >= 3800 -> 2160
        v.width >= 2500 -> 1440
        v.width >= 1900 -> 1080
        v.width >= 1200 -> 720
        v.width >= 800 -> 480
        v.width > 0 -> 360
        else -> 0
    }

    val withDims = variants.map { it to effectiveHeight(it) }.filter { it.second > 0 }
    val chosen = if (withDims.isNotEmpty()) {
        val underCap = withDims.filter { it.second <= preferredMaxHeight }
        if (underCap.isNotEmpty()) {
            underCap.maxWithOrNull(
                compareBy<Pair<HlsVariantDescriptor, Int>> { it.second }
                    .thenBy { it.first.bitrate.coerceAtLeast(0) }
            )!!.first
        } else {
            withDims.minWithOrNull(
                compareBy<Pair<HlsVariantDescriptor, Int>> { it.second }
                    .thenByDescending { it.first.bitrate.coerceAtLeast(0) }
            )!!.first
        }
    } else {
        variants.maxByOrNull { it.bitrate.coerceAtLeast(0) } ?: variants.first()
    }

    val keys = mutableListOf(GROUP_INDEX_VARIANT to chosen.index)
    val audioGroup = chosen.audioGroupId?.takeIf { it.isNotBlank() }
    if (audioGroup != null) {
        val groupMatches = audioRenditions.filter { it.groupId == audioGroup }
        val defaults = groupMatches.filter { it.isDefault }
        val chosenAudios = defaults.ifEmpty { groupMatches.take(1) }
        chosenAudios.forEach { keys.add(GROUP_INDEX_AUDIO to it.index) }
    }
    return keys
}

/** Mirrors the player's stream mime detection (pure version for the data layer). */
fun inferStreamMimeType(streamUrl: String, streamType: String?): String? {
    val cleanPath = streamUrl.substringBefore('?').substringBefore('#').lowercase()
    val looksLikeDirectVideo = cleanPath.endsWith(".mp4") ||
        cleanPath.endsWith(".m4v") ||
        cleanPath.endsWith(".mkv") ||
        cleanPath.endsWith(".webm") ||
        streamUrl.contains("googlevideo.com", ignoreCase = true)
    return when {
        cleanPath.endsWith(".m3u8") || streamUrl.contains(".m3u8", ignoreCase = true) -> "application/x-mpegURL"
        streamType.equals("mp4", ignoreCase = true) || looksLikeDirectVideo -> "video/mp4"
        streamType.equals("hls", ignoreCase = true) -> "application/x-mpegURL"
        else -> null
    }
}

/** Download-manager requirement flags: network always, unmetered only when Wi-Fi-only is on. */
fun downloadRequirementFlags(wifiOnly: Boolean): Int =
    if (wifiOnly) {
        androidx.media3.exoplayer.scheduler.Requirements.NETWORK or
            androidx.media3.exoplayer.scheduler.Requirements.NETWORK_UNMETERED
    } else {
        androidx.media3.exoplayer.scheduler.Requirements.NETWORK
    }

/** Filesystem-safe folder/file name derived from a download id. */
fun sanitizeDownloadId(id: String): String = id.replace(Regex("[^a-zA-Z0-9._-]"), "_")

/** UI-ready projection of an episode download across active, failed, and completed states. */
data class DownloadLibraryEntry(
    val id: String,
    val pluginId: String,
    val animeId: String,
    val animeTitle: String,
    val episodeNumber: Int,
    val episodeTitle: String,
    val thumbnail: String,
    val episodeId: String?,
    val state: Int?,
    val isPreparing: Boolean,
    val bytesDownloaded: Long,
    val contentLength: Long,
    val percentDownloaded: Float,
    val updateTimeMs: Long,
    val subtitleCount: Int,
    val download: androidx.media3.exoplayer.offline.Download? = null,
) {
    val isActive: Boolean
        get() = isPreparing || isActiveDownloadState(state)

    val isCompleted: Boolean
        get() = state == androidx.media3.exoplayer.offline.Download.STATE_COMPLETED

    val isFailed: Boolean
        get() = state == androidx.media3.exoplayer.offline.Download.STATE_FAILED
}

internal fun isActiveDownloadState(state: Int?): Boolean =
    state == androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING ||
        state == androidx.media3.exoplayer.offline.Download.STATE_QUEUED ||
        state == androidx.media3.exoplayer.offline.Download.STATE_RESTARTING

private fun entryBucketOrder(entry: DownloadLibraryEntry): Int = when {
    entry.state == androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING ||
        entry.state == androidx.media3.exoplayer.offline.Download.STATE_RESTARTING -> 0
    entry.state == androidx.media3.exoplayer.offline.Download.STATE_QUEUED -> 1
    entry.isPreparing -> 2
    entry.state == androidx.media3.exoplayer.offline.Download.STATE_FAILED -> 3
    entry.state == androidx.media3.exoplayer.offline.Download.STATE_STOPPED -> 4
    entry.state == androidx.media3.exoplayer.offline.Download.STATE_COMPLETED -> 5
    else -> 6
}

/** Orders active transfers first, then failures/paused, then completed episodes grouped by show. */
fun sortDownloadEntries(entries: List<DownloadLibraryEntry>): List<DownloadLibraryEntry> =
    entries.sortedWith(
        compareBy<DownloadLibraryEntry> { entryBucketOrder(it) }
            .thenBy { it.animeTitle.lowercase(java.util.Locale.ROOT) }
            .thenBy { it.episodeNumber }
    )

/** Formats byte counts into compact human-readable KB / MB / GB strings for download rows. */
fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(java.util.Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(java.util.Locale.US, "%.0f MB", bytes / mb)
        bytes >= kb -> String.format(java.util.Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

/**
 * Resolves a normalized download fraction in `0f..1f` when determinate progress is available,
 * falling back to `bytesDownloaded / contentLength` if [percentDownloaded] is unset, or `null`
 * when progress is still indeterminate.
 */
fun computeDownloadFraction(
    percentDownloaded: Float,
    bytesDownloaded: Long,
    contentLength: Long,
): Float? {
    if (!percentDownloaded.isNaN() && percentDownloaded >= 0f) {
        return (percentDownloaded / 100f).coerceIn(0f, 1f)
    }
    if (bytesDownloaded > 0L && contentLength > 0L) {
        return (bytesDownloaded.toDouble() / contentLength.toDouble()).toFloat().coerceIn(0f, 1f)
    }
    return null
}

/** Navigation badge state for the Library tab (active downloads take priority over failed). */
data class DownloadBadgeState(
    val activeCount: Int = 0,
    val failedCount: Int = 0,
) {
    val badgeCount: Int get() = if (activeCount > 0) activeCount else failedCount
    val isError: Boolean get() = activeCount == 0 && failedCount > 0
}

/** Summarizes active and failed download counts from the current library entries. */
fun computeDownloadBadgeState(entries: List<DownloadLibraryEntry>): DownloadBadgeState {
    var active = 0
    var failed = 0
    for (entry in entries) {
        when {
            entry.isActive -> active++
            entry.isFailed -> failed++
        }
    }
    return DownloadBadgeState(activeCount = active, failedCount = failed)
}
