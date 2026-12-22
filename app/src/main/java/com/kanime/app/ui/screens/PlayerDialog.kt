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

private fun buildRoutedMediaDataSourceFactory(
    context: Context,
    streamReferer: String?,
    extensionHeaders: ExtensionPlaybackHeaders?
): DataSource.Factory {
    val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36"
    val streamHttpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(ua)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(20000)
        .setReadTimeoutMs(45000)
        .setDefaultRequestProperties(
            mapOf(
                "Referer" to (streamReferer ?: "https://anikototv.bz/"),
                "Origin" to (streamReferer?.trimEnd('/') ?: "https://anikototv.bz")
            )
        )
    val cleanSubHttpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(ua)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(12000)
        .setReadTimeoutMs(12000)
    val streamDataFactory = DefaultDataSource.Factory(context, extensionHeaders?.factory() ?: streamHttpFactory)
    val cleanDataFactory = DefaultDataSource.Factory(context, cleanSubHttpFactory)

    return DataSource.Factory {
        val streamDs = streamDataFactory.createDataSource()
        val cleanDs = cleanDataFactory.createDataSource()
        object : DataSource {
            private var activeDs: DataSource = streamDs

            override fun addTransferListener(transferListener: TransferListener) {
                streamDs.addTransferListener(transferListener)
                cleanDs.addTransferListener(transferListener)
            }

            override fun open(dataSpec: DataSpec): Long {
                val url = dataSpec.uri.toString()
                val scheme = dataSpec.uri.scheme?.lowercase(Locale.ROOT)
                activeDs = if (scheme == "http" || scheme == "https") {
                    if (SubtitleOffsetHelper.shouldAttachStreamReferer(url)) streamDs else cleanDs
                } else {
                    streamDs
                }
                return activeDs.open(dataSpec)
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                activeDs.read(buffer, offset, length)

            override fun getUri(): Uri? = activeDs.uri

            override fun getResponseHeaders(): Map<String, List<String>> = activeDs.responseHeaders

            override fun close() {
                activeDs.close()
            }
        }
    }
}

private fun applySubtitleTrackSelection(
    exoPlayer: ExoPlayer,
    enabled: Boolean,
    selectedTrackLabel: String
) {
    val builder = exoPlayer.trackSelectionParameters.buildUpon()
        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
    if (!enabled || selectedTrackLabel == "Off") {
        builder
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .setIgnoredTextSelectionFlags(
                C.SELECTION_FLAG_FORCED or C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_AUTOSELECT
            )
    } else {
        builder
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setIgnoredTextSelectionFlags(0)
        val targetLang = subtitleLanguageCode(selectedTrackLabel)
        builder.setPreferredTextLanguage(targetLang)
        builder.setSelectUndeterminedTextLanguage(true)

        var exactMatch: Pair<TrackGroup, Int>? = null
        var fallbackMatch: Pair<TrackGroup, Int>? = null
        var langMatch: Pair<TrackGroup, Int>? = null
        for (group in exoPlayer.currentTracks.groups) {
            if (group.type == C.TRACK_TYPE_TEXT) {
                val trackGroup = group.mediaTrackGroup
                for (i in 0 until trackGroup.length) {
                    val format = trackGroup.getFormat(i)
                    val label = format.label ?: format.language ?: "Embedded Subtitles"
                    if (label.equals(selectedTrackLabel, ignoreCase = true)) {
                        exactMatch = trackGroup to i
                        break
                    }
                    if (fallbackMatch == null && (
                            (selectedTrackLabel.length >= 3 && label.contains(selectedTrackLabel, ignoreCase = true)) ||
                                selectedTrackLabel.equals("Embedded Subtitles", ignoreCase = true)
                            )
                    ) {
                        fallbackMatch = trackGroup to i
                    }
                    if (langMatch == null && format.language != null &&
                        subtitleLanguageCode(format.language.orEmpty(), format.language) == targetLang
                    ) {
                        langMatch = trackGroup to i
                    }
                }
                if (exactMatch != null) break
            }
        }
        (exactMatch ?: fallbackMatch ?: langMatch)?.let { (tg, idx) ->
            builder.setOverrideForType(TrackSelectionOverride(tg, idx))
        }
    }
    val nextParams = builder.build()
    if (nextParams != exoPlayer.trackSelectionParameters) {
        exoPlayer.trackSelectionParameters = nextParams
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private const val ACTION_PIP_CONTROL = "com.kanime.app.PIP_CONTROL"
private const val EXTRA_PIP_COMMAND = "pip_command"
private const val PIP_CMD_PLAY_PAUSE = 1
private const val PIP_CMD_REWIND = 2
private const val PIP_CMD_FORWARD = 3

@androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
private fun buildPipParams(
    context: Context,
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    autoEnter: Boolean
): PictureInPictureParams {
    val ratio = if (videoWidth > 0 && videoHeight > 0) {
        val aspect = videoWidth.toFloat() / videoHeight.toFloat()
        // Android PiP requires aspect ratio between 0.418410 and 2.390000
        if (aspect in 0.42f..2.38f) Rational(videoWidth, videoHeight) else Rational(16, 9)
    } else {
        Rational(16, 9)
    }

    fun makeAction(cmd: Int, iconRes: Int, title: String): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL)
            .setPackage(context.packageName)
            .putExtra(EXTRA_PIP_COMMAND, cmd)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            cmd,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(
            AndroidIcon.createWithResource(context, iconRes),
            title,
            title,
            pendingIntent
        )
    }

    val actions = listOf(
        makeAction(PIP_CMD_REWIND, android.R.drawable.ic_media_rew, "Rewind 10s"),
        makeAction(
            PIP_CMD_PLAY_PAUSE,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (isPlaying) "Pause" else "Play"
        ),
        makeAction(PIP_CMD_FORWARD, android.R.drawable.ic_media_ff, "Forward 10s")
    )

    val builder = PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
        .setActions(actions)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        builder.setAutoEnterEnabled(autoEnter)
        builder.setSeamlessResizeEnabled(true)
    }

    return builder.build()
}

