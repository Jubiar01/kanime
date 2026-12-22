package com.kanime.app.ui.player

import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import com.kanime.app.data.plugin.PluginServer
import java.util.Locale

internal enum class VideoQualityMode {
    DEFAULT_1080P,
    AUTO_MAX,
    MANUAL
}

internal data class EmbeddedVideoTrack(
    val key: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val shortLabel: String,
    val detailLabel: String,
    val isSelected: Boolean,
    val trackGroup: TrackGroup
)

internal data class VideoQualityOption(
    val key: String,
    val shortLabel: String,
    val detailLabel: String,
    val isSelected: Boolean
)

internal object VideoQualitySelector {
    const val DEFAULT_TARGET_HEIGHT = 1080
    const val DEFAULT_MAX_VIDEO_WIDTH = 2048
    const val DEFAULT_MAX_VIDEO_HEIGHT = 1088
    const val MAX_UHD_VIDEO_WIDTH = 4096
    const val MAX_UHD_VIDEO_HEIGHT = 2160
    const val DEFAULT_MAX_VIDEO_BITRATE = Int.MAX_VALUE
    const val DEFAULT_INITIAL_BITRATE_ESTIMATE_BPS = 12_000_000L

    fun formatResolutionShortLabel(width: Int, height: Int): String = when {
        height >= 2160 || width >= 3800 -> "2160p"
        height >= 1440 || width >= 2500 -> "1440p"
        height >= 1080 || width >= 1900 -> "1080p"
        height >= 720 || width >= 1200 -> "720p"
        height > 0 -> "${height}p"
        width > 0 -> "${width}w"
        else -> "Auto"
    }

    fun formatResolutionDetailLabel(width: Int, height: Int, bitrate: Int): String {
        val dims = if (width > 0 && height > 0) "${width}x${height}" else ""
        val tierTag = when {
            height >= 2160 || width >= 3800 -> "4K UHD"
            height >= 1440 || width >= 2500 -> "QHD"
            height >= 1080 || width >= 1900 -> "Full HD"
            height >= 720 || width >= 1200 -> "HD"
            else -> ""
        }
        val mbps = if (bitrate > 0) String.format(Locale.US, "%.1f Mbps", bitrate / 1_000_000.0) else ""
        return listOf(dims, tierTag, mbps).filter { it.isNotBlank() }.joinToString(" • ")
    }

    fun resolveMaxVideoConstraints(
        mode: VideoQualityMode,
        manualWidth: Int = 0,
        manualHeight: Int = 0
    ): Pair<Int, Int> = when (mode) {
        VideoQualityMode.DEFAULT_1080P -> DEFAULT_MAX_VIDEO_WIDTH to DEFAULT_MAX_VIDEO_HEIGHT
        VideoQualityMode.AUTO_MAX -> MAX_UHD_VIDEO_WIDTH to MAX_UHD_VIDEO_HEIGHT
        VideoQualityMode.MANUAL ->
            maxOf(MAX_UHD_VIDEO_WIDTH, manualWidth) to maxOf(MAX_UHD_VIDEO_HEIGHT, manualHeight)
    }

    fun streamHeight(name: String): Int? =
        Regex("""(?i)\b(2160|1440|1080|720|576|480|360|240)p""").find(name)?.groupValues?.get(1)?.toInt()
            ?: 2160.takeIf { Regex("""(?i)\b(4k|uhd)\b""").containsMatchIn(name) }

    fun qualityTitle(height: Int): String = when {
        height >= 2160 -> "4K (2160p)"
        height >= 1440 -> "2K (1440p)"
        height >= 1080 -> "Full HD (1080p)"
        height >= 720 -> "HD (720p)"
        else -> "${height}p"
    }

    fun shortServerLabel(name: String): String {
        val height = streamHeight(name) ?: return name
        val host = name.substringBefore(" · ").takeIf { it != name && streamHeight(it) == null }
        return listOfNotNull("${height}p", host?.take(16)).joinToString(" · ")
    }

