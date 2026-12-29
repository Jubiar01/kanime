@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.media3.common.util.UnstableApi::class)

package com.kanime.app.ui.screens

import com.kanime.app.data.api.NEXT_EPISODE_LABEL
import com.kanime.app.data.api.withNextEpisode
import androidx.compose.material3.LocalContentColor
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeOutlinedButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.Manifest
import com.kanime.app.ui.player.InlinePlayerSlots
import com.kanime.app.ui.player.InlinePlayerStatus
import com.kanime.app.ui.player.InlinePlayerUiState
import com.kanime.app.ui.player.InlinePlayerViewport
import com.kanime.app.ui.player.InlinePlayerControlsBar
import com.kanime.app.ui.player.KanimeLandscapePlayerScreen
import com.kanime.app.ui.player.KanimeLandscapeUiState
import com.kanime.app.ui.player.KanimePortraitPlayerScreen
import com.kanime.app.ui.player.KanimePlayerUiState
import com.kanime.app.ui.player.LandscapePillOption
import com.kanime.app.ui.player.PlayerEpisodeUiItem
import com.kanime.app.data.api.WatchHistoryStore
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import com.kanime.app.MainActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kanime.app.R
import com.kanime.app.data.api.AniSkipApi
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.EpisodeSkipTimes
import com.kanime.app.data.api.SkipSegment
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.extension.EXT_PREFIX
import com.kanime.app.data.extension.extensionTitleCandidates
import com.kanime.app.data.extension.ExtensionPlaybackHeaders
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.data.plugin.PluginStream
import com.kanime.app.data.plugin.PluginSubtitle
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeDateFormatter
import com.kanime.app.ui.components.EpisodeCountdownChip
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.components.UpcomingEpisodeCountdownCard
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.player.AudioDelayProcessor
import com.kanime.app.ui.player.CaptionBackground
import com.kanime.app.ui.player.CaptionColor
import com.kanime.app.ui.player.CaptionEdgeStyle
import com.kanime.app.ui.player.CaptionFont
import com.kanime.app.ui.player.CaptionPosition
import com.kanime.app.ui.player.CaptionTextSize
import com.kanime.app.ui.player.PlayerAudioSheetContent
import com.kanime.app.ui.player.PlayerAudioNightModeEffect
import com.kanime.app.ui.player.PlayerCountdownModalCard
import com.kanime.app.ui.player.PlayerEnhanceSheetContent
import com.kanime.app.ui.player.PlayerIconButton
import com.kanime.app.ui.player.PlayerModalSheetShell
import com.kanime.app.ui.player.PlayerPictureSheetContent
import com.kanime.app.ui.player.PlayerScrims
import com.kanime.app.ui.player.PlayerSettingsHubSheetContent
import com.kanime.app.ui.player.PlayerSoundBoostEffect
import com.kanime.app.ui.player.SoundBoosterOverlay
import com.kanime.app.ui.player.PlayerSourceSheetContent
import com.kanime.app.ui.player.PlayerSpeedSheetContent
import com.kanime.app.ui.player.PlaybackHold
import com.kanime.app.ui.player.rewindPosition
import com.kanime.app.ui.player.DolbyPassthroughOutputProvider
import com.kanime.app.ui.player.EmbeddedVideoTrack
import com.kanime.app.ui.player.isDolbyAudioMimeType
import com.kanime.app.ui.player.PlayerStreamsSheetContent
import com.kanime.app.ui.player.PlayerSubtitlesSheetContent
import com.kanime.app.ui.player.SecondarySubtitleCue
import com.kanime.app.ui.player.SecondarySubtitleHelper
import com.kanime.app.ui.player.SheetEmbeddedAudioTrack
import com.kanime.app.ui.player.SheetServerAudioOption
import com.kanime.app.ui.player.SubtitleCueSanitizer
import com.kanime.app.ui.player.SubtitleOffsetHelper
import com.kanime.app.ui.player.VideoPictureMode
import com.kanime.app.ui.player.VideoQualityMode
import com.kanime.app.ui.player.VideoQualityOption
import com.kanime.app.ui.player.VideoQualitySelector
import com.kanime.app.ui.player.RecoveryAction
import com.kanime.app.ui.player.ServerRecoveryTracker
import com.kanime.app.ui.player.applyCaptionStyle
import com.kanime.app.ui.player.outlinedCaptionView
import com.kanime.app.ui.player.CAPTION_STROKE_RATIO
import androidx.media3.common.text.CueGroup
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.text.font.Font
import com.kanime.app.ui.player.extractHttpStatusCode
import com.kanime.app.ui.player.isLoopbackStreamUrl
import com.kanime.app.ui.player.planServersToTry
import com.kanime.app.ui.player.selectTransportFallbackCandidate
import com.kanime.app.ui.player.anime.AnimeColorProfile
import com.kanime.app.ui.player.anime.AnimeEnhancementStatus
import com.kanime.app.ui.player.anime.AnimeLiveRenderState
import com.kanime.app.ui.player.anime.AnimeShaderStatusTracker
import com.kanime.app.ui.player.anime.AnimeShaders
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.components.EpisodeSpoilers
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.theme.DevicePerformanceTier
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.liquidHudGlass
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.kanime.app.data.watchtogether.WatchTogetherCommand
import com.kanime.app.data.watchtogether.WatchTogetherController
import com.kanime.app.data.watchtogether.WatchTogetherPhase
import com.kanime.app.data.watchtogether.WatchTogetherTurnConfig
import com.kanime.app.data.watchtogether.WatchTogetherUiState
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceEngine
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceMicPermission
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoicePeerLink
import com.kanime.app.ui.player.VoiceInviteBanner
import com.kanime.app.ui.components.KanimeSnackbarHost
import com.kanime.app.ui.player.WatchTogetherSheetContent
import com.kanime.app.ui.player.WatchTogetherVideoOverlay
import com.kanime.app.ui.player.WatchTogetherVolumeControls
import com.kanime.app.ui.player.videoOverlayState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface StreamResolutionState {
    data class Loading(val message: String) : StreamResolutionState
    data class Success(val stream: PluginStream) : StreamResolutionState
    data class Error(val message: String) : StreamResolutionState
}