@Suppress("DEPRECATION")
@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerDialog(
    anime: Anime,
    episode: Episode,
    initialPositionMs: Long = 0L,
    autoPlayNext: Boolean = true,
    isInPipMode: Boolean = false,
    onToggleAutoPlayNext: ((Boolean) -> Unit)? = null,
    onSaveProgress: ((positionMs: Long, durationMs: Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    onNextEpisode: (() -> Unit)? = null,
    onPreviousEpisode: (() -> Unit)? = null,
    onSelectEpisode: ((Episode) -> Unit)? = null
) {
    var localFullscreen by remember { mutableStateOf(false) }
    PlayerSessionHost(
        anime = anime,
        episode = episode,
        initialPositionMs = initialPositionMs,
        isFullscreen = localFullscreen,
        appDarkTheme = true,
        dynamicColor = ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle().value,
        autoPlayNext = autoPlayNext,
        isInPipMode = isInPipMode,
        canRenderInlineInDetail = false,
        onSetFullscreen = { localFullscreen = it },
        onToggleAutoPlayNext = onToggleAutoPlayNext,
        onSaveProgress = onSaveProgress,
        onDismiss = onDismiss,
        onNextEpisode = onNextEpisode,
        onPreviousEpisode = onPreviousEpisode,
        onSelectEpisode = onSelectEpisode,
        content = {}
    )
}

private class HeldPlayback(val direction: PlaybackHold, val player: ExoPlayer) {
    val wasPlaying = player.playWhenReady
    val startMs = player.currentPosition.coerceAtLeast(0L)
    private val startedAt = SystemClock.elapsedRealtime()

    fun rewindTarget() = rewindPosition(startMs, SystemClock.elapsedRealtime() - startedAt)
}

@Stable
private class PlayerPlaybackBridge {
    var activeExoPlayer by mutableStateOf<ExoPlayer?>(null)
    var measuredVideoAspectRatio by mutableFloatStateOf(16f / 9f)
    var bufferedPositionMsProvider: () -> Long = { 0L }
    var playOrResume: () -> Unit = {}
    var pause: () -> Unit = {}
    var seekTo: (Long) -> Unit = {}
    var doubleTapSeek: (Int) -> Unit = {}
    var skipSegment: (SkipSegment) -> Unit = {}
    var enterPip: () -> Unit = {}
}

@Suppress("DEPRECATION")
@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerSessionHost(
    anime: Anime,
    episode: Episode,
    initialPositionMs: Long = 0L,
    isFullscreen: Boolean = false,
    appDarkTheme: Boolean = true,
    dynamicColor: Boolean = ThemePreferences.DEFAULT_DYNAMIC_COLOR,
    autoPlayNext: Boolean = true,
    isInPipMode: Boolean = false,
    canRenderInlineInDetail: Boolean = true,
    onSetFullscreen: (Boolean) -> Unit = {},
    onToggleAutoPlayNext: ((Boolean) -> Unit)? = null,
    onSaveProgress: ((positionMs: Long, durationMs: Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    onNextEpisode: (() -> Unit)? = null,
    onPreviousEpisode: (() -> Unit)? = null,
    onSelectEpisode: ((Episode) -> Unit)? = null,
    watchTogetherController: WatchTogetherController? = null,
    onWatchTogetherSwitchEpisode: ((animeId: String, episodeNumber: Int, positionMs: Long) -> Unit)? = null,
    snackbarHostState: SnackbarHostState? = null,
    onOpenHistory: (() -> Unit)? = null,
    content: @Composable (InlinePlayerSlots?) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val effectiveInPip = isInPipMode || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity?.isInPictureInPictureMode == true)
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isTabletDevice = configuration.smallestScreenWidthDp >= 600
    val isFullscreenMode = !effectiveInPip && isFullscreen
    val shouldRenderInline = !effectiveInPip && !isFullscreenMode && canRenderInlineInDetail

    val allPlugins by PluginManager.sources.collectAsStateWithLifecycle()
    val availablePlugins = remember(allPlugins) { allPlugins.filter { it.isVideoPlugin } }
    val activeSourceId by PluginManager.activeSourceId.collectAsStateWithLifecycle()

    val rememberAnimePrefs by CatalogConfig.rememberAnimePrefsFlow.collectAsStateWithLifecycle()
    val savedAnimePrefs = remember(anime.id) {
        if (CatalogConfig.rememberAnimePrefs) AnimePlaybackPrefsStore.get(anime.id) else null
    }

    var resolutionState by remember(anime.id, episode.episodeNumber) {
        mutableStateOf<StreamResolutionState>(StreamResolutionState.Loading("Loading episode ${episode.episodeNumber}..."))
    }
    // Non-null while the player is serving a completed offline download.
    var playingOfflineDownload by remember(anime.id, episode.episodeNumber) { mutableStateOf<Download?>(null) }
    var availableServers by remember(anime.id, episode.episodeNumber, activeSourceId) {
        mutableStateOf<List<PluginServer>>(emptyList())
    }
    var selectedServer by remember(anime.id, episode.episodeNumber, activeSourceId) {
        mutableStateOf<PluginServer?>(null)
    }
    var autoSelectStream by remember(anime.id, activeSourceId) { mutableStateOf(true) }
    var preferredManualServerName by remember(anime.id, activeSourceId) { mutableStateOf<String?>(null) }
    val serverRecoveryTracker = remember(anime.id, episode.episodeNumber, activeSourceId) { ServerRecoveryTracker() }
    // Servers whose stream already died with a transport error in ExoPlayer (bad HTTP status,
    // dead/expired link, refused proxy port). Kept so automatic fallback walks forward instead
    // of looping between the same dead servers; cleared on a fresh full resolve or healthy play.
    var transportFailedSourceIds by remember(anime.id, episode.episodeNumber, activeSourceId) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var selectedAudioType by remember(anime.id) { mutableStateOf(savedAnimePrefs?.audioType ?: "sub") } // e.g. "sub", "dub", "raw", "id"
    var embeddedAudioTracks by remember { mutableStateOf<List<EmbeddedAudioTrack>>(emptyList()) }
    var selectedEmbeddedAudioKey by remember { mutableStateOf<String?>(null) }
    var pendingAudioTrackSelection by remember { mutableStateOf<EmbeddedAudioTrack?>(null) }
    var embeddedVideoTracks by remember { mutableStateOf<List<EmbeddedVideoTrack>>(emptyList()) }
    var selectedVideoTrackKey by remember { mutableStateOf<String?>(null) }
    var pendingVideoTrackSelection by remember { mutableStateOf<EmbeddedVideoTrack?>(null) }
    var preferredManualVideoHeight by remember { mutableStateOf<Int?>(null) }
    var videoQualityMode by remember { mutableStateOf(VideoQualityMode.DEFAULT_1080P) }
    var videoTrackSelectionNonce by remember { mutableIntStateOf(0) }
    var pendingAudioResumePosMs by remember(anime.id, episode.episodeNumber) { mutableLongStateOf(0L) }

    // Bottom sheets state
    var showStreamsSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showSoundBooster by remember { mutableStateOf(false) }
    var showEnhanceSheet by remember { mutableStateOf(false) }
    var showPictureSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCountdownSheet by remember { mutableStateOf(false) }
    var showWatchTogetherSheet by remember { mutableStateOf(false) }
    var showPlaybackSettingsModal by remember { mutableStateOf(false) }

    val wtController = watchTogetherController
    val fallbackWtState = remember { MutableStateFlow(WatchTogetherUiState()) }
    // Only playback-relevant changes should recompose the player. Sheets and overlays
    // read the live snapshot in their own composition scopes.
    val wtSnapshot = (wtController?.state ?: fallbackWtState).collectAsStateWithLifecycle()
    val latestWtState by wtSnapshot
    val wtOverlay by remember(wtSnapshot) { derivedStateOf { wtSnapshot.value.videoOverlayState() } }
    val wtActive by remember(wtSnapshot) { derivedStateOf { wtSnapshot.value.isSessionActive } }
    val wtHost by remember(wtSnapshot) { derivedStateOf { wtSnapshot.value.isHost } }
    val wtSummary by remember(wtSnapshot) {
        derivedStateOf { wtSnapshot.value.activeRoom?.let { it.code to it.members.size } }
    }
    val wtInvite by remember(wtSnapshot) { derivedStateOf { wtSnapshot.value.voiceInvite } }
    val wtVoiceActive by remember(wtSnapshot) {
        derivedStateOf {
            wtSnapshot.value.voice.peers.values.any { it.link != WatchTogetherVoicePeerLink.UNAVAILABLE }
        }
    }
    val reducePartyMotion = LocalReducedMotion.current
    val lowPowerDevice = LocalLowPowerDevice.current

    // --- Watch Together v1.5: voice engine + mic permission + result toasts -----------------
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        wtController?.onMicPermissionResult(granted)
    }
    fun connectPartyAudio() {
        val controller = wtController ?: return
        controller.connectAudio()
        if (controller.voiceCoordinator.state.value.micPermission == WatchTogetherVoiceMicPermission.REQUESTING) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // Attach the platform voice engine once a Context is available; TURN config rides the
    // room-joined envelope and is applied at connect time.
    LaunchedEffect(wtController, lowPowerDevice) {
        val controller = wtController ?: return@LaunchedEffect
        controller.attachVoiceEngineFactory { localMemberId ->
            val engine = WatchTogetherVoiceEngine(
                lowPowerDevice = lowPowerDevice,
                listenOnly = controller.voiceCoordinator.state.value.listenOnly,
                appContext = context.applicationContext,
                localMemberId = localMemberId,
                sendSignal = { to, signalJson ->
                    controller.session.sendVoiceSignal(to, signalJson)
                },
                listener = controller.voiceCoordinator,
            )
            val turn: WatchTogetherTurnConfig? = controller.session.turnConfig.value
            engine.configureTurn(
                urls = turn?.urls ?: emptyList(),
                username = turn?.username ?: "",
                credential = turn?.credential ?: "",
            )
            engine
        }
    }
    // Episode-request outcomes surface via the existing in-player snackbar/toast
    // (collector lives below, after aspectRatioToastMessage is declared).
    var isUserScrubbing by remember { mutableStateOf(false) }
    var wtNudgedSpeed by remember { mutableStateOf<Float?>(null) }
    val latestOnWatchTogetherSwitchEpisode by rememberUpdatedState(onWatchTogetherSwitchEpisode)
    val soundBoostLevel by CatalogConfig.soundBoostLevelFlow.collectAsStateWithLifecycle()
    var soundBoostUnavailable by remember { mutableStateOf(false) }
    val nightModeAudio by CatalogConfig.nightModeAudioFlow.collectAsStateWithLifecycle()
    var nightModeUnavailable by remember { mutableStateOf(false) }
    var audioDelayMs by remember(anime.id, episode.episodeNumber) { mutableIntStateOf(0) }
    val audioDelayProcessor = remember(context) { AudioDelayProcessor() }
    LaunchedEffect(audioDelayMs) {
        audioDelayProcessor.setOffsetMs(audioDelayMs)
    }

    val activeAudioShortLabel = remember(embeddedAudioTracks, selectedEmbeddedAudioKey, selectedAudioType) {
        val activeEmbedded = embeddedAudioTracks.firstOrNull { it.key == selectedEmbeddedAudioKey }
            ?: embeddedAudioTracks.firstOrNull { it.isSelected }
        activeEmbedded?.shortLanguage ?: audioTypeShortLanguage(selectedAudioType)
    }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var selectedSubtitleTrack by remember(anime.id) { mutableStateOf(savedAnimePrefs?.subtitleTrack ?: "English [CC]") }
    var secondarySubtitleTrack by remember(anime.id) { mutableStateOf<String?>(null) }
    var secondaryCues by remember(anime.id, episode.episodeNumber, secondarySubtitleTrack) {
        mutableStateOf<List<SecondarySubtitleCue>>(emptyList())
    }
    var embeddedTextTrackLabels by remember(anime.id, episode.episodeNumber) { mutableStateOf<List<String>>(emptyList()) }
    val latestSubtitlesEnabled by rememberUpdatedState(subtitlesEnabled)
    val latestSelectedSubtitleTrack by rememberUpdatedState(selectedSubtitleTrack)
    var useOpenSubtitle by remember { mutableStateOf(PluginManager.isUseOpenSubtitleInPlayer(context)) }
    var openSubtitleTracks by remember(anime.id, episode.episodeNumber) { mutableStateOf<List<PluginSubtitle>>(emptyList()) }
    var isLoadingOpenSubtitles by remember(anime.id, episode.episodeNumber) { mutableStateOf(false) }
    var openSubtitleFetched by remember(anime.id, episode.episodeNumber) { mutableStateOf(false) }
    var subtitleDelayMs by remember(anime.id, episode.episodeNumber) { mutableLongStateOf(0L) }
    var subtitleScale by remember(anime.id, episode.episodeNumber) { mutableDoubleStateOf(1.0) }
    var isAutoSyncing by remember(anime.id, episode.episodeNumber) { mutableStateOf(false) }
    var autoSyncedKey by remember(anime.id, episode.episodeNumber) { mutableStateOf("") }
    val subtitlePluginEntry = remember(allPlugins) { allPlugins.firstOrNull { it.isSubtitlePlugin } }
    val activeSubtitlePlugin = remember(allPlugins) {
        allPlugins.firstOrNull { it.isSubtitlePlugin && it.isInstalled && it.isEnabled }
    }
    var subtitleSheetTab by remember { mutableIntStateOf(0) } // 0 = Tracks, 1 = Style
    val captionStyle by CatalogConfig.captionStyleFlow.collectAsStateWithLifecycle()
    var extensionSearchQuery by remember { mutableStateOf("") }
    var sourceFilterTab by remember { mutableStateOf("Installed") } // "Installed" or "All Plugins"

    val currentActivePlugin = remember(availablePlugins, activeSourceId) {
        availablePlugins.firstOrNull { it.id == activeSourceId } ?: availablePlugins.firstOrNull()
    }
    val activePluginLabel = currentActivePlugin?.name ?: "No Plugin"

    // Persisted Anime4K 2x Upscaler, Line Sharpening, Color Profile & Frame Rate Match settings
    val animeUpscaleEnabled by CatalogConfig.animeUpscaleEnabledFlow.collectAsStateWithLifecycle()
    val lineSharpeningEnabled by CatalogConfig.animeLineSharpeningFlow.collectAsStateWithLifecycle()
    val animeUpscaleQuality by CatalogConfig.animeUpscaleQualityFlow.collectAsStateWithLifecycle()
    val animeSharpenStrength by CatalogConfig.animeSharpenStrengthFlow.collectAsStateWithLifecycle()
    val animeDebandEnabled by CatalogConfig.animeDebandEnabledFlow.collectAsStateWithLifecycle()
    val animeTarget4kEnabled by CatalogConfig.animeTarget4kEnabledFlow.collectAsStateWithLifecycle()
    val animeColorProfile by CatalogConfig.animeColorProfileFlow.collectAsStateWithLifecycle()
    val smoothMotion60Fps by CatalogConfig.smoothMotion60FpsFlow.collectAsStateWithLifecycle()
    val matchDisplayFrameRate by CatalogConfig.matchDisplayFrameRateFlow.collectAsStateWithLifecycle()
    val audioPassthroughEnabled by CatalogConfig.audioPassthroughFlow.collectAsStateWithLifecycle()
    val autoSkipIntroOutro by CatalogConfig.autoSkipIntroOutroFlow.collectAsStateWithLifecycle()
    var splitCompareEnabled by remember { mutableStateOf(false) }
    var splitCompareRatio by remember { mutableFloatStateOf(0.5f) }
    val liveRenderState = remember { AnimeLiveRenderState() }
    LaunchedEffect(animeColorProfile, splitCompareEnabled, splitCompareRatio) {
        liveRenderState.colorProfile = animeColorProfile
        liveRenderState.splitCompareRatio = if (splitCompareEnabled) splitCompareRatio else -1f
    }
    var animeEnhancementStatus by remember { mutableStateOf<AnimeEnhancementStatus?>(null) }
    val activeVideoTrack = remember(embeddedVideoTracks, selectedVideoTrackKey) {
        embeddedVideoTracks.firstOrNull { it.key == selectedVideoTrackKey }
            ?: embeddedVideoTracks.firstOrNull { it.isSelected }
    }
    val activeVideoResolutionLabel = activeVideoTrack?.shortLabel ?: "Auto"
    val isVideoEnhanced = animeUpscaleEnabled || lineSharpeningEnabled ||
        animeColorProfile != AnimeColorProfile.NATURAL || smoothMotion60Fps
    val baseEnhancementLabel = animeEnhancementStatus?.badgeLabel() ?: when {
        animeUpscaleEnabled && lineSharpeningEnabled -> "A4K ${if (animeTarget4kEnabled) "4K" else "2x"} ${animeUpscaleQuality.shortLabel} • SHARP"
        animeUpscaleEnabled -> "A4K ${if (animeTarget4kEnabled) "4K" else "2x"} ${animeUpscaleQuality.shortLabel}"
        lineSharpeningEnabled -> "A4K SHARP"
        animeColorProfile != AnimeColorProfile.NATURAL -> animeColorProfile.label
        else -> null
    }
    val qualityBadgeText = when {
        baseEnhancementLabel != null && smoothMotion60Fps -> "$baseEnhancementLabel • 60fps"
        baseEnhancementLabel != null -> baseEnhancementLabel
        smoothMotion60Fps -> "60fps"
        else -> activeVideoResolutionLabel
    }

    // Dolby bitstream passthrough status for the audio sheet.
    val activeEmbeddedAudioTrack = embeddedAudioTracks.firstOrNull { it.key == selectedEmbeddedAudioKey }
        ?: embeddedAudioTracks.firstOrNull { it.isSelected }
    val activeAudioIsDolby = isDolbyAudioMimeType(activeEmbeddedAudioTrack?.sampleMimeType)
    val deviceSupportsDolbyBitstream = remember {
        runCatching {
            val caps = AudioCapabilities.getCapabilities(context)
            caps.supportsEncoding(C.ENCODING_AC3) ||
                caps.supportsEncoding(C.ENCODING_E_AC3) ||
                caps.supportsEncoding(C.ENCODING_E_AC3_JOC) ||
                caps.supportsEncoding(C.ENCODING_AC4)
        }.getOrDefault(false)
    }

    // Double-tap seek feedback state (-10s left / +10s right, accumulates on rapid taps)
    var doubleTapSeekSide by remember { mutableStateOf<String?>(null) } // "left" or "right"
    var doubleTapSeekSeconds by remember { mutableIntStateOf(0) }
    var doubleTapSeekNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(doubleTapSeekNonce) {
        if (doubleTapSeekNonce > 0) {
            delay(850)
            doubleTapSeekSide = null
            doubleTapSeekSeconds = 0
        }
    }

    // ExoPlayer & Picture / Aspect ratio state
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    // Short debounce so a quick seek does not flash a "Buffering" badge for one frame.
    var showBufferingIndicator by remember { mutableStateOf(false) }
    LaunchedEffect(isBuffering) {
        if (isBuffering) {
            delay(400)
            showBufferingIndicator = true
        } else {
            showBufferingIndicator = false
        }
    }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    val livePositionRef = remember(anime.id, episode.episodeNumber) {
        java.util.concurrent.atomic.AtomicLong(0L)
    }
    val secondarySubtitleClockMs = remember(anime.id, episode.episodeNumber) {
        mutableLongStateOf(0L)
    }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var pictureMode by remember(anime.id) { mutableStateOf(VideoPictureMode.fromName(savedAnimePrefs?.pictureModeName)) }
    var videoZoom by remember { mutableFloatStateOf(1.0f) }
    val resizeMode = pictureMode.exoResizeMode
    val playbackBridge = remember { PlayerPlaybackBridge() }
    var preferredSpeed by remember(anime.id) { mutableFloatStateOf(savedAnimePrefs?.playbackSpeed ?: 1f) }
    var heldPlayback by remember { mutableStateOf<HeldPlayback?>(null) }
    val playbackSpeed by remember(anime.id) {
        derivedStateOf { if (heldPlayback?.direction == PlaybackHold.FORWARD) 2f else preferredSpeed }
    }
    var aspectRatioToastMessage by remember { mutableStateOf<String?>(null) }

    fun endPlaybackHold() {
        val hold = heldPlayback ?: return
        heldPlayback = null
        if (hold.player !== playbackBridge.activeExoPlayer) return
        if (hold.direction == PlaybackHold.REWIND) {
            val target = hold.rewindTarget()
            playbackBridge.seekTo(target)
            if (wtActive && wtHost) wtController?.onLocalSeek(target)
        } else if (wtActive && wtHost) {
            wtController?.onLocalSpeedChanged(preferredSpeed)
        }
        hold.player.playWhenReady = hold.wasPlaying
    }

    fun setPlayerSpeed(speed: Float) {
        endPlaybackHold()
        preferredSpeed = speed
        wtNudgedSpeed = null
        wtController?.onLocalSpeedChanged(speed)
    }

    fun handleSpeedLongPress(direction: PlaybackHold?) {
        if (direction == null) return endPlaybackHold()
        if (heldPlayback != null) return
        if (wtActive && !wtHost) {
            aspectRatioToastMessage = "The host controls playback"
            return
        }
        val player = playbackBridge.activeExoPlayer ?: return
        if (direction == PlaybackHold.REWIND && !player.isCurrentMediaItemSeekable) {
            aspectRatioToastMessage = "This stream doesn't support rewind"
            return
        }
        aspectRatioToastMessage = null
        heldPlayback = HeldPlayback(direction, player)
        if (direction == PlaybackHold.REWIND) {
            player.pause()
        } else {
            if (wtActive) wtController?.onLocalSpeedChanged(2f)
            player.play()
        }
    }

    // Media3 plays forward only. Sample the elapsed time so slow seeks never accumulate drift.
    LaunchedEffect(heldPlayback) {
        val hold = heldPlayback ?: return@LaunchedEffect
        if (hold.direction != PlaybackHold.REWIND) return@LaunchedEffect
        while (heldPlayback === hold && playbackBridge.activeExoPlayer === hold.player) {
            delay(200)
            if (heldPlayback !== hold || playbackBridge.activeExoPlayer !== hold.player) break
            val target = hold.rewindTarget()
            playbackBridge.seekTo(target)
            if (target == 0L) break
        }
    }

    // Episode-request outcomes surface via the existing in-player snackbar/toast.
    LaunchedEffect(wtController) {
        val controller = wtController ?: return@LaunchedEffect
        controller.session.episodeRequestResults.collect { approved ->
            aspectRatioToastMessage = context.getString(
                if (approved) R.string.watch_together_episode_toast_approved
                else R.string.watch_together_episode_toast_dismissed,
            )
        }
    }

    LaunchedEffect(anime.id, rememberAnimePrefs) {
        if (!rememberAnimePrefs) return@LaunchedEffect
        snapshotFlow {
            listOf(selectedAudioType, selectedSubtitleTrack, pictureMode.name, preferredSpeed)
        }
            .drop(1)
            .collect {
                AnimePlaybackPrefsStore.update(
                    animeId = anime.id,
                    audioType = selectedAudioType,
                    subtitleTrack = selectedSubtitleTrack,
                    pictureModeName = pictureMode.name,
                    playbackSpeed = preferredSpeed
                )
            }
    }

    // Reference for PiP action triggered from the Settings bottom sheet
    var enterPipTrigger by remember { mutableStateOf<(() -> Unit)?>(null) }

    val spoilers = LocalEpisodeSpoilers.current
    val formattedEpisodeHeading = if (spoilers.hides(anime.id, episode.episodeNumber)) {
        stringResource(R.string.episode_number, episode.episodeNumber)
    } else {
        remember(episode.episodeNumber, episode.title) { formatEpisodeHeading(episode.episodeNumber, episode.title) }
    }

    var resolvedNextAiring by remember(anime.id, anime.nextAiringEpisode, anime.nextAiringAtSec) {
        val ep = anime.nextAiringEpisode
        val at = anime.nextAiringAtSec
        val nowSec = System.currentTimeMillis() / 1000L
        mutableStateOf(
            if (ep != null && ep > 0 && at != null && at > nowSec) ep to at else null
        )
    }
    var countdownRefreshNonce by remember(anime.id) { mutableIntStateOf(0) }
    LaunchedEffect(anime.id, anime.status, anime.nextAiringAtSec, countdownRefreshNonce) {
        val isOngoing = AnimeDateFormatter.isAiringStatus(anime.status) ||
            AnimeDateFormatter.isUpcomingStatus(anime.status)
        if (!isOngoing) return@LaunchedEffect
        val nowSec = System.currentTimeMillis() / 1000L
        val current = resolvedNextAiring
        if (countdownRefreshNonce > 0 || current == null || current.second <= nowSec) {
            val fresh = runCatching {
                AnimeRepository.refreshNextAiring(
                    anime = anime,
                    forceRefresh = countdownRefreshNonce > 0 || current != null
                )
            }.getOrNull()
            resolvedNextAiring = if (fresh != null && fresh.second > System.currentTimeMillis() / 1000L) {
                fresh
            } else if (fresh == null && countdownRefreshNonce == 0) {
                current?.takeIf { it.second > System.currentTimeMillis() / 1000L }
            } else {
                null
            }
        }
    }

    val playerNextEp = resolvedNextAiring?.first
    val playerNextAtSec = resolvedNextAiring?.second
    val showPlayerCountdown = remember(anime, episode.episodeNumber, playerNextEp, playerNextAtSec) {
        val ep = playerNextEp ?: return@remember false
        val atSec = playerNextAtSec ?: return@remember false
        EpisodeCountdownFormatter.shouldShowPlayerCountdown(
            anime = anime,
            playingEpisodeNumber = episode.episodeNumber,
            nextEpisodeNumber = ep,
            airingAtSec = atSec
        )
    }
    val upcomingMetaEpisode = remember(anime.episodeList, playerNextEp) {
        playerNextEp?.let { num -> anime.episodeList.firstOrNull { it.episodeNumber == num } }
    }
    val upcomingCountdownThumb = remember(upcomingMetaEpisode, anime.bannerUrl, anime.coverUrl) {
        upcomingMetaEpisode?.thumbnail?.takeIf { it.isNotBlank() } ?: anime.bannerUrl.ifBlank { anime.coverUrl }
    }
    val picturePillLabel = remember(pictureMode, videoZoom) {
        val zoomSuffix = if (videoZoom > 1.01f) " ${(videoZoom * 100).toInt()}%" else ""
        "Picture: ${pictureMode.shortLabel}$zoomSuffix"
    }

    // Auto-Play Next Episode & Watch Progress state (reset per episode)
    val autoPlayTriggered = remember(anime.id, episode.episodeNumber) { mutableStateOf(false) }
    val latestAutoPlayNext by rememberUpdatedState(autoPlayNext)
    val latestOnNextEpisode by rememberUpdatedState(onNextEpisode)
    // The outgoing player can save once more after autoplay selects the next episode.
    val progressCallback by key(anime.id, episode.episodeNumber) { rememberUpdatedState(onSaveProgress) }
    val tracker = remember(anime.id, episode.episodeNumber) {
        arrayOfNulls<com.kanime.app.data.stats.PlaybackTracker>(1)
    }
    val listTracker = remember(anime.id, episode.episodeNumber) {
        arrayOfNulls<com.kanime.app.data.anilist.PlaybackCompletion>(1)
    }
    SideEffect {
        tracker[0]?.anime = anime
        listTracker[0]?.anime = anime
    }
    val latestOnSaveProgress: ((Long, Long) -> Unit)? = { position, duration ->
        tracker[0]?.progress(position, duration)
        listTracker[0]?.sample(position, duration)
        progressCallback?.invoke(position, duration)
    }

    LaunchedEffect(wtActive, wtHost) {
        if (!wtActive || wtHost) {
            wtNudgedSpeed = null
        }
    }

    LaunchedEffect(wtActive, anime.id, episode.episodeNumber, resolutionState) {
        if (wtActive && resolutionState !is StreamResolutionState.Success) {
            wtController?.updateLocalPlaybackState(
                animeId = anime.id,
                episodeNumber = episode.episodeNumber,
                positionMs = initialPositionMs.coerceAtLeast(0L),
                isPlaying = false,
                isBuffering = true,
                isUserScrubbing = false,
                playbackSpeed = playbackSpeed,
            )
        }
    }

    // AniSkip Intro / Recap / Outro timestamps matched to the exact stream duration
    var skipTimes by remember(anime.id, episode.episodeNumber) { mutableStateOf(EpisodeSkipTimes()) }
    var activeSkipSegment by remember(anime.id, episode.episodeNumber) {
        mutableStateOf<SkipSegment?>(null)
    }
    LaunchedEffect(skipTimes) {
        val nextSeg = skipTimes.activeSegmentAt(livePositionRef.get())
        if (nextSeg != activeSkipSegment) {
            activeSkipSegment = nextSeg
        }
    }
    var autoSkippedSegmentKeys by remember(anime.id, episode.episodeNumber) { mutableStateOf<Set<String>>(emptySet()) }
    var pendingUndoSkip by remember(anime.id, episode.episodeNumber) { mutableStateOf<Pair<SkipSegment, Long>?>(null) }
    LaunchedEffect(pendingUndoSkip) {
        if (pendingUndoSkip != null) {
            delay(4500L)
            pendingUndoSkip = null
        }
    }

    // Subtitle auto-sync (KOpenSubtitle 1.0.3+)
    fun runSubtitleAutoSync(manual: Boolean) {
        val plugin = activeSubtitlePlugin ?: return
        val track = openSubtitleTracks.firstOrNull { it.lang.equals(selectedSubtitleTrack, ignoreCase = true) }
        if (track == null) {
            if (manual) aspectRatioToastMessage = "Select an OpenSubtitles track first"
            return
        }
        val intro = skipTimes.intro
        val outro = skipTimes.outro
        if (intro == null && outro == null) {
            if (manual) aspectRatioToastMessage = "No intro/outro data for this episode yet"
            return
        }
        if (isAutoSyncing) return
        coroutineScope.launch {
            isAutoSyncing = true
            val res = PluginBridge.analyzeSync(
                context = context,
                url = track.url,
                opStartMs = intro?.startMs ?: 0L,
                opEndMs = intro?.endMs ?: 0L,
                edStartMs = outro?.startMs ?: 0L,
                edEndMs = outro?.endMs ?: 0L,
                authority = plugin.providerAuthority,
                durationMs = durationMs
            )
            isAutoSyncing = false
            if (res == null) {
                if (manual) aspectRatioToastMessage = "Update KOpenSubtitle to 1.0.4 for better auto-sync"
                return@launch
            }
            val usable = res.ok && (res.confidence == "high" || res.confidence == "medium")
            if (!usable) {
                if (manual) aspectRatioToastMessage = "Couldn't auto-sync this subtitle — adjust manually"
                return@launch
            }
            if (res.offsetMs == 0L && res.scale == 1.0) {
                if (manual) aspectRatioToastMessage = "Subtitles are already in sync"
                return@launch
            }
            subtitleScale = res.scale
            subtitleDelayMs = res.offsetMs.coerceIn(-60_000L, 60_000L)
            val sec = subtitleDelayMs / 1000.0
            aspectRatioToastMessage = "Subtitles auto-synced " + String.format(Locale.US, "%+.1fs", sec) +
                (if (res.scale != 1.0) " (fps fix)" else "") +
                (if (res.confidence != "high") " · fine-tune if needed" else "")
        }
    }

    // Marks drawn on the seek bar (recap / intro / outro)
    val seekSegments = remember(skipTimes) {
        listOfNotNull(skipTimes.recap, skipTimes.intro, skipTimes.outro)
            .filter { it.endMs > it.startMs }
            .map { it.startMs..it.endMs }
    }

    // "Sync to line": aligns nearest subtitle cue to current playback position
    fun syncSubtitleToLine() {
        val stream = (resolutionState as? StreamResolutionState.Success)?.stream
        val playableSourceSubs = filterPlayableSourceSubtitles(stream?.subtitles.orEmpty())
        val track = openSubtitleTracks.firstOrNull { it.lang.equals(selectedSubtitleTrack, ignoreCase = true) }
            ?: playableSourceSubs.firstOrNull { it.lang.equals(selectedSubtitleTrack, ignoreCase = true) }
            ?: if (useOpenSubtitle) null else playableSourceSubs.firstOrNull { it.isDefault } ?: playableSourceSubs.firstOrNull()
        if (track == null) {
            aspectRatioToastMessage = "Select an external subtitle track first"
            return
        }
        val tapPositionMs = livePositionRef.get()
        coroutineScope.launch {
            val starts = SubtitleOffsetHelper.loadCueStarts(track.url, stream?.referer)
            if (starts.isEmpty()) {
                aspectRatioToastMessage = "Couldn't read this subtitle file"
                return@launch
            }
            val heardAtMs = (tapPositionMs - 250L).coerceAtLeast(0L)
            val scale = subtitleScale.coerceAtLeast(0.01)
            val currentDelay = subtitleDelayMs
            // O(log N) binary search on monotonically increasing sorted cue start times
            val targetRawMs = ((heardAtMs - currentDelay).toDouble() / scale).toLong()
            var low = 0
            var high = starts.lastIndex
            while (low < high) {
                val mid = (low + high) ushr 1
                if (starts[mid] < targetRawMs) low = mid + 1 else high = mid
            }
            val candidateA = low.coerceIn(0, starts.lastIndex)
            val candidateB = (low - 1).coerceIn(0, starts.lastIndex)
            val distA = kotlin.math.abs(((starts[candidateA] * scale).toLong() + currentDelay) - heardAtMs)
            val distB = kotlin.math.abs(((starts[candidateB] * scale).toLong() + currentDelay) - heardAtMs)
            val bestIndex = if (distA <= distB) candidateA else candidateB
            val bestDistance = minOf(distA, distB)
            if (bestIndex < 0 || bestDistance > 30_000L) {
                aspectRatioToastMessage = "No subtitle line near this moment — try again at a line"
                return@launch
            }
            val newDelay = heardAtMs - (starts[bestIndex] * scale).toLong()
            subtitleDelayMs = newDelay.coerceIn(-60_000L, 60_000L)
            aspectRatioToastMessage = "Subtitles synced " + String.format(Locale.US, "%+.1fs", subtitleDelayMs / 1000.0)
        }
    }

    LaunchedEffect(openSubtitleTracks, selectedSubtitleTrack, skipTimes, useOpenSubtitle) {
        if (!useOpenSubtitle || openSubtitleTracks.isEmpty() || skipTimes.isEmpty) return@LaunchedEffect
        val track = openSubtitleTracks.firstOrNull { it.lang.equals(selectedSubtitleTrack, ignoreCase = true) }
            ?: return@LaunchedEffect
        if (autoSyncedKey == track.url) return@LaunchedEffect
        if (autoSyncedKey.isNotEmpty()) {
            subtitleDelayMs = 0L
            subtitleScale = 1.0
        } else if (subtitleDelayMs != 0L || subtitleScale != 1.0) {
            return@LaunchedEffect
        }
        autoSyncedKey = track.url
        runSubtitleAutoSync(manual = false)
    }

    // Audio & Brightness Gestures
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var brightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.let { if (it < 0f) 0.5f else it } ?: 0.5f
        )
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var gestureType by remember { mutableStateOf<String?>(null) } // "brightness" or "volume"
    var gestureLevel by remember { mutableFloatStateOf(0f) }

    DisposableEffect(activity, isFullscreenMode) {
        fun release() {
            activity?.window?.let { window ->
                window.attributes = window.attributes.apply { screenBrightness = -1f }
            }
        }
        val observer = object : android.database.ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = release()
        }
        context.contentResolver.registerContentObserver(
            android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS),
            false, observer
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
            release()
        }
    }

    // Accumulate fractional movement even when a single pointer event is smaller than a volume step.
    var volumeLevel by remember { mutableFloatStateOf(0f) }

    fun cycleAspectRatio() {
        val next = when (pictureMode) {
            VideoPictureMode.FIT -> VideoPictureMode.COVER
            VideoPictureMode.COVER -> VideoPictureMode.STRETCH
            VideoPictureMode.STRETCH -> VideoPictureMode.CLASSIC_4_3
            VideoPictureMode.CLASSIC_4_3 -> VideoPictureMode.FIT
        }
        pictureMode = next
        if (next == VideoPictureMode.FIT) {
            videoZoom = 1.0f
        }
        aspectRatioToastMessage = next.toastLabel
    }

    LaunchedEffect(aspectRatioToastMessage) {
        if (aspectRatioToastMessage != null) {
            delay(2000)
            aspectRatioToastMessage = null
        }
    }

    // Restore screen orientation & disable auto-PiP when player dialog is dismissed
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            (activity as? MainActivity)?.onUserLeaveHintPipHandler = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    activity?.setPictureInPictureParams(
                        PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(false)
                            .build()
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    LaunchedEffect(isFullscreenMode, isLandscape, effectiveInPip) {
        endPlaybackHold()
        if (isFullscreenMode) {
            isUserScrubbing = false
            gestureType = null
            showControls = true
        }
    }

    // Restart the full timeout on rotation instead of hiding the newly laid out controls.
    LaunchedEffect(
        showControls,
        isLandscape,
        isFullscreenMode,
        isUserScrubbing,
        gestureType,
        heldPlayback,
        isPlaying,
        isControlsLocked,
        showStreamsSheet,
        showSourceSheet,
        showSpeedSheet,
        showSubtitlesSheet,
        showAudioSheet,
        showEnhanceSheet,
        showPictureSheet,
        showSettingsSheet,
        showCountdownSheet,
        showWatchTogetherSheet,
        showPlaybackSettingsModal
    ) {
        if (
            showControls &&
            !isUserScrubbing && gestureType == null && heldPlayback == null &&
            isPlaying &&
            !isControlsLocked &&
            !showStreamsSheet &&
            !showSourceSheet &&
            !showSpeedSheet &&
            !showSubtitlesSheet &&
            !showAudioSheet &&
            !showEnhanceSheet &&
            !showPictureSheet &&
            !showSettingsSheet &&
            !showCountdownSheet &&
            !showWatchTogetherSheet &&
            !showPlaybackSettingsModal
        ) {
            delay(5000)
            showControls = false
        }
    }

    val activeLeasePlugin = currentActivePlugin?.takeIf { it.isInstalled && it.isEnabled }
    LaunchedEffect(activeLeasePlugin?.id, activeLeasePlugin?.providerAuthority, playingOfflineDownload) {
        val authority = activeLeasePlugin?.takeIf { playingOfflineDownload == null }?.providerAuthority.orEmpty()
        PluginBridge.setOwnerLeases(
            context = context,
            owner = PluginBridge.LEASE_OWNER_PLAYER,
            authorities = if (authority.isNotBlank()) setOf(authority) else emptySet(),
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            PluginBridge.releaseOwnerLeasesAsync(PluginBridge.LEASE_OWNER_PLAYER)
        }
    }

    // Resolve stream via the active installed plugin through PluginBridge
    var resolveJob by remember { mutableStateOf<Job?>(null) }
    fun resolveStream(
        serverToUse: PluginServer? = null,
        autoChain: Boolean = false,
        forceFresh: Boolean = false,
    ) {
        resolveJob?.cancel()
        resolveJob = coroutineScope.launch {
            // A full (non-fallback) resolve starts a clean attempt across every server again.
            if (serverToUse == null) transportFailedSourceIds = emptySet()

            // A completed offline download short-circuits everything: instant start, zero data
            // usage, and it is the most reliable copy the user can have. Explicit server
            // switches (serverToUse != null) always go online as requested.
            if (serverToUse == null) {
                val offlineDownload = DownloadEngine.findCompleted(anime.id, episode.episodeNumber)
                if (offlineDownload != null) {
                    val meta = DownloadEngine.decodeMeta(offlineDownload)
                    DownloadEngine.registerReferer(offlineDownload.request.uri.toString(), meta?.referer)
                    playingOfflineDownload = offlineDownload
                    selectedServer = PluginServer(name = "Downloaded", sourceId = offlineDownload.request.id, type = "sub")
                    availableServers = emptyList()
                    val offlineStreamType = if (offlineDownload.request.mimeType == MimeTypes.VIDEO_MP4) "mp4" else "hls"
                    resolutionState = StreamResolutionState.Success(
                        PluginStream(
                            embedUrl = "",
                            m3u8 = offlineDownload.request.uri.toString(),
                            referer = meta?.referer,
                            subtitles = meta?.subtitles?.map { sub ->
                                PluginSubtitle(
                                    lang = sub.lang,
                                    url = Uri.fromFile(java.io.File(sub.localPath)).toString(),
                                    isDefault = false,
                                    langCode = sub.langCode,
                                )
                            }.orEmpty(),
                            serverName = "Downloaded",
                            type = offlineStreamType,
                        )
                    )
                    aspectRatioToastMessage = "Playing downloaded episode"
                    return@launch
                }
            }
            playingOfflineDownload = null
            PluginManager.checkPluginStatusAsync(context)
            val videoPlugins = PluginManager.sources.value.filter { it.isVideoPlugin }
            val activePlugin = videoPlugins.firstOrNull { it.id == activeSourceId }
                ?: videoPlugins.firstOrNull { it.isInstalled && it.isEnabled }
                ?: videoPlugins.firstOrNull()

            if (activePlugin == null || !activePlugin.isInstalled) {
                resolutionState = StreamResolutionState.Error(
                    "${activePlugin?.name ?: "Source plugin"} is not installed. Go to Settings > Video Source Plugins to download and install it."
                )
                return@launch
            }
            if (!activePlugin.isEnabled) {
                resolutionState = StreamResolutionState.Error("${activePlugin.name} is turned off. Turn on the switch in Settings > Video Source Plugins to stream.")
                return@launch
            }

            val authority = activePlugin.providerAuthority
            PluginBridge.acquireOwnerLease(context, PluginBridge.LEASE_OWNER_PLAYER, authority)
            val episodeCacheKey = ResolvedStreamCache.episodeKey(activePlugin.id, anime.id, episode.episodeNumber)
            resolutionState = StreamResolutionState.Loading("Loading servers via ${activePlugin.name}...")
            try {
                val isExtension = authority.startsWith(EXT_PREFIX)
                var sourceFailure: String? = null
                suspend fun extractStream(srv: PluginServer): PluginStream? {
                    val first = PluginBridge.getStream(context, srv.sourceId, authority = authority) { sourceFailure = it }
                    if (isExtension) return first
                    if (first != null && !first.m3u8.isNullOrBlank()) return first
                    // One warm-up + retry: the external plugin process may still be initializing,
                    // and a single cold scrape must not push the player to hop to another server.
                    PluginBridge.ping(context, authority = authority)
                    delay(250L)
                    return PluginBridge.getStream(context, srv.sourceId, authority = authority) ?: first
                }

                var servers = if (isExtension && forceFresh) null else ResolvedStreamCache.servers(episodeCacheKey)
                if (servers == null) {
                    val alreadyResolvedForActivePlugin = episode.id.isNotBlank() &&
                        episode.description == "Streamed via ${activePlugin.name}"

                    servers = if (alreadyResolvedForActivePlugin) {
                        PluginBridge.getServers(context, episode.id, authority = authority) { sourceFailure = it }
                    } else {
                        emptyList()
                    }

                    // An extension can rotate its episode identifiers while the detail screen
                    // is open. Resolve the same episode once before reporting no servers.
                    if (servers.isEmpty()) {
                        resolutionState = StreamResolutionState.Loading("Resolving anime via ${activePlugin.name}...")
                        val titleCandidates = listOfNotNull(
                            anime.englishTitle,
                            anime.title,
                            anime.romajiTitle,
                            anime.japaneseTitle
                        ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                        val episodes = PluginBridge.resolvePluginEpisodesWithRetry(
                            titleCandidates = extensionTitleCandidates(authority, anime.anilistId, titleCandidates),
                            findSlug = { candidate -> PluginBridge.findSlug(context, candidate, authority) { sourceFailure = it } },
                            getEpisodes = { slug -> PluginBridge.getEpisodes(context, slug, authority) { sourceFailure = it } },
                            warmUp = { PluginBridge.ping(context, authority = authority) },
                            retryDelaysMs = if (isExtension) emptyList() else listOf(450L, 900L)
                        )

                        if (episodes.isEmpty()) {
                            resolutionState = StreamResolutionState.Error(sourceFailure ?: "Anime '${anime.title}' was not found on ${activePlugin.name}.")
                            return@launch
                        }

                        val targetEp = episodes.firstOrNull { it.num == episode.episodeNumber.toDouble() }
                            ?: episodes.firstOrNull { Math.abs(it.num - episode.episodeNumber) < 0.1 }
                            ?: episodes.firstOrNull()?.takeUnless { isExtension }

                        if (targetEp == null) {
                            resolutionState = StreamResolutionState.Error("Episode ${episode.episodeNumber} not found on ${activePlugin.name}.")
                            return@launch
                        }

                        resolutionState = StreamResolutionState.Loading("Loading server nodes...")
                        if (!isExtension || !alreadyResolvedForActivePlugin || targetEp.id != episode.id || forceFresh) {
                            servers = PluginBridge.getServers(context, targetEp.id, authority = authority) { sourceFailure = it }
                        }
                    }
                    if (isExtension && servers.isEmpty()) {
                        android.util.Log.w("KAnimeExtensions", "${activePlugin.packageName} returned no servers for episode ${episode.episodeNumber}")
                    }
                    ResolvedStreamCache.putServers(episodeCacheKey, servers)
                }
                availableServers = servers

                val sortedServers = servers.sortedWith(preferredServerOrder(selectedAudioType))
                val serversToTry = planServersToTry(
                    sortedServers = sortedServers,
                    serverToUse = if (isExtension && forceFresh && serverToUse != null)
                        servers.firstOrNull { it.name == serverToUse.name && it.type == serverToUse.type } else serverToUse,
                    autoChain = autoChain,
                    preferredManualServerName = preferredManualServerName,
                    selectedAudioType = selectedAudioType,
                    failedSourceIds = transportFailedSourceIds,
                    lockToPreferredManualServer = !autoSelectStream,
                )
                if (serversToTry.isEmpty()) {
                    resolutionState = StreamResolutionState.Error(sourceFailure ?: "No streaming servers available for this episode.")
                    return@launch
                }

                if (forceFresh) {
                    serversToTry.forEach { srv ->
                        ResolvedStreamCache.purgeStream(ResolvedStreamCache.streamKey(episodeCacheKey, srv.sourceId))
                    }
                }

                var foundStream: PluginStream? = null
                var foundServer: PluginServer? = null

                // Replay the last known-good extraction for one of the servers we are about to
                // try instead of re-scraping every server again (the plugin scrape is the slow
                // part; the cache keeps reopen & auto-fallback instant when a server was good).
                if (!forceFresh) {
                    for (srv in serversToTry) {
                        if (srv.sourceId in transportFailedSourceIds && srv.sourceId != serverToUse?.sourceId) continue
                        val cached = ResolvedStreamCache.stream(
                            ResolvedStreamCache.streamKey(episodeCacheKey, srv.sourceId)
                        )
                        if (cached != null) {
                            foundServer = cached.first
                            foundStream = cached.second
                            break
                        }
                    }
                }

                if (foundStream == null) {
                    // Single pass over the servers: prefer the first playable m3u8 stream and
                    // remember the first non-iframe result as a fallback — no second probe round.
                    var nonIframeFallback: Pair<PluginServer, PluginStream>? = null
                    for (srv in serversToTry) {
                        resolutionState = StreamResolutionState.Loading("Connecting to ${srv.name} (${srv.type.uppercase()})...")
                        val stream = extractStream(srv)
                        if (stream == null) continue
                        if (!stream.m3u8.isNullOrBlank()) {
                            foundStream = stream
                            foundServer = srv
                            break
                        }
                        if (nonIframeFallback == null && !stream.type.equals("iframe", ignoreCase = true)) {
                            nonIframeFallback = srv to stream
                        }
                    }
                    if (foundStream == null) {
                        nonIframeFallback?.let { (srv, stream) ->
                            foundServer = srv
                            foundStream = stream
                        }
                    }
                }

                if (foundStream != null && foundServer != null) {
                    ResolvedStreamCache.putStream(
                        ResolvedStreamCache.streamKey(episodeCacheKey, foundServer.sourceId),
                        foundServer,
                        foundStream,
                    )
                    if (foundServer.sourceId in transportFailedSourceIds) {
                        transportFailedSourceIds = transportFailedSourceIds - foundServer.sourceId
                    }
                    val switchedServer = selectedServer?.sourceId != foundServer.sourceId
                    selectedServer = foundServer
                    if (switchedServer) {
                        serverRecoveryTracker.onServerSelected(foundServer.sourceId)
                    }
                    resolutionState = StreamResolutionState.Success(foundStream)
                } else {
                    resolutionState = StreamResolutionState.Error(sourceFailure ?: "Unable to connect to streaming servers on ${activePlugin.name}. Please verify plugin is installed and active.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                resolutionState = StreamResolutionState.Error("${activePlugin.name} stream extraction error: ${e.message}")
            }
        }
    }

    fun selectServerManually(srv: PluginServer) {
        autoSelectStream = false
        preferredManualServerName = srv.name
        transportFailedSourceIds = transportFailedSourceIds - srv.sourceId
        if (selectedServer?.sourceId == srv.sourceId && resolutionState is StreamResolutionState.Success) {
            aspectRatioToastMessage = "Locked to ${srv.name}"
            return
        }
        pendingAudioResumePosMs = livePositionRef.get().coerceAtLeast(0L)
        selectedEmbeddedAudioKey = null
        embeddedAudioTracks = emptyList()
        selectedVideoTrackKey = null
        embeddedVideoTracks = emptyList()
        pendingVideoTrackSelection = null
        preferredManualVideoHeight = null
        if (videoQualityMode == VideoQualityMode.MANUAL) {
            videoQualityMode = VideoQualityMode.DEFAULT_1080P
        }
        videoTrackSelectionNonce += 1
        selectedServer = srv
        serverRecoveryTracker.onServerSelected(srv.sourceId)
        resolveStream(srv)
        aspectRatioToastMessage = "Switching server to ${srv.name}"
    }

    fun retryPlaybackStream() {
        val currentSrv = selectedServer
        if (currentSrv != null && !autoSelectStream && availableServers.any { it.sourceId == currentSrv.sourceId }) {
            transportFailedSourceIds = transportFailedSourceIds - currentSrv.sourceId
            serverRecoveryTracker.onServerSelected(currentSrv.sourceId)
            resolveStream(currentSrv, autoChain = false, forceFresh = true)
        } else {
            selectedServer = null
            preferredManualServerName = null
            serverRecoveryTracker.onServerSelected(null)
            resolveStream(forceFresh = true)
        }
    }

    LaunchedEffect(anime.id, episode.episodeNumber, selectedAudioType, activeSourceId) {
        resolveStream()
    }

    val latestSelectedServer by rememberUpdatedState(selectedServer)
    val latestAvailableServers by rememberUpdatedState(availableServers)
    val latestTransportFailedIds by rememberUpdatedState(transportFailedSourceIds)
    val latestAutoSelectStream by rememberUpdatedState(autoSelectStream)
    val latestSelectedAudioType by rememberUpdatedState(selectedAudioType)
    val latestActivePluginAuthority by rememberUpdatedState(activeLeasePlugin?.providerAuthority)

    val latestRefreshSameServer by rememberUpdatedState { srv: PluginServer, resumePositionMs: Long ->
        if (resumePositionMs > 0L) pendingAudioResumePosMs = resumePositionMs
        resolveStream(srv, autoChain = false, forceFresh = true)
    }

    val latestReportManualError by rememberUpdatedState { serverName: String, resumePositionMs: Long ->
        if (resumePositionMs > 0L) pendingAudioResumePosMs = resumePositionMs
        resolutionState = StreamResolutionState.Error(
            "$serverName connection interrupted. Tap Retry to reconnect or choose another server."
        )
    }

    // Transport-error recovery, invoked from ExoPlayer's error listener only after same-server
    // reconnect and fresh re-extraction have both failed in this burst (and autoSelectStream is on).
    val latestTransportServerFallback by rememberUpdatedState { failedSourceId: String?, resumePositionMs: Long ->
        val failedSet = buildSet {
            addAll(transportFailedSourceIds)
            if (!failedSourceId.isNullOrBlank()) add(failedSourceId)
        }
        transportFailedSourceIds = failedSet
        // The failed server's cached stream is a dead link: forget it so the next attempt
        // re-extracts a fresh stream instead of replaying the expired one.
        if (!failedSourceId.isNullOrBlank()) {
            val videoPlugins = PluginManager.sources.value.filter { it.isVideoPlugin }
            val pluginForEpisode = videoPlugins.firstOrNull { it.id == activeSourceId }
                ?: videoPlugins.firstOrNull { it.isInstalled && it.isEnabled }
                ?: videoPlugins.firstOrNull()
            if (pluginForEpisode != null) {
                ResolvedStreamCache.purgeStream(
                    ResolvedStreamCache.streamKey(
                        ResolvedStreamCache.episodeKey(pluginForEpisode.id, anime.id, episode.episodeNumber),
                        failedSourceId,
                    )
                )
            }
        }
        val nextServer = nextTransportFallbackServer(availableServers, failedSet, selectedAudioType)
        if (nextServer == null) {
            false
        } else {
            preferredManualServerName = null
            if (resumePositionMs > 0L) pendingAudioResumePosMs = resumePositionMs
            resolveStream(nextServer, autoChain = true)
            true
        }
    }

    // Fetch online subtitles asynchronously in the background when "Use KOpenSubtitle" is enabled
    LaunchedEffect(anime.id, episode.episodeNumber, useOpenSubtitle, activeSubtitlePlugin?.providerAuthority, playingOfflineDownload) {
        val subPlugin = activeSubtitlePlugin
        if (!useOpenSubtitle || subPlugin == null || playingOfflineDownload != null) return@LaunchedEffect
        if (openSubtitleFetched) {
            if (openSubtitleTracks.isNotEmpty() && subtitlesEnabled) {
                val hasCurrentOpenSub = openSubtitleTracks.any { it.lang.equals(selectedSubtitleTrack, ignoreCase = true) }
                if (!hasCurrentOpenSub) {
                    selectedSubtitleTrack = (openSubtitleTracks.firstOrNull { it.isDefault } ?: openSubtitleTracks.first()).lang
                }
            }
            return@LaunchedEffect
        }
        isLoadingOpenSubtitles = true
        try {
            val fetched = PluginBridge.getOnlineSubtitles(
                context = context,
                title = anime.title,
                episode = episode.episodeNumber,
                englishTitle = anime.englishTitle,
                romajiTitle = anime.romajiTitle,
                year = anime.year,
                malId = anime.malId,
                anilistId = anime.anilistId,
                kitsuId = anime.kitsuId,
                mediaType = anime.type,
                episodeTitle = episode.title,
                episodeAired = episode.aired,
                runtimeMin = parseDurationMinutes(episode.duration.ifBlank { anime.duration }),
                authority = subPlugin.providerAuthority
            )
            openSubtitleTracks = fetched
            openSubtitleFetched = true
            if (fetched.isNotEmpty() && subtitlesEnabled) {
                selectedSubtitleTrack = (fetched.firstOrNull { it.isDefault } ?: fetched.first()).lang
            }
        } finally {
            isLoadingOpenSubtitles = false
        }
    }

    // Keep selectedSubtitleTrack synchronized with actual resolved external/embedded tracks
    LaunchedEffect(
        resolutionState,
        useOpenSubtitle,
        activeSubtitlePlugin,
        openSubtitleTracks,
        embeddedTextTrackLabels,
        subtitlesEnabled
    ) {
        if (!subtitlesEnabled || selectedSubtitleTrack == "Off") return@LaunchedEffect
        val sourceValid = filterPlayableSourceSubtitles(
            (resolutionState as? StreamResolutionState.Success)?.stream?.subtitles.orEmpty()
        )
        val openActive = useOpenSubtitle && activeSubtitlePlugin != null && openSubtitleTracks.isNotEmpty()
        val activeExternal = if (openActive) {
            (openSubtitleTracks + sourceValid).distinctBy { it.url }
        } else {
            sourceValid
        }
        val availableLabels = buildList<String> {
            activeExternal.forEach { if (none { l -> l.equals(it.lang, ignoreCase = true) }) add(it.lang) }
            embeddedTextTrackLabels.forEach { if (none { l -> l.equals(it, ignoreCase = true) }) add(it) }
        }
        if (availableLabels.isNotEmpty() && availableLabels.none { it.equals(selectedSubtitleTrack, ignoreCase = true) }) {
            pickPreferredSubtitleLabel(activeExternal, embeddedTextTrackLabels)?.let {
                selectedSubtitleTrack = it
            }
        }
    }

    val windowSize = LocalWindowSizeClass.current

    // Immersive mode & display cutout handling (only hide system bars in explicit fullscreen mode)
    DisposableEffect(activity, isFullscreenMode, shouldRenderInline, windowSize.useTwoPaneDetail, windowSize.isLandscape, appDarkTheme) {
        val win = activity?.window
        if (win != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val lp = win.attributes
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                win.attributes = lp
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = win.attributes
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                win.attributes = lp
            }
            win.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            win.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            win.statusBarColor = android.graphics.Color.TRANSPARENT
            win.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.setDecorFitsSystemWindows(win, false)

            val insetsController = WindowCompat.getInsetsController(win, win.decorView)
            if (isFullscreenMode) {
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                val portraitInlineHasDarkTop = shouldRenderInline && !windowSize.useTwoPaneDetail && !windowSize.isLandscape
                insetsController.isAppearanceLightStatusBars = if (portraitInlineHasDarkTop) false else !appDarkTheme
                insetsController.isAppearanceLightNavigationBars = !appDarkTheme
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val w = activity?.window
            if (w != null) {
                val insetsController = WindowCompat.getInsetsController(w, w.decorView)
                insetsController.isAppearanceLightStatusBars = !appDarkTheme
                insetsController.isAppearanceLightNavigationBars = !appDarkTheme
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val lp = w.attributes
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    w.attributes = lp
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val lp = w.attributes
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    w.attributes = lp
                }
                w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                w.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                w.decorView.setOnSystemUiVisibilityChangeListener(null)
            }
        }
    }

    val density = LocalDensity.current.density
    var viewportWidthDp by remember(context) { mutableFloatStateOf(0f) }
    var viewportHeightDp by remember(context) { mutableFloatStateOf(0f) }
    val latestResizeMode by rememberUpdatedState(
        if (effectiveInPip) AspectRatioFrameLayout.RESIZE_MODE_FIT else pictureMode.exoResizeMode
    )

    val playerView = remember(context) {
        PlayerView(context).apply {
            useController = false
            setEnableComposeSurfaceSyncWorkaround(true)
            this.resizeMode = resizeMode
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
            ensurePlayerViewCentered(this, resizeMode)
        }
    }
    val subtitleHostView = remember(context) {
        FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
    }

    DisposableEffect(playerView) {
        val layoutListener = View.OnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            val w = right - left
            val h = bottom - top
            val oldW = oldRight - oldLeft
            val oldH = oldBottom - oldTop
            if (viewportWidthDp <= 0f && w > 0 && h > 0 && density > 0f) {
                viewportWidthDp = w / density
                viewportHeightDp = h / density
            }
            if (w != oldW || h != oldH) {
                val pv = v as? PlayerView ?: return@OnLayoutChangeListener
                ensurePlayerViewCentered(pv, latestResizeMode)
                pv.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)?.requestLayout()
                pv.post { if (pv.isAttachedToWindow) pv.requestLayout() }
            }
        }
        playerView.addOnLayoutChangeListener(layoutListener)
        onDispose {
            playerView.removeOnLayoutChangeListener(layoutListener)
        }
    }

    fun enterFullscreen() {
        onSetFullscreen(true)
        if (!isTabletDevice && !isLandscape) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    fun exitFullscreen() {
        showPlaybackSettingsModal = false
        isControlsLocked = false
        onSetFullscreen(false)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    val activeStream = (resolutionState as? StreamResolutionState.Success)?.stream
    if (activeStream != null) {
                    val stream = activeStream
                    val streamUrl = stream.m3u8 ?: stream.embedUrl
                    val lifecycleOwner = LocalLifecycleOwner.current
                    val mainHandler = remember { Handler(Looper.getMainLooper()) }

                    val resumePositionRef = remember(streamUrl, anime.id, episode.episodeNumber) {
                        val startMs = if (pendingAudioResumePosMs > 0L) {
                            val saved = pendingAudioResumePosMs
                            pendingAudioResumePosMs = 0L
                            saved
                        } else {
                            initialPositionMs.coerceAtLeast(0L)
                        }
                        mutableLongStateOf(startMs)
                    }
                    val resumePlayWhenReadyRef = remember(streamUrl) {
                        val initialPlay = if (wtActive && !wtHost) {
                            wtController?.state?.value?.activeRoom?.isPlaying ?: true
                        } else {
                            true
                        }
                        mutableStateOf(initialPlay)
                    }
                    LaunchedEffect(streamUrl, anime.id, episode.episodeNumber) {
                        if (initialPositionMs >= 5_000L) {
                            aspectRatioToastMessage = "Resumed at ${formatTime(initialPositionMs)}"
                        }
                    }
                    var videoEffectsDisabledByError by remember(streamUrl) { mutableStateOf(false) }
                    var streamMimeOverride by remember(streamUrl) { mutableStateOf<String?>(null) }
                    var animeRebuildGeneration by remember(streamUrl) { mutableIntStateOf(0) }
                    var measuredVideoAspectRatio by remember(streamUrl) { mutableFloatStateOf(16f / 9f) }
                    var detectedVideoFrameRate by remember(streamUrl) { mutableFloatStateOf(0f) }
                    val exoVideoEffectsHolder = remember(streamUrl) { ExoVideoEffectsHolder() }
                    val animeStatusTracker = remember(streamUrl) {
                        AnimeShaderStatusTracker { status ->
                            mainHandler.post { animeEnhancementStatus = status }
                        }
                    }

                    // Feed the Anime4K quality governor the real stream frame rate so a pipeline
                    // that renders slower than the episode is detected and stepped down instead of
                    // freezing the picture while audio keeps playing.
                    LaunchedEffect(detectedVideoFrameRate) {
                        liveRenderState.targetFrameRate = detectedVideoFrameRate
                    }

                    val exoPlayer = remember(streamUrl, stream.extensionHeaders, anime.id, episode.episodeNumber, animeRebuildGeneration, videoEffectsDisabledByError, streamMimeOverride) {
                        // Drop any TrackGroup reference captured from a previous ExoPlayer instance.
                        pendingVideoTrackSelection = null
                        val validSourceSubtitles = filterPlayableSourceSubtitles(stream.subtitles)
                        val initialSubtitles = if (useOpenSubtitle && activeSubtitlePlugin != null && openSubtitleTracks.isNotEmpty()) {
                            (openSubtitleTracks + validSourceSubtitles).distinctBy { it.url }
                        } else {
                            validSourceSubtitles
                        }
                        val initialDefaultSub = initialSubtitles.firstOrNull {
                            it.lang.equals(selectedSubtitleTrack, ignoreCase = true)
                        } ?: initialSubtitles.firstOrNull { it.isDefault }
                            ?: initialSubtitles.firstOrNull { subtitleLanguageCode(it.lang, it.langCode) == "en" }
                            ?: initialSubtitles.firstOrNull()

                        val subtitleConfigs = initialSubtitles.map { sub ->
                            val langCode = subtitleLanguageCode(sub.lang, sub.langCode)
                            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                                .setMimeType(detectSubtitleMimeType(sub.url))
                                .setLanguage(langCode)
                                .setLabel(sub.lang)
                                .setSelectionFlags(if (sub == initialDefaultSub) C.SELECTION_FLAG_DEFAULT else 0)
                                .build()
                        }

                        val dataSourceFactory = if (playingOfflineDownload != null) {
                            // Downloaded episode: serve everything from the shared offline cache
                            // (instant start, no network) with the original referer for any gaps.
                            DownloadEngine.playbackDataSourceFactory(streamUrl, stream.referer)
                        } else {
                            buildRoutedMediaDataSourceFactory(context, stream.referer, stream.extensionHeaders)
                        }
                        val mediaSourceFactory = DefaultMediaSourceFactory(context)
                            .setDataSourceFactory(dataSourceFactory)
                            .apply {
                                if (playingOfflineDownload == null) {
                                    setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(5))
                                }
                            }

                        val initialTextLang = if (subtitlesEnabled && selectedSubtitleTrack != "Off") {
                            subtitleLanguageCode(selectedSubtitleTrack)
                        } else {
                            "en"
                        }
                        val (initialMaxW, initialMaxH) = VideoQualitySelector.resolveMaxVideoConstraints(videoQualityMode)
                        val trackSelector = DefaultTrackSelector(context).apply {
                            setParameters(
                                buildUponParameters()
                                    .setPreferredTextLanguage(initialTextLang)
                                    .setPreferredTextRoleFlags(C.ROLE_FLAG_SUBTITLE or C.ROLE_FLAG_CAPTION)
                                    .setSelectUndeterminedTextLanguage(true)
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                                    .setMaxVideoSize(initialMaxW, initialMaxH)
                                    .setMaxVideoBitrate(VideoQualitySelector.DEFAULT_MAX_VIDEO_BITRATE)
                            )
                        }
                        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
                            .setInitialBitrateEstimate(VideoQualitySelector.DEFAULT_INITIAL_BITRATE_ESTIMATE_BPS)
                            .build()
                        val renderersFactory = object : DefaultRenderersFactory(context) {
                            override fun buildAudioSink(
                                context: Context,
                                enableFloatOutput: Boolean,
                                enableAudioOutputPlaybackParams: Boolean
                            ): AudioSink = DefaultAudioSink.Builder(context)
                                .setEnableFloatOutput(enableFloatOutput)
                                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                                .setAudioOutputProvider(
                                    // OFF: Dolby tracks decode on-device to PCM so session effects
                                    // (Sound Booster, Night Mode, audio sync delay) keep working.
                                    // ON: the untouched AC-3/E-AC-3/Atmos bitstream is preferred for
                                    // TV boxes, soundbars & AVRs (true Dolby Atmos output).
                                    DolbyPassthroughOutputProvider(
                                        context,
                                        forceBitstream = CatalogConfig.audioPassthroughEnabled
                                    )
                                )
                                .setAudioProcessors(arrayOf(audioDelayProcessor))
                                .build()
                        }

                        val upscaleForBuild = CatalogConfig.animeUpscaleEnabled
                        val sharpenForBuild = CatalogConfig.animeLineSharpening
                        val qualityForBuild = CatalogConfig.animeUpscaleQuality
                        val strengthForBuild = CatalogConfig.animeSharpenStrength
                        val debandForBuild = CatalogConfig.animeDebandEnabled
                        val target4kForBuild = CatalogConfig.animeTarget4kEnabled
                        val colorGradingForBuild = CatalogConfig.animeColorProfile != AnimeColorProfile.NATURAL || splitCompareEnabled
                        val smoothMotionForBuild = CatalogConfig.smoothMotion60Fps
                        val animeVideoEffects = if (videoEffectsDisabledByError) {
                            emptyList()
                        } else {
                            AnimeShaders.exoVideoEffects(
                                context = context,
                                upscaleEnabled = upscaleForBuild,
                                lineSharpenEnabled = sharpenForBuild,
                                quality = qualityForBuild,
                                sharpenStrength = strengthForBuild,
                                debandEnabled = debandForBuild,
                                target4kEnabled = target4kForBuild,
                                colorGradingEnabled = colorGradingForBuild,
                                smoothMotion60FpsEnabled = smoothMotionForBuild,
                                liveRenderState = liveRenderState,
                                statusTracker = animeStatusTracker,
                            )
                        }

                        val perfTier = DevicePerformanceTier.tier(context)
                        val bufferProfile = DevicePerformanceTier.playbackBufferProfile(perfTier)
                        val loadControl = DefaultLoadControl.Builder()
                            .setBufferDurationsMs(
                                bufferProfile.minBufferMs,
                                bufferProfile.maxBufferMs,
                                bufferProfile.bufferForPlaybackMs,
                                bufferProfile.bufferForPlaybackAfterRebufferMs
                            )
                            .setPrioritizeTimeOverSizeThresholds(bufferProfile.prioritizeTimeOverSizeThresholds)
                            .build()
                        ExoPlayer.Builder(context, renderersFactory)
                            .setLoadControl(loadControl)
                            .setBandwidthMeter(bandwidthMeter)
                            .setTrackSelector(trackSelector)
                            .setMediaSourceFactory(com.kanime.app.ui.player.ExtensionAudioSourceFactory(
                                mediaSourceFactory, streamUrl,
                                if (playingOfflineDownload == null) stream.audioTracks else emptyList()
                            ))
                            .setHandleAudioBecomingNoisy(true)
                            .build().apply {
                                val streamMimeType = playingOfflineDownload?.request?.mimeType
                                    ?: streamMimeOverride
                                    ?: detectStreamMimeType(streamUrl, stream.type)
                                val offlineStreamKeys = playingOfflineDownload?.request?.streamKeys.orEmpty()

                                val mediaItem = MediaItem.Builder()
                                    .setUri(Uri.parse(streamUrl))
                                    .setMimeType(streamMimeType)
                                    .setSubtitleConfigurations(subtitleConfigs)
                                    .apply {
                                        if (offlineStreamKeys.isNotEmpty()) {
                                            setStreamKeys(offlineStreamKeys)
                                        }
                                    }
                                    .build()

                                if (animeVideoEffects.isNotEmpty()) {
                                    try {
                                        setVideoEffects(animeVideoEffects)
                                    } catch (t: Throwable) {
                                        Log.e("PlayerDialog", "Failed to attach Anime4K shaders; falling back", t)
                                        videoEffectsDisabledByError = true
                                    }
                                } else {
                                    animeEnhancementStatus = null
                                }

                                exoVideoEffectsHolder.update(
                                    pipelineConfigured = animeVideoEffects.isNotEmpty(),
                                    upscaleEnabled = upscaleForBuild,
                                    lineSharpenEnabled = sharpenForBuild,
                                    quality = qualityForBuild,
                                    sharpenStrength = strengthForBuild,
                                    debandEnabled = debandForBuild,
                                    target4kEnabled = target4kForBuild,
                                    colorGradingEnabled = colorGradingForBuild,
                                    smoothMotion60Fps = smoothMotionForBuild,
                                )

                                setMediaItem(mediaItem)
                                val savedPos = resumePositionRef.longValue
                                if (savedPos > 0L) {
                                    seekTo(savedPos)
                                }
                                prepare()
                                playWhenReady = resumePlayWhenReadyRef.value

                                addListener(object : Player.Listener {
                                    override fun onIsPlayingChanged(playing: Boolean) {
                                        isPlaying = playing
                                    }

                                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                                        if (videoSize.width > 0 && videoSize.height > 0) {
                                            val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                                                videoSize.height.toFloat()
                                            if (ratio in 0.2f..5.0f) {
                                                measuredVideoAspectRatio = ratio
                                            }
                                        }
                                        val fps = videoFormat?.frameRate ?: 0f
                                        if (fps in 10f..120f) {
                                            detectedVideoFrameRate = fps
                                        }
                                    }

                                    override fun onTracksChanged(tracks: Tracks) {
                                        val fps = videoFormat?.frameRate ?: 0f
                                        if (fps in 10f..120f) {
                                            detectedVideoFrameRate = fps
                                        }
                                        val parsed = extractEmbeddedAudioTracks(tracks, selectedAudioType)
                                        embeddedAudioTracks = parsed
                                        val active = parsed.firstOrNull { it.isSelected }
                                        if (active != null) {
                                            selectedEmbeddedAudioKey = active.key
                                        }

                                        val videoTracks = VideoQualitySelector.extractEmbeddedVideoTracks(tracks)
                                        embeddedVideoTracks = videoTracks
                                        val selectedVideoTrack = videoTracks.firstOrNull { it.isSelected }
                                        val targetManualHeight = preferredManualVideoHeight
                                        if (videoQualityMode == VideoQualityMode.MANUAL && targetManualHeight != null && videoTracks.isNotEmpty()) {
                                            val matchesTarget = selectedVideoTrack != null &&
                                                kotlin.math.abs(selectedVideoTrack.height - targetManualHeight) <= 32
                                            if (!matchesTarget) {
                                                val desired = videoTracks.firstOrNull {
                                                    kotlin.math.abs(it.height - targetManualHeight) <= 32
                                                } ?: videoTracks.firstOrNull { it.height <= targetManualHeight }
                                                if (desired != null) {
                                                    selectedVideoTrackKey = desired.key
                                                    val alreadyPending = pendingVideoTrackSelection?.let {
                                                        it.key == desired.key && it.trackGroup == desired.trackGroup
                                                    } == true
                                                    if (!alreadyPending) {
                                                        pendingVideoTrackSelection = desired
                                                        videoTrackSelectionNonce += 1
                                                    }
                                                } else {
                                                    selectedVideoTrackKey = selectedVideoTrack?.key
                                                }
                                            } else {
                                                selectedVideoTrackKey = selectedVideoTrack.key
                                            }
                                        } else {
                                            selectedVideoTrackKey = selectedVideoTrack?.key
                                        }

                                        val textLabels = mutableListOf<String>()
                                        for (group in tracks.groups) {
                                            if (group.type == C.TRACK_TYPE_TEXT) {
                                                val tg = group.mediaTrackGroup
                                                for (i in 0 until tg.length) {
                                                    val fmt = tg.getFormat(i)
                                                    val lbl = fmt.label?.takeIf { it.isNotBlank() }
                                                        ?: fmt.language?.takeIf { it.isNotBlank() && it != "und" }?.let { audioTypeShortLanguage(it) }
                                                        ?: "Embedded Subtitles"
                                                    if (!textLabels.contains(lbl)) textLabels.add(lbl)
                                                }
                                            }
                                        }
                                        embeddedTextTrackLabels = textLabels

                                        applySubtitleTrackSelection(
                                            exoPlayer = this@apply,
                                            enabled = latestSubtitlesEnabled,
                                            selectedTrackLabel = latestSelectedSubtitleTrack
                                        )
                                    }

                                    override fun onPlayerError(error: PlaybackException) {
                                        Log.e("PlayerDialog", "ExoPlayer error (code=${error.errorCodeName}): ${error.message}", error)
                                        if (!videoEffectsDisabledByError && (
                                                error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                                                    error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED
                                                )
                                        ) {
                                            resumePositionRef.longValue = currentPosition.coerceAtLeast(0L)
                                            resumePlayWhenReadyRef.value = true
                                            animeEnhancementStatus = null
                                            videoEffectsDisabledByError = true
                                            return
                                        }

                                        // A forced Dolby bitstream that the current output cannot
                                        // carry fails right at AudioTrack init. Disarm the toggle
                                        // once and rebuild with on-device decoding instead of
                                        // surfacing an error or walking servers for a good stream.
                                        if (CatalogConfig.audioPassthroughEnabled &&
                                            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
                                        ) {
                                            CatalogConfig.setAudioPassthroughEnabled(false)
                                            aspectRatioToastMessage = "Dolby passthrough not supported on this output — decoding on device"
                                            return
                                        }

                                        if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED &&
                                            playingOfflineDownload == null &&
                                            streamMimeOverride == null &&
                                            detectStreamMimeType(streamUrl, stream.type) != MimeTypes.APPLICATION_M3U8
                                        ) {
                                            resumePositionRef.longValue = currentPosition.takeIf { it > 0L }
                                                ?: resumePositionRef.longValue
                                            resumePlayWhenReadyRef.value = true
                                            streamMimeOverride = MimeTypes.APPLICATION_M3U8
                                            return
                                        }

                                        val isDecoderOrFormatError =
                                            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                                                error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                                                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                                                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                                                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                                        val isIoOrNetworkError =
                                            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                                                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                                                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                                                error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                                                error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                                                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                                                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                                                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                                        if (isIoOrNetworkError) {
                                            val resumeMs = if (currentPosition > 0L) currentPosition else livePositionRef.get().coerceAtLeast(0L)
                                            val currentSrv = latestSelectedServer
                                            val isLoopback = isLoopbackStreamUrl(streamUrl)
                                            val httpCode = extractHttpStatusCode(error)
                                            val candidateCheck = nextTransportFallbackServer(
                                                latestAvailableServers,
                                                latestTransportFailedIds + listOfNotNull(currentSrv?.sourceId),
                                                latestSelectedAudioType,
                                            ) != null
                                            when (
                                                serverRecoveryTracker.decideRecovery(
                                                    nowMs = SystemClock.elapsedRealtime(),
                                                    currentSourceId = currentSrv?.sourceId ?: streamUrl,
                                                    httpStatusCode = httpCode,
                                                    isLoopbackUrl = isLoopback,
                                                    autoSelectStream = latestAutoSelectStream,
                                                    hasFallbackCandidate = candidateCheck,
                                                )
                                            ) {
                                                RecoveryAction.NONE -> return

                                                RecoveryAction.REPREPARE_SAME_URL -> {
                                                    val srvLabel = currentSrv?.name
                                                    aspectRatioToastMessage = if (srvLabel.isNullOrBlank()) {
                                                        "Reconnecting to the stream…"
                                                    } else {
                                                        "Reconnecting to $srvLabel…"
                                                    }
                                                    val playerRef = this@apply
                                                    resumePositionRef.longValue = resumeMs
                                                    val auth = latestActivePluginAuthority.orEmpty()
                                                    if (isLoopback && auth.isNotBlank()) {
                                                        coroutineScope.launch {
                                                            PluginBridge.acquireOwnerLease(
                                                                context,
                                                                PluginBridge.LEASE_OWNER_PLAYER,
                                                                auth,
                                                            )
                                                            if (playbackBridge.activeExoPlayer === playerRef) {
                                                                playerRef.seekTo(resumeMs)
                                                                playerRef.prepare()
                                                                playerRef.playWhenReady = true
                                                            }
                                                        }
                                                    } else {
                                                        seekTo(resumeMs)
                                                        prepare()
                                                        playWhenReady = true
                                                    }
                                                    return
                                                }

                                                RecoveryAction.REFRESH_SAME_SERVER -> {
                                                    val srv = currentSrv
                                                    if (srv != null) {
                                                        aspectRatioToastMessage = "Refreshing ${srv.name}…"
                                                        latestRefreshSameServer(srv, resumeMs)
                                                        return
                                                    }
                                                }

                                                RecoveryAction.SWITCH_TO_FALLBACK -> {
                                                    val failedServerName = currentSrv?.name
                                                    if (latestTransportServerFallback(currentSrv?.sourceId, resumeMs)) {
                                                        aspectRatioToastMessage = if (failedServerName.isNullOrBlank()) {
                                                            "Playback error (${error.errorCodeName}) — switching server"
                                                        } else {
                                                            "Server $failedServerName unavailable — switching"
                                                        }
                                                        return
                                                    }
                                                }

                                                RecoveryAction.SHOW_MANUAL_RETRY -> {
                                                    val srvName = currentSrv?.name ?: "Server"
                                                    aspectRatioToastMessage = "$srvName connection interrupted — tap Retry or switch server"
                                                    latestReportManualError(srvName, resumeMs)
                                                    return
                                                }
                                            }
                                            aspectRatioToastMessage = "Playback error (${error.errorCodeName}) — try switching server"
                                            return
                                        }
                                        if (videoQualityMode == VideoQualityMode.MANUAL && isDecoderOrFormatError) {
                                            val failedHeight = preferredManualVideoHeight
                                            val resumeMs = if (currentPosition > 0L) currentPosition else livePositionRef.get().coerceAtLeast(0L)
                                            videoQualityMode = VideoQualityMode.DEFAULT_1080P
                                            preferredManualVideoHeight = null
                                            pendingVideoTrackSelection = null
                                            val (maxW1080, maxH1080) = VideoQualitySelector.resolveMaxVideoConstraints(VideoQualityMode.DEFAULT_1080P)
                                            trackSelectionParameters = trackSelectionParameters.buildUpon()
                                                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                                .setMaxVideoSize(maxW1080, maxH1080)
                                                .setMaxVideoBitrate(VideoQualitySelector.DEFAULT_MAX_VIDEO_BITRATE)
                                                .build()
                                            if (resumeMs > 0L) {
                                                seekTo(resumeMs)
                                            }
                                            prepare()
                                            playWhenReady = true
                                            aspectRatioToastMessage = "${failedHeight?.let { "${it}p" } ?: "Selected quality"} unavailable on this stream/device — switched to 1080p"
                                        } else {
                                            aspectRatioToastMessage = "Playback error (${error.errorCodeName}) — try switching server"
                                        }
                                    }

                                    override fun onPlaybackStateChanged(playbackState: Int) {
                                        isBuffering = playbackState == Player.STATE_BUFFERING
                                        if (playbackState == Player.STATE_ENDED) {
                                            if (duration > 0L) latestOnSaveProgress?.invoke(duration, duration)
                                            val followerBlockedAutoPlay = latestWtState.isSessionActive && !latestWtState.isHost
                                            if (!followerBlockedAutoPlay && latestAutoPlayNext && latestOnNextEpisode != null && !autoPlayTriggered.value) {
                                                autoPlayTriggered.value = true
                                                latestOnNextEpisode?.invoke()
                                            } else {
                                                showControls = true
                                            }
                                        }
                                    }
                                })
                            }
                    }

                    val effectiveOpenSubsActive = useOpenSubtitle && activeSubtitlePlugin != null
                    val validSourceSubtitlesMemo = remember(stream.subtitles) {
                        filterPlayableSourceSubtitles(stream.subtitles)
                    }
                    val mergedSubtitlesMemo = remember(effectiveOpenSubsActive, openSubtitleTracks, validSourceSubtitlesMemo) {
                        if (effectiveOpenSubsActive && openSubtitleTracks.isNotEmpty()) {
                            (openSubtitleTracks + validSourceSubtitlesMemo).distinctBy { it.url }
                        } else {
                            validSourceSubtitlesMemo
                        }
                    }
                    val targetSubForPrep = remember(mergedSubtitlesMemo, selectedSubtitleTrack) {
                        mergedSubtitlesMemo.firstOrNull {
                            it.lang.equals(selectedSubtitleTrack, ignoreCase = true)
                        } ?: mergedSubtitlesMemo.firstOrNull { it.isDefault } ?: mergedSubtitlesMemo.firstOrNull()
                    }
                    val prepSignature = remember(mergedSubtitlesMemo, targetSubForPrep, subtitleDelayMs, subtitleScale) {
                        mergedSubtitlesMemo.mapNotNull { sub ->
                            val isTarget = sub == targetSubForPrep
                            if (needsLocalSubtitlePreparation(sub, isTarget, subtitleDelayMs, subtitleScale)) {
                                val off = if (isTarget) subtitleDelayMs else 0L
                                val scl = if (isTarget) subtitleScale else 1.0
                                "${sub.url}@$off@$scl"
                            } else {
                                null
                            }
                        }.joinToString("|")
                    }
                    val currentSubSignature = remember(effectiveOpenSubsActive, openSubtitleTracks, prepSignature, selectedSubtitleTrack) {
                        val urls = if (effectiveOpenSubsActive) openSubtitleTracks.joinToString("|") { it.url } else ""
                        val selKey = if (subtitleDelayMs != 0L || subtitleScale != 1.0) selectedSubtitleTrack else ""
                        "$effectiveOpenSubsActive::$urls::$prepSignature::$selKey"
                    }
                    val appliedSubSignatureRef = remember(exoPlayer) {
                        val initUrls = if (effectiveOpenSubsActive) openSubtitleTracks.joinToString("|") { it.url } else ""
                        mutableStateOf("$effectiveOpenSubsActive::$initUrls::::")
                    }
                    val preparedSubsCache = remember(streamUrl) { mutableMapOf<String, com.kanime.app.ui.player.PreparedSubtitle>() }

                    LaunchedEffect(exoPlayer, streamUrl, currentSubSignature) {
                        if (currentSubSignature == appliedSubSignatureRef.value) return@LaunchedEffect
                        delay(250L)
                        val mergedSubtitles = mergedSubtitlesMemo
                        val targetShiftTrack = targetSubForPrep
                        val defaultTrack = mergedSubtitles.firstOrNull {
                            it.lang.equals(selectedSubtitleTrack, ignoreCase = true)
                        } ?: mergedSubtitles.firstOrNull { it.isDefault }
                            ?: mergedSubtitles.firstOrNull { subtitleLanguageCode(it.lang, it.langCode) == "en" }
                            ?: mergedSubtitles.firstOrNull()

                        val updatedConfigs = mergedSubtitles.map { sub ->
                            val langCode = subtitleLanguageCode(sub.lang, sub.langCode)
                            val isTarget = sub == targetShiftTrack
                            val needsPrep = needsLocalSubtitlePreparation(sub, isTarget, subtitleDelayMs, subtitleScale)
                            val prepared = if (needsPrep) {
                                val off = if (isTarget) subtitleDelayMs else 0L
                                val scl = if (isTarget) subtitleScale else 1.0
                                val cacheKey = "${sub.url}::$off::$scl"
                                preparedSubsCache[cacheKey] ?: SubtitleOffsetHelper.preparePlaybackSubtitle(
                                    context = context,
                                    url = sub.url,
                                    referer = stream.referer,
                                    offsetMs = off,
                                    scale = scl
                                )?.also { preparedSubsCache[cacheKey] = it }
                            } else {
                                null
                            }

                            val subUri = prepared?.uri ?: Uri.parse(sub.url)
                            val subMime = prepared?.mimeType ?: detectSubtitleMimeType(sub.url)
                            MediaItem.SubtitleConfiguration.Builder(subUri)
                                .setMimeType(subMime)
                                .setLanguage(langCode)
                                .setLabel(sub.lang)
                                .setSelectionFlags(if (sub == defaultTrack) C.SELECTION_FLAG_DEFAULT else 0)
                                .build()
                        }

                        val updatedMediaItem = MediaItem.Builder()
                            .setUri(Uri.parse(streamUrl))
                            .setMimeType(streamMimeOverride ?: detectStreamMimeType(streamUrl, stream.type))
                            .setSubtitleConfigurations(updatedConfigs)
                            .build()

                        val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
                        exoPlayer.setMediaItem(updatedMediaItem, savedPos)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = wasPlaying
                        appliedSubSignatureRef.value = currentSubSignature
                    }

                    // Debounced clean ExoPlayer rebuild when Anime4K / color / 60fps pipeline toggles change
                    val needsColorGradingOrSplit = animeColorProfile != AnimeColorProfile.NATURAL || splitCompareEnabled
                    LaunchedEffect(
                        exoPlayer,
                        animeUpscaleEnabled,
                        lineSharpeningEnabled,
                        animeUpscaleQuality,
                        animeSharpenStrength,
                        animeDebandEnabled,
                        animeTarget4kEnabled,
                        needsColorGradingOrSplit,
                        smoothMotion60Fps,
                    ) {
                        if (
                            exoVideoEffectsHolder.matches(
                                animeUpscaleEnabled,
                                lineSharpeningEnabled,
                                animeUpscaleQuality,
                                animeSharpenStrength,
                                animeDebandEnabled,
                                animeTarget4kEnabled,
                                needsColorGradingOrSplit,
                                smoothMotion60Fps,
                            )
                        ) {
                            return@LaunchedEffect
                        }
                        if (!exoVideoEffectsHolder.pipelineConfigured && !animeUpscaleEnabled && !lineSharpeningEnabled && !needsColorGradingOrSplit && !smoothMotion60Fps) {
                            exoVideoEffectsHolder.update(
                                false,
                                false,
                                false,
                                animeUpscaleQuality,
                                animeSharpenStrength,
                                animeDebandEnabled,
                                animeTarget4kEnabled,
                                false,
                                false,
                            )
                            return@LaunchedEffect
                        }
                        delay(700L)
                        resumePositionRef.longValue = exoPlayer.currentPosition.coerceAtLeast(0L)
                        resumePlayWhenReadyRef.value = exoPlayer.playWhenReady || exoPlayer.isPlaying
                        videoEffectsDisabledByError = false
                        animeRebuildGeneration += 1
                    }

                    // Clean ExoPlayer rebuild when the Dolby bitstream passthrough toggle changes:
                    // the audio sink and its output provider are built at player construction time.
                    val lastSeenPassthroughSetting = remember { mutableStateOf<Boolean?>(null) }
                    LaunchedEffect(audioPassthroughEnabled) {
                        if (lastSeenPassthroughSetting.value == null ||
                            lastSeenPassthroughSetting.value == audioPassthroughEnabled
                        ) {
                            lastSeenPassthroughSetting.value = audioPassthroughEnabled
                            return@LaunchedEffect
                        }
                        lastSeenPassthroughSetting.value = audioPassthroughEnabled
                        delay(200L)
                        resumePositionRef.longValue = exoPlayer.currentPosition.coerceAtLeast(0L)
                        resumePlayWhenReadyRef.value = exoPlayer.playWhenReady || exoPlayer.isPlaying
                        animeRebuildGeneration += 1
                        aspectRatioToastMessage = if (audioPassthroughEnabled) {
                            "Dolby bitstream passthrough: ON"
                        } else {
                            "Dolby passthrough: OFF — decoding on device"
                        }
                    }

                    // Dual subtitles: asynchronously load & parse secondary subtitle track cues
                    LaunchedEffect(streamUrl, secondarySubtitleTrack, openSubtitleTracks, useOpenSubtitle) {
                        val targetLabel = secondarySubtitleTrack
                        if (targetLabel.isNullOrBlank()) {
                            secondaryCues = emptyList()
                            return@LaunchedEffect
                        }
                        val validSourceSubs = filterPlayableSourceSubtitles(stream.subtitles)
                        val pool = if (useOpenSubtitle && activeSubtitlePlugin != null && openSubtitleTracks.isNotEmpty()) {
                            (openSubtitleTracks + validSourceSubs).distinctBy { it.url }
                        } else {
                            validSourceSubs
                        }
                        val sub = pool.firstOrNull { it.lang.equals(targetLabel, ignoreCase = true) }
                        secondaryCues = if (sub != null) {
                            SecondarySubtitleHelper.loadCues(sub.url, stream.referer)
                        } else {
                            emptyList()
                        }
                    }

                    // Pause/resume cleanly across lifecycle changes (while preserving PiP playback)
                    DisposableEffect(lifecycleOwner, exoPlayer) {
                        // Playback intent captured at pause time. ON_STOP runs after ON_PAUSE has
                        // already paused the player, so it must not re-read the player there: the
                        // player always reports "paused" and returning to the app froze the video.
                        var resumePlaybackOnReturn = false
                        var capturedPlaybackIntent = false
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_PAUSE -> {
                                    endPlaybackHold()
                                    val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                        activity?.isInPictureInPictureMode == true
                                    val pausePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    val pauseDur = exoPlayer.duration.coerceAtLeast(0L)
                                    resumePositionRef.longValue = pausePos
                                    latestOnSaveProgress?.invoke(pausePos, pauseDur)
                                    if (!inPipNow) {
                                        resumePlaybackOnReturn = exoPlayer.playWhenReady || exoPlayer.isPlaying
                                        resumePlayWhenReadyRef.value = resumePlaybackOnReturn
                                        capturedPlaybackIntent = true
                                        exoPlayer.pause()
                                    } else {
                                        // In PiP playback continues; capture at ON_STOP instead.
                                        capturedPlaybackIntent = false
                                    }
                                }
                                Lifecycle.Event.ON_STOP -> {
                                    if (!capturedPlaybackIntent) {
                                        // ON_PAUSE ran in PiP and left playback untouched, so the
                                        // player still honestly reflects whether it was playing.
                                        resumePlaybackOnReturn = exoPlayer.playWhenReady || exoPlayer.isPlaying
                                        resumePlayWhenReadyRef.value = resumePlaybackOnReturn
                                    }
                                    val stopPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    val stopDur = exoPlayer.duration.coerceAtLeast(0L)
                                    resumePositionRef.longValue = stopPos
                                    resumePlayWhenReadyRef.value = resumePlaybackOnReturn
                                    latestOnSaveProgress?.invoke(stopPos, stopDur)
                                    exoPlayer.pause()
                                    // v1.5: player UI left the foreground — start the voice
                                    // 30s grace timer (peers close after expiry).
                                    wtController?.onPlayerForegroundChanged(false)
                                }
                                Lifecycle.Event.ON_RESUME -> {
                                    if (exoPlayer.playbackState == Player.STATE_IDLE) {
                                        val pos = resumePositionRef.longValue
                                        exoPlayer.prepare()
                                        if (pos > 0L) exoPlayer.seekTo(pos)
                                    }
                                    if (resumePlaybackOnReturn) {
                                        resumePlaybackOnReturn = false
                                        resumePlayWhenReadyRef.value = true
                                        exoPlayer.playWhenReady = true
                                        exoPlayer.play()
                                    }
                                    // v1.5: cancel the voice background grace timer.
                                    wtController?.onPlayerForegroundChanged(true)
                                }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }

                    // v1.5 audio-focus war guard: while the voice call is active the call owns
                    // focus; ExoPlayer must stop handling focus so the video never pauses/ducks
                    // the call. Previous handling is restored when voice ends.
                    LaunchedEffect(wtVoiceActive, exoPlayer) {
                        exoPlayer.setAudioAttributes(exoPlayer.audioAttributes, !wtVoiceActive)
                    }

                    fun resumeOrPlay() {
                        if (exoPlayer.playbackState == Player.STATE_IDLE) {
                            val pos = resumePositionRef.longValue
                            exoPlayer.prepare()
                            if (pos > 0L) exoPlayer.seekTo(pos)
                        } else if (exoPlayer.playbackState == Player.STATE_ENDED) {
                            autoPlayTriggered.value = false
                            exoPlayer.seekTo(0L)
                        }
                        resumePlayWhenReadyRef.value = true
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }

                    fun pausePlayback() {
                        resumePlayWhenReadyRef.value = false
                        exoPlayer.pause()
                    }

                    fun enterPipMode() {
                        val act = activity ?: return
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                            aspectRatioToastMessage = "Picture-in-Picture requires Android 8.0+"
                            return
                        }
                        if (!act.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                            aspectRatioToastMessage = "Picture-in-Picture is not supported on this device"
                            return
                        }
                        showControls = false
                        showStreamsSheet = false
                        showSourceSheet = false
                        showSpeedSheet = false
                        showSubtitlesSheet = false
                        showAudioSheet = false
                        showSoundBooster = false
                        showEnhanceSheet = false
                        showPictureSheet = false
                        showSettingsSheet = false
                        showCountdownSheet = false
                        showWatchTogetherSheet = false
                        showPlaybackSettingsModal = false
                        try {
                            val vs = exoPlayer.videoSize
                            val params = buildPipParams(
                                context = context,
                                isPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady,
                                videoWidth = vs.width,
                                videoHeight = vs.height,
                                autoEnter = exoPlayer.isPlaying || exoPlayer.playWhenReady
                            )
                            act.enterPictureInPictureMode(params)
                        } catch (e: Exception) {
                            Log.w("PlayerDialog", "Failed to enter PiP mode: ${e.message}")
                            aspectRatioToastMessage = "Enable Picture-in-Picture in App Settings"
                        }
                    }

                    SideEffect {
                        enterPipTrigger = { enterPipMode() }
                    }

                    LaunchedEffect(exoPlayer, isPlaying, effectiveInPip) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                            try {
                                val vs = exoPlayer.videoSize
                                activity.setPictureInPictureParams(
                                    buildPipParams(
                                        context = context,
                                        isPlaying = isPlaying,
                                        videoWidth = vs.width,
                                        videoHeight = vs.height,
                                        autoEnter = isPlaying
                                    )
                                )
                            } catch (_: Exception) {
                            }
                        }
                    }

                    DisposableEffect(activity, exoPlayer) {
                        val mainAct = activity as? MainActivity
                        mainAct?.onUserLeaveHintPipHandler = {
                            if (exoPlayer.isPlaying || exoPlayer.playWhenReady) {
                                enterPipMode()
                            }
                        }

                        val pipReceiver = object : BroadcastReceiver() {
                            override fun onReceive(ctx: Context?, intent: Intent?) {
                                if (intent?.action != ACTION_PIP_CONTROL) return
                                when (intent.getIntExtra(EXTRA_PIP_COMMAND, -1)) {
                                    PIP_CMD_PLAY_PAUSE -> {
                                        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        if (exoPlayer.isPlaying) {
                                            pausePlayback()
                                            wtController?.onLocalPause(pos)
                                        } else {
                                            resumeOrPlay()
                                            wtController?.onLocalPlay(pos)
                                        }
                                    }
                                    PIP_CMD_REWIND -> {
                                        val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                        exoPlayer.seekTo(target)
                                        livePositionRef.set(target)
                                        secondarySubtitleClockMs.longValue = target
                                        if (showControls) currentPositionMs = target
                                        resumePositionRef.longValue = target
                                        wtController?.onLocalSeek(target)
                                    }
                                    PIP_CMD_FORWARD -> {
                                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                                        val target = if (dur > 0L) {
                                            (exoPlayer.currentPosition + 10_000L).coerceAtMost(dur)
                                        } else {
                                            exoPlayer.currentPosition + 10_000L
                                        }
                                        exoPlayer.seekTo(target)
                                        livePositionRef.set(target)
                                        secondarySubtitleClockMs.longValue = target
                                        if (showControls) currentPositionMs = target
                                        resumePositionRef.longValue = target
                                        wtController?.onLocalSeek(target)
                                    }
                                }
                            }
                        }

                        ContextCompat.registerReceiver(
                            context,
                            pipReceiver,
                            IntentFilter(ACTION_PIP_CONTROL),
                            ContextCompat.RECEIVER_NOT_EXPORTED
                        )

                        onDispose {
                            mainAct?.onUserLeaveHintPipHandler = null
                            try {
                                context.unregisterReceiver(pipReceiver)
                            } catch (_: Exception) {
                            }
                        }
                    }

                    fun performDoubleTapSeek(deltaSeconds: Int) {
                        val side = if (deltaSeconds < 0) "left" else "right"
                        val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                        val targetMs = if (maxDur > 0L) {
                            (exoPlayer.currentPosition + deltaSeconds * 1000L).coerceIn(0L, maxDur)
                        } else {
                            (exoPlayer.currentPosition + deltaSeconds * 1000L).coerceAtLeast(0L)
                        }
                        exoPlayer.seekTo(targetMs)
                        livePositionRef.set(targetMs)
                        secondarySubtitleClockMs.longValue = targetMs
                        if (showControls) currentPositionMs = targetMs
                        resumePositionRef.longValue = targetMs
                        doubleTapSeekSeconds = if (doubleTapSeekSide == side) {
                            doubleTapSeekSeconds + kotlin.math.abs(deltaSeconds)
                        } else {
                            kotlin.math.abs(deltaSeconds)
                        }
                        doubleTapSeekSide = side
                        doubleTapSeekNonce++
                    }

                    val effectiveExoSpeed = if (wtActive && !wtHost) {
                        wtNudgedSpeed ?: playbackSpeed
                    } else {
                        playbackSpeed
                    }
                    LaunchedEffect(exoPlayer, effectiveExoSpeed, playbackSpeed) {
                        exoPlayer.playbackParameters = PlaybackParameters(effectiveExoSpeed)
                        liveRenderState.playbackSpeed = effectiveExoSpeed
                    }

                    LaunchedEffect(exoPlayer) {
                        val parsed = extractEmbeddedAudioTracks(exoPlayer.currentTracks, selectedAudioType)
                        if (parsed.isNotEmpty()) {
                            embeddedAudioTracks = parsed
                            parsed.firstOrNull { it.isSelected }?.let { selectedEmbeddedAudioKey = it.key }
                        }
                    }

                    LaunchedEffect(exoPlayer, pendingAudioTrackSelection) {
                        val target = pendingAudioTrackSelection ?: return@LaunchedEffect
                        val builder = exoPlayer.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(TrackSelectionOverride(target.trackGroup, target.trackIndex))
                        exoPlayer.trackSelectionParameters = builder.build()
                        selectedEmbeddedAudioKey = target.key
                        embeddedAudioTracks = embeddedAudioTracks.map { it.copy(isSelected = it.key == target.key) }
                        pendingAudioTrackSelection = null
                    }

                    LaunchedEffect(exoPlayer, videoTrackSelectionNonce) {
                        if (videoTrackSelectionNonce <= 0) return@LaunchedEffect
                        val target = pendingVideoTrackSelection
                        val mode = videoQualityMode
                        val (maxW, maxH) = VideoQualitySelector.resolveMaxVideoConstraints(
                            mode = mode,
                            manualWidth = target?.width ?: 0,
                            manualHeight = target?.height ?: 0
                        )
                        val builder = exoPlayer.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                            .setMaxVideoSize(maxW, maxH)
                            .setMaxVideoBitrate(VideoQualitySelector.DEFAULT_MAX_VIDEO_BITRATE)
                        val hasMatchingTrackGroup = target != null &&
                            exoPlayer.currentTracks.groups.any { it.mediaTrackGroup == target.trackGroup }
                        if (mode == VideoQualityMode.MANUAL && target != null && hasMatchingTrackGroup) {
                            builder.setOverrideForType(TrackSelectionOverride(target.trackGroup, target.trackIndex))
                            selectedVideoTrackKey = target.key
                            embeddedVideoTracks = embeddedVideoTracks.map { it.copy(isSelected = it.key == target.key) }
                        } else {
                            selectedVideoTrackKey = if (mode == VideoQualityMode.AUTO_MAX) null else {
                                embeddedVideoTracks.firstOrNull { it.isSelected }?.key
                            }
                        }
                        exoPlayer.trackSelectionParameters = builder.build()
                    }

                    LaunchedEffect(exoPlayer, subtitlesEnabled, selectedSubtitleTrack, embeddedTextTrackLabels) {
                        applySubtitleTrackSelection(
                            exoPlayer = exoPlayer,
                            enabled = subtitlesEnabled,
                            selectedTrackLabel = selectedSubtitleTrack
                        )
                    }

                    val latestShowControls by rememberUpdatedState(showControls)
                    val latestSkipTimes by rememberUpdatedState(skipTimes)
                    val latestAutoSkipIntroOutro by rememberUpdatedState(autoSkipIntroOutro)
                    val latestIsControlsLocked by rememberUpdatedState(isControlsLocked)
                    val latestSecondaryEnabled by rememberUpdatedState(
                        subtitlesEnabled && !secondarySubtitleTrack.isNullOrBlank() && secondaryCues.isNotEmpty()
                    )
                    LaunchedEffect(showControls) {
                        if (showControls) {
                            currentPositionMs = livePositionRef.get()
                        }
                    }
                    LaunchedEffect(subtitlesEnabled, secondarySubtitleTrack, secondaryCues) {
                        if (subtitlesEnabled && !secondarySubtitleTrack.isNullOrBlank() && secondaryCues.isNotEmpty()) {
                            secondarySubtitleClockMs.longValue = livePositionRef.get()
                        }
                    }
                    LaunchedEffect(exoPlayer) {
                        var tick = 0
                        while (true) {
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val dur = exoPlayer.duration.coerceAtLeast(0L)
                            val readyAndPlaying = exoPlayer.playbackState == Player.STATE_READY && exoPlayer.isPlaying
                            if (serverRecoveryTracker.onPlaybackStateTick(
                                    nowMs = SystemClock.elapsedRealtime(),
                                    isReadyAndPlaying = readyAndPlaying,
                                    serverMarkedFailed = selectedServer?.sourceId?.let { it in transportFailedSourceIds } == true,
                                )
                            ) {
                                selectedServer?.sourceId?.let { recoveredId ->
                                    transportFailedSourceIds = transportFailedSourceIds - recoveredId
                                }
                            }
                            livePositionRef.set(pos)
                            if (pos > 0L) {
                                resumePositionRef.longValue = pos
                            }
                            if (dur != durationMs) {
                                durationMs = dur
                            }
                            if (latestShowControls) {
                                currentPositionMs = pos
                            }
                            if (latestSecondaryEnabled) {
                                secondarySubtitleClockMs.longValue = pos
                            }
                            val segNow = latestSkipTimes.activeSegmentAt(pos)
                            if (segNow != activeSkipSegment) {
                                activeSkipSegment = segNow
                            }
                            if (latestWtState.isSessionActive || latestWtState.phase is WatchTogetherPhase.Joining) {
                                wtController?.updateLocalPlaybackState(
                                    animeId = anime.id,
                                    episodeNumber = episode.episodeNumber,
                                    positionMs = pos,
                                    isPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady,
                                    isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
                                    isUserScrubbing = isUserScrubbing || heldPlayback?.direction == PlaybackHold.REWIND,
                                    playbackSpeed = playbackSpeed,
                                )
                            }
                            val canAutoSkip = !latestWtState.isSessionActive || latestWtState.isHost
                            if (canAutoSkip && heldPlayback == null && segNow != null && latestAutoSkipIntroOutro && !latestIsControlsLocked) {
                                val segKey = "${segNow.type}_${segNow.startMs}"
                                if (segKey !in autoSkippedSegmentKeys && pos >= segNow.startMs && pos < segNow.endMs - 1500L) {
                                    autoSkippedSegmentKeys = autoSkippedSegmentKeys + segKey
                                    pendingUndoSkip = segNow to pos
                                    val target = if (dur > 0L) segNow.endMs.coerceAtMost(dur) else segNow.endMs
                                    exoPlayer.seekTo(target)
                                    livePositionRef.set(target)
                                    resumePositionRef.longValue = target
                                    if (latestShowControls) {
                                        currentPositionMs = target
                                    }
                                    if (latestSecondaryEnabled) {
                                        secondarySubtitleClockMs.longValue = target
                                    }
                                    activeSkipSegment = latestSkipTimes.activeSegmentAt(target)
                                    latestOnSaveProgress?.invoke(target, dur)
                                    wtController?.onLocalSeek(target)
                                }
                            }
                            if (tick % 16 == 0 && (pos > 2_000L || dur > 0L)) {
                                latestOnSaveProgress?.invoke(pos, dur)
                            }
                            tick++
                            delay(250)
                        }
                    }

                    val durationBucket = if (durationMs > 60_000L) (durationMs / 5_000L).toInt() else 0
                    LaunchedEffect(anime.id, anime.malId, episode.episodeNumber, durationBucket) {
                        if (durationMs > 60_000L) {
                            skipTimes = AniSkipApi.getSkipTimes(
                                anime = anime,
                                episodeNumber = episode.episodeNumber,
                                episodeLengthSec = durationMs / 1000.0,
                            ).withNextEpisode(durationMs, latestOnNextEpisode != null)
                        }
                    }

                    LaunchedEffect(
                        playerView,
                        captionStyle,
                        isLandscape,
                        effectiveInPip,
                        isFullscreenMode,
                        viewportWidthDp,
                        viewportHeightDp,
                        measuredVideoAspectRatio,
                        pictureMode,
                        showControls
                    ) {
                        ensureSubtitleParentForMode(
                            playerView = playerView,
                            unscaledSubtitleHost = subtitleHostView,
                            useUnscaledOverlay = !effectiveInPip
                        )
                        applyCaptionStyle(
                            context = context,
                            subtitleView = playerView.subtitleView,
                            style = captionStyle,
                            isLandscape = isLandscape,
                            isInPip = effectiveInPip,
                            isFullscreen = isFullscreenMode,
                            viewportWidthDp = viewportWidthDp,
                            viewportHeightDp = viewportHeightDp,
                            videoAspectRatio = measuredVideoAspectRatio,
                            videoFillsHeight = pictureMode == VideoPictureMode.COVER || pictureMode == VideoPictureMode.STRETCH,
                            isClassic43 = pictureMode == VideoPictureMode.CLASSIC_4_3,
                            areControlsVisible = showControls
                        )
                        playerView.subtitleView?.requestLayout()
                    }

                    LaunchedEffect(playerView, subtitlesEnabled, selectedSubtitleTrack) {
                        val showCaptions = subtitlesEnabled && selectedSubtitleTrack != "Off"
                        playerView.subtitleView?.apply {
                            if (!showCaptions) {
                                setCues(emptyList())
                                alpha = 0f
                                visibility = View.GONE
                            } else {
                                alpha = 1f
                                visibility = View.VISIBLE
                            }
                        }
                    }

                    LaunchedEffect(playerView, exoPlayer, pictureMode, effectiveInPip, isLandscape, isFullscreenMode, measuredVideoAspectRatio) {
                        val targetResize = if (effectiveInPip) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } else {
                            pictureMode.exoResizeMode
                        }
                        ensurePlayerViewCentered(playerView, targetResize)
                        exoPlayer.videoScalingMode = if (!effectiveInPip && pictureMode == VideoPictureMode.COVER) {
                            C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                        } else {
                            C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                        }
                        playerView.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)?.requestLayout()
                        playerView.requestLayout()
                    }

                    DisposableEffect(exoPlayer) {
                        if (com.kanime.app.data.anilist.accountsEnabled) {
                            listTracker[0] = com.kanime.app.data.anilist.PlaybackCompletion(exoPlayer, anime, episode)
                        }
                        if (com.kanime.app.BuildConfig.WRAPPED) {
                            tracker[0] = com.kanime.app.data.stats.PlaybackTracker(exoPlayer, anime, episode.episodeNumber)
                        }
                        playbackBridge.activeExoPlayer = exoPlayer
                        playerView.player = exoPlayer
                        fun filterCurrentCues() {
                            val filtered = SubtitleCueSanitizer.filterCues(exoPlayer.currentCues.cues) ?: return
                            playerView.subtitleView?.setCues(filtered)
                        }
                        // onEvents runs after PlayerView's onCues. A posted update could
                        // otherwise overwrite a newer subtitle after a seek or track switch.
                        val cueFilter = object : Player.Listener {
                            override fun onEvents(player: Player, events: Player.Events) {
                                if (events.contains(Player.EVENT_CUES)) filterCurrentCues()
                            }
                        }
                        exoPlayer.addListener(cueFilter)
                        filterCurrentCues()
                        playerView.onResume()
                        onDispose {
                            exoPlayer.removeListener(cueFilter)
                            if (heldPlayback?.player === exoPlayer) endPlaybackHold()
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val dur = exoPlayer.duration.coerceAtLeast(0L)
                            if (pos > 0L) resumePositionRef.longValue = pos
                            if (pos > 0L || dur > 0L) {
                                latestOnSaveProgress?.invoke(pos, dur)
                            }
                            resumePlayWhenReadyRef.value = exoPlayer.playWhenReady || exoPlayer.isPlaying
                            if (playbackBridge.activeExoPlayer === exoPlayer) {
                                playbackBridge.activeExoPlayer = null
                            }
                            if (playerView.player === exoPlayer) {
                                playerView.player = null
                            }
                            tracker[0]?.close()
                            tracker[0] = null
                            listTracker[0]?.close()
                            listTracker[0] = null
                            exoPlayer.release()
                        }
                    }

                    // Keep the local mix through mute, PTT and reconnects. The slider updates
                    // ExoPlayer directly without recomposing the player or changing system volume.
                    if (wtActive && wtController != null) {
                        val volumeScope = rememberCoroutineScope()
                        DisposableEffect(exoPlayer, wtController) {
                            val previousVolume = exoPlayer.volume
                            val volumeJob = volumeScope.launch {
                                wtController.volumes.map { it.anime }.distinctUntilChanged().collect { percent ->
                                    exoPlayer.volume = previousVolume * (percent / 100f)
                                }
                            }
                            onDispose {
                                volumeJob.cancel()
                                exoPlayer.volume = previousVolume
                            }
                        }
                    }

                    // Passthrough sends the encoded bitstream straight to the output, so
                    // PCM-session audio effects cannot apply — keep them disengaged while on.
                    // Keep effects detached for the call so holding/releasing PTT never
                    // repeatedly allocates Android audio effects on low-memory devices.
                    if (!audioPassthroughEnabled && !wtVoiceActive) {
                        PlayerSoundBoostEffect(exoPlayer, soundBoostLevel) { soundBoostUnavailable = it }
                        PlayerAudioNightModeEffect(exoPlayer, nightModeAudio) { nightModeUnavailable = it }
                    }

                    // Display Refresh Rate Matching (syncs 60fps when motion interpolation is active, else native 24fps)
                    DisposableEffect(playerView, detectedVideoFrameRate, matchDisplayFrameRate, smoothMotion60Fps, videoEffectsDisabledByError, effectiveInPip) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val surface = (playerView.videoSurfaceView as? SurfaceView)?.holder?.surface
                            if (surface != null && surface.isValid) {
                                val effectiveTargetFps = if (
                                    smoothMotion60Fps &&
                                    !videoEffectsDisabledByError &&
                                    detectedVideoFrameRate in 10f..48f
                                ) {
                                    60f
                                } else {
                                    detectedVideoFrameRate
                                }
                                val targetRate = if (matchDisplayFrameRate && !effectiveInPip && effectiveTargetFps > 0f) {
                                    effectiveTargetFps
                                } else {
                                    0f
                                }
                                runCatching {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        surface.setFrameRate(
                                            targetRate,
                                            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                                            Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                                        )
                                    } else {
                                        surface.setFrameRate(
                                            targetRate,
                                            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
                                        )
                                    }
                                }
                            }
                        }
                        onDispose {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val surface = (playerView.videoSurfaceView as? SurfaceView)?.holder?.surface
                                if (surface != null && surface.isValid) {
                                    runCatching {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            surface.setFrameRate(
                                                0f,
                                                Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                                                Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                                            )
                                        } else {
                                            surface.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    fun skipSegmentTo(seg: SkipSegment) {
                        val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                        val canAdvance = !latestWtState.isSessionActive || latestWtState.isHost
                        if (seg.label == NEXT_EPISODE_LABEL && canAdvance && !autoPlayTriggered.value) {
                            autoPlayTriggered.value = true
                            latestOnSaveProgress?.invoke(maxDur, maxDur)
                            latestOnNextEpisode?.invoke()
                            return
                        }
                        val target = if (maxDur > 0L) seg.endMs.coerceAtMost(maxDur) else seg.endMs
                        exoPlayer.seekTo(target)
                        livePositionRef.set(target)
                        secondarySubtitleClockMs.longValue = target
                        if (showControls) currentPositionMs = target
                        activeSkipSegment = skipTimes.activeSegmentAt(target)
                        resumePositionRef.longValue = target
                        latestOnSaveProgress?.invoke(target, maxDur)
                        aspectRatioToastMessage = seg.label.replace("Skip ", "Skipped ")
                    }

                    SideEffect {
                        playbackBridge.activeExoPlayer = exoPlayer
                        playbackBridge.measuredVideoAspectRatio = measuredVideoAspectRatio
                        playbackBridge.bufferedPositionMsProvider = { exoPlayer.bufferedPosition.coerceAtLeast(0L) }
                        playbackBridge.playOrResume = ::resumeOrPlay
                        playbackBridge.pause = ::pausePlayback
                        playbackBridge.seekTo = { targetMs ->
                            exoPlayer.seekTo(targetMs)
                            livePositionRef.set(targetMs)
                            secondarySubtitleClockMs.longValue = targetMs
                            if (showControls) currentPositionMs = targetMs
                            activeSkipSegment = skipTimes.activeSegmentAt(targetMs)
                            resumePositionRef.longValue = targetMs
                        }
                        playbackBridge.doubleTapSeek = ::performDoubleTapSeek
                        playbackBridge.skipSegment = ::skipSegmentTo
                        playbackBridge.enterPip = ::enterPipMode
                    }
    } else {
        LaunchedEffect(Unit) {
            playbackBridge.activeExoPlayer = null
            playbackBridge.bufferedPositionMsProvider = { 0L }
            enterPipTrigger = null
        }
    }

    // The movable content below is created once, so plain captured values (PiP/fullscreen flags,
    // orientation) would stay frozen at their first-composition value. Keep them in state so the
    // video surface always adopts the current mode.
    val latestEffectiveInPip by rememberUpdatedState(effectiveInPip)
    val latestIsFullscreenMode by rememberUpdatedState(isFullscreenMode)
    val latestIsLandscape by rememberUpdatedState(isLandscape)

    val sharedVideoSurface = remember(playerView, subtitleHostView) {
        movableContentOf {
            val baseScaleX = when {
                latestEffectiveInPip -> 1f
                pictureMode == VideoPictureMode.CLASSIC_4_3 -> 0.75f
                !latestIsFullscreenMode && pictureMode == VideoPictureMode.COVER -> 1.18f
                !latestIsFullscreenMode && pictureMode == VideoPictureMode.STRETCH -> 1.16f
                else -> 1f
            }
            val baseScaleY = when {
                latestEffectiveInPip -> 1f
                !latestIsFullscreenMode && pictureMode == VideoPictureMode.COVER -> 1.18f
                else -> 1f
            }
            val zoomFactor = if (latestEffectiveInPip) 1f else videoZoom

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .onSizeChanged { size ->
                        if (size.width > 0 && size.height > 0 && density > 0f) {
                            viewportWidthDp = size.width / density
                            viewportHeightDp = size.height / density
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = {
                        (playerView.parent as? ViewGroup)?.removeView(playerView)
                        playerView
                    },
                    update = { pv ->
                        val targetPlayer = playbackBridge.activeExoPlayer
                        if (pv.player !== targetPlayer) pv.player = targetPlayer
                        val targetResize = if (latestEffectiveInPip) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } else {
                            pictureMode.exoResizeMode
                        }
                        val sizeChangedBefore = pv.resizeMode != targetResize
                        ensurePlayerViewCentered(pv, targetResize)
                        ensureSubtitleParentForMode(
                            playerView = pv,
                            unscaledSubtitleHost = subtitleHostView,
                            useUnscaledOverlay = !latestEffectiveInPip
                        )
                        val showCaptions = subtitlesEnabled && selectedSubtitleTrack != "Off"
                        pv.subtitleView?.let { sv ->
                            val targetVis = if (showCaptions) View.VISIBLE else View.GONE
                            val targetAlpha = if (showCaptions) 1f else 0f
                            if (sv.visibility != targetVis || sv.alpha != targetAlpha) {
                                if (!showCaptions) sv.setCues(emptyList())
                                sv.alpha = targetAlpha
                                sv.visibility = targetVis
                            }
                        }
                        if (sizeChangedBefore) {
                            pv.requestLayout()
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = baseScaleX * zoomFactor
                            scaleY = baseScaleY * zoomFactor
                        }
                )

                // A stalled ExoPlayer otherwise looks like a broken/frozen picture with no feedback.
                PlayerBufferingOverlay(
                    visible = showBufferingIndicator,
                    controlsVisible = showControls,
                    bufferedAheadMs = {
                        playbackBridge.bufferedPositionMsProvider() - livePositionRef.get()
                    }
                )

                if (!latestEffectiveInPip) {
                    val subtitleInsetsModifier = if (latestIsFullscreenMode && latestIsLandscape) {
                        Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    } else {
                        Modifier
                    }
                    AndroidView(
                        factory = {
                            (subtitleHostView.parent as? ViewGroup)?.removeView(subtitleHostView)
                            subtitleHostView
                        },
                        update = { host ->
                            ensureSubtitleParentForMode(
                                playerView = playerView,
                                unscaledSubtitleHost = host,
                                useUnscaledOverlay = true
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(subtitleInsetsModifier)
                    )
                }

                if (!latestEffectiveInPip && subtitlesEnabled && !secondarySubtitleTrack.isNullOrBlank() && secondaryCues.isNotEmpty()) {
                    val isTabletViewport = (viewportHeightDp >= 600f && viewportWidthDp >= 600f)
                    val isCompactViewport = !latestIsFullscreenMode || viewportWidthDp in 1f..679f || viewportHeightDp in 1f..369f
                    val secondaryTopOffset = when {
                        !latestIsFullscreenMode -> if (showControls) 44.dp else 10.dp
                        showControls && isTabletViewport -> 74.dp
                        showControls && isCompactViewport -> 54.dp
                        showControls -> 64.dp
                        isTabletViewport -> 24.dp
                        else -> 16.dp
                    }
                    val secondaryCutoutModifier = if (latestIsFullscreenMode) {
                        if (latestIsLandscape) {
                            Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        } else {
                            Modifier.windowInsetsPadding(WindowInsets.displayCutout)
                        }
                    } else {
                        Modifier
                    }
                    SecondarySubtitleOverlay(
                        positionState = secondarySubtitleClockMs,
                        secondaryCues = secondaryCues,
                        enabled = true,
                        trackLabel = secondarySubtitleTrack,
                        textColor = Color(captionStyle.textColor.argb),
                        backgroundArgb = captionStyle.background.argb,
                        isBold = captionStyle.isBold,
                        compact = !latestIsFullscreenMode || isCompactViewport,
                        tablet = latestIsFullscreenMode && isTabletViewport,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .then(secondaryCutoutModifier)
                            .padding(
                                top = secondaryTopOffset,
                                start = if (latestIsFullscreenMode && latestIsLandscape) 32.dp else 18.dp,
                                end = if (latestIsFullscreenMode && latestIsLandscape) 32.dp else 18.dp
                            )
                    )
                }
            }
        }
    }

    val dynamicColor by ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle()

    val inlineQualityLabel = remember(
        selectedServer,
        activeVideoTrack,
        selectedVideoTrackKey,
        playingOfflineDownload
    ) {
        VideoQualitySelector.resolveQualityChipLabel(
            activeVideoShortLabel = activeVideoTrack?.shortLabel,
            selectedServerName = if (playingOfflineDownload != null) "Offline" else selectedServer?.name
        )
    }
    val inlineSubtitleLabel = subtitleChipLabel(subtitlesEnabled, selectedSubtitleTrack)
    val inlineEnhanceLabel = if (isVideoEnhanced) qualityBadgeText else "Enhance"
    val inlineStatus = when (val res = resolutionState) {
        is StreamResolutionState.Loading -> InlinePlayerStatus.Loading(res.message, activePluginLabel)
        is StreamResolutionState.Error -> InlinePlayerStatus.Error(res.message, availableServers.isNotEmpty())
        is StreamResolutionState.Success -> InlinePlayerStatus.Ready
    }
    val inlineUiState = InlinePlayerUiState(
        episodeNumber = episode.episodeNumber,
        episodeHeading = formattedEpisodeHeading,
        animeTitle = anime.title,
        isPlaying = isPlaying,
        showControls = showControls,
        currentPositionMs = currentPositionMs,
        durationMs = durationMs,
        bufferedPositionMs = if (showControls) playbackBridge.bufferedPositionMsProvider() else 0L,
        seekSegments = seekSegments,
        qualityLabel = inlineQualityLabel,
        subtitleLabel = inlineSubtitleLabel,
        audioLabel = activeAudioShortLabel,
        enhanceLabel = inlineEnhanceLabel,
        isVideoEnhanced = isVideoEnhanced,
        subtitlesEnabled = subtitlesEnabled,
        playbackSpeed = playbackSpeed,
        hasPreviousEpisode = onPreviousEpisode != null,
        hasNextEpisode = onNextEpisode != null,
        nextAiringEpisode = if (showPlayerCountdown) playerNextEp else null,
        nextAiringAtSec = if (showPlayerCountdown) playerNextAtSec else null,
        status = inlineStatus
    )

    val watchTogetherSubtitle = wtSummary?.let { (code, count) ->
        stringResource(R.string.watch_together_subtitle_active, code, count)
    } ?: stringResource(R.string.watch_together_subtitle_idle)

    fun handleUserPlayPauseToggle() {
        val pos = livePositionRef.get().coerceAtLeast(0L)
        if (isPlaying) {
            playbackBridge.pause()
            wtController?.onLocalPause(pos)
        } else {
            playbackBridge.playOrResume()
            wtController?.onLocalPlay(pos)
        }
    }

    fun handleUserSeekTo(targetMs: Long) {
        playbackBridge.seekTo(targetMs)
        wtController?.onLocalSeek(targetMs)
    }

    fun handleUserDoubleTapSeek(deltaSeconds: Int) {
        playbackBridge.doubleTapSeek(deltaSeconds)
        wtController?.onLocalSeek(livePositionRef.get())
    }

    // Collect programmatic Watch Together commands without re-entering onLocal* gesture hooks.
    LaunchedEffect(wtController, anime.id, episode.episodeNumber) {
        val controller = wtController ?: return@LaunchedEffect
        controller.commands.collect { cmd ->
            when (cmd) {
                is WatchTogetherCommand.Play -> {
                    cmd.positionMs?.let { target ->
                        if (kotlin.math.abs(livePositionRef.get() - target) > 400L) {
                            playbackBridge.seekTo(target)
                        }
                    }
                    playbackBridge.playOrResume()
                }
                WatchTogetherCommand.Pause -> {
                    playbackBridge.pause()
                }
                is WatchTogetherCommand.SeekTo -> {
                    playbackBridge.seekTo(cmd.positionMs)
                }
                is WatchTogetherCommand.SetPlaybackSpeed -> {
                    val roomSpeed = latestWtState.activeRoom?.playbackSpeed
                    if (roomSpeed != null && kotlin.math.abs(cmd.speed - roomSpeed) <= 0.001f) {
                        wtNudgedSpeed = null
                        endPlaybackHold()
                        preferredSpeed = cmd.speed
                    } else {
                        wtNudgedSpeed = cmd.speed
                    }
                }
                is WatchTogetherCommand.SwitchEpisode -> {
                    if (cmd.animeId == anime.id && cmd.episodeNumber == episode.episodeNumber) {
                        if (kotlin.math.abs(livePositionRef.get() - cmd.positionMs) > 400L) {
                            playbackBridge.seekTo(cmd.positionMs)
                        }
                        if (cmd.playing) playbackBridge.playOrResume() else playbackBridge.pause()
                    } else {
                        latestOnWatchTogetherSwitchEpisode?.invoke(cmd.animeId, cmd.episodeNumber, cmd.positionMs)
                    }
                }
            }
        }
    }

    val inlineSlots = if (shouldRenderInline) {
        InlinePlayerSlots(
            playingEpisodeNumber = episode.episodeNumber,
            pauseForReading = {
                playbackBridge.pause()
                if (isPlaying) wtController?.onLocalPause(livePositionRef.get().coerceAtLeast(0L))
            },
            viewport = { slotModifier ->
                InlinePlayerViewport(
                    state = inlineUiState,
                    dynamicColor = dynamicColor,
                    videoSurface = {
                        if (activeStream != null) {
                            sharedVideoSurface()
                        }
                    },
                    onScrubbingChanged = { isUserScrubbing = it },
                    videoOverlayExtras = {
                        DoubleTapSeekOverlay(
                            side = doubleTapSeekSide,
                            seconds = doubleTapSeekSeconds,
                            compact = true
                        )
                        SkipSegmentOverlay(
                            segment = activeSkipSegment,
                            compact = true,
                            bottomPadding = if (showControls) 56.dp else 12.dp,
                            endPadding = 12.dp,
                            onSkip = { seg ->
                                playbackBridge.skipSegment(seg)
                                wtController?.onLocalSeek(livePositionRef.get())
                            }
                        )
                        AutoSkipUndoOverlay(
                            undoState = pendingUndoSkip,
                            compact = true,
                            bottomPadding = if (showControls) 56.dp else 12.dp,
                            endPadding = 12.dp,
                            onUndo = { (_, originalPosMs) ->
                                playbackBridge.seekTo(originalPosMs)
                                wtController?.onLocalSeek(originalPosMs)
                                pendingUndoSkip = null
                                aspectRatioToastMessage = "Restored before skip"
                            }
                        )
                        WatchTogetherVideoOverlay(
                            room = wtOverlay,
                            controlsVisible = showControls,
                            controlsLocked = false,
                            compact = true,
                            onOpenSheet = { showWatchTogetherSheet = true },
                            onSendReaction = { emoji -> wtController?.sendReaction(emoji) },
                        )
                    },
                    onCloseClick = onDismiss,
                    onFullscreenClick = { enterFullscreen() },
                    onPipClick = { playbackBridge.enterPip() },
                    onSettingsClick = { showSettingsSheet = true },
                    onToggleControls = { showControls = !showControls },
                    onPlayPauseToggle = { handleUserPlayPauseToggle() },
                    onRewind10 = { handleUserDoubleTapSeek(-10) },
                    onForward10 = { handleUserDoubleTapSeek(+10) },
                    onDoubleTapLeft = { handleUserDoubleTapSeek(-10) },
                    onDoubleTapRight = { handleUserDoubleTapSeek(+10) },
                    onSpeedLongPress = ::handleSpeedLongPress,
                    onSeekTo = { targetMs -> handleUserSeekTo(targetMs) },
                    onRetryClick = { retryPlaybackStream() },
                    onSwitchSourceClick = { showSourceSheet = true },
                    onServersClick = { showStreamsSheet = true },
                    modifier = slotModifier
                )
            },
            controlsBar = {
                InlinePlayerControlsBar(
                    state = inlineUiState,
                    onQualityClick = { showStreamsSheet = true },
                    onSubtitlesClick = { showSubtitlesSheet = true },
                    onAudioClick = { showAudioSheet = true },
                    onSpeedClick = { showSpeedSheet = true },
                    onEnhanceClick = { showEnhanceSheet = true },
                    onPreviousEpisodeClick = { onPreviousEpisode?.invoke() },
                    onNextEpisodeClick = { onNextEpisode?.invoke() },
                    watchTogetherActive = wtActive,
                    onWatchTogetherClick = { showWatchTogetherSheet = true }
                )
            }
        )
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        content(inlineSlots)

        if (!shouldRenderInline) {
            KAnimeTheme(
                darkTheme = true,
                dynamicColor = dynamicColor,
                updateSystemBars = false,
                animateTransition = false,
                playerGlass = true
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim)
                        .pointerInput(Unit) {}
                ) {
                    if (effectiveInPip) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeStream != null) {
                                sharedVideoSurface()
                            } else {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    } else if (!isFullscreenMode) {
                        when (val state = resolutionState) {
                            is StreamResolutionState.Loading, is StreamResolutionState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.background)
                                        .statusBarsPadding()
                                ) {
                                    InlinePlayerViewport(
                                        state = inlineUiState,
                                        dynamicColor = dynamicColor,
                                        videoSurface = {},
                                        onCloseClick = onDismiss,
                                        onFullscreenClick = { enterFullscreen() },
                                        onPipClick = {},
                                        onSettingsClick = { showSettingsSheet = true },
                                        onToggleControls = {},
                                        onPlayPauseToggle = {},
                                        onRewind10 = {},
                                        onForward10 = {},
                                        onDoubleTapLeft = {},
                                        onDoubleTapRight = {},
                                        onSeekTo = {},
                                        onRetryClick = { retryPlaybackStream() },
                                        onSwitchSourceClick = { showSourceSheet = true },
                                        onServersClick = { showStreamsSheet = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                    )
                                }
                            }
                            is StreamResolutionState.Success -> {
                                val fallbackDuration = anime.duration.ifBlank { if (durationMs > 0L) formatTime(durationMs) else "24:00" }
                                val portraitEpisodes = remember(anime, fallbackDuration, spoilers) {
                                    anime.episodeList.map { it.toPlayerEpisode(anime, fallbackDuration, spoilers) }
                                }
                                val currentPortraitEpisode = remember(portraitEpisodes, episode, anime, durationMs, spoilers) {
                                    portraitEpisodes.firstOrNull { it.number == episode.episodeNumber }
                                        ?: episode.toPlayerEpisode(
                                            anime, if (durationMs > 0L) formatTime(durationMs) else fallbackDuration, spoilers
                                        )
                                }

                                val portraitQualityChipLabel = remember(selectedServer, activeVideoTrack, playingOfflineDownload) {
                                    VideoQualitySelector.resolveQualityChipLabel(
                                        activeVideoShortLabel = activeVideoTrack?.shortLabel,
                                        selectedServerName = if (playingOfflineDownload != null) "Offline" else selectedServer?.name
                                    )
                                }

                                val portraitSubtitleChipLabel = remember(subtitlesEnabled, selectedSubtitleTrack) {
                                    subtitleChipLabel(subtitlesEnabled, selectedSubtitleTrack)
                                }

                                val portraitUiState = KanimePlayerUiState(
                                    animeId = anime.id,
                                    animeTitle = anime.title,
                                    animePosterUrl = anime.coverUrl,
                                    rating = qualityBadgeText,
                                    currentEpisode = currentPortraitEpisode,
                                    episodes = portraitEpisodes.ifEmpty { listOf(currentPortraitEpisode) },
                                    isPlaying = isPlaying,
                                    showControls = showControls,
                                    currentPositionMs = currentPositionMs,
                                    durationMs = durationMs,
                                    bufferedPositionMs = if (showControls) playbackBridge.bufferedPositionMsProvider() else 0L,
                                    seekSegments = seekSegments,
                                    currentQualityLabel = portraitQualityChipLabel,
                                    currentSubtitleLabel = portraitSubtitleChipLabel,
                                    playbackSpeed = playbackSpeed,
                                    hasNextEpisode = onNextEpisode != null,
                                    nextAiringEpisode = if (showPlayerCountdown) playerNextEp else null,
                                    nextAiringAtSec = if (showPlayerCountdown) playerNextAtSec else null,
                                    nextAiringTitle = upcomingMetaEpisode?.title,
                                    nextAiringSummary = upcomingMetaEpisode?.summary,
                                    nextAiringThumbnailUrl = upcomingCountdownThumb,
                                    totalEpisodes = anime.episodes.takeIf { it > 0 },
                                    animeDuration = anime.duration,
                                    animeStudio = anime.studio,
                                    isUpcomingSeries = AnimeDateFormatter.isUpcomingStatus(anime.status)
                                )

                                KanimePortraitPlayerScreen(
                                    state = portraitUiState,
                                    onOpenHistory = onOpenHistory,
                                    onEpisodeCompletionChange = { number, completed ->
                                        val target = if (number == episode.episodeNumber) episode
                                            else anime.episodeList.firstOrNull { it.episodeNumber == number }
                                        target?.let { WatchHistoryStore.setEpisodeCompleted(anime, it, completed) }
                                    },
                                    videoSurface = {
                                        sharedVideoSurface()
                                    },
                                    onScrubbingChanged = { isUserScrubbing = it },
                                    watchTogetherActive = wtActive,
                                    onWatchTogetherClick = { showWatchTogetherSheet = true },
                                    videoOverlayExtras = {
                                        DoubleTapSeekOverlay(
                                            side = doubleTapSeekSide,
                                            seconds = doubleTapSeekSeconds,
                                            compact = true
                                        )
                                        SkipSegmentOverlay(
                                            segment = activeSkipSegment,
                                            compact = true,
                                            bottomPadding = if (showControls) 56.dp else 12.dp,
                                            endPadding = 12.dp,
                                            onSkip = { seg ->
                                                playbackBridge.skipSegment(seg)
                                                wtController?.onLocalSeek(livePositionRef.get())
                                            }
                                        )
                                        AutoSkipUndoOverlay(
                                            undoState = pendingUndoSkip,
                                            compact = true,
                                            bottomPadding = if (showControls) 56.dp else 12.dp,
                                            endPadding = 12.dp,
                                            onUndo = { (_, originalPosMs) ->
                                                playbackBridge.seekTo(originalPosMs)
                                                wtController?.onLocalSeek(originalPosMs)
                                                pendingUndoSkip = null
                                                aspectRatioToastMessage = "Restored before skip"
                                            }
                                        )
                                        WatchTogetherVideoOverlay(
                                            room = wtOverlay,
                                            controlsVisible = showControls,
                                            controlsLocked = false,
                                            compact = true,
                                            onOpenSheet = { showWatchTogetherSheet = true },
                                            onSendReaction = { emoji -> wtController?.sendReaction(emoji) },
                                        )
                                    },
                                    onBack = onDismiss,
                                    onCastClick = {
                                        aspectRatioToastMessage = "Searching for Google Cast devices..."
                                    },
                                    onSettingsClick = { showSettingsSheet = true },
                                    onFullscreenClick = { enterFullscreen() },
                                    onToggleControls = { showControls = !showControls },
                                    onDoubleTapLeft = { handleUserDoubleTapSeek(-10) },
                                    onDoubleTapRight = { handleUserDoubleTapSeek(+10) },
                                    onSpeedLongPress = ::handleSpeedLongPress,
                                    onPlayPauseToggle = { handleUserPlayPauseToggle() },
                                    onRewind10 = { handleUserDoubleTapSeek(-10) },
                                    onForward10 = { handleUserDoubleTapSeek(+10) },
                                    onSeekTo = { targetMs -> handleUserSeekTo(targetMs) },
                                    onRatingBadgeClick = { showEnhanceSheet = true },
                                    onQualityClick = { showStreamsSheet = true },
                                    onSubtitlesClick = { showSubtitlesSheet = true },
                                    onSpeedClick = { showSpeedSheet = true },
                                    onCountdownElapsed = { countdownRefreshNonce += 1 },
                                    onNextEpisodeClick = { onNextEpisode?.invoke() },
                                    onEpisodeSelect = { selected ->
                                        anime.episodeList
                                            .firstOrNull { it.episodeNumber == selected.number }
                                            ?.let { ep ->
                                                if (ep.episodeNumber != episode.episodeNumber) {
                                                    onSelectEpisode?.invoke(ep)
                                                }
                                            }
                                    }
                                )
                            }
                        }
                    } else {
                        when (val state = resolutionState) {
                            is StreamResolutionState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .safeDrawingPadding()
                                            .padding(horizontal = 24.dp, vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(54.dp)
                                        )
                                        Spacer(modifier = Modifier.height(20.dp))
                                        Text(
                                            text = anime.title,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 360.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = formattedEpisodeHeading,
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 360.dp)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = state.message,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 340.dp)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = activePluginLabel,
                                                color = MaterialTheme.colorScheme.primary,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (showPlayerCountdown && playerNextEp != null && playerNextAtSec != null) {
                                            Spacer(modifier = Modifier.height(14.dp))
                                            EpisodeCountdownChip(
                                                episodeNumber = playerNextEp,
                                                airingAtSec = playerNextAtSec
                                            )
                                        }
                                    }
                                    KanimeIconButton(
                                        onClick = { exitFullscreen() },
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .safeDrawingPadding()
                                            .padding(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.action_back),
                                            tint = IconTint.GREEN.color
                                        )
                                    }
                                }
                            }

                            is StreamResolutionState.Error -> {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .safeDrawingPadding()
                                            .padding(horizontal = 24.dp, vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(54.dp)
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = "Streaming Unavailable",
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = state.message,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            style = MaterialTheme.typography.bodyMedium,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.widthIn(max = 420.dp)
                                        )
                                        Spacer(modifier = Modifier.height(24.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            KanimeTonalButton(onClick = { retryPlaybackStream() }) {
                                                Icon(
                                                    Icons.Default.Refresh,
                                                    contentDescription = null,
                                                    tint = IconTint.TEAL.color,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Retry")
                                            }
                                            KanimeFilledButton(onClick = { showSourceSheet = true }) {
                                                Icon(
                                                    Icons.Default.SwapHoriz,
                                                    contentDescription = null,
                                                    tint = IconTint.onPrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Switch Source")
                                            }
                                            if (availableServers.isNotEmpty()) {
                                                KanimeOutlinedButton(onClick = { showStreamsSheet = true }) {
                                                    Icon(
                                                        Icons.Default.Dns,
                                                        contentDescription = null,
                                                        tint = IconTint.BLUE.color,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Servers")
                                                }
                                            }
                                        }
                                        if (showPlayerCountdown && playerNextEp != null && playerNextAtSec != null) {
                                            Spacer(modifier = Modifier.height(20.dp))
                                            Box(modifier = Modifier.widthIn(max = 560.dp)) {
                                                UpcomingEpisodeCountdownCard(
                                                    episodeNumber = playerNextEp,
                                                    airingAtSec = playerNextAtSec,
                                                    animeTitle = anime.title,
                                                    thumbnailUrl = upcomingCountdownThumb,
                                                    coverUrl = anime.coverUrl,
                                                    episodeTitle = upcomingMetaEpisode?.title,
                                                    episodeSummary = upcomingMetaEpisode?.summary,
                                                    totalEpisodes = anime.episodes.takeIf { it > 0 },
                                                    duration = anime.duration,
                                                    studio = anime.studio,
                                                    isUpcomingSeries = AnimeDateFormatter.isUpcomingStatus(anime.status),
                                                    onCountdownElapsed = { countdownRefreshNonce += 1 }
                                                )
                                            }
                                        }
                                    }
                                    KanimeIconButton(
                                        onClick = { exitFullscreen() },
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .safeDrawingPadding()
                                            .padding(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.action_back),
                                            tint = IconTint.GREEN.color
                                        )
                                    }
                                }
                            }

                            is StreamResolutionState.Success -> {
                                val stream = state.stream
                                val landscapeQualityOptions = remember(
                                    embeddedVideoTracks,
                                    selectedVideoTrackKey,
                                    videoQualityMode,
                                    availableServers,
                                    selectedServer,
                                    autoSelectStream,
                                    selectedAudioType
                                ) {
                                    val matchingServers = availableServers
                                        .filter { it.type.equals(selectedAudioType, ignoreCase = true) }
                                        .ifEmpty { availableServers }
                                        .sortedWith(compareByDescending<PluginServer> { VideoQualitySelector.streamHeight(it.name) ?: 0 }
                                            .thenByDescending { VideoQualitySelector.serverQualityRank(it) })
                                        .distinctBy { it.name }
                                        .take(10)

                                    val list = mutableListOf<LandscapePillOption>()
                                    if (embeddedVideoTracks.size >= 2) {
                                        list.add(
                                            LandscapePillOption(
                                                id = "vid:auto",
                                                label = "Auto (Max)",
                                                isSelected = videoQualityMode == VideoQualityMode.AUTO_MAX
                                            )
                                        )
                                        embeddedVideoTracks.take(6).forEach { vt ->
                                            list.add(
                                                LandscapePillOption(
                                                    id = "vid:${vt.key}",
                                                    label = vt.shortLabel,
                                                    isSelected = videoQualityMode != VideoQualityMode.AUTO_MAX &&
                                                        selectedVideoTrackKey == vt.key
                                                )
                                            )
                                        }
                                        matchingServers.take(3).forEach { srv ->
                                            list.add(
                                                LandscapePillOption(
                                                    id = "srv:${srv.sourceId}",
                                                    label = VideoQualitySelector.shortServerLabel(srv.name),
                                                    isSelected = selectedServer?.sourceId == srv.sourceId
                                                )
                                            )
                                        }
                                    } else {
                                        list.add(
                                            LandscapePillOption(
                                                id = "auto",
                                                label = "Auto",
                                                isSelected = autoSelectStream && selectedServer == null
                                            )
                                        )
                                        matchingServers.forEach { srv ->
                                            list.add(
                                                LandscapePillOption(
                                                    id = "srv:${srv.sourceId}",
                                                    label = VideoQualitySelector.shortServerLabel(srv.name),
                                                    isSelected = selectedServer?.sourceId == srv.sourceId
                                                )
                                            )
                                        }
                                    }
                                    list
                                }

                                val landscapeSubtitleOptions = remember(
                                    resolutionState,
                                    useOpenSubtitle,
                                    activeSubtitlePlugin,
                                    openSubtitleTracks,
                                    embeddedTextTrackLabels,
                                    subtitlesEnabled,
                                    selectedSubtitleTrack
                                ) {
                                    val sourceSubs = filterPlayableSourceSubtitles(
                                        (resolutionState as? StreamResolutionState.Success)?.stream?.subtitles.orEmpty()
                                    )

                                    val trackLabels = mutableListOf<String>()
                                    if (useOpenSubtitle && activeSubtitlePlugin != null) {
                                        openSubtitleTracks.forEach { sub ->
                                            if (trackLabels.none { it.equals(sub.lang, ignoreCase = true) }) {
                                                trackLabels.add(sub.lang)
                                            }
                                        }
                                    }
                                    sourceSubs.forEach { sub ->
                                        if (trackLabels.none { it.equals(sub.lang, ignoreCase = true) }) {
                                            trackLabels.add(sub.lang)
                                        }
                                    }
                                    embeddedTextTrackLabels.forEach { lbl ->
                                        if (trackLabels.none { it.equals(lbl, ignoreCase = true) }) {
                                            trackLabels.add(lbl)
                                        }
                                    }
                                    if (trackLabels.isEmpty()) {
                                        trackLabels.add("English [CC]")
                                    }

                                    val seenShort = mutableMapOf<String, Int>()
                                    buildList {
                                        add(
                                            LandscapePillOption(
                                                id = "Off",
                                                label = "Off",
                                                isSelected = !subtitlesEnabled
                                            )
                                        )
                                        trackLabels.take(10).forEach { rawLabel ->
                                            val baseShort = formatShortSubtitleLabel(rawLabel)
                                            val count = seenShort[baseShort.lowercase(Locale.ROOT)] ?: 0
                                            seenShort[baseShort.lowercase(Locale.ROOT)] = count + 1
                                            val displayLabel = if (count == 0) baseShort else "$baseShort #${count + 1}"
                                            add(
                                                LandscapePillOption(
                                                    id = rawLabel,
                                                    label = displayLabel,
                                                    isSelected = subtitlesEnabled && selectedSubtitleTrack.equals(rawLabel, ignoreCase = true)
                                                )
                                            )
                                        }
                                    }
                                }

                                val landscapeAudioOptions = remember(embeddedAudioTracks, selectedEmbeddedAudioKey, availableServers, selectedAudioType) {
                                    if (embeddedAudioTracks.size > 1) {
                                        embeddedAudioTracks.map { track ->
                                            LandscapePillOption(
                                                id = "emb:${track.key}",
                                                label = track.shortLanguage,
                                                isSelected = track.key == selectedEmbeddedAudioKey ||
                                                    (selectedEmbeddedAudioKey == null && track.isSelected)
                                            )
                                        }
                                    } else {
                                        val serverTypes = availableServers
                                            .map { it.type.trim().lowercase().ifBlank { "sub" } }
                                            .distinct()
                                            .sortedBy { audioLanguageSortOrder(it) }
                                            .ifEmpty { listOf(selectedAudioType.lowercase()) }

                                        serverTypes.map { typeKey ->
                                            LandscapePillOption(
                                                id = "srv:$typeKey",
                                                label = audioTypeShortLanguage(typeKey),
                                                isSelected = selectedAudioType.equals(typeKey, ignoreCase = true)
                                            )
                                        }
                                    }
                                }

                                val landscapeQualityChipLabel = remember(
                                    selectedServer,
                                    activeVideoTrack,
                                    playingOfflineDownload
                                ) {
                                    VideoQualitySelector.resolveQualityChipLabel(
                                        activeVideoShortLabel = activeVideoTrack?.shortLabel,
                                        selectedServerName = if (playingOfflineDownload != null) "Offline" else selectedServer?.name
                                    )
                                }

                                val hasExternalSubsForSync = (playingOfflineDownload == null && useOpenSubtitle && activeSubtitlePlugin != null && openSubtitleTracks.isNotEmpty()) ||
                                    filterPlayableSourceSubtitles(stream.subtitles).isNotEmpty()
                                val landscapeUiState = KanimeLandscapeUiState(
                                    episodeHeading = formattedEpisodeHeading,
                                    animeTitle = anime.title,
                                    qualityBadgeText = qualityBadgeText,
                                    isVideoEnhanced = isVideoEnhanced,
                                    isPlaying = isPlaying,
                                    showControls = showControls,
                                    isControlsLocked = isControlsLocked,
                                    showPlaybackSettings = showPlaybackSettingsModal,
                                    currentPositionMs = currentPositionMs,
                                    durationMs = durationMs,
                                    bufferedPositionMs = if (showControls) playbackBridge.bufferedPositionMsProvider() else 0L,
                                    seekSegments = seekSegments,
                                    qualityLabel = landscapeQualityChipLabel,
                                    subtitleLabel = subtitleChipLabel(subtitlesEnabled, selectedSubtitleTrack),
                                    playbackSpeed = playbackSpeed,
                                    hasPreviousEpisode = onPreviousEpisode != null,
                                    hasNextEpisode = onNextEpisode != null,
                                    isSubtitlesEnabled = subtitlesEnabled,
                                    showSyncSubtitlePill = subtitlesEnabled && hasExternalSubsForSync,
                                    syncSubtitleLabel = stringResource(R.string.player_subtitle_sync_line),
                                    isAspectRatioModified = pictureMode != VideoPictureMode.FIT || videoZoom > 1.01f,
                                    qualityOptions = landscapeQualityOptions,
                                    subtitleOptions = landscapeSubtitleOptions,
                                    audioOptions = landscapeAudioOptions,
                                    enhancementSubtitle = animeEnhancementStatus?.detailLabel()
                                        ?: "Improve video quality (if available)",
                                    gestureType = gestureType,
                                    gestureLevel = gestureLevel,
                                    nextAiringEpisode = if (showPlayerCountdown) playerNextEp else null,
                                    nextAiringAtSec = if (showPlayerCountdown) playerNextAtSec else null
                                )

                                KanimeLandscapePlayerScreen(
                                    state = landscapeUiState,
                                    videoSurface = {
                                        sharedVideoSurface()
                                    },
                                    watchTogetherActive = wtActive,
                                    watchTogetherSubtitle = watchTogetherSubtitle,
                                    onWatchTogetherClick = {
                                        showPlaybackSettingsModal = false
                                        showWatchTogetherSheet = true
                                    },
                                    onScrubbingChanged = { isUserScrubbing = it },
                                    videoOverlayExtras = {
                                        DoubleTapSeekOverlay(
                                            side = doubleTapSeekSide,
                                            seconds = doubleTapSeekSeconds,
                                            compact = false
                                        )
                                        SkipSegmentOverlay(
                                            segment = if (isControlsLocked || showPlaybackSettingsModal) null else activeSkipSegment,
                                            compact = false,
                                            bottomPadding = if (showControls) (if (isLandscape) 120.dp else 192.dp) else 28.dp,
                                            endPadding = 28.dp,
                                            onSkip = { seg ->
                                                playbackBridge.skipSegment(seg)
                                                wtController?.onLocalSeek(livePositionRef.get())
                                            }
                                        )
                                        AutoSkipUndoOverlay(
                                            undoState = if (isControlsLocked || showPlaybackSettingsModal) null else pendingUndoSkip,
                                            compact = false,
                                            bottomPadding = if (showControls) (if (isLandscape) 120.dp else 192.dp) else 28.dp,
                                            endPadding = 28.dp,
                                            onUndo = { (_, originalPosMs) ->
                                                playbackBridge.seekTo(originalPosMs)
                                                wtController?.onLocalSeek(originalPosMs)
                                                pendingUndoSkip = null
                                                aspectRatioToastMessage = "Restored before skip"
                                            }
                                        )
                                        WatchTogetherVideoOverlay(
                                            room = wtOverlay,
                                            controlsVisible = showControls,
                                            controlsLocked = isControlsLocked || showPlaybackSettingsModal,
                                            compact = false,
                                            onOpenSheet = { showWatchTogetherSheet = true },
                                            onSendReaction = { emoji -> wtController?.sendReaction(emoji) },
                                        )
                                    },
                                    onBack = { exitFullscreen() },
                                    onToggleControls = {
                                        if (!isControlsLocked) {
                                            showControls = !showControls
                                        } else {
                                            showControls = true
                                        }
                                    },
                                    onDoubleTapLeft = { handleUserDoubleTapSeek(-10) },
                                    onDoubleTapRight = { handleUserDoubleTapSeek(+10) },
                                    onSpeedLongPress = ::handleSpeedLongPress,
                                    onVerticalDragEnd = { gestureType = null },
                                    onVerticalDragStart = { isLeftSide ->
                                        if (isLeftSide) {
                                            gestureType = "brightness"
                                            val override = activity?.window?.attributes?.screenBrightness ?: -1f
                                            brightness = if (override >= 0f) override else (android.provider.Settings.System.getInt(
                                                context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128
                                            ) / 255f).coerceIn(0.01f, 1f)
                                            gestureLevel = brightness
                                        } else {
                                            gestureType = "volume"
                                            volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                                            gestureLevel = volumeLevel
                                        }
                                    },
                                    onVerticalDragDelta = { dragAmount ->
                                        if (gestureType == "brightness") {
                                            brightness = (brightness - dragAmount).coerceIn(0.01f, 1f)
                                            gestureLevel = brightness
                                            activity?.window?.attributes = activity.window.attributes.apply {
                                                screenBrightness = brightness
                                            }
                                        } else if (gestureType == "volume") {
                                            volumeLevel = (volumeLevel - dragAmount).coerceIn(0f, 1f)
                                            val target = (volumeLevel * maxVolume).roundToInt()
                                            if (target != (gestureLevel * maxVolume).roundToInt()) {
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                                                gestureLevel = target.toFloat() / maxVolume
                                            }
                                        }
                                    },
                                    onPlayPauseToggle = { handleUserPlayPauseToggle() },
                                    onRewind10 = { handleUserDoubleTapSeek(-10) },
                                    onForward10 = { handleUserDoubleTapSeek(+10) },
                                    onPreviousEpisode = { onPreviousEpisode?.invoke() },
                                    onNextEpisode = { onNextEpisode?.invoke() },
                                    onSeekTo = { newPos -> handleUserSeekTo(newPos) },
                                    onToggleLock = {
                                        showPlaybackSettingsModal = false
                                        isControlsLocked = !isControlsLocked
                                    },
                                    onTogglePlaybackSettings = {
                                        showPlaybackSettingsModal = !showPlaybackSettingsModal
                                        if (showPlaybackSettingsModal) {
                                            showControls = true
                                        }
                                    },
                                    onDismissPlaybackSettings = {
                                        showPlaybackSettingsModal = false
                                    },
                                    onQualityBadgeClick = {
                                        showPlaybackSettingsModal = false
                                        showEnhanceSheet = true
                                    },
                                    onEnhanceIconClick = {
                                        showPlaybackSettingsModal = false
                                        showEnhanceSheet = true
                                    },
                                    onPictureSheetClick = {
                                        showPlaybackSettingsModal = false
                                        showPictureSheet = true
                                    },
                                    onCycleAspectRatioClick = {
                                        cycleAspectRatio()
                                    },
                                    onQualityChipClick = {
                                        showPlaybackSettingsModal = false
                                        showStreamsSheet = true
                                    },
                                    onSubtitlesChipClick = {
                                        showPlaybackSettingsModal = false
                                        showSubtitlesSheet = true
                                    },
                                    onSpeedChipClick = {
                                        showPlaybackSettingsModal = false
                                        showSpeedSheet = true
                                    },
                                    onAudioRowClick = {
                                        showPlaybackSettingsModal = false
                                        showAudioSheet = true
                                    },
                                    onSyncSubtitleClick = {
                                        syncSubtitleToLine()
                                    },
                                    onPipClick = {
                                        playbackBridge.enterPip()
                                    },
                                    onRotateScreenClick = {
                                        showPlaybackSettingsModal = false
                                        if (isLandscape) {
                                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        } else {
                                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    },
                                    onExitFullscreenClick = { exitFullscreen() },
                                    onSelectQualityOption = { opt ->
                                        when {
                                            opt.id == "vid:auto" -> {
                                                videoQualityMode = VideoQualityMode.AUTO_MAX
                                                preferredManualVideoHeight = null
                                                pendingVideoTrackSelection = null
                                                videoTrackSelectionNonce += 1
                                                aspectRatioToastMessage = "Video Quality: Auto (Max)"
                                            }
                                            opt.id.startsWith("vid:") -> {
                                                val key = opt.id.removePrefix("vid:")
                                                embeddedVideoTracks.firstOrNull { it.key == key }?.let { vt ->
                                                    videoQualityMode = VideoQualityMode.MANUAL
                                                    preferredManualVideoHeight = vt.height.takeIf { it > 0 }
                                                    pendingVideoTrackSelection = vt
                                                    videoTrackSelectionNonce += 1
                                                    aspectRatioToastMessage = "Video Quality: ${vt.shortLabel}"
                                                }
                                            }
                                            opt.id == "auto" -> {
                                                autoSelectStream = true
                                                preferredManualServerName = null
                                                transportFailedSourceIds = emptySet()
                                                pendingAudioResumePosMs = livePositionRef.get().coerceAtLeast(0L)
                                                selectedVideoTrackKey = null
                                                embeddedVideoTracks = emptyList()
                                                pendingVideoTrackSelection = null
                                                preferredManualVideoHeight = null
                                                if (videoQualityMode == VideoQualityMode.MANUAL) {
                                                    videoQualityMode = VideoQualityMode.DEFAULT_1080P
                                                }
                                                videoTrackSelectionNonce += 1
                                                selectedServer = null
                                                serverRecoveryTracker.onServerSelected(null)
                                                resolveStream()
                                                aspectRatioToastMessage = "Video Quality: Auto"
                                            }
                                            opt.id.startsWith("srv:") -> {
                                                val sourceId = opt.id.removePrefix("srv:")
                                                availableServers.firstOrNull { it.sourceId == sourceId }?.let { srv ->
                                                    selectServerManually(srv)
                                                }
                                            }
                                            else -> {
                                                showPlaybackSettingsModal = false
                                                showStreamsSheet = true
                                            }
                                        }
                                    },
                                    onSelectSubtitleOption = { opt ->
                                        if (opt.id == "Off") {
                                            subtitlesEnabled = false
                                            aspectRatioToastMessage = "Subtitles: Off"
                                        } else {
                                            subtitlesEnabled = true
                                            selectedSubtitleTrack = opt.id
                                            aspectRatioToastMessage = "Subtitles: ${opt.label}"
                                        }
                                    },
                                    onSelectSpeedOption = { spd ->
                                        setPlayerSpeed(spd)
                                        aspectRatioToastMessage = "Playback Speed: ${spd}x"
                                    },
                                    onSelectAudioOption = { opt ->
                                        when {
                                            opt.id.startsWith("emb:") -> {
                                                val key = opt.id.removePrefix("emb:")
                                                embeddedAudioTracks.firstOrNull { it.key == key }?.let { track ->
                                                    pendingAudioTrackSelection = track
                                                    aspectRatioToastMessage = "Audio: ${track.displayName}"
                                                }
                                            }
                                            opt.id.startsWith("srv:") -> {
                                                val typeKey = opt.id.removePrefix("srv:")
                                                if (!selectedAudioType.equals(typeKey, ignoreCase = true)) {
                                                    pendingAudioResumePosMs = livePositionRef.get().coerceAtLeast(0L)
                                                    selectedEmbeddedAudioKey = null
                                                    embeddedAudioTracks = emptyList()
                                                    selectedVideoTrackKey = null
                                                    embeddedVideoTracks = emptyList()
                                                    selectedAudioType = typeKey
                                                    aspectRatioToastMessage = "Switching audio to ${opt.label}"
                                                }
                                            }
                                        }
                                    },
                                    onNextAiringClick = {
                                        showPlaybackSettingsModal = false
                                        showCountdownSheet = true
                                    },
                                    onToggleEnhancementSwitch = { enabled ->
                                        CatalogConfig.setAnimeUpscaleEnabled(enabled)
                                        CatalogConfig.setAnimeLineSharpening(enabled)
                                        aspectRatioToastMessage = if (enabled) {
                                            "Anime4K (${animeUpscaleQuality.shortLabel} + Sharpen): ON"
                                        } else {
                                            "Anime4K Enhancement: OFF"
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        KAnimeTheme(
            darkTheme = if (isFullscreenMode) true else appDarkTheme,
            dynamicColor = dynamicColor,
            updateSystemBars = false,
            animateTransition = false,
            playerGlass = true
        ) {
            Box(modifier = Modifier.fillMaxSize()) {

            // ══════════════════════════════════════════════════════════════
            // FLOATING TOAST OVERLAY (Quality / Aspect Ratio / Sync / Speed)
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = !effectiveInPip && (heldPlayback != null || aspectRatioToastMessage != null),
                enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isFullscreenMode && !isLandscape) 148.dp else 70.dp)
                    .zIndex(25f)
            ) {
                val liquidToast = LocalLiquidGlass.current
                Surface(
                    shape = PillShape,
                    color = if (liquidToast) Color.Transparent else MaterialTheme.colorScheme.inverseSurface,
                    contentColor = if (liquidToast) Color.White else MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = if (liquidToast) 0.dp else 4.dp,
                    modifier = Modifier.liquidHudGlass(PillShape)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            when (heldPlayback?.direction) {
                                PlaybackHold.FORWARD -> Icons.Default.FastForward
                                PlaybackHold.REWIND -> Icons.Default.FastRewind
                                null -> Icons.Default.AutoAwesome
                            },
                            contentDescription = null,
                            tint = IconTint.AMBER.color,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (heldPlayback?.direction) {
                                PlaybackHold.FORWARD -> "2× speed"
                                PlaybackHold.REWIND -> "2× rewind"
                                null -> aspectRatioToastMessage.orEmpty()
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // ══════════════════════════════════════════════════════════════
            // BOTTOM SHEETS BACKDROP
            // ══════════════════════════════════════════════════════════════
            if (!effectiveInPip && (showStreamsSheet || showSourceSheet || showSpeedSheet || showSubtitlesSheet || showAudioSheet || showEnhanceSheet || showPictureSheet || showSettingsSheet || showCountdownSheet || showWatchTogetherSheet)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(15f)
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f))
                        .clickable {
                            showStreamsSheet = false
                            showSourceSheet = false
                            showSpeedSheet = false
                            showSubtitlesSheet = false
                            showAudioSheet = false
                            showEnhanceSheet = false
                            showPictureSheet = false
                            showSettingsSheet = false
                            showCountdownSheet = false
                            showWatchTogetherSheet = false
                        }
                )
            }

            // ══════════════════════════════════════════════════════════════
            // UPCOMING EPISODE COUNTDOWN MODAL SHEET (Landscape / Fullscreen)
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = !effectiveInPip && showCountdownSheet && showPlayerCountdown && playerNextEp != null && playerNextAtSec != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.Center)
                    .zIndex(20f)
            ) {
                val nextEp = playerNextEp
                val nextAtSec = playerNextAtSec
                if (nextEp != null && nextAtSec != null) {
                    PlayerCountdownModalCard(
                        playerNextEp = nextEp,
                        playerNextAtSec = nextAtSec,
                        animeTitle = anime.title,
                        thumbnailUrl = upcomingCountdownThumb,
                        coverUrl = anime.coverUrl,
                        metaEpisode = upcomingMetaEpisode,
                        totalEpisodes = anime.episodes.takeIf { it > 0 },
                        duration = anime.duration,
                        studio = anime.studio,
                        isUpcomingSeries = AnimeDateFormatter.isUpcomingStatus(anime.status),
                        onCountdownElapsed = { countdownRefreshNonce += 1 },
                        onDismiss = { showCountdownSheet = false }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // PLAYER SETTINGS HUB BOTTOM SHEET (Top Bar Settings Gear)
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = !effectiveInPip && showSettingsSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                PlayerModalSheetShell(
                    title = "Player Settings",
                    subtitle = "$activePluginLabel · $activeAudioShortLabel",
                    icon = Icons.Default.Settings,
                    isLandscape = isLandscape,
                    onDismiss = { showSettingsSheet = false }
                ) { isWide ->
                    PlayerSettingsHubSheetContent(
                        isWide = isWide,
                        isVideoEnhanced = isVideoEnhanced,
                        qualityBadgeText = qualityBadgeText,
                        activeAudioShortLabel = activeAudioShortLabel,
                        activePluginLabel = activePluginLabel,
                        picturePillLabel = picturePillLabel,
                        autoPlayNext = autoPlayNext,
                        autoSkipIntroOutro = autoSkipIntroOutro,
                        matchDisplayFrameRate = matchDisplayFrameRate,
                        smoothMotion60Fps = smoothMotion60Fps,
                        onOpenEnhance = {
                            showSettingsSheet = false
                            showEnhanceSheet = true
                        },
                        onOpenAudio = {
                            showSettingsSheet = false
                            showAudioSheet = true
                        },
                        onOpenSource = {
                            showSettingsSheet = false
                            showSourceSheet = true
                        },
                        onOpenPicture = {
                            showSettingsSheet = false
                            showPictureSheet = true
                        },
                        onEnterPip = {
                            showSettingsSheet = false
                            enterPipTrigger?.invoke()
                        },
                        onToggleAutoPlayNext = { nextState ->
                            onToggleAutoPlayNext?.invoke(nextState)
                            aspectRatioToastMessage = if (nextState) "Auto-Play Next Episode enabled" else "Auto-Play Next Episode disabled"
                        },
                        onToggleAutoSkipIntroOutro = { next ->
                            CatalogConfig.setAutoSkipIntroOutro(next)
                            aspectRatioToastMessage = if (next) "Auto-Skip Intro/Outro enabled" else "Auto-Skip Intro/Outro disabled"
                        },
                        onToggleMatchFrameRate = { next ->
                            CatalogConfig.setMatchDisplayFrameRate(next)
                            aspectRatioToastMessage = if (next) "Refresh rate matching enabled" else "Refresh rate matching off"
                        },
                        onToggleSmoothMotion60Fps = { next ->
                            CatalogConfig.setSmoothMotion60Fps(next)
                            aspectRatioToastMessage = if (next) "Smooth 60fps Motion: ON" else "Smooth 60fps Motion: OFF"
                        },
                        watchTogetherSubtitle = watchTogetherSubtitle,
                        isWatchTogetherActive = wtActive,
                        onOpenWatchTogether = {
                            showSettingsSheet = false
                            showWatchTogetherSheet = true
                        }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // STREAMS BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = showStreamsSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                PlayerModalSheetShell(
                    title = if (playingOfflineDownload != null) stringResource(R.string.player_offline_stream_title) else "Streams",
                    subtitle = buildString {
                        append(
                            if (playingOfflineDownload != null) {
                                stringResource(R.string.player_offline_stream_subtitle)
                            } else {
                                selectedServer?.name ?: "Auto"
                            }
                        )
                        activeVideoTrack?.shortLabel?.let { append(" • $it") }
                    },
                    icon = Icons.Default.HighQuality,
                    isLandscape = isLandscape,
                    fillMaxFractionHeight = true,
                    onDismiss = { showStreamsSheet = false }
                ) { _ ->
                    val streamVideoOptions = remember(embeddedVideoTracks, selectedVideoTrackKey, activeVideoTrack) {
                        embeddedVideoTracks.map { vt ->
                            VideoQualityOption(
                                key = vt.key,
                                shortLabel = vt.shortLabel,
                                detailLabel = vt.detailLabel,
                                isSelected = (selectedVideoTrackKey ?: activeVideoTrack?.key) == vt.key
                            )
                        }
                    }
                    PlayerStreamsSheetContent(
                        autoSelectStream = autoSelectStream,
                        onAutoSelectStreamChange = { enabled ->
                            autoSelectStream = enabled
                            if (enabled) {
                                preferredManualServerName = null
                                transportFailedSourceIds = emptySet()
                                serverRecoveryTracker.onServerSelected(selectedServer?.sourceId)
                            } else {
                                preferredManualServerName = selectedServer?.name
                            }
                        },
                        availableServers = availableServers,
                        selectedServer = selectedServer,
                        selectedAudioType = selectedAudioType,
                        activeVideoShortLabel = activeVideoTrack?.shortLabel,
                        videoQualityOptions = streamVideoOptions,
                        isAutoMaxQuality = videoQualityMode == VideoQualityMode.AUTO_MAX,
                        onSelectAutoMaxQuality = {
                            videoQualityMode = VideoQualityMode.AUTO_MAX
                            preferredManualVideoHeight = null
                            pendingVideoTrackSelection = null
                            videoTrackSelectionNonce += 1
                            showStreamsSheet = false
                            aspectRatioToastMessage = "Video Quality: Auto (Max)"
                        },
                        onSelectVideoQuality = { key ->
                            embeddedVideoTracks.firstOrNull { it.key == key }?.let { vt ->
                                videoQualityMode = VideoQualityMode.MANUAL
                                preferredManualVideoHeight = vt.height.takeIf { it > 0 }
                                pendingVideoTrackSelection = vt
                                videoTrackSelectionNonce += 1
                                showStreamsSheet = false
                                aspectRatioToastMessage = "Video Quality: ${vt.shortLabel}"
                            }
                        },
                        onSelectServer = { srv ->
                            showStreamsSheet = false
                            selectServerManually(srv)
                        },
                        isOfflinePlayback = playingOfflineDownload != null
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // SUBTITLES & CAPTIONS BOTTOM SHEET (TRACKS + LIVE STYLE EDITOR)
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = showSubtitlesSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                val canUseOpenSub = activeSubtitlePlugin != null && playingOfflineDownload == null
                val openSubStatusText = when {
                    playingOfflineDownload != null ->
                        stringResource(R.string.player_kopensubtitle_offline)
                    subtitlePluginEntry == null || !subtitlePluginEntry.isInstalled ->
                        stringResource(R.string.player_kopensubtitle_not_installed)
                    !subtitlePluginEntry.isEnabled ->
                        stringResource(R.string.player_kopensubtitle_disabled)
                    isLoadingOpenSubtitles ->
                        stringResource(R.string.player_kopensubtitle_loading)
                    useOpenSubtitle && openSubtitleTracks.isNotEmpty() ->
                        stringResource(R.string.player_kopensubtitle_loaded, openSubtitleTracks.size)
                    useOpenSubtitle && openSubtitleFetched && openSubtitleTracks.isEmpty() ->
                        stringResource(R.string.player_kopensubtitle_empty)
                    else ->
                        stringResource(R.string.player_kopensubtitle_desc)
                }
                val sourceValidSubtitles = remember(resolutionState) {
                    filterPlayableSourceSubtitles(
                        (resolutionState as? StreamResolutionState.Success)?.stream?.subtitles.orEmpty()
                    )
                }
                val hasExternalSubtitles = sourceValidSubtitles.isNotEmpty() ||
                    (canUseOpenSub && useOpenSubtitle && openSubtitleTracks.isNotEmpty())
                val subOptions = remember(
                    canUseOpenSub,
                    useOpenSubtitle,
                    openSubtitleTracks,
                    sourceValidSubtitles,
                    embeddedTextTrackLabels
                ) {
                    buildList<String> {
                        if (canUseOpenSub && useOpenSubtitle) {
                            openSubtitleTracks.forEach { sub ->
                                if (none { it.equals(sub.lang, ignoreCase = true) }) add(sub.lang)
                            }
                        }
                        sourceValidSubtitles.forEach { sub ->
                            if (none { it.equals(sub.lang, ignoreCase = true) }) add(sub.lang)
                        }
                        embeddedTextTrackLabels.forEach { lbl ->
                            if (none { it.equals(lbl, ignoreCase = true) }) add(lbl)
                        }
                        if (isEmpty()) add("English [CC]")
                        add("Off")
                    }
                }
                val secondaryPool = remember(openSubtitleTracks, sourceValidSubtitles, canUseOpenSub, useOpenSubtitle) {
                    buildList<String> {
                        if (canUseOpenSub && useOpenSubtitle) {
                            openSubtitleTracks.forEach { sub ->
                                if (none { it.equals(sub.lang, ignoreCase = true) }) add(sub.lang)
                            }
                        }
                        sourceValidSubtitles.forEach { sub ->
                            if (none { it.equals(sub.lang, ignoreCase = true) }) add(sub.lang)
                        }
                    }
                }
                val hasOpenSubTracks = canUseOpenSub && useOpenSubtitle && openSubtitleTracks.isNotEmpty()
                val showHardsubNotice = sourceValidSubtitles.isEmpty() && embeddedTextTrackLabels.isEmpty() && !hasOpenSubTracks

                PlayerModalSheetShell(
                    title = "Subtitles & Captions",
                    subtitle = if (subtitlesEnabled) formatShortSubtitleLabel(selectedSubtitleTrack) else "Off",
                    icon = Icons.Default.Subtitles,
                    isLandscape = isLandscape,
                    fillMaxFractionHeight = true,
                    trailingAction = if (subtitleSheetTab == 1) {
                        {
                            KanimeTextButton(
                                onClick = {
                                    CatalogConfig.resetCaptionStyle()
                                    aspectRatioToastMessage = "Caption style reset to default"
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Reset",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else null,
                    onDismiss = { showSubtitlesSheet = false }
                ) { isWide ->
                    PlayerSubtitlesSheetContent(
                        isWide = isWide,
                        subtitleSheetTab = subtitleSheetTab,
                        onSelectTab = { subtitleSheetTab = it },
                        subtitlesEnabled = subtitlesEnabled,
                        onToggleSubtitles = { subtitlesEnabled = it },
                        canUseOpenSub = canUseOpenSub,
                        useOpenSubtitle = useOpenSubtitle,
                        isLoadingOpenSubtitles = isLoadingOpenSubtitles,
                        openSubStatusText = openSubStatusText,
                        onToggleOpenSubtitle = { enabled ->
                            useOpenSubtitle = enabled
                            PluginManager.setUseOpenSubtitleInPlayer(context, enabled)
                            if (enabled) {
                                subtitlesEnabled = true
                            } else {
                                val sourceSub = filterPlayableSourceSubtitles(
                                    (resolutionState as? StreamResolutionState.Success)?.stream?.subtitles.orEmpty()
                                ).firstOrNull()
                                val isSelectedFromOpenSubs = openSubtitleTracks.any {
                                    it.lang.equals(selectedSubtitleTrack, ignoreCase = true)
                                } || selectedSubtitleTrack.contains("OpenSubtitles", ignoreCase = true)
                                if (isSelectedFromOpenSubs) {
                                    selectedSubtitleTrack = sourceSub?.lang ?: embeddedTextTrackLabels.firstOrNull() ?: "English [CC]"
                                }
                                subtitleDelayMs = 0L
                                subtitleScale = 1.0
                            }
                        },
                        hasExternalSubtitles = hasExternalSubtitles,
                        subtitleDelayMs = subtitleDelayMs,
                        subtitleScale = subtitleScale,
                        isAutoSyncing = isAutoSyncing,
                        onShiftDelay = { step ->
                            subtitleDelayMs = (subtitleDelayMs + step).coerceIn(-60_000L, 60_000L)
                        },
                        onResetDelayAndScale = {
                            subtitleDelayMs = 0L
                            subtitleScale = 1.0
                        },
                        onSyncToLine = { syncSubtitleToLine() },
                        onAutoSync = { runSubtitleAutoSync(manual = true) },
                        showHardsubNotice = showHardsubNotice,
                        secondaryPool = secondaryPool,
                        secondarySubtitleTrack = secondarySubtitleTrack,
                        onSelectSecondaryTrack = { secondarySubtitleTrack = it },
                        subOptions = subOptions,
                        selectedSubtitleTrack = selectedSubtitleTrack,
                        onSelectTrackOption = { opt ->
                            if (opt == "Off") {
                                subtitlesEnabled = false
                            } else {
                                subtitlesEnabled = true
                                selectedSubtitleTrack = opt
                            }
                            showSubtitlesSheet = false
                        },
                        captionStyle = captionStyle,
                        onUpdateCaptionStyle = { updater -> CatalogConfig.updateCaptionStyle(updater) }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // AUDIO TRACKS & LANGUAGES BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = showAudioSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                val serverAudioGroups = remember(availableServers, selectedAudioType) {
                    val groupedByType = availableServers
                        .groupBy { it.type.trim().lowercase().ifBlank { "sub" } }
                    val list = groupedByType.map { (typeKey, serversForType) ->
                        ServerAudioOption(
                            typeKey = typeKey,
                            displayName = audioTypeDisplayName(typeKey),
                            shortName = audioTypeShortLanguage(typeKey),
                            serverCount = serversForType.size
                        )
                    }.sortedBy { audioLanguageSortOrder(it.typeKey) }

                    if (list.isEmpty()) {
                        listOf(
                            ServerAudioOption(
                                typeKey = selectedAudioType.lowercase(),
                                displayName = audioTypeDisplayName(selectedAudioType),
                                shortName = audioTypeShortLanguage(selectedAudioType),
                                serverCount = 1
                            )
                        )
                    } else {
                        list
                    }
                }
                val sheetEmbeddedTracks = remember(embeddedAudioTracks, selectedEmbeddedAudioKey) {
                    embeddedAudioTracks.map { track ->
                        SheetEmbeddedAudioTrack(
                            key = track.key,
                            displayName = track.displayName,
                            detail = track.detail,
                            isSelected = track.key == selectedEmbeddedAudioKey ||
                                (selectedEmbeddedAudioKey == null && track.isSelected)
                        )
                    }
                }
                val sheetServerAudio = remember(serverAudioGroups, selectedAudioType, embeddedAudioTracks) {
                    serverAudioGroups.map { option ->
                        val isSelected = selectedAudioType.equals(option.typeKey, ignoreCase = true)
                        val activeTrackDetail = if (isSelected && embeddedAudioTracks.size == 1) {
                            embeddedAudioTracks.first().detail
                        } else {
                            ""
                        }
                        SheetServerAudioOption(
                            typeKey = option.typeKey,
                            displayName = option.displayName,
                            serverCount = option.serverCount,
                            activeTrackDetail = activeTrackDetail,
                            isSelected = isSelected
                        )
                    }
                }

                PlayerModalSheetShell(
                    title = "Audio",
                    subtitle = buildString {
                        append(activeAudioShortLabel)
                        if (audioDelayMs != 0) append(" • ${audioDelayMs}ms")
                    },
                    icon = Icons.Default.Headphones,
                    isLandscape = isLandscape,
                    fillMaxFractionHeight = true,
                    onDismiss = { showAudioSheet = false }
                ) { _ ->
                    PlayerAudioSheetContent(
                        soundBoostLevel = soundBoostLevel,
                        soundBoostUnavailable = soundBoostUnavailable,
                        onOpenSoundBooster = {
                            showAudioSheet = false
                            showControls = false
                            showSoundBooster = true
                        },
                        nightModeAudio = nightModeAudio,
                        nightModeSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
                        nightModeUnavailable = nightModeUnavailable,
                        onNightModeToggle = { enabled ->
                            CatalogConfig.setNightModeAudio(enabled)
                            aspectRatioToastMessage = if (enabled) "Night Mode Audio: ON" else "Night Mode Audio: OFF"
                        },
                        passthroughEnabled = audioPassthroughEnabled,
                        passthroughDolbyTrackActive = activeAudioIsDolby,
                        passthroughOutputSupported = deviceSupportsDolbyBitstream,
                        onPassthroughToggle = { enabled ->
                            CatalogConfig.setAudioPassthroughEnabled(enabled)
                        },
                        audioDelayMs = audioDelayMs,
                        onAudioDelayChange = { audioDelayMs = it },
                        embeddedAudioTracks = sheetEmbeddedTracks,
                        onSelectEmbeddedTrack = { item ->
                            embeddedAudioTracks.firstOrNull { it.key == item.key }?.let { track ->
                                pendingAudioTrackSelection = track
                                aspectRatioToastMessage = "Audio: ${track.displayName}"
                            }
                            showAudioSheet = false
                        },
                        serverAudioGroups = sheetServerAudio,
                        onSelectServerAudio = { typeKey ->
                            val opt = serverAudioGroups.firstOrNull { it.typeKey == typeKey }
                            if (!selectedAudioType.equals(typeKey, ignoreCase = true)) {
                                pendingAudioResumePosMs = livePositionRef.get().coerceAtLeast(0L)
                                selectedEmbeddedAudioKey = null
                                embeddedAudioTracks = emptyList()
                                selectedVideoTrackKey = null
                                embeddedVideoTracks = emptyList()
                                pendingVideoTrackSelection = null
                                preferredManualVideoHeight = null
                                if (videoQualityMode == VideoQualityMode.MANUAL) {
                                    videoQualityMode = VideoQualityMode.DEFAULT_1080P
                                }
                                videoTrackSelectionNonce += 1
                                selectedAudioType = typeKey
                                aspectRatioToastMessage = "Switching audio to ${opt?.displayName ?: typeKey}"
                            } else {
                                aspectRatioToastMessage = "Audio: ${opt?.displayName ?: typeKey}"
                            }
                            showAudioSheet = false
                        }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // SOURCE PLUGINS BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = showSourceSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                PlayerModalSheetShell(
                    title = "Source Plugins",
                    subtitle = "Active: $activePluginLabel",
                    icon = Icons.Default.Extension,
                    isLandscape = isLandscape,
                    fillMaxFractionHeight = true,
                    onDismiss = { showSourceSheet = false }
                ) { isWide ->
                    PlayerSourceSheetContent(
                        isWide = isWide,
                        availablePlugins = availablePlugins,
                        activeSourceId = activeSourceId,
                        sourceFilterTab = sourceFilterTab,
                        onSelectFilterTab = { sourceFilterTab = it },
                        searchQuery = extensionSearchQuery,
                        onSearchQueryChange = { extensionSearchQuery = it },
                        onSelectPlugin = { plugin ->
                            if (!plugin.isInstalled) {
                                aspectRatioToastMessage = "${plugin.name} is not installed (Settings → Plugins)"
                                return@PlayerSourceSheetContent
                            }
                            if (!plugin.isEnabled) {
                                aspectRatioToastMessage = "${plugin.name} is turned off (Settings → Plugins)"
                                return@PlayerSourceSheetContent
                            }
                            if (plugin.id != activeSourceId) {
                                pendingAudioResumePosMs = livePositionRef.get().coerceAtLeast(0L)
                                selectedEmbeddedAudioKey = null
                                embeddedAudioTracks = emptyList()
                                selectedServer = null
                                availableServers = emptyList()
                                PluginManager.setActiveSource(plugin.id)
                                aspectRatioToastMessage = "Switched source to ${plugin.name}"
                            }
                            showSourceSheet = false
                        }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // SPEED BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = showSpeedSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                PlayerModalSheetShell(
                    title = "Playback Speed",
                    subtitle = if (playbackSpeed == 1.0f) "1.0x (Normal)" else "${playbackSpeed}x",
                    icon = Icons.Default.Speed,
                    isLandscape = isLandscape,
                    trailingAction = if (playbackSpeed != 1.0f) {
                        {
                            KanimeTextButton(
                                onClick = {
                                    setPlayerSpeed(1f)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Reset",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else null,
                    onDismiss = { showSpeedSheet = false }
                ) { isWide ->
                    PlayerSpeedSheetContent(
                        isWide = isWide,
                        playbackSpeed = playbackSpeed,
                        onSelectSpeed = { spd ->
                            setPlayerSpeed(spd)
                            showSpeedSheet = false
                        }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // PICTURE & ASPECT RATIO BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = !effectiveInPip && showPictureSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                PlayerModalSheetShell(
                    title = "Picture & Aspect Ratio",
                    subtitle = picturePillLabel,
                    icon = Icons.Default.AspectRatio,
                    isLandscape = isLandscape,
                    trailingAction = {
                        KanimeTextButton(
                            onClick = {
                                pictureMode = VideoPictureMode.FIT
                                videoZoom = 1.0f
                                aspectRatioToastMessage = "Picture reset to Fit (100%)"
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Reset",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    onDismiss = { showPictureSheet = false }
                ) { isWide ->
                    PlayerPictureSheetContent(
                        isWide = isWide,
                        pictureMode = pictureMode,
                        videoZoom = videoZoom,
                        onSelectMode = { mode ->
                            pictureMode = mode
                            if (mode == VideoPictureMode.FIT) videoZoom = 1.0f
                            aspectRatioToastMessage = mode.toastLabel
                        },
                        onZoomChange = { videoZoom = it }
                    )
                }
            }

            // ══════════════════════════════════════════════════════════════
            // ANIME4K UPSCALER & LINE SHARPENING BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = showEnhanceSheet,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                PlayerModalSheetShell(
                    title = "Anime4K Shaders",
                    subtitle = if (isVideoEnhanced) qualityBadgeText else "Off",
                    icon = Icons.Default.AutoAwesome,
                    isLandscape = isLandscape,
                    fillMaxFractionHeight = true,
                    onDismiss = { showEnhanceSheet = false }
                ) { _ ->
                    PlayerEnhanceSheetContent(
                        animeEnhancementStatus = animeEnhancementStatus,
                        animeUpscaleEnabled = animeUpscaleEnabled,
                        onUpscaleToggle = { enabled ->
                            CatalogConfig.setAnimeUpscaleEnabled(enabled)
                            aspectRatioToastMessage = if (enabled) "Anime4K 2x (${animeUpscaleQuality.shortLabel}): ON" else "Anime4K 2x Upscaler: OFF"
                        },
                        animeUpscaleQuality = animeUpscaleQuality,
                        onSelectQualityPreset = { preset ->
                            CatalogConfig.setAnimeUpscaleQuality(preset)
                            aspectRatioToastMessage = "Anime4K Model: ${preset.label}"
                        },
                        lineSharpeningEnabled = lineSharpeningEnabled,
                        onLineSharpeningToggle = { enabled ->
                            CatalogConfig.setAnimeLineSharpening(enabled)
                            aspectRatioToastMessage = if (enabled) "Anime Line Sharpening (${animeSharpenStrength.label}): ON" else "Anime Line Sharpening: OFF"
                        },
                        animeSharpenStrength = animeSharpenStrength,
                        onSelectSharpenStrength = { level ->
                            CatalogConfig.setAnimeSharpenStrength(level)
                            aspectRatioToastMessage = "Line Sharpening: ${level.label}"
                        },
                        animeDebandEnabled = animeDebandEnabled,
                        onDebandToggle = { enabled ->
                            CatalogConfig.setAnimeDebandEnabled(enabled)
                            aspectRatioToastMessage = if (enabled) "Pre-Deband: ON" else "Pre-Deband: OFF"
                        },
                        animeTarget4kEnabled = animeTarget4kEnabled,
                        onTarget4kToggle = { enabled ->
                            CatalogConfig.setAnimeTarget4kEnabled(enabled)
                            aspectRatioToastMessage = if (enabled) "4K Target (2160p): ON" else "1440p Target: Default"
                        },
                        animeColorProfile = animeColorProfile,
                        onSelectColorProfile = { profile ->
                            CatalogConfig.setAnimeColorProfile(profile)
                            aspectRatioToastMessage = "Color: ${profile.label}"
                        },
                        splitCompareEnabled = splitCompareEnabled,
                        splitCompareRatio = splitCompareRatio,
                        onSplitCompareToggle = { enabled ->
                            splitCompareEnabled = enabled
                            if (enabled) splitCompareRatio = 0.5f
                        },
                        onSplitCompareRatioChange = { splitCompareRatio = it },
                        onInspectFullscreen = { showEnhanceSheet = false },
                        matchDisplayFrameRate = matchDisplayFrameRate,
                        onMatchDisplayFrameRateToggle = { enabled ->
                            CatalogConfig.setMatchDisplayFrameRate(enabled)
                            aspectRatioToastMessage = if (enabled) "Display frame-rate match: ON" else "Display frame-rate match: OFF"
                        },
                        smoothMotion60Fps = smoothMotion60Fps,
                        onSmoothMotion60FpsToggle = { enabled ->
                            CatalogConfig.setSmoothMotion60Fps(enabled)
                            aspectRatioToastMessage = if (enabled) "Smooth 60fps Motion: ON" else "Smooth 60fps Motion: OFF"
                        }
                    )
                }
            }

            // Floating compact Split-Screen Compare slider pill when inspecting fullscreen
            if (!effectiveInPip && splitCompareEnabled && !showEnhanceSheet) {
                val liquidCompare = LocalLiquidGlass.current
                Surface(
                    shape = PillShape,
                    color = if (liquidCompare) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    contentColor = if (liquidCompare) Color.White else MaterialTheme.colorScheme.onSurface,
                    shadowElevation = if (liquidCompare) 0.dp else 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .widthIn(max = 420.dp)
                        .zIndex(14f)
                        .liquidHudGlass(PillShape)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Orig", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Slider(
                            value = splitCompareRatio,
                            onValueChange = { splitCompareRatio = it },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f)
                        )
                        Text("Enh", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        KanimeIconButton(
                            onClick = { splitCompareEnabled = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close compare",
                                tint = IconTint.CORAL.color,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            // ══════════════════════════════════════════════════════════════
            // WATCH TOGETHER BOTTOM SHEET
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = !effectiveInPip && showWatchTogetherSheet,
                enter = if (reducePartyMotion) fadeIn(snap()) else slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = if (reducePartyMotion) fadeOut(snap()) else slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(20f)
            ) {
                val ime = WindowInsets.ime
                val sheetDensity = LocalDensity.current
                val keyboardOpen by remember(ime, sheetDensity) {
                    derivedStateOf { ime.getBottom(sheetDensity) > 0 }
                }
                PlayerModalSheetShell(
                    title = stringResource(R.string.watch_together_title),
                    compactForKeyboard = keyboardOpen && isLandscape,
                    maxHeightFraction = when {
                        keyboardOpen -> 1f
                        isLandscape -> 0.90f
                        else -> 0.78f
                    },
                    subtitle = watchTogetherSubtitle,
                    icon = Icons.Rounded.Group,
                    isLandscape = isLandscape,
                    onDismiss = { showWatchTogetherSheet = false }
                ) { isWide ->
                    WatchTogetherSheetContent(
                        isWide = isWide,
                        uiState = latestWtState,
                        onCreateRoom = { nick, url ->
                            wtController?.createRoom(
                                nickname = nick,
                                relayUrl = url,
                                animeId = anime.id,
                                episodeNumber = episode.episodeNumber,
                                positionMs = livePositionRef.get().coerceAtLeast(0L),
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
                            )
                        },
                        onJoinRoom = { code, nick, url ->
                            wtController?.joinRoom(
                                code = code,
                                nickname = nick,
                                relayUrl = url,
                                currentAnimeId = anime.id,
                                currentEpisodeNumber = episode.episodeNumber,
                                currentPositionMs = livePositionRef.get().coerceAtLeast(0L),
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
                            )
                        },
                        onLeaveRoom = {
                            wtController?.leaveRoom()
                        },
                        onCopyCode = { code ->
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("Watch Together Code", code))
                            }
                            aspectRatioToastMessage = context.getString(R.string.watch_together_copied, code)
                        },
                        onShareCode = { code ->
                            val shareText = context.getString(R.string.watch_together_share_text, code)
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, null))
                            }
                        },
                        onClearError = { wtController?.clearError() },
                        onSendChat = { text -> wtController?.sendChat(text) == true },
                        onSetChatPanelOpen = { open -> wtController?.setChatPanelOpen(open) },
                        onVoicePanelVisible = { visible -> wtController?.voiceCoordinator?.setStatsVisible(visible) },
                        volumeControls = { showVoice ->
                            if (wtController != null) {
                                val levels by wtController.volumes.collectAsStateWithLifecycle()
                                DisposableEffect(wtController) {
                                    onDispose { wtController.saveVolumes() }
                                }
                                WatchTogetherVolumeControls(
                                    levels = levels,
                                    showVoice = showVoice,
                                    onAnimeChange = { wtController.setVolumes(anime = it) },
                                    onVoiceChange = { wtController.setVolumes(voice = it) },
                                    onFinished = wtController::saveVolumes,
                                )
                            }
                        },
                        onToggleDnd = { wtController?.setDndMode(!(wtController?.state?.value?.dndMode ?: false)) },
                        onConnectAudio = { connectPartyAudio() },
                        onDisconnectAudio = { wtController?.disconnectAudio() },
                        onToggleMicMuted = { wtController?.toggleMicMuted() },
                        onSetPttActive = { active -> wtController?.setPttActive(active) },
                        onToggleSpeaker = { wtController?.toggleSpeaker() },
                        onSetPushToTalk = { enabled -> wtController?.setPushToTalk(enabled) },
                        onRequestEpisodeChange = {
                            wtController?.requestEpisodeChange(anime.id, episode.episodeNumber)
                        },
                        onApproveEpisodeRequest = { wtController?.approveEpisodeRequest() },
                        onDismissEpisodeRequest = { wtController?.dismissEpisodeRequest() },
                    )
                }
            }

            if (!effectiveInPip && !isControlsLocked) {
                wtInvite?.let { sender ->
                    VoiceInviteBanner(
                        sender = sender,
                        onJoin = {
                            if (wtController?.state?.value?.voiceInvite?.id == sender.id) {
                                connectPartyAudio()
                            }
                        },
                        onDismiss = { wtController?.dismissVoiceInvite() },
                        modifier = Modifier.align(Alignment.TopCenter)
                            .zIndex(32f)
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (!shouldRenderInline && !effectiveInPip && snackbarHostState != null) {
                KanimeSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .zIndex(30f)
                )
            }
        }
        }

        // Use the app's selected palette outside the fullscreen player's dark theme.
        if (showSoundBooster && !effectiveInPip) {
            Box(Modifier.fillMaxSize().zIndex(33f)) {
                Box(Modifier.matchParentSize().pointerInput(Unit) {
                    detectTapGestures { showSoundBooster = false }
                })
                SoundBoosterOverlay(
                    level = soundBoostLevel,
                    unavailable = soundBoostUnavailable || audioPassthroughEnabled || wtVoiceActive,
                    onChange = CatalogConfig::setSoundBoostLevel,
                    onDismiss = { showSoundBooster = false },
                    modifier = Modifier
                        .align(if (isFullscreenMode || isLandscape) Alignment.TopEnd else Alignment.BottomCenter)
                        .safeDrawingPadding()
                        .padding(12.dp)
                )
            }
        }

        // Registered last inside PlayerSessionHost so it handles Back ahead of DetailScreen.
        BackHandler {
            when {
                showSoundBooster -> showSoundBooster = false
                showCountdownSheet -> showCountdownSheet = false
                showWatchTogetherSheet -> showWatchTogetherSheet = false
                showPlaybackSettingsModal -> showPlaybackSettingsModal = false
                showStreamsSheet -> showStreamsSheet = false
                showSourceSheet -> showSourceSheet = false
                showSpeedSheet -> showSpeedSheet = false
                showSubtitlesSheet -> showSubtitlesSheet = false
                showAudioSheet -> showAudioSheet = false
                showEnhanceSheet -> showEnhanceSheet = false
                showPictureSheet -> showPictureSheet = false
                showSettingsSheet -> showSettingsSheet = false
                isFullscreenMode -> exitFullscreen()
                else -> onDismiss()
            }
        }
    }
}

private class ExoVideoEffectsHolder {
    @Volatile
    var pipelineConfigured = false
        private set
    @Volatile
    private var upscaleEnabled = false
    @Volatile
    private var lineSharpenEnabled = false
    @Volatile
    private var quality = AnimeUpscaleQuality.AUTO
    @Volatile
    private var sharpenStrength = AnimeSharpenStrength.BALANCED
    @Volatile
    private var debandEnabled = true
    @Volatile
    private var target4kEnabled = false
    @Volatile
    private var colorGradingEnabled = false
    @Volatile
    private var smoothMotion60Fps = false

    fun update(
        pipelineConfigured: Boolean,
        upscaleEnabled: Boolean,
        lineSharpenEnabled: Boolean,
        quality: AnimeUpscaleQuality,
        sharpenStrength: AnimeSharpenStrength,
        debandEnabled: Boolean,
        target4kEnabled: Boolean,
        colorGradingEnabled: Boolean,
        smoothMotion60Fps: Boolean = false,
    ) {
        this.pipelineConfigured = pipelineConfigured
        this.upscaleEnabled = upscaleEnabled
        this.lineSharpenEnabled = lineSharpenEnabled
        this.quality = quality
        this.sharpenStrength = sharpenStrength
        this.debandEnabled = debandEnabled
        this.target4kEnabled = target4kEnabled
        this.colorGradingEnabled = colorGradingEnabled
        this.smoothMotion60Fps = smoothMotion60Fps
    }

    fun matches(
        upscaleEnabled: Boolean,
        lineSharpenEnabled: Boolean,
        quality: AnimeUpscaleQuality,
        sharpenStrength: AnimeSharpenStrength,
        debandEnabled: Boolean,
        target4kEnabled: Boolean,
        colorGradingEnabled: Boolean,
        smoothMotion60Fps: Boolean = false,
    ): Boolean =
        this.upscaleEnabled == upscaleEnabled &&
            this.lineSharpenEnabled == lineSharpenEnabled &&
            this.quality == quality &&
            this.sharpenStrength == sharpenStrength &&
            this.debandEnabled == debandEnabled &&
            this.target4kEnabled == target4kEnabled &&
            this.colorGradingEnabled == colorGradingEnabled &&
            this.smoothMotion60Fps == smoothMotion60Fps
}

/**
 * Full-viewport buffering overlay: a soft radial vignette keeps the spinner readable on bright
 * scenes, a glassy centered spinner replaces the frozen frame feeling, and the pill below counts
 * animated dots plus how much of the episode is already buffered ahead ("· 24s ready"). If a
 * stall drags on, the pill quietly suggests trying another server instead of spinning forever.
 */
@Composable
private fun BoxScope.PlayerBufferingOverlay(
    visible: Boolean,
    controlsVisible: Boolean,
    bufferedAheadMs: () -> Long
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(snap())
        } else {
            fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = tween(180))
        },
        exit = if (reducedMotion) {
            fadeOut(snap())
        } else {
            fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150))
        },
        modifier = Modifier.matchParentSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val radius = size.minDimension * 0.62f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.50f), Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                }
        )

        // Step aside from the centered play/pause chrome while controls are on screen.
        val indicatorOffset by animateDpAsState(
            targetValue = if (controlsVisible) (-72).dp else 0.dp,
            animationSpec = if (reducedMotion) snap() else tween(220),
            label = "bufferingIndicatorOffset"
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = indicatorOffset),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White
            ) {
                Box(
                    modifier = Modifier.size(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        strokeWidth = 3.dp,
                        color = Color.White
                    )
                }
            }

            BufferingLabel(bufferedAheadMs = bufferedAheadMs)
        }
    }
}

@Composable
private fun BufferingLabel(bufferedAheadMs: () -> Long) {
    val reducedMotion = LocalReducedMotion.current
    val baseLabel = stringResource(R.string.player_buffering)
        .removeSuffix("…")
        .removeSuffix("...")

    // How much of the episode sits ready beyond the playhead — reassuring while a seek refills.
    var readyAheadSec by remember { mutableStateOf(0) }
    var stalledForAWhile by remember { mutableStateOf(false) }
    val latestBufferedAhead by rememberUpdatedState(bufferedAheadMs)
    LaunchedEffect(Unit) {
        while (true) {
            val ahead = (latestBufferedAhead() / 1000L).toInt().coerceAtLeast(0)
            readyAheadSec = if (ahead >= 3) ahead else 0
            delay(500L)
        }
    }
    LaunchedEffect(Unit) {
        delay(10_000L)
        stalledForAWhile = true
    }

    val dots = if (reducedMotion) {
        3
    } else {
        val dotsProgress by rememberInfiniteTransition(label = "bufferingDots").animateFloat(
            initialValue = 0f,
            targetValue = 4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "bufferingDotsStep"
        )
        dotsProgress.toInt().coerceIn(0, 3)
    }

    Surface(
        shape = PillShape,
        color = Color.Black.copy(alpha = 0.62f),
        contentColor = Color.White
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = baseLabel + ".".repeat(dots),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (stalledForAWhile) {
                Text(
                    text = "Slow connection — try another server",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (readyAheadSec > 0) {
                Text(
                    text = "· ${readyAheadSec}s ready",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun SecondarySubtitleOverlay(
    positionState: LongState,
    secondaryCues: List<SecondarySubtitleCue>,
    enabled: Boolean,
    trackLabel: String?,
    textColor: Color,
    backgroundArgb: Int,
    isBold: Boolean,
    compact: Boolean,
    tablet: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (!enabled || trackLabel.isNullOrBlank() || secondaryCues.isEmpty()) return
    val activeText by remember(secondaryCues) {
        derivedStateOf {
            SecondarySubtitleHelper.findActiveCueText(secondaryCues, positionState.longValue)
        }
    }
    val line = activeText ?: return
    SecondarySubtitleBanner(
        text = line,
        textColor = textColor,
        backgroundArgb = backgroundArgb,
        isBold = isBold,
        compact = compact,
        tablet = tablet,
        modifier = modifier
    )
}

@Composable
private fun SecondarySubtitleBanner(
    text: String,
    textColor: Color,
    backgroundArgb: Int,
    isBold: Boolean,
    compact: Boolean,
    tablet: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bgColor = if (backgroundArgb == android.graphics.Color.TRANSPARENT) {
        Color.Black.copy(alpha = 0.56f)
    } else {
        Color(backgroundArgb)
    }
    val fontSize = when {
        tablet -> 16.sp
        compact -> 11.5.sp
        else -> 13.5.sp
    }
    Box(
        modifier = modifier
            .widthIn(max = if (tablet) 640.dp else if (compact) 340.dp else 520.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(
                horizontal = if (tablet) 14.dp else if (compact) 8.dp else 12.dp,
                vertical = if (tablet) 6.dp else if (compact) 3.dp else 5.dp
            )
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = GeistFontFamily,
            fontSize = fontSize,
            fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall.copy(
                lineHeight = (fontSize.value * 1.32f).sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(1f, 1f),
                    blurRadius = 3f
                )
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BoxScope.AutoSkipUndoOverlay(
    undoState: Pair<SkipSegment, Long>?,
    compact: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    endPadding: androidx.compose.ui.unit.Dp,
    onUndo: (Pair<SkipSegment, Long>) -> Unit
) {
    AnimatedVisibility(
        visible = undoState != null,
        enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 2 }),
        exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 2 }),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = endPadding, bottom = bottomPadding)
            .zIndex(9f)
    ) {
        val current = undoState ?: return@AnimatedVisibility
        val liquidUndo = LocalLiquidGlass.current
        Surface(
            onClick = { onUndo(current) },
            shape = PillShape,
            color = if (liquidUndo) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
            contentColor = if (liquidUndo) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.liquidHudGlass(PillShape)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(
                    horizontal = if (compact) 12.dp else 16.dp,
                    vertical = if (compact) 7.dp else 10.dp
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Replay,
                    contentDescription = null,
                    tint = IconTint.TEAL.color,
                    modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                )
                Text(
                    text = "Undo Skip",
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun BoxScope.SkipSegmentOverlay(
    segment: SkipSegment?,
    compact: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    endPadding: androidx.compose.ui.unit.Dp,
    onSkip: (SkipSegment) -> Unit
) {
    AnimatedVisibility(
        visible = segment != null,
        enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 2 }),
        exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 2 }),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = endPadding, bottom = bottomPadding)
            .zIndex(8f)
    ) {
        val current = segment ?: return@AnimatedVisibility
        val liquidSkip = LocalLiquidGlass.current
        Surface(
            onClick = { onSkip(current) },
            shape = PillShape,
            color = if (liquidSkip) Color.Transparent else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
            contentColor = if (liquidSkip) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.liquidHudGlass(PillShape, highlighted = true)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact) 14.dp else 18.dp,
                    vertical = if (compact) 9.dp else 12.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = current.label,
                    tint = IconTint.GREEN.color,
                    modifier = Modifier.size(if (compact) 18.dp else 22.dp)
                )
                Text(
                    text = current.label,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (current.label != NEXT_EPISODE_LABEL) {
                    val seconds = current.endMs / 1000
                    Text(
                        text = "to ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalContentColor.current.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.DoubleTapSeekOverlay(
    side: String?,
    seconds: Int,
    compact: Boolean
) {
    AnimatedVisibility(
        visible = side != null && seconds > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(if (side == "left") Alignment.CenterStart else Alignment.CenterEnd)
            .padding(horizontal = if (compact) 24.dp else 64.dp)
    ) {
        val liquidSeek = LocalLiquidGlass.current
        Surface(
            shape = PillShape,
            color = if (liquidSeek) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            contentColor = if (liquidSeek) Color.White else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.liquidHudGlass(PillShape)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact) 16.dp else 20.dp,
                    vertical = if (compact) 10.dp else 14.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (side == "left") Icons.Default.FastRewind else Icons.Default.FastForward,
                    contentDescription = null,
                    tint = IconTint.AMBER.color,
                    modifier = Modifier.size(if (compact) 22.dp else 26.dp)
                )
                Text(
                    text = if (side == "left") "-${seconds}s" else "+${seconds}s",
                    style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private data class EmbeddedAudioTrack(
    val key: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val displayName: String,
    val shortLanguage: String,
    val detail: String,
    val isSelected: Boolean,
    val trackGroup: TrackGroup,
    val sampleMimeType: String? = null
)

private data class ServerAudioOption(
    val typeKey: String,
    val displayName: String,
    val shortName: String,
    val serverCount: Int
)

private fun audioLanguageSortOrder(typeKey: String): Int = when (typeKey.lowercase()) {
    "sub", "ja", "jpn", "japanese" -> 0
    "dub", "en", "eng", "english" -> 1
    "id", "ind", "in", "indo", "indonesian" -> 2
    "raw" -> 3
    else -> 4
}

private fun audioTypeShortLanguage(typeKey: String): String {
    val clean = typeKey.trim().lowercase()
    return when {
        clean == "sub" || clean == "raw" || clean == "ja" || clean == "jpn" || clean.contains("japan") -> "Japanese"
        clean == "dub" || clean == "en" || clean == "eng" || clean.contains("english") -> "English"
        clean == "id" || clean == "ind" || clean == "in" || clean.contains("indo") -> "Indonesian"
        clean == "ms" || clean == "msa" || clean.contains("malay") -> "Malay"
        clean == "ko" || clean == "kor" || clean.contains("korean") -> "Korean"
        clean == "zh" || clean == "zho" || clean == "chi" || clean.contains("chin") -> "Chinese"
        clean == "es" || clean == "spa" || clean.contains("span") -> "Spanish"
        clean == "pt" || clean == "por" || clean.contains("portug") -> "Portuguese"
        clean == "fr" || clean == "fra" || clean == "fre" || clean.contains("french") -> "French"
        clean == "de" || clean == "deu" || clean == "ger" || clean.contains("german") -> "German"
        clean == "th" || clean == "tha" || clean.contains("thai") -> "Thai"
        clean == "vi" || clean == "vie" || clean.contains("viet") -> "Vietnamese"
        clean == "ar" || clean == "ara" || clean.contains("arab") -> "Arabic"
        clean == "hi" || clean == "hin" || clean.contains("hindi") -> "Hindi"
        clean == "tl" || clean == "fil" || clean.contains("tagalog") || clean.contains("filip") -> "Filipino"
        else -> {
            val localeName = Locale.forLanguageTag(clean).getDisplayLanguage(Locale.ENGLISH)
            if (localeName.isNotBlank() && !localeName.equals(clean, ignoreCase = true) && !localeName.equals("und", ignoreCase = true)) {
                localeName.replaceFirstChar { it.uppercase() }
            } else {
                clean.replaceFirstChar { it.uppercase() }.ifBlank { "Japanese" }
            }
        }
    }
}

private fun audioTypeDisplayName(typeKey: String): String {
    return when (typeKey.trim().lowercase()) {
        "sub" -> "Japanese (Original • Sub)"
        "dub" -> "English (Dub)"
        "raw" -> "Japanese (Raw)"
        "id", "ind", "in", "indo", "indonesian" -> "Indonesian"
        else -> audioTypeShortLanguage(typeKey)
    }
}

private fun formatAudioLanguageName(
    langCode: String?,
    label: String?,
    fallbackAudioType: String
): Pair<String, String> {
    val cleanLabel = label?.trim().orEmpty()
    val cleanCode = langCode?.trim()?.lowercase().orEmpty()
        .takeIf { it.isNotBlank() && it != "und" && it != "unknown" }

    if (cleanCode != null) {
        val shortLang = audioTypeShortLanguage(cleanCode)
        val display = if (cleanLabel.isNotBlank() && !cleanLabel.equals(shortLang, ignoreCase = true) && !cleanLabel.equals(cleanCode, ignoreCase = true)) {
            "$shortLang ($cleanLabel)"
        } else {
            shortLang
        }
        return Pair(display, shortLang)
    }

    if (cleanLabel.isNotBlank() && !cleanLabel.equals("und", ignoreCase = true) && !cleanLabel.equals("unknown", ignoreCase = true)) {
        val shortLang = audioTypeShortLanguage(cleanLabel)
        val display = if (cleanLabel.equals(shortLang, ignoreCase = true)) shortLang else cleanLabel
        return Pair(display, shortLang)
    }

    val fallbackShort = audioTypeShortLanguage(fallbackAudioType)
    return Pair(audioTypeDisplayName(fallbackAudioType), fallbackShort)
}

private fun extractEmbeddedAudioTracks(tracks: Tracks, fallbackAudioType: String): List<EmbeddedAudioTrack> {
    val result = mutableListOf<EmbeddedAudioTrack>()
    tracks.groups.forEachIndexed { groupIdx, group ->
        if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
        val mediaGroup = group.mediaTrackGroup
        for (trackIdx in 0 until mediaGroup.length) {
            if (!group.isTrackSupported(trackIdx)) continue
            val fmt = mediaGroup.getFormat(trackIdx)
            val (displayName, shortLang) = formatAudioLanguageName(fmt.language, fmt.label, fallbackAudioType)
            val channelLabel = when (fmt.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1 Surround"
                8 -> "7.1 Surround"
                else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else null
            }
            val codecLabel = when {
                fmt.sampleMimeType?.contains("mp4a", ignoreCase = true) == true || fmt.codecs?.startsWith("mp4a", ignoreCase = true) == true -> "AAC"
                fmt.sampleMimeType?.contains("eac3", ignoreCase = true) == true -> "Dolby Digital+"
                fmt.sampleMimeType?.contains("ac3", ignoreCase = true) == true -> "Dolby Digital"
                fmt.sampleMimeType?.contains("opus", ignoreCase = true) == true -> "Opus"
                fmt.sampleMimeType?.contains("flac", ignoreCase = true) == true -> "FLAC"
                else -> null
            }
            val bitrateLabel = if (fmt.bitrate > 0) "${fmt.bitrate / 1000} kbps" else null
            val detail = listOfNotNull(channelLabel, codecLabel, bitrateLabel).joinToString(" • ")

            result.add(
                EmbeddedAudioTrack(
                    key = "${groupIdx}_${trackIdx}_${fmt.id.orEmpty()}_${fmt.language.orEmpty()}",
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    displayName = displayName,
                    shortLanguage = shortLang,
                    detail = detail,
                    isSelected = group.isTrackSelected(trackIdx),
                    trackGroup = mediaGroup,
                    sampleMimeType = fmt.sampleMimeType
                )
            )
        }
    }
    return result
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentTint = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = containerColor,
        contentColor = contentTint
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 42.dp)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) IconTint.GREEN.color else IconTint.BLUE.color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = contentTint,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun ensurePlayerViewCentered(playerView: PlayerView, resizeMode: Int) {
    if (playerView.resizeMode != resizeMode) {
        playerView.resizeMode = resizeMode
    }
    enforceMatchParentCentered(playerView)
    enforceMatchParentCentered(playerView.findViewById(androidx.media3.ui.R.id.exo_content_frame))
    enforceMatchParentCentered(playerView.videoSurfaceView)
}

private fun enforceMatchParentCentered(view: View?) {
    val target = view ?: return
    val lp = target.layoutParams as? FrameLayout.LayoutParams ?: return
    if (lp.width != FrameLayout.LayoutParams.MATCH_PARENT ||
        lp.height != FrameLayout.LayoutParams.MATCH_PARENT ||
        lp.gravity != Gravity.CENTER
    ) {
        lp.width = FrameLayout.LayoutParams.MATCH_PARENT
        lp.height = FrameLayout.LayoutParams.MATCH_PARENT
        lp.gravity = Gravity.CENTER
        target.layoutParams = lp
    }
}

private fun ensureSubtitleParentForMode(
    playerView: PlayerView,
    unscaledSubtitleHost: ViewGroup?,
    useUnscaledOverlay: Boolean
) {
    val subtitleView = playerView.subtitleView ?: return
    val contentFrame = playerView.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_content_frame)
    val targetParent: ViewGroup? = if (useUnscaledOverlay && unscaledSubtitleHost != null) {
        unscaledSubtitleHost
    } else {
        contentFrame
    }
    if (targetParent != null && subtitleView.parent !== targetParent) {
        (subtitleView.parent as? ViewGroup)?.removeView(subtitleView)
        targetParent.addView(
            subtitleView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }
}

internal fun Episode.toPlayerEpisode(anime: Anime, fallbackDuration: String, spoilers: EpisodeSpoilers): PlayerEpisodeUiItem {
    val hidden = spoilers.hides(anime.id, episodeNumber)
    return PlayerEpisodeUiItem(
        id = "${episodeNumber}_$id",
        number = episodeNumber,
        title = if (hidden) "" else title.ifBlank { "Episode $episodeNumber" },
        durationLabel = duration.ifBlank { fallbackDuration },
        airDateLabel = aired.orEmpty(),
        thumbnailUrl = if (hidden) "" else thumbnail.ifBlank { anime.coverUrl },
        hidden = hidden
    )
}

private fun formatEpisodeHeading(episodeNumber: Int, rawTitle: String): String {
    val trimmed = rawTitle.trim()
    val isRedundant = trimmed.isBlank() ||
        trimmed.equals("Episode $episodeNumber", ignoreCase = true) ||
        trimmed.equals("Episode 0$episodeNumber", ignoreCase = true) ||
        trimmed.equals("Ep $episodeNumber", ignoreCase = true)
    return if (isRedundant) "Episode $episodeNumber" else "Ep $episodeNumber • $trimmed"
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%02d:%02d", minutes, seconds)
}

@Preview(name = "Player HUD Light Host Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Player HUD Dark Host Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Player HUD Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.TABLET)
@Composable
private fun PlayerHudPreview() {
    KAnimeTheme(darkTheme = true, animateTransition = false) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.scrim)
                .padding(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Pause,
                        contentDescription = "Pause",
                        tint = IconTint.GREEN.color,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionPill(icon = Icons.Default.Subtitles, label = "Subtitles", isActive = true, onClick = {})
                ActionPill(icon = Icons.Default.Speed, label = "1.0x", isActive = false, onClick = {})
            }
        }
    }
}