    fun resolveQualityChipLabel(
        activeVideoShortLabel: String?,
        selectedServerName: String?
    ): String = when {
        !activeVideoShortLabel.isNullOrBlank() -> activeVideoShortLabel
        !selectedServerName.isNullOrBlank() -> shortServerLabel(selectedServerName)
        else -> "1080p"
    }

    /**
     * Ranks server candidates so 1080p / adaptive multi-quality streams play by default,
     * while 1440p and 2160p discrete servers follow closely ahead of 720p and below.
     */
    fun serverQualityRank(srv: PluginServer): Int = serverQualityRank(srv.name, srv.sourceId)

    fun serverQualityRank(name: String, sourceId: String): Int {
        val nameLower = name.lowercase(Locale.ROOT)
        val sourceLower = sourceId.lowercase(Locale.ROOT)
        val explicitLower = "$nameLower ${extractExplicitResolutionTokens(sourceLower)}"

        if (nameLower.contains("settlar") && nameLower.contains("softsub")) return 108
        if (Regex("""\b360p?\b|::360""").containsMatchIn(explicitLower)) return 30
        if (nameLower.contains("kiwi") || sourceLower.startsWith("kiwi::")) return 45
        if (Regex("""\b480p?\b|\bsd\b|::480""").containsMatchIn(explicitLower)) return 50
        if (Regex("""\b720p?\b|::720""").containsMatchIn(explicitLower)) return 68
        if (Regex("""\b1080p?\b|::1080|full\s*hd|\bfhd\b""").containsMatchIn(explicitLower)) return 100
        if (Regex("""\b1440p?\b|::1440|\bqhd\b|\b2k\b""").containsMatchIn(explicitLower)) return 95
        if (Regex("""\b(2160p?|4k|uhd)\b|::2160""").containsMatchIn(explicitLower)) return 92

        return when {
            nameLower.contains("vidstream") || nameLower.contains("megacloud") ||
                nameLower.contains("hd-2") || nameLower.contains("hd-1") ||
                nameLower.contains("animeheaven") -> 88
            nameLower.contains("settlar") || nameLower.contains("(beta)") ||
                sourceLower.startsWith("beta|") -> 84
            nameLower.contains("ok.ru") || sourceLower.startsWith("okru::") ||
                nameLower.contains("google drive") || sourceLower.startsWith("gdrive::") ||
                nameLower.contains("archive") || nameLower.contains("blogger") -> 78
            else -> 72
        }
    }

    private fun extractExplicitResolutionTokens(sourceLower: String): String {
        return Regex("""::(2160|1440|1080|720|480|360)|\b(2160p|1440p|1080p|720p|480p|360p|4k)\b""")
            .findAll(sourceLower)
            .joinToString(" ") { it.value }
    }

    fun extractEmbeddedVideoTracks(tracks: Tracks): List<EmbeddedVideoTrack> {
        val candidates = mutableListOf<EmbeddedVideoTrack>()
        tracks.groups.forEachIndexed { groupIdx, group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            val mediaGroup = group.mediaTrackGroup
            for (trackIdx in 0 until mediaGroup.length) {
                if (!group.isTrackSupported(trackIdx)) continue
                val fmt = mediaGroup.getFormat(trackIdx)
                val h = fmt.height.coerceAtLeast(0)
                val w = fmt.width.coerceAtLeast(0)
                if (h <= 0 && w <= 0) continue
                val shortLabel = formatResolutionShortLabel(w, h)
                val bitrate = fmt.bitrate.coerceAtLeast(0)
                candidates.add(
                    EmbeddedVideoTrack(
                        key = "${groupIdx}_${trackIdx}_${h}_$bitrate",
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        width = w,
                        height = h,
                        bitrate = bitrate,
                        shortLabel = shortLabel,
                        detailLabel = formatResolutionDetailLabel(w, h, bitrate),
                        isSelected = group.isTrackSelected(trackIdx),
                        trackGroup = mediaGroup,
                    )
                )
            }
        }
        return candidates
            .sortedWith(
                compareByDescending<EmbeddedVideoTrack> { it.height }
                    .thenByDescending { it.width }
                    .thenByDescending { it.bitrate }
                    .thenByDescending { it.isSelected }
            )
            .distinctBy { it.shortLabel }
    }
}