internal fun detectSubtitleMimeType(url: String): String {
    val clean = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
    return when {
        clean.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        clean.endsWith(".srt") ||
            url.contains("opensubtitles", ignoreCase = true) ||
            url.contains("strem.io", ignoreCase = true) ||
            url.contains("subencoding-", ignoreCase = true) -> MimeTypes.APPLICATION_SUBRIP
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

internal fun detectStreamMimeType(streamUrl: String, streamType: String?): String? {
    val cleanPath = streamUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
    val looksLikeDirectVideo = cleanPath.endsWith(".mp4") ||
        cleanPath.endsWith(".m4v") ||
        cleanPath.endsWith(".mkv") ||
        cleanPath.endsWith(".webm") ||
        streamUrl.contains("googlevideo.com", ignoreCase = true)
    return when {
        streamType.equals("dash", true) || cleanPath.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
        cleanPath.endsWith(".m3u8") || streamUrl.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
        streamType.equals("mp4", ignoreCase = true) || looksLikeDirectVideo -> MimeTypes.VIDEO_MP4
        streamType.equals("hls", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
        else -> null
    }
}

/**
 * Playback preference order for a plugin's servers: the user's audio type first, then
 * quality-ranked names (1080p/HD-1/HD-2/Vidstream/MegaCloud ahead of lower tiers and kiwi
 * mirrors). Shared by stream resolution and transport-error auto-fallback so both walk the
 * exact same order.
 */
internal fun preferredServerOrder(selectedAudioType: String): Comparator<PluginServer> {
    return compareByDescending<PluginServer> { it.type.equals(selectedAudioType, ignoreCase = true) }
        .thenByDescending { VideoQualitySelector.serverQualityRank(it) }
        .thenByDescending { !it.sourceId.startsWith("kiwi") }
}

/**
 * Picks the next untried server after a transport-level playback failure (bad HTTP status,
 * expired/blocked stream link, refused local proxy port, malformed manifest). Returns null when
 * every known server has already been attempted, so the caller can surface the manual error UI.
 */
internal fun nextTransportFallbackServer(
    availableServers: List<PluginServer>,
    failedSourceIds: Set<String>,
    selectedAudioType: String
): PluginServer? = selectTransportFallbackCandidate(
    availableServers = availableServers,
    failedSourceIds = failedSourceIds,
    selectedAudioType = selectedAudioType
)

/**
 * Session-scoped memory of the last known-good servers & streams per (plugin, anime, episode).
 *
 * The plugin's stream extraction (embed-page scrape) is the slowest step of opening a player, so
 * without this cache every reopen — and every auto-fallback onto an already-good server — walked
 * the whole "Resolving anime → Loading servers → Connecting to X..." chain again even though the
 * server had just worked ("player is always finding a server"). A hit replays the known-good
 * stream instantly; entries expire quickly (stream links are short-lived) and are purged as soon
 * as ExoPlayer reports a transport error, so dead links are always re-extracted fresh.
 */
internal object ResolvedStreamCache {
    private const val ENTRY_TTL_MS = 30L * 60L * 1000L

    private data class CachedServers(val servers: List<PluginServer>, val cachedAtMs: Long)
    private data class CachedStream(val server: PluginServer, val stream: PluginStream, val cachedAtMs: Long)

    private val serversByKey = LinkedHashMap<String, CachedServers>(64, 0.75f, true)
    private val streamsByKey = LinkedHashMap<String, CachedStream>(128, 0.75f, true)

    fun episodeKey(pluginId: String, animeId: String, episodeNumber: Int): String =
        "$pluginId|$animeId|$episodeNumber"

    fun streamKey(episodeKey: String, serverSourceId: String): String =
        "$episodeKey|$serverSourceId"

    @Synchronized
    fun servers(episodeKey: String, nowMs: Long = System.currentTimeMillis()): List<PluginServer>? {
        val entry = serversByKey[episodeKey] ?: return null
        val ttl = if (episodeKey.startsWith(EXT_PREFIX)) 120_000L else ENTRY_TTL_MS
        if (nowMs - entry.cachedAtMs > ttl) {
            serversByKey.remove(episodeKey)
            return null
        }
        return entry.servers
    }

    @Synchronized
    fun putServers(episodeKey: String, servers: List<PluginServer>, nowMs: Long = System.currentTimeMillis()) {
        if (servers.isEmpty()) {
            if (episodeKey.startsWith(EXT_PREFIX)) serversByKey.remove(episodeKey)
            return
        }
        serversByKey[episodeKey] = CachedServers(servers, nowMs)
        if (serversByKey.size > 64) serversByKey.remove(serversByKey.keys.first())
    }

    @Synchronized
    fun stream(streamKey: String, nowMs: Long = System.currentTimeMillis()): Pair<PluginServer, PluginStream>? {
        val entry = streamsByKey[streamKey] ?: return null
        if (nowMs - entry.cachedAtMs > ENTRY_TTL_MS) {
            streamsByKey.remove(streamKey)
            return null
        }
        return entry.server to entry.stream
    }

    @Synchronized
    fun putStream(streamKey: String, server: PluginServer, stream: PluginStream, nowMs: Long = System.currentTimeMillis()) {
        // A relay can change port or lose its session whenever the extension process restarts.
        if (stream.extensionHeaders != null) return
        if (stream.m3u8.isNullOrBlank() && stream.type.equals("iframe", ignoreCase = true)) return
        streamsByKey[streamKey] = CachedStream(server, stream, nowMs)
        if (streamsByKey.size > 128) streamsByKey.remove(streamsByKey.keys.first())
    }

    /** Forgets a server's cached stream, e.g. when ExoPlayer reports its link as dead. */
    @Synchronized
    fun purgeStream(streamKey: String) {
        streamsByKey.remove(streamKey)
    }

    @Synchronized
    fun clear() {
        serversByKey.clear()
        streamsByKey.clear()
    }
}

internal fun parseDurationMinutes(raw: String): Int {
    if (raw.isBlank()) return 0
    val hrMatch = Regex("""(\d+)\s*(?:hr|h)\b""", RegexOption.IGNORE_CASE).find(raw)
    val minMatch = Regex("""(\d+)\s*(?:min|m)\b""", RegexOption.IGNORE_CASE).find(raw)
    if (hrMatch != null || minMatch != null) {
        val hrs = hrMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = minMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return hrs * 60 + mins
    }
    return Regex("""\d+""").find(raw)?.value?.toIntOrNull() ?: 0
}

internal fun filterPlayableSourceSubtitles(subs: List<PluginSubtitle>): List<PluginSubtitle> {
    return subs.filter { sub ->
        val url = sub.url.trim()
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        url.isNotBlank() &&
            !cleanPath.endsWith(".m3u8") &&
            !url.contains("thumbnails", ignoreCase = true) &&
            !url.contains("sprite", ignoreCase = true) &&
            !sub.lang.contains("thumbnail", ignoreCase = true) &&
            !sub.lang.contains("chapter", ignoreCase = true) &&
            !sub.lang.contains("unknown", ignoreCase = true)
    }
}

internal fun needsLocalSubtitlePreparation(
    sub: PluginSubtitle,
    isTargetTrack: Boolean,
    offsetMs: Long,
    scale: Double
): Boolean {
    val cleanPath = sub.url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
    if (cleanPath.endsWith(".m3u8")) return false
    if ((offsetMs != 0L || scale != 1.0) && isTargetTrack) return true
    if (cleanPath.endsWith(".ass") || cleanPath.endsWith(".ssa")) return true
    // The active SRT/VTT track is always rewritten locally so overlapping cues are split/stacked
    // instead of being drawn on top of each other by ExoPlayer's SubtitleView.
    return isTargetTrack
}

internal fun formatShortSubtitleLabel(rawLabel: String): String {
    val cleaned = rawLabel.trim()
        .removeSuffix(" (OpenSubtitles)")
        .removeSuffix("(OpenSubtitles)")
        .trim()
    val base = cleaned.substringBefore(" · ").substringBefore(" (").substringBefore(" [").trim()
    val dotTag = cleaned.substringAfter(" · ", "").trim()
    if (dotTag.isNotBlank()) {
        return "$base · $dotTag".take(26)
    }
    val paren = cleaned.substringAfter("(", "").substringBeforeLast(")", "").trim()
    if (paren.isNotBlank()) {
        val compactTag = when {
            paren.contains("Signs", ignoreCase = true) -> "Signs & Songs"
            paren.contains("Dubtitle", ignoreCase = true) -> "Dubtitle"
            paren.contains("Full", ignoreCase = true) -> "Full"
            else -> paren.replace(Regex("""\[[^\]]*]"""), "").trim()
        }.take(16).trim()
        if (compactTag.isNotBlank() && !compactTag.equals(base, ignoreCase = true)) {
            return "$base · $compactTag"
        }
    }
    return base.ifBlank { rawLabel.trim() }
}

/**
 * Short label for the subtitle chip: the active language ("English") instead of a generic
 * "Subtitles", or "Off". Variant tags ("· Signs & Songs") are dropped; the chip stays compact and
 * the full label remains in the Subtitles sheet.
 */
internal fun subtitleChipLabel(enabled: Boolean, selectedTrack: String): String {
    if (!enabled || selectedTrack.isBlank() || selectedTrack.equals("Off", ignoreCase = true)) return "Off"
    val language = formatShortSubtitleLabel(selectedTrack).substringBefore(" · ").trim()
    return language.ifBlank { "Subtitles" }
}

internal fun subtitleLanguageCode(label: String, explicitLangCode: String? = null): String {
    val rawCode = explicitLangCode?.trim()?.lowercase(Locale.ROOT).orEmpty()
    val baseLabel = label.trim()
        .substringBefore(" ·")
        .substringBefore(" (")
        .substringBefore(" [")
        .trim()
        .lowercase(Locale.ROOT)
    val l = rawCode.ifBlank { baseLabel }
    return when {
        l == "en" || l == "eng" || l.startsWith("english") -> "en"
        l == "es" || l == "spa" || l.startsWith("spanish") -> "es"
        l == "pt" || l == "por" || l == "pob" || l == "pb" || l == "pt-br" || l.startsWith("portuguese") -> "pt"
        l == "fr" || l == "fre" || l == "fra" || l.startsWith("french") -> "fr"
        l == "id" || l == "ind" || l == "in" || l.startsWith("indonesian") -> "id"
        l == "ms" || l == "msa" || l == "may" || l.startsWith("malay") -> "ms"
        l == "de" || l == "deu" || l == "ger" || l.startsWith("german") -> "de"
        l == "it" || l == "ita" || l.startsWith("italian") -> "it"
        l == "ar" || l == "ara" || l.startsWith("arabic") -> "ar"
        l == "ja" || l == "jpn" || l == "jap" || l.startsWith("japanese") -> "ja"
        l == "ko" || l == "kor" || l.startsWith("korean") -> "ko"
        l == "zh" || l == "zho" || l == "chi" || l == "zht" || l.startsWith("chinese") -> "zh"
        l == "vi" || l == "vie" || l.startsWith("vietnamese") -> "vi"
        l == "th" || l == "tha" || l.startsWith("thai") -> "th"
        l == "ru" || l == "rus" || l.startsWith("russian") -> "ru"
        l == "tr" || l == "tur" || l.startsWith("turkish") -> "tr"
        l == "pl" || l == "pol" || l.startsWith("polish") -> "pl"
        l == "nl" || l == "nld" || l == "dut" || l.startsWith("dutch") -> "nl"
        l == "tl" || l == "tgl" || l == "fil" || l.startsWith("filipino") || l.startsWith("tagalog") -> "tl"
        l == "ro" || l == "ron" || l == "rum" || l.startsWith("romanian") -> "ro"
        l == "fi" || l == "fin" || l.startsWith("finnish") -> "fi"
        l == "fa" || l == "per" || l == "fas" || l.startsWith("persian") || l.startsWith("farsi") -> "fa"
        l == "bn" || l == "ben" || l.startsWith("bengali") -> "bn"
        l == "el" || l == "ell" || l == "gre" || l.startsWith("greek") -> "el"
        l == "ca" || l == "cat" || l.startsWith("catalan") -> "ca"
        l == "hu" || l == "hun" || l.startsWith("hungarian") -> "hu"
        l == "cs" || l == "ces" || l == "cze" || l.startsWith("czech") -> "cs"
        l == "sv" || l == "swe" || l.startsWith("swedish") -> "sv"
        l == "da" || l == "dan" || l.startsWith("danish") -> "da"
        l == "no" || l == "nor" || l.startsWith("norwegian") -> "no"
        l == "he" || l == "heb" || l.startsWith("hebrew") -> "he"
        l == "uk" || l == "ukr" || l.startsWith("ukrainian") -> "uk"
        l == "hi" || l == "hin" || l.startsWith("hindi") -> "hi"
        l == "hr" || l == "hrv" || l.startsWith("croatian") -> "hr"
        l == "sr" || l == "srp" || l.startsWith("serbian") -> "sr"
        l == "bg" || l == "bul" || l.startsWith("bulgarian") -> "bg"
        l == "sk" || l == "slk" || l == "slo" || l.startsWith("slovak") -> "sk"
        else -> l.take(3).ifBlank { "en" }
    }
}

internal fun pickPreferredSubtitleLabel(
    externalSubtitles: List<PluginSubtitle>,
    embeddedLabels: List<String>
): String? {
    return externalSubtitles.firstOrNull { it.isDefault }?.lang
        ?: externalSubtitles.firstOrNull { subtitleLanguageCode(it.lang, it.langCode) == "en" }?.lang
        ?: externalSubtitles.firstOrNull()?.lang
        ?: embeddedLabels.firstOrNull { it.contains("English", ignoreCase = true) }
        ?: embeddedLabels.firstOrNull()
}
