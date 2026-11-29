@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.media3.common.util.UnstableApi::class)

package com.kanime.app.ui.screens

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import com.kanime.app.ui.player.KanimeLandscapePlayerScreen
import com.kanime.app.ui.player.KanimeLandscapeUiState
import com.kanime.app.ui.player.KanimePortraitPlayerScreen
import com.kanime.app.ui.player.KanimePlayerUiState
import com.kanime.app.ui.player.LandscapePillOption
import com.kanime.app.ui.player.PlayerEpisodeUiItem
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
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.res.stringResource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kanime.app.R
import com.kanime.app.data.api.AniSkipApi
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.EpisodeSkipTimes
import com.kanime.app.data.api.SkipSegment
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.data.plugin.PluginStream
import com.kanime.app.data.plugin.PluginSubtitle
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeDateFormatter
import com.kanime.app.ui.components.EpisodeCountdownChip
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.components.UpcomingEpisodeCountdownCard
import com.kanime.app.ui.player.AudioDelayControls
import com.kanime.app.ui.player.AudioDelayProcessor
import com.kanime.app.ui.player.CaptionBackground
import com.kanime.app.ui.player.CaptionColor
import com.kanime.app.ui.player.CaptionEdgeStyle
import com.kanime.app.ui.player.CaptionFont
import com.kanime.app.ui.player.CaptionPosition
import com.kanime.app.ui.player.CaptionTextSize
import com.kanime.app.ui.player.NightModeAudioRow
import com.kanime.app.ui.player.PlayerAudioNightModeEffect
import com.kanime.app.ui.player.PlayerIconButton
import com.kanime.app.ui.player.PlayerScrims
import com.kanime.app.ui.player.PlayerSeekBar
import com.kanime.app.ui.player.PlayerSoundBoostEffect
import com.kanime.app.ui.player.SecondarySubtitleCue
import com.kanime.app.ui.player.SecondarySubtitleHelper
import com.kanime.app.ui.player.SoundBoosterControls
import com.kanime.app.ui.player.SubtitleOffsetHelper
import com.kanime.app.ui.player.applyCaptionStyle
import com.kanime.app.ui.player.anime.AnimeColorProfile
import com.kanime.app.ui.player.anime.AnimeEnhancementStatus
import com.kanime.app.ui.player.anime.AnimeLiveRenderState
import com.kanime.app.ui.player.anime.AnimeShaderStatusTracker
import com.kanime.app.ui.player.anime.AnimeShaders
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.components.EpisodeSpoilers
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.ThemePreferences
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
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

internal fun detectStreamMimeType(streamUrl: String, streamType: String?): String? = when {
    streamUrl.contains(".m3u8", ignoreCase = true) || streamType.equals("hls", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
    streamType.equals("mp4", ignoreCase = true) || streamUrl.contains(".mp4", ignoreCase = true) || streamUrl.contains("googlevideo.com", ignoreCase = true) -> MimeTypes.VIDEO_MP4
    else -> null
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
    val hasExplicitExt = cleanPath.endsWith(".srt") || cleanPath.endsWith(".vtt")
    return isTargetTrack && !hasExplicitExt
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
    streamReferer: String?
): DataSource.Factory {
    val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36"
    val streamHttpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(ua)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15000)
        .setReadTimeoutMs(15000)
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
    val streamDataFactory = DefaultDataSource.Factory(context, streamHttpFactory)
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
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val effectiveInPip = isInPipMode || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && activity?.isInPictureInPictureMode == true)
    val isLandscape = !effectiveInPip && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var isPortraitFullscreen by remember { mutableStateOf(false) }
    val isFullscreenMode = !effectiveInPip && (isLandscape || isPortraitFullscreen)

    val allPlugins by PluginManager.plugins.collectAsStateWithLifecycle()
    val availablePlugins = remember(allPlugins) { allPlugins.filter { it.isVideoPlugin } }
    val activeSourceId by PluginManager.activeSourceId.collectAsStateWithLifecycle()

    val rememberAnimePrefs by CatalogConfig.rememberAnimePrefsFlow.collectAsStateWithLifecycle()
    val savedAnimePrefs = remember(anime.id) {
        if (CatalogConfig.rememberAnimePrefs) AnimePlaybackPrefsStore.get(anime.id) else null
    }

    var resolutionState by remember(anime.id, episode.episodeNumber) {
        mutableStateOf<StreamResolutionState>(StreamResolutionState.Loading("Loading episode ${episode.episodeNumber}..."))
    }
    var availableServers by remember { mutableStateOf<List<PluginServer>>(emptyList()) }
    var selectedServer by remember { mutableStateOf<PluginServer?>(null) }
    var selectedAudioType by remember(anime.id) { mutableStateOf(savedAnimePrefs?.audioType ?: "sub") } // e.g. "sub", "dub", "raw", "id"
    var embeddedAudioTracks by remember { mutableStateOf<List<EmbeddedAudioTrack>>(emptyList()) }
    var selectedEmbeddedAudioKey by remember { mutableStateOf<String?>(null) }
    var pendingAudioTrackSelection by remember { mutableStateOf<EmbeddedAudioTrack?>(null) }
    var embeddedVideoTracks by remember { mutableStateOf<List<EmbeddedVideoTrack>>(emptyList()) }
    var selectedVideoTrackKey by remember { mutableStateOf<String?>(null) }
    var pendingVideoTrackSelection by remember { mutableStateOf<EmbeddedVideoTrack?>(null) }
    var videoTrackSelectionNonce by remember { mutableIntStateOf(0) }
    var pendingAudioResumePosMs by remember(anime.id, episode.episodeNumber) { mutableLongStateOf(0L) }

    // Bottom sheets state
    var showStreamsSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitlesSheet by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showEnhanceSheet by remember { mutableStateOf(false) }
    var showPictureSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCountdownSheet by remember { mutableStateOf(false) }
    var showPlaybackSettingsModal by remember { mutableStateOf(false) }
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
    var autoSelectStream by remember { mutableStateOf(true) }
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
    val matchDisplayFrameRate by CatalogConfig.matchDisplayFrameRateFlow.collectAsStateWithLifecycle()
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
    val isVideoEnhanced = animeUpscaleEnabled || lineSharpeningEnabled || animeColorProfile != AnimeColorProfile.NATURAL
    val qualityBadgeText = animeEnhancementStatus?.badgeLabel() ?: when {
        animeUpscaleEnabled && lineSharpeningEnabled -> "A4K ${if (animeTarget4kEnabled) "4K" else "2x"} ${animeUpscaleQuality.shortLabel} • SHARP"
        animeUpscaleEnabled -> "A4K ${if (animeTarget4kEnabled) "4K" else "2x"} ${animeUpscaleQuality.shortLabel}"
        lineSharpeningEnabled -> "A4K SHARP"
        animeColorProfile != AnimeColorProfile.NATURAL -> animeColorProfile.label
        else -> activeVideoResolutionLabel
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
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var pictureMode by remember(anime.id) { mutableStateOf(VideoPictureMode.fromName(savedAnimePrefs?.pictureModeName)) }
    var videoZoom by remember { mutableFloatStateOf(1.0f) }
    val resizeMode = pictureMode.exoResizeMode
    var playbackSpeed by remember(anime.id) { mutableFloatStateOf(savedAnimePrefs?.playbackSpeed ?: 1.0f) }
    var aspectRatioToastMessage by remember { mutableStateOf<String?>(null) }
    val activeSecondaryText by remember(currentPositionMs, secondaryCues, subtitlesEnabled, secondarySubtitleTrack) {
        derivedStateOf {
            if (!subtitlesEnabled || secondarySubtitleTrack == null) null
            else SecondarySubtitleHelper.findActiveCueText(secondaryCues, currentPositionMs)
        }
    }

    LaunchedEffect(anime.id, rememberAnimePrefs) {
        if (!rememberAnimePrefs) return@LaunchedEffect
        snapshotFlow {
            listOf(selectedAudioType, selectedSubtitleTrack, pictureMode.name, playbackSpeed)
        }
            .drop(1)
            .collect {
                AnimePlaybackPrefsStore.update(
                    animeId = anime.id,
                    audioType = selectedAudioType,
                    subtitleTrack = selectedSubtitleTrack,
                    pictureModeName = pictureMode.name,
                    playbackSpeed = playbackSpeed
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
    val latestOnSaveProgress by key(anime.id, episode.episodeNumber) { rememberUpdatedState(onSaveProgress) }

    // AniSkip Intro / Recap / Outro timestamps matched to the exact stream duration
    var skipTimes by remember(anime.id, episode.episodeNumber) { mutableStateOf(EpisodeSkipTimes()) }
    val activeSkipSegment by remember(anime.id, episode.episodeNumber) {
        derivedStateOf { skipTimes.activeSegmentAt(currentPositionMs) }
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
        val tapPositionMs = currentPositionMs
        coroutineScope.launch {
            val starts = SubtitleOffsetHelper.loadCueStarts(track.url, stream?.referer)
            if (starts.isEmpty()) {
                aspectRatioToastMessage = "Couldn't read this subtitle file"
                return@launch
            }
            val heardAtMs = (tapPositionMs - 250L).coerceAtLeast(0L)
            val scale = subtitleScale
            val currentDelay = subtitleDelayMs
            var bestIndex = -1
            var bestDistance = Long.MAX_VALUE
            for (i in starts.indices) {
                val shownAt = (starts[i] * scale).toLong() + currentDelay
                val distance = kotlin.math.abs(shownAt - heardAtMs)
                if (distance < bestDistance) {
                    bestDistance = distance
                    bestIndex = i
                }
            }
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
    var volume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var gestureType by remember { mutableStateOf<String?>(null) } // "brightness" or "volume"
    var gestureLevel by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(gestureType) {
        if (gestureType != null) {
            delay(1500)
            gestureType = null
        }
    }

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

    // Auto-hide controls timer (5 seconds)
    LaunchedEffect(
        showControls,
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
        showPlaybackSettingsModal
    ) {
        if (
            showControls &&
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
            !showPlaybackSettingsModal
        ) {
            delay(5000)
            showControls = false
        }
    }

    // Resolve stream via the active installed plugin through PluginBridge
    var resolveJob by remember { mutableStateOf<Job?>(null) }
    fun resolveStream(serverToUse: PluginServer? = null) {
        resolveJob?.cancel()
        resolveJob = coroutineScope.launch {
            PluginManager.checkPluginStatus(context)
            val videoPlugins = PluginManager.plugins.value.filter { it.isVideoPlugin }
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
            resolutionState = StreamResolutionState.Loading("Loading servers via ${activePlugin.name}...")
            try {
                val alreadyResolvedForActivePlugin = episode.id.isNotBlank() &&
                    episode.description == "Streamed via ${activePlugin.name}"

                var servers = if (alreadyResolvedForActivePlugin) {
                    PluginBridge.getServers(context, episode.id, authority = authority)
                } else {
                    emptyList()
                }

                if (servers.isEmpty()) {
                    resolutionState = StreamResolutionState.Loading("Resolving anime via ${activePlugin.name}...")
                    val titleCandidates = listOfNotNull(
                        anime.englishTitle,
                        anime.title,
                        anime.romajiTitle,
                        anime.japaneseTitle
                    ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                    val episodes = PluginBridge.resolvePluginEpisodesWithRetry(
                        titleCandidates = titleCandidates,
                        findSlug = { candidate -> PluginBridge.findSlug(context, candidate, authority = authority) },
                        getEpisodes = { slug -> PluginBridge.getEpisodes(context, slug, authority = authority) },
                        warmUp = { PluginBridge.ping(context, authority = authority) }
                    )

                    if (episodes.isEmpty()) {
                        resolutionState = StreamResolutionState.Error("Anime '${anime.title}' was not found on ${activePlugin.name}.")
                        return@launch
                    }

                    val targetEp = episodes.firstOrNull { it.num == episode.episodeNumber.toDouble() }
                        ?: episodes.firstOrNull { Math.abs(it.num - episode.episodeNumber) < 0.1 }
                        ?: episodes.firstOrNull()

                    if (targetEp == null) {
                        resolutionState = StreamResolutionState.Error("Episode ${episode.episodeNumber} not found on ${activePlugin.name}.")
                        return@launch
                    }

                    resolutionState = StreamResolutionState.Loading("Loading server nodes...")
                    servers = PluginBridge.getServers(context, targetEp.id, authority = authority)
                }
                availableServers = servers

                val sortedServers = servers.sortedWith(
                    compareByDescending<PluginServer> { it.type.equals(selectedAudioType, ignoreCase = true) }
                        .thenByDescending { serverQualityRank(it) }
                        .thenByDescending { !it.sourceId.startsWith("kiwi") }
                )

                val serversToTry = if (serverToUse != null) listOf(serverToUse) else sortedServers
                if (serversToTry.isEmpty()) {
                    resolutionState = StreamResolutionState.Error("No streaming servers available for this episode.")
                    return@launch
                }

                var foundStream: PluginStream? = null
                var foundServer: PluginServer? = null

                for (srv in serversToTry) {
                    resolutionState = StreamResolutionState.Loading("Connecting to ${srv.name} (${srv.type.uppercase()})...")
                    val stream = PluginBridge.getStream(context, srv.sourceId, authority = authority)
                    if (stream != null && !stream.m3u8.isNullOrBlank()) {
                        foundStream = stream
                        foundServer = srv
                        break
                    }
                }

                if (foundStream == null) {
                    for (srv in serversToTry) {
                        val stream = PluginBridge.getStream(context, srv.sourceId, authority = authority)
                        if (stream != null) {
                            foundStream = stream
                            foundServer = srv
                            break
                        }
                    }
                }

                if (foundStream != null && foundServer != null) {
                    selectedServer = foundServer
                    resolutionState = StreamResolutionState.Success(foundStream)
                } else {
                    resolutionState = StreamResolutionState.Error("Unable to connect to streaming servers on ${activePlugin.name}. Please verify plugin is installed and active.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                resolutionState = StreamResolutionState.Error("${activePlugin.name} stream extraction error: ${e.message}")
            }
        }
    }

    LaunchedEffect(anime.id, episode.episodeNumber, selectedAudioType, activeSourceId) {
        resolveStream()
    }

    // Fetch online subtitles asynchronously in the background when "Use KOpenSubtitle" is enabled
    LaunchedEffect(anime.id, episode.episodeNumber, useOpenSubtitle, activeSubtitlePlugin?.providerAuthority) {
        val subPlugin = activeSubtitlePlugin
        if (!useOpenSubtitle || subPlugin == null) return@LaunchedEffect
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

    // Native back press handling: close floating Playback Settings first, then exit fullscreen, then close player
    BackHandler {
        when {
            showCountdownSheet -> showCountdownSheet = false
            showPlaybackSettingsModal -> showPlaybackSettingsModal = false
            isLandscape -> {
                isPortraitFullscreen = false
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            isPortraitFullscreen -> isPortraitFullscreen = false
            else -> onDismiss()
        }
    }

    // Immersive mode & display cutout handling (both portrait and landscape fullscreen)
    DisposableEffect(activity, isFullscreenMode, isLandscape) {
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
            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false
            if (isFullscreenMode) {
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val w = activity?.window
            if (w != null) {
                val insetsController = WindowCompat.getInsetsController(w, w.decorView)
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

    val dynamicColor by ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle()

    KAnimeTheme(
        darkTheme = true,
        dynamicColor = dynamicColor,
        updateSystemBars = false,
        animateTransition = false
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
        ) {
            when (val state = resolutionState) {
                is StreamResolutionState.Loading -> {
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
                }

                is StreamResolutionState.Error -> {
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
                            FilledTonalButton(onClick = { resolveStream() }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                            Button(onClick = { showSourceSheet = true }) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Switch Source")
                            }
                            if (availableServers.isNotEmpty()) {
                                OutlinedButton(onClick = { showStreamsSheet = true }) {
                                    Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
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
                }

                is StreamResolutionState.Success -> {
                    val stream = state.stream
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
                    val resumePlayWhenReadyRef = remember(streamUrl) { mutableStateOf(true) }
                    LaunchedEffect(streamUrl, anime.id, episode.episodeNumber) {
                        if (initialPositionMs >= 5_000L) {
                            aspectRatioToastMessage = "Resumed at ${formatTime(initialPositionMs)}"
                        }
                    }
                    var videoEffectsDisabledByError by remember(streamUrl) { mutableStateOf(false) }
                    var animeRebuildGeneration by remember(streamUrl) { mutableIntStateOf(0) }
                    var measuredVideoAspectRatio by remember(streamUrl) { mutableFloatStateOf(16f / 9f) }
                    var detectedVideoFrameRate by remember(streamUrl) { mutableFloatStateOf(0f) }
                    val exoVideoEffectsHolder = remember(streamUrl) { ExoVideoEffectsHolder() }
                    val animeStatusTracker = remember(streamUrl) {
                        AnimeShaderStatusTracker { status ->
                            mainHandler.post { animeEnhancementStatus = status }
                        }
                    }

                    val exoPlayer = remember(streamUrl, animeRebuildGeneration, videoEffectsDisabledByError) {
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

                        val dataSourceFactory = buildRoutedMediaDataSourceFactory(context, stream.referer)
                        val mediaSourceFactory = DefaultMediaSourceFactory(context)
                            .setDataSourceFactory(dataSourceFactory)

                        val initialTextLang = if (subtitlesEnabled && selectedSubtitleTrack != "Off") {
                            subtitleLanguageCode(selectedSubtitleTrack)
                        } else {
                            "en"
                        }
                        val trackSelector = DefaultTrackSelector(context).apply {
                            setParameters(
                                buildUponParameters()
                                    .setPreferredTextLanguage(initialTextLang)
                                    .setPreferredTextRoleFlags(C.ROLE_FLAG_SUBTITLE or C.ROLE_FLAG_CAPTION)
                                    .setSelectUndeterminedTextLanguage(true)
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                                    .setMaxVideoSize(1280, 720)
                                    .setMaxVideoBitrate(6_000_000)
                            )
                        }
                        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
                            .setInitialBitrateEstimate(5_000_000L)
                            .build()
                        val renderersFactory = object : DefaultRenderersFactory(context) {
                            override fun buildAudioSink(
                                context: Context,
                                enableFloatOutput: Boolean,
                                enableAudioOutputPlaybackParams: Boolean
                            ): AudioSink = DefaultAudioSink.Builder(context)
                                .setEnableFloatOutput(enableFloatOutput)
                                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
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
                                liveRenderState = liveRenderState,
                                statusTracker = animeStatusTracker,
                            )
                        }

                        ExoPlayer.Builder(context, renderersFactory)
                            .setBandwidthMeter(bandwidthMeter)
                            .setTrackSelector(trackSelector)
                            .setMediaSourceFactory(mediaSourceFactory)
                            .build().apply {
                                val streamMimeType = detectStreamMimeType(streamUrl, stream.type)

                                val mediaItem = MediaItem.Builder()
                                    .setUri(Uri.parse(streamUrl))
                                    .setMimeType(streamMimeType)
                                    .setSubtitleConfigurations(subtitleConfigs)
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

                                        val videoTracks = extractEmbeddedVideoTracks(tracks)
                                        embeddedVideoTracks = videoTracks
                                        selectedVideoTrackKey = videoTracks.firstOrNull { it.isSelected }?.key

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
                                        }
                                    }

                                    override fun onPlaybackStateChanged(playbackState: Int) {
                                        if (playbackState == Player.STATE_ENDED) {
                                            if (duration > 0L) latestOnSaveProgress?.invoke(duration, duration)
                                            if (latestAutoPlayNext && latestOnNextEpisode != null && !autoPlayTriggered.value) {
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
                            .setMimeType(detectStreamMimeType(streamUrl, stream.type))
                            .setSubtitleConfigurations(updatedConfigs)
                            .build()

                        val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
                        exoPlayer.setMediaItem(updatedMediaItem, savedPos)
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = wasPlaying
                        appliedSubSignatureRef.value = currentSubSignature
                    }

                    // Debounced clean ExoPlayer rebuild when Anime4K / color pipeline toggles change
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
                            )
                        ) {
                            return@LaunchedEffect
                        }
                        if (!exoVideoEffectsHolder.pipelineConfigured && !animeUpscaleEnabled && !lineSharpeningEnabled && !needsColorGradingOrSplit) {
                            exoVideoEffectsHolder.update(
                                false,
                                false,
                                false,
                                animeUpscaleQuality,
                                animeSharpenStrength,
                                animeDebandEnabled,
                                animeTarget4kEnabled,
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

                    // Auto-skip OP/ED segments once per segment when enabled
                    LaunchedEffect(exoPlayer, activeSkipSegment, autoSkipIntroOutro, currentPositionMs, isControlsLocked) {
                        val seg = activeSkipSegment ?: return@LaunchedEffect
                        if (!autoSkipIntroOutro || isControlsLocked) return@LaunchedEffect
                        val segKey = "${seg.type}_${seg.startMs}"
                        if (segKey in autoSkippedSegmentKeys) return@LaunchedEffect
                        if (currentPositionMs >= seg.endMs - 1500L) return@LaunchedEffect

                        autoSkippedSegmentKeys = autoSkippedSegmentKeys + segKey
                        val returnPos = currentPositionMs
                        val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                        val target = if (maxDur > 0L) seg.endMs.coerceAtMost(maxDur) else seg.endMs
                        pendingUndoSkip = seg to returnPos
                        exoPlayer.seekTo(target)
                        currentPositionMs = target
                        resumePositionRef.longValue = target
                        latestOnSaveProgress?.invoke(target, maxDur)
                    }

                    // Pause/resume cleanly across lifecycle changes (while preserving PiP playback)
                    DisposableEffect(lifecycleOwner, exoPlayer) {
                        var wasPlayingOnStop = false
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_PAUSE -> {
                                    val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                        activity?.isInPictureInPictureMode == true
                                    val pausePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    val pauseDur = exoPlayer.duration.coerceAtLeast(0L)
                                    resumePositionRef.longValue = pausePos
                                    latestOnSaveProgress?.invoke(pausePos, pauseDur)
                                    if (!inPipNow) {
                                        wasPlayingOnStop = exoPlayer.playWhenReady || exoPlayer.isPlaying
                                        resumePlayWhenReadyRef.value = wasPlayingOnStop
                                        exoPlayer.pause()
                                    }
                                }
                                Lifecycle.Event.ON_STOP -> {
                                    wasPlayingOnStop = exoPlayer.playWhenReady || exoPlayer.isPlaying
                                    val stopPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    val stopDur = exoPlayer.duration.coerceAtLeast(0L)
                                    resumePositionRef.longValue = stopPos
                                    resumePlayWhenReadyRef.value = wasPlayingOnStop
                                    latestOnSaveProgress?.invoke(stopPos, stopDur)
                                    exoPlayer.pause()
                                }
                                Lifecycle.Event.ON_RESUME -> {
                                    if (exoPlayer.playbackState == Player.STATE_IDLE) {
                                        val pos = resumePositionRef.longValue
                                        exoPlayer.prepare()
                                        if (pos > 0L) exoPlayer.seekTo(pos)
                                    }
                                    if (wasPlayingOnStop) {
                                        wasPlayingOnStop = false
                                        exoPlayer.playWhenReady = true
                                        exoPlayer.play()
                                    }
                                }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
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
                        showEnhanceSheet = false
                        showPictureSheet = false
                        showSettingsSheet = false
                        showCountdownSheet = false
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
                                        if (exoPlayer.isPlaying) pausePlayback() else resumeOrPlay()
                                    }
                                    PIP_CMD_REWIND -> {
                                        val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                        exoPlayer.seekTo(target)
                                        currentPositionMs = target
                                        resumePositionRef.longValue = target
                                    }
                                    PIP_CMD_FORWARD -> {
                                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                                        val target = if (dur > 0L) {
                                            (exoPlayer.currentPosition + 10_000L).coerceAtMost(dur)
                                        } else {
                                            exoPlayer.currentPosition + 10_000L
                                        }
                                        exoPlayer.seekTo(target)
                                        currentPositionMs = target
                                        resumePositionRef.longValue = target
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
                        currentPositionMs = targetMs
                        resumePositionRef.longValue = targetMs
                        doubleTapSeekSeconds = if (doubleTapSeekSide == side) {
                            doubleTapSeekSeconds + kotlin.math.abs(deltaSeconds)
                        } else {
                            kotlin.math.abs(deltaSeconds)
                        }
                        doubleTapSeekSide = side
                        doubleTapSeekNonce++
                    }

                    LaunchedEffect(exoPlayer, playbackSpeed) {
                        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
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
                        val builder = exoPlayer.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                        if (target != null) {
                            builder.setOverrideForType(TrackSelectionOverride(target.trackGroup, target.trackIndex))
                            selectedVideoTrackKey = target.key
                            embeddedVideoTracks = embeddedVideoTracks.map { it.copy(isSelected = it.key == target.key) }
                        } else {
                            builder.setMaxVideoSize(3840, 2160)
                                .setMaxVideoBitrate(Int.MAX_VALUE)
                            selectedVideoTrackKey = null
                            embeddedVideoTracks = embeddedVideoTracks.map { it.copy(isSelected = false) }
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

                    LaunchedEffect(exoPlayer) {
                        var tick = 0
                        while (true) {
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val dur = exoPlayer.duration.coerceAtLeast(0L)
                            currentPositionMs = pos
                            if (pos > 0L) {
                                resumePositionRef.longValue = pos
                            }
                            durationMs = dur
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
                            )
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
                            this.player = exoPlayer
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

                    DisposableEffect(playerView) {
                        val layoutListener = View.OnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                            val w = right - left
                            val h = bottom - top
                            val oldW = oldRight - oldLeft
                            val oldH = oldBottom - oldTop
                            if (w > 0 && h > 0 && density > 0f) {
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
                        val usePortraitOverlay = !isLandscape && isFullscreenMode && !effectiveInPip
                        ensureSubtitleParentForMode(playerView, useFullViewportOverlay = usePortraitOverlay)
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
                        playerView.player = exoPlayer
                        playerView.onResume()
                        onDispose {
                            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            val dur = exoPlayer.duration.coerceAtLeast(0L)
                            if (pos > 0L) resumePositionRef.longValue = pos
                            if (pos > 0L || dur > 0L) {
                                latestOnSaveProgress?.invoke(pos, dur)
                            }
                            resumePlayWhenReadyRef.value = exoPlayer.playWhenReady || exoPlayer.isPlaying
                            if (playerView.player === exoPlayer) {
                                playerView.player = null
                            }
                            exoPlayer.release()
                        }
                    }

                    PlayerSoundBoostEffect(exoPlayer, soundBoostLevel) { soundBoostUnavailable = it }
                    PlayerAudioNightModeEffect(exoPlayer, nightModeAudio) { nightModeUnavailable = it }

                    // Display Refresh Rate Matching (24fps / 120Hz judder fix on Android 11+)
                    DisposableEffect(playerView, detectedVideoFrameRate, matchDisplayFrameRate, effectiveInPip) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val surface = (playerView.videoSurfaceView as? SurfaceView)?.holder?.surface
                            if (surface != null && surface.isValid) {
                                val targetRate = if (matchDisplayFrameRate && !effectiveInPip && detectedVideoFrameRate > 0f) {
                                    detectedVideoFrameRate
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
                        val target = if (maxDur > 0L) seg.endMs.coerceAtMost(maxDur) else seg.endMs
                        exoPlayer.seekTo(target)
                        currentPositionMs = target
                        resumePositionRef.longValue = target
                        latestOnSaveProgress?.invoke(target, maxDur)
                        aspectRatioToastMessage = seg.label.replace("Skip ", "Skipped ")
                    }

                    @Composable
                    fun VideoSurface(modifier: Modifier = Modifier) {
                        val baseScaleX = when {
                            effectiveInPip -> 1f
                            pictureMode == VideoPictureMode.CLASSIC_4_3 -> 0.75f
                            !isFullscreenMode && pictureMode == VideoPictureMode.COVER -> 1.18f
                            !isFullscreenMode && pictureMode == VideoPictureMode.STRETCH -> 1.16f
                            else -> 1f
                        }
                        val baseScaleY = when {
                            effectiveInPip -> 1f
                            !isFullscreenMode && pictureMode == VideoPictureMode.COVER -> 1.18f
                            else -> 1f
                        }
                        val zoomFactor = if (effectiveInPip) 1f else videoZoom

                        Box(
                            modifier = modifier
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
                                    if (pv.player != exoPlayer) pv.player = exoPlayer
                                    val targetResize = if (effectiveInPip) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    } else {
                                        pictureMode.exoResizeMode
                                    }
                                    val sizeChangedBefore = pv.resizeMode != targetResize
                                    ensurePlayerViewCentered(pv, targetResize)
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

                            val secondaryLine = activeSecondaryText
                            if (!effectiveInPip && !secondaryLine.isNullOrBlank()) {
                                SecondarySubtitleBanner(
                                    text = secondaryLine,
                                    textColor = Color(captionStyle.textColor.argb),
                                    backgroundArgb = captionStyle.background.argb,
                                    isBold = captionStyle.isBold,
                                    compact = !isFullscreenMode,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(
                                            top = if (isFullscreenMode && !showControls) 18.dp else 10.dp,
                                            start = 20.dp,
                                            end = 20.dp
                                        )
                                )
                            }
                        }
                    }

                    // ══════════════════════════════════════════════════════════════
                    // CONDITIONAL LAYOUT: PIP FULL-BLEED VS PORTRAIT INLINE VS FULLSCREEN (PORTRAIT OR LANDSCAPE)
                    // ══════════════════════════════════════════════════════════════
                    if (effectiveInPip) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim)
                        ) {
                            VideoSurface(modifier = Modifier.fillMaxSize())
                        }
                    } else if (!isFullscreenMode) {
                        // ──────────────────────────────────────────────────────────
                        // PORTRAIT MODE — Wired to KanimePortraitPlayerScreen
                        // ──────────────────────────────────────────────────────────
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

                        val portraitQualityChipLabel = remember(selectedServer, qualityBadgeText, isVideoEnhanced) {
                            when {
                                isVideoEnhanced -> "A4K"
                                selectedServer != null -> selectedServer!!.name
                                else -> "Quality"
                            }
                        }

                        val portraitSubtitleChipLabel = remember(subtitlesEnabled, selectedSubtitleTrack) {
                            if (!subtitlesEnabled || selectedSubtitleTrack == "Off") {
                                "Off"
                            } else {
                                "Subtitles"
                            }
                        }

                        // Tip: If your Anime data class has a rating/score field (e.g. anime.rating),
                        // replace qualityBadgeText below with anime.rating.ifBlank { qualityBadgeText }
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
                            videoSurface = {
                                VideoSurface(modifier = Modifier.fillMaxSize())
                            },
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
                                    onSkip = ::skipSegmentTo
                                )
                                AutoSkipUndoOverlay(
                                    undoState = pendingUndoSkip,
                                    compact = true,
                                    bottomPadding = if (showControls) 56.dp else 12.dp,
                                    endPadding = 12.dp,
                                    onUndo = { (_, originalPosMs) ->
                                        exoPlayer.seekTo(originalPosMs)
                                        currentPositionMs = originalPosMs
                                        resumePositionRef.longValue = originalPosMs
                                        pendingUndoSkip = null
                                        aspectRatioToastMessage = "Restored before skip"
                                    }
                                )
                            },
                            onBack = onDismiss,
                            onCastClick = {
                                aspectRatioToastMessage = "Searching for Google Cast devices..."
                            },
                            onSettingsClick = { showSettingsSheet = true },
                            onFullscreenClick = {
                                isPortraitFullscreen = false
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            },
                            onToggleControls = { showControls = !showControls },
                            onDoubleTapLeft = { performDoubleTapSeek(-10) },
                            onDoubleTapRight = { performDoubleTapSeek(+10) },
                            onPlayPauseToggle = {
                                if (isPlaying) pausePlayback() else resumeOrPlay()
                            },
                            onRewind10 = { performDoubleTapSeek(-10) },
                            onForward10 = { performDoubleTapSeek(+10) },
                            onSeekTo = { targetMs ->
                                exoPlayer.seekTo(targetMs)
                                currentPositionMs = targetMs
                                resumePositionRef.longValue = targetMs
                            },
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
                    } else {
                        // ──────────────────────────────────────────────────────────
                        // LANDSCAPE MODE — Wired to KanimeLandscapePlayerScreen
                        // ──────────────────────────────────────────────────────────
                        val landscapeQualityOptions = remember(
                            embeddedVideoTracks,
                            selectedVideoTrackKey,
                            availableServers,
                            selectedServer,
                            autoSelectStream,
                            selectedAudioType
                        ) {
                            val matchingServers = availableServers
                                .filter { it.type.equals(selectedAudioType, ignoreCase = true) }
                                .ifEmpty { availableServers }
                                .distinctBy { it.name }
                                .take(4)

                            val list = mutableListOf<LandscapePillOption>()
                            if (embeddedVideoTracks.size >= 2) {
                                list.add(
                                    LandscapePillOption(
                                        id = "vid:auto",
                                        label = "Auto (Max)",
                                        isSelected = selectedVideoTrackKey == null
                                    )
                                )
                                embeddedVideoTracks.take(4).forEach { vt ->
                                    list.add(
                                        LandscapePillOption(
                                            id = "vid:${vt.key}",
                                            label = vt.shortLabel,
                                            isSelected = selectedVideoTrackKey == vt.key
                                        )
                                    )
                                }
                                matchingServers.take(3).forEach { srv ->
                                    list.add(
                                        LandscapePillOption(
                                            id = "srv:${srv.sourceId}",
                                            label = srv.name,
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
                                            label = srv.name,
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
                            selectedVideoTrackKey,
                            isVideoEnhanced,
                            animeTarget4kEnabled
                        ) {
                            when {
                                isVideoEnhanced -> if (animeTarget4kEnabled) "4K" else "A4K"
                                selectedVideoTrackKey != null && activeVideoTrack != null -> activeVideoTrack.shortLabel
                                selectedServer != null && activeVideoTrack != null -> "${selectedServer!!.name} • ${activeVideoTrack.shortLabel}"
                                selectedServer != null -> selectedServer!!.name
                                else -> "Quality"
                            }
                        }

                        val hasExternalSubsForSync = (useOpenSubtitle && activeSubtitlePlugin != null && openSubtitleTracks.isNotEmpty()) ||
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
                            bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L),
                            seekSegments = seekSegments,
                            qualityLabel = landscapeQualityChipLabel,
                            subtitleLabel = if (subtitlesEnabled && selectedSubtitleTrack != "Off") "Subtitles" else "Off",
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
                                VideoSurface(modifier = Modifier.fillMaxSize())
                            },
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
                                    onSkip = ::skipSegmentTo
                                )
                                AutoSkipUndoOverlay(
                                    undoState = if (isControlsLocked || showPlaybackSettingsModal) null else pendingUndoSkip,
                                    compact = false,
                                    bottomPadding = if (showControls) (if (isLandscape) 120.dp else 192.dp) else 28.dp,
                                    endPadding = 28.dp,
                                    onUndo = { (_, originalPosMs) ->
                                        exoPlayer.seekTo(originalPosMs)
                                        currentPositionMs = originalPosMs
                                        resumePositionRef.longValue = originalPosMs
                                        pendingUndoSkip = null
                                        aspectRatioToastMessage = "Restored before skip"
                                    }
                                )
                            },
                            onBack = {
                                showPlaybackSettingsModal = false
                                isControlsLocked = false
                                isPortraitFullscreen = false
                                if (isLandscape) {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                            },
                            onToggleControls = {
                                if (!isControlsLocked) {
                                    showControls = !showControls
                                } else {
                                    showControls = true
                                }
                            },
                            onDoubleTapLeft = { performDoubleTapSeek(-10) },
                            onDoubleTapRight = { performDoubleTapSeek(+10) },
                            onVerticalDragStart = { isLeftSide ->
                                if (isLeftSide) {
                                    gestureType = "brightness"
                                    gestureLevel = brightness
                                } else {
                                    gestureType = "volume"
                                    gestureLevel = volume.toFloat() / maxVolume.toFloat()
                                }
                            },
                            onVerticalDragDelta = { dragAmount ->
                                if (gestureType == "brightness") {
                                    brightness = (brightness - (dragAmount / 350f)).coerceIn(0.01f, 1.0f)
                                    gestureLevel = brightness
                                    activity?.window?.attributes = activity.window.attributes.apply {
                                        screenBrightness = brightness
                                    }
                                } else if (gestureType == "volume") {
                                    val step = -(dragAmount / 25f).toInt()
                                    val newVol = (volume + step).coerceIn(0, maxVolume)
                                    if (newVol != volume) {
                                        volume = newVol
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
                                        gestureLevel = volume.toFloat() / maxVolume.toFloat()
                                    }
                                }
                            },
                            onPlayPauseToggle = {
                                if (isPlaying) pausePlayback() else resumeOrPlay()
                            },
                            onRewind10 = { performDoubleTapSeek(-10) },
                            onForward10 = { performDoubleTapSeek(+10) },
                            onPreviousEpisode = { onPreviousEpisode?.invoke() },
                            onNextEpisode = { onNextEpisode?.invoke() },
                            onSeekTo = { newPos ->
                                exoPlayer.seekTo(newPos)
                                currentPositionMs = newPos
                                resumePositionRef.longValue = newPos
                            },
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
                                enterPipMode()
                            },
                            onRotateScreenClick = {
                                showPlaybackSettingsModal = false
                                if (isLandscape) {
                                    isPortraitFullscreen = true
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    isPortraitFullscreen = false
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                }
                            },
                            onExitFullscreenClick = {
                                showPlaybackSettingsModal = false
                                isControlsLocked = false
                                isPortraitFullscreen = false
                                if (isLandscape) {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                }
                            },
                            onSelectQualityOption = { opt ->
                                when {
                                    opt.id == "vid:auto" -> {
                                        pendingVideoTrackSelection = null
                                        videoTrackSelectionNonce += 1
                                        aspectRatioToastMessage = "Video Quality: Auto (Max)"
                                    }
                                    opt.id.startsWith("vid:") -> {
                                        val key = opt.id.removePrefix("vid:")
                                        embeddedVideoTracks.firstOrNull { it.key == key }?.let { vt ->
                                            pendingVideoTrackSelection = vt
                                            videoTrackSelectionNonce += 1
                                            aspectRatioToastMessage = "Video Quality: ${vt.shortLabel}"
                                        }
                                    }
                                    opt.id == "auto" -> {
                                        autoSelectStream = true
                                        pendingAudioResumePosMs = currentPositionMs.coerceAtLeast(0L)
                                        selectedVideoTrackKey = null
                                        embeddedVideoTracks = emptyList()
                                        selectedServer = null
                                        resolveStream()
                                        aspectRatioToastMessage = "Video Quality: Auto"
                                    }
                                    opt.id.startsWith("srv:") -> {
                                        val sourceId = opt.id.removePrefix("srv:")
                                        val srv = availableServers.firstOrNull { it.sourceId == sourceId }
                                        if (srv != null && selectedServer?.sourceId != srv.sourceId) {
                                            autoSelectStream = false
                                            pendingAudioResumePosMs = currentPositionMs.coerceAtLeast(0L)
                                            selectedEmbeddedAudioKey = null
                                            embeddedAudioTracks = emptyList()
                                            selectedVideoTrackKey = null
                                            embeddedVideoTracks = emptyList()
                                            selectedServer = srv
                                            resolveStream(srv)
                                            aspectRatioToastMessage = "Switching server to ${srv.name}"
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
                                playbackSpeed = spd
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
                                            pendingAudioResumePosMs = currentPositionMs.coerceAtLeast(0L)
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

            // ══════════════════════════════════════════════════════════════
            // FLOATING TOAST OVERLAY (Quality / Aspect Ratio / Sync / Speed)
            // ══════════════════════════════════════════════════════════════
            AnimatedVisibility(
                visible = !effectiveInPip && aspectRatioToastMessage != null,
                enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 70.dp)
                    .zIndex(25f)
            ) {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = aspectRatioToastMessage ?: "",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // ══════════════════════════════════════════════════════════════
            // BOTTOM SHEETS BACKDROP
            // ══════════════════════════════════════════════════════════════
            if (!effectiveInPip && (showStreamsSheet || showSourceSheet || showSpeedSheet || showSubtitlesSheet || showAudioSheet || showEnhanceSheet || showPictureSheet || showSettingsSheet || showCountdownSheet)) {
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .fillMaxWidth()
                        .safeDrawingPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.detail_upcoming_badge),
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { showCountdownSheet = false }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (playerNextEp != null && playerNextAtSec != null) {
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 4.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Player Settings",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        PlayerSettingsRow(
                            icon = Icons.Default.AutoAwesome,
                            title = "Anime4K Shaders",
                            subtitle = if (isVideoEnhanced) qualityBadgeText else "Off",
                            highlighted = isVideoEnhanced,
                            onClick = {
                                showSettingsSheet = false
                                showEnhanceSheet = true
                            }
                        )

                        PlayerSettingsRow(
                            icon = Icons.Default.Headphones,
                            title = stringResource(R.string.player_audio),
                            subtitle = stringResource(R.string.player_audio_options, activeAudioShortLabel),
                            onClick = {
                                showSettingsSheet = false
                                showAudioSheet = true
                            }
                        )

                        PlayerSettingsRow(
                            icon = Icons.Default.Extension,
                            title = "Source Plugin",
                            subtitle = activePluginLabel,
                            onClick = {
                                showSettingsSheet = false
                                showSourceSheet = true
                            }
                        )

                        PlayerSettingsRow(
                            icon = Icons.Default.AspectRatio,
                            title = "Picture & Aspect Ratio",
                            subtitle = picturePillLabel,
                            onClick = {
                                showSettingsSheet = false
                                showPictureSheet = true
                            }
                        )

                        PlayerSettingsRow(
                            icon = Icons.Default.PictureInPicture,
                            title = "Picture-in-Picture",
                            subtitle = "",
                            onClick = {
                                showSettingsSheet = false
                                enterPipTrigger?.invoke()
                            }
                        )

                        PlayerSettingsSwitchRow(
                            icon = Icons.Default.SkipNext,
                            title = "Auto-Play Next Episode",
                            subtitle = if (autoPlayNext) "Enabled" else "Disabled",
                            checked = autoPlayNext,
                            onCheckedChange = { nextState ->
                                onToggleAutoPlayNext?.invoke(nextState)
                                aspectRatioToastMessage = if (nextState) "Auto-Play Next Episode enabled" else "Auto-Play Next Episode disabled"
                            }
                        )

                        PlayerSettingsSwitchRow(
                            icon = Icons.Default.FastForward,
                            title = "Auto-Skip Intro / Outro",
                            subtitle = if (autoSkipIntroOutro) "Auto-skips with Undo option" else "Tap button to skip",
                            checked = autoSkipIntroOutro,
                            onCheckedChange = { next ->
                                CatalogConfig.setAutoSkipIntroOutro(next)
                                aspectRatioToastMessage = if (next) "Auto-Skip Intro/Outro enabled" else "Auto-Skip Intro/Outro disabled"
                            }
                        )

                        PlayerSettingsSwitchRow(
                            icon = Icons.Default.Speed,
                            title = "Match Display Refresh Rate",
                            subtitle = if (matchDisplayFrameRate) "Syncs 24fps on Android 11+" else "Use system refresh rate",
                            checked = matchDisplayFrameRate,
                            onCheckedChange = { next ->
                                CatalogConfig.setMatchDisplayFrameRate(next)
                                aspectRatioToastMessage = if (next) "Refresh rate matching enabled" else "Refresh rate matching off"
                            }
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                    }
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(if (isLandscape) 0.90f else 0.65f),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 8.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Text(
                            text = "Streams",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Auto select stream",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = autoSelectStream,
                                onCheckedChange = { autoSelectStream = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSurface,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        val grouped = if (availableServers.isNotEmpty()) {
                            availableServers.groupBy { it.name }
                        } else {
                            mapOf(
                                "HD-1" to listOf(
                                    PluginServer("HD-1", "hd1-sub", "sub"),
                                    PluginServer("HD-1", "hd1-dub", "dub")
                                ),
                                "Vidstream-2" to listOf(
                                    PluginServer("Vidstream-2", "vid2-sub", "sub"),
                                    PluginServer("Vidstream-2", "vid2-dub", "dub")
                                )
                            )
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize().padding(bottom = 16.dp)
                        ) {
                            grouped.forEach { (serverName, srvList) ->
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$serverName  ${srvList.size} streams",
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(
                                            Icons.Default.KeyboardArrowUp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                items(srvList) { srv ->
                                    val isSelected = selectedServer?.sourceId == srv.sourceId ||
                                        (selectedServer == null && srv.name == "HD-1" && srv.type == selectedAudioType)

                                    Surface(
                                        onClick = {
                                            pendingAudioResumePosMs = currentPositionMs.coerceAtLeast(0L)
                                            selectedEmbeddedAudioKey = null
                                            embeddedAudioTracks = emptyList()
                                            selectedVideoTrackKey = null
                                            embeddedVideoTracks = emptyList()
                                            selectedServer = srv
                                            showStreamsSheet = false
                                            resolveStream(srv)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.PlayCircle,
                                                    contentDescription = null,
                                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                val serverAudioTag = srv.type.replaceFirstChar { it.uppercase() }
                                                val streamTag = if (isSelected && activeVideoTrack != null) {
                                                    " • ${activeVideoTrack.shortLabel}"
                                                } else {
                                                    ""
                                                }
                                                Text(
                                                    text = "${srv.name} - $serverAudioTag$streamTag",
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }

                                            if (isSelected) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(if (isLandscape) 0.90f else 0.74f),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 8.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Subtitles,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Subtitles & Captions",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (subtitleSheetTab == 1) {
                                TextButton(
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
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Tracks", "Style").forEachIndexed { idx, tabLabel ->
                                val selected = subtitleSheetTab == idx
                                Surface(
                                    onClick = { subtitleSheetTab = idx },
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    shape = RoundedCornerShape(9.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = tabLabel,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (subtitleSheetTab == 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                    Text(
                                        text = "Subtitles",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                Switch(
                                    checked = subtitlesEnabled,
                                    onCheckedChange = { subtitlesEnabled = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onSurface,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            val canUseOpenSub = activeSubtitlePlugin != null
                            val openSubStatusText = when {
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

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.player_use_kopensubtitle),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (isLoadingOpenSubtitles) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Text(
                                            text = openSubStatusText,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Switch(
                                        checked = canUseOpenSub && useOpenSubtitle,
                                        enabled = canUseOpenSub,
                                        onCheckedChange = { enabled ->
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
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onSurface,
                                            checkedTrackColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                            }

                            val sourceValidSubtitles = remember(resolutionState) {
                                filterPlayableSourceSubtitles(
                                    (resolutionState as? StreamResolutionState.Success)?.stream?.subtitles.orEmpty()
                                )
                            }
                            val hasExternalSubtitles = sourceValidSubtitles.isNotEmpty() ||
                                (canUseOpenSub && useOpenSubtitle && openSubtitleTracks.isNotEmpty())

                            if (subtitlesEnabled && hasExternalSubtitles) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(R.string.player_subtitle_sync),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = stringResource(R.string.player_subtitle_sync_hint),
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            val delaySec = subtitleDelayMs / 1000.0
                                            val delayLabel = if (subtitleDelayMs > 0L) {
                                                String.format(Locale.US, "+%.1fs", delaySec)
                                            } else {
                                                String.format(Locale.US, "%.1fs", delaySec)
                                            }
                                            val hasShift = subtitleDelayMs != 0L || subtitleScale != 1.0
                                            Box(
                                                modifier = Modifier
                                                    .clip(PillShape)
                                                    .background(
                                                        if (hasShift) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                                    )
                                                    .clickable(enabled = hasShift) {
                                                        subtitleDelayMs = 0L
                                                        subtitleScale = 1.0
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = if (hasShift) "$delayLabel · ${stringResource(R.string.player_subtitle_sync_reset)}" else delayLabel,
                                                    color = if (hasShift) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            listOf(-1000L to "-1s", -100L to "-0.1s", 100L to "+0.1s", 1000L to "+1s").forEach { (step, label) ->
                                                FilledTonalButton(
                                                    onClick = { subtitleDelayMs = (subtitleDelayMs + step).coerceIn(-60_000L, 60_000L) },
                                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(38.dp)
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { syncSubtitleToLine() },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                            ) {
                                                Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.player_subtitle_sync_line),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                            FilledTonalButton(
                                                onClick = { runSubtitleAutoSync(manual = true) },
                                                enabled = !isAutoSyncing,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                            ) {
                                                if (isAutoSyncing) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                } else {
                                                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                }
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.player_subtitle_auto_sync),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.player_subtitle_sync_line_hint),
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            val hasOpenSubTracks = canUseOpenSub && useOpenSubtitle && openSubtitleTracks.isNotEmpty()
                            if (sourceValidSubtitles.isEmpty() && embeddedTextTrackLabels.isEmpty() && !hasOpenSubTracks) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.player_hardsub_notice),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            val subOptions = mutableListOf<String>()
                            if (canUseOpenSub && useOpenSubtitle) {
                                openSubtitleTracks.forEach { sub ->
                                    if (subOptions.none { it.equals(sub.lang, ignoreCase = true) }) {
                                        subOptions.add(sub.lang)
                                    }
                                }
                            }
                            sourceValidSubtitles.forEach { sub ->
                                if (subOptions.none { it.equals(sub.lang, ignoreCase = true) }) {
                                    subOptions.add(sub.lang)
                                }
                            }
                            embeddedTextTrackLabels.forEach { lbl ->
                                if (subOptions.none { it.equals(lbl, ignoreCase = true) }) {
                                    subOptions.add(lbl)
                                }
                            }
                            if (subOptions.isEmpty()) {
                                subOptions.add("English [CC]")
                            }
                            subOptions.add("Off")

                            val secondaryPool = remember(openSubtitleTracks, sourceValidSubtitles, canUseOpenSub, useOpenSubtitle) {
                                val list = mutableListOf<String>()
                                if (canUseOpenSub && useOpenSubtitle) {
                                    openSubtitleTracks.forEach { sub ->
                                        if (list.none { it.equals(sub.lang, ignoreCase = true) }) list.add(sub.lang)
                                    }
                                }
                                sourceValidSubtitles.forEach { sub ->
                                    if (list.none { it.equals(sub.lang, ignoreCase = true) }) list.add(sub.lang)
                                }
                                list.toList()
                            }

                            if (secondaryPool.size > 1) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(bottom = 10.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_subtitle_dual_title),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = secondarySubtitleTrack == null,
                                            onClick = { secondarySubtitleTrack = null },
                                            label = { Text(stringResource(R.string.player_subtitle_dual_off)) },
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        secondaryPool.forEach { trackLang ->
                                            val selected = secondarySubtitleTrack.equals(trackLang, ignoreCase = true)
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    secondarySubtitleTrack = if (selected) null else trackLang
                                                },
                                                label = { Text(formatShortSubtitleLabel(trackLang)) },
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = 16.dp)
                            ) {
                                items(subOptions.distinct()) { opt ->
                                    val isSelected = (opt == "Off" && !subtitlesEnabled) ||
                                        (opt != "Off" && subtitlesEnabled && selectedSubtitleTrack.equals(opt, ignoreCase = true))

                                    Surface(
                                        onClick = {
                                            if (opt == "Off") {
                                                subtitlesEnabled = false
                                            } else {
                                                subtitlesEnabled = true
                                                selectedSubtitleTrack = opt
                                            }
                                            showSubtitlesSheet = false
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.Subtitles,
                                                    contentDescription = null,
                                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Text(
                                                    text = opt,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }

                                            if (isSelected) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            val previewFontFamily = when (captionStyle.font) {
                                CaptionFont.GEIST -> GeistFontFamily
                                CaptionFont.SANS_SERIF -> FontFamily.SansSerif
                                CaptionFont.SERIF -> FontFamily.Serif
                                CaptionFont.MONOSPACE -> FontFamily.Monospace
                                CaptionFont.CASUAL -> FontFamily.Cursive
                            }
                            val previewShadow = when (captionStyle.edgeStyle) {
                                CaptionEdgeStyle.OUTLINE -> Shadow(color = MaterialTheme.colorScheme.scrim, offset = Offset(0f, 0f), blurRadius = 6f)
                                CaptionEdgeStyle.DROP_SHADOW -> Shadow(color = MaterialTheme.colorScheme.scrim, offset = Offset(3f, 3f), blurRadius = 5f)
                                CaptionEdgeStyle.RAISED -> Shadow(color = MaterialTheme.colorScheme.scrim, offset = Offset(0f, 3f), blurRadius = 3f)
                                CaptionEdgeStyle.NONE -> Shadow.None
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.background)
                                            )
                                        )
                                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = when (captionStyle.position) {
                                        CaptionPosition.LOW -> Alignment.BottomCenter
                                        CaptionPosition.NORMAL -> Alignment.Center
                                        CaptionPosition.HIGH -> Alignment.TopCenter
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(captionStyle.background.argb))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "This is how your anime captions look.",
                                            color = Color(captionStyle.textColor.argb),
                                            fontFamily = previewFontFamily,
                                            fontWeight = if (captionStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = captionStyle.textSize.previewSp.sp,
                                            style = MaterialTheme.typography.bodyMedium.copy(shadow = previewShadow),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Font Family",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CaptionFont.entries.forEach { font ->
                                            val isSelected = captionStyle.font == font
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { CatalogConfig.updateCaptionStyle { it.copy(font = font) } },
                                                label = { Text(font.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Bold Captions",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Switch(
                                        checked = captionStyle.isBold,
                                        onCheckedChange = { bold -> CatalogConfig.updateCaptionStyle { it.copy(isBold = bold) } },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onSurface,
                                            checkedTrackColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.player_subtitle_preserve_styles),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = stringResource(R.string.player_subtitle_preserve_styles_desc),
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = captionStyle.preserveEmbeddedStyles,
                                        onCheckedChange = { preserve ->
                                            CatalogConfig.updateCaptionStyle { it.copy(preserveEmbeddedStyles = preserve) }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = MaterialTheme.colorScheme.onSurface,
                                            checkedTrackColor = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Text Size",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CaptionTextSize.entries.forEach { size ->
                                            val isSelected = captionStyle.textSize == size
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { CatalogConfig.updateCaptionStyle { it.copy(textSize = size) } },
                                                label = { Text(size.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Text Color",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CaptionColor.entries.forEach { col ->
                                            val isSelected = captionStyle.textColor == col
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.clickable {
                                                    CatalogConfig.updateCaptionStyle { it.copy(textColor = col) }
                                                }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(col.argb))
                                                        .border(
                                                            width = if (isSelected) 2.5.dp else 1.dp,
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = col.label,
                                                            tint = MaterialTheme.colorScheme.scrim,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = col.label,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Edge Style",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CaptionEdgeStyle.entries.forEach { edge ->
                                            val isSelected = captionStyle.edgeStyle == edge
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { CatalogConfig.updateCaptionStyle { it.copy(edgeStyle = edge) } },
                                                label = { Text(edge.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Background",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CaptionBackground.entries.forEach { bg ->
                                            val isSelected = captionStyle.background == bg
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { CatalogConfig.updateCaptionStyle { it.copy(background = bg) } },
                                                label = { Text(bg.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Vertical Position",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CaptionPosition.entries.forEach { pos ->
                                            val isSelected = captionStyle.position == pos
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { CatalogConfig.updateCaptionStyle { it.copy(position = pos) } },
                                                label = { Text(pos.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    labelColor = MaterialTheme.colorScheme.onSurface
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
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

                Surface(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(if (isLandscape) 0.88f else 0.58f),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 8.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Audio",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 16.dp)
                        ) {
                            item(key = "sound_booster") {
                                SoundBoosterControls(soundBoostLevel, soundBoostUnavailable, CatalogConfig::setSoundBoostLevel)
                            }
                            item(key = "night_mode_audio") {
                                NightModeAudioRow(
                                    enabled = nightModeAudio,
                                    supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
                                    unavailable = nightModeUnavailable,
                                    onToggle = { enabled ->
                                        CatalogConfig.setNightModeAudio(enabled)
                                        aspectRatioToastMessage = if (enabled) "Night Mode Audio: ON" else "Night Mode Audio: OFF"
                                    }
                                )
                            }
                            item(key = "audio_delay_sync") {
                                AudioDelayControls(
                                    offsetMs = audioDelayMs,
                                    onOffsetChange = { audioDelayMs = it }
                                )
                            }
                            if (embeddedAudioTracks.size > 1) {
                                item(key = "embedded_audio_header") {
                                    Text(
                                        text = "IN-STREAM AUDIO TRACKS",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }

                                items(embeddedAudioTracks, key = { it.key }) { track ->
                                    val isSelected = track.key == selectedEmbeddedAudioKey ||
                                        (selectedEmbeddedAudioKey == null && track.isSelected)
                                    Surface(
                                        onClick = {
                                            pendingAudioTrackSelection = track
                                            aspectRatioToastMessage = "Audio: ${track.displayName}"
                                            showAudioSheet = false
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.GraphicEq,
                                                    contentDescription = null,
                                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Text(
                                                        text = track.displayName,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                    if (track.detail.isNotBlank()) {
                                                        Text(
                                                            text = track.detail,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                }
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "source_audio_header") {
                                Text(
                                    text = if (embeddedAudioTracks.size > 1) "SOURCE AUDIO STREAMS" else "AVAILABLE AUDIO",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = if (embeddedAudioTracks.size > 1) 8.dp else 2.dp, bottom = 2.dp)
                                )
                            }

                            items(serverAudioGroups, key = { "srv_audio_${it.typeKey}" }) { option ->
                                val isSelected = selectedAudioType.equals(option.typeKey, ignoreCase = true)
                                val activeTrackDetail = if (isSelected && embeddedAudioTracks.size == 1) {
                                    embeddedAudioTracks.first().detail
                                } else {
                                    ""
                                }
                                Surface(
                                    onClick = {
                                        if (!isSelected) {
                                            pendingAudioResumePosMs = currentPositionMs.coerceAtLeast(0L)
                                            selectedEmbeddedAudioKey = null
                                            embeddedAudioTracks = emptyList()
                                            selectedAudioType = option.typeKey
                                            aspectRatioToastMessage = "Switching audio to ${option.displayName}"
                                        } else {
                                            aspectRatioToastMessage = "Audio: ${option.displayName}"
                                        }
                                        showAudioSheet = false
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.RecordVoiceOver,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(
                                                    text = option.displayName,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                                val subtitleParts = listOfNotNull(
                                                    "${option.serverCount} ${if (option.serverCount == 1) "server" else "servers"}",
                                                    activeTrackDetail.takeIf { it.isNotBlank() }
                                                ).joinToString(" • ")
                                                Text(
                                                    text = subtitleParts,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }

                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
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
                val installedCount = remember(availablePlugins) { availablePlugins.count { it.isInstalled } }
                val filteredPlugins = remember(availablePlugins, sourceFilterTab, extensionSearchQuery) {
                    availablePlugins
                        .filter { plugin ->
                            val matchesTab = if (sourceFilterTab == "Installed") plugin.isInstalled else true
                            val matchesQuery = extensionSearchQuery.isBlank() ||
                                plugin.name.contains(extensionSearchQuery, ignoreCase = true) ||
                                plugin.id.contains(extensionSearchQuery, ignoreCase = true)
                            matchesTab && matchesQuery
                        }
                        .sortedWith(
                            compareByDescending<com.kanime.app.data.plugin.AnimeSourcePlugin> { it.isInstalled && it.isEnabled }
                                .thenByDescending { it.isInstalled }
                                .thenBy { it.name.lowercase() }
                        )
                }

                Surface(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(if (isLandscape) 0.90f else 0.65f),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 8.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Source Plugins",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                "Installed" to "Installed ($installedCount)",
                                "All Plugins" to "All (${availablePlugins.size})"
                            ).forEach { (tabKey, tabLabel) ->
                                val isChosen = sourceFilterTab == tabKey
                                FilterChip(
                                    selected = isChosen,
                                    onClick = { sourceFilterTab = tabKey },
                                    label = { Text(tabLabel) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        labelColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }

                        if (availablePlugins.size > 3) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = extensionSearchQuery,
                                onValueChange = { extensionSearchQuery = it },
                                placeholder = { Text("Search plugins...", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (filteredPlugins.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ExtensionOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = if (sourceFilterTab == "Installed") "No plugins installed yet" else "No matching plugins found",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Install or manage plugins in Settings → Video Source Plugins",
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = 16.dp)
                            ) {
                                items(filteredPlugins, key = { it.id }) { plugin ->
                                    val isSelected = plugin.id == activeSourceId
                                    val canUse = plugin.isInstalled && plugin.isEnabled
                                    Surface(
                                        onClick = {
                                            if (!plugin.isInstalled) {
                                                aspectRatioToastMessage = "${plugin.name} is not installed (Settings → Plugins)"
                                                return@Surface
                                            }
                                            if (!plugin.isEnabled) {
                                                aspectRatioToastMessage = "${plugin.name} is turned off (Settings → Plugins)"
                                                return@Surface
                                            }
                                            if (!isSelected) {
                                                pendingAudioResumePosMs = currentPositionMs.coerceAtLeast(0L)
                                                selectedEmbeddedAudioKey = null
                                                embeddedAudioTracks = emptyList()
                                                selectedServer = null
                                                availableServers = emptyList()
                                                PluginManager.setActiveSource(plugin.id)
                                                aspectRatioToastMessage = "Switched source to ${plugin.name}"
                                            }
                                            showSourceSheet = false
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Surface(
                                                    color = when {
                                                        isSelected && canUse -> MaterialTheme.colorScheme.primaryContainer
                                                        canUse -> MaterialTheme.colorScheme.secondaryContainer
                                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                                    },
                                                    shape = CircleShape,
                                                    modifier = Modifier.size(38.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = if (canUse) Icons.Default.Extension else Icons.Default.ExtensionOff,
                                                            contentDescription = null,
                                                            tint = if (canUse) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = plugin.name,
                                                            color = if (canUse) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                        )
                                                        Text(
                                                            text = "v${plugin.installedVersion ?: plugin.version}",
                                                            color = MaterialTheme.colorScheme.primary.copy(alpha = if (canUse) 0.9f else 0.5f),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    val statusText = when {
                                                        plugin.isInstalled && plugin.isEnabled -> "Installed • Active"
                                                        plugin.isInstalled -> "Installed • Disabled"
                                                        else -> "Not Installed"
                                                    }
                                                    Text(
                                                        text = "$statusText • ${plugin.author}",
                                                        color = when {
                                                            plugin.isInstalled && plugin.isEnabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                                            plugin.isInstalled -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                                                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                                                        },
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }

                                            if (isSelected && canUse) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 8.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Text(
                            text = "Playback Speed",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                        speeds.forEach { spd ->
                            val isSelected = playbackSpeed == spd
                            Surface(
                                onClick = {
                                    playbackSpeed = spd
                                    showSpeedSheet = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (spd == 1.0f) "1.0x (Normal)" else "${spd}x",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 4.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AspectRatio,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Picture & Aspect Ratio",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            TextButton(
                                onClick = {
                                    pictureMode = VideoPictureMode.FIT
                                    videoZoom = 1.0f
                                    aspectRatioToastMessage = "Picture reset to Fit (100%)"
                                }
                            ) {
                                Text("Reset", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoPictureMode.entries.forEach { mode ->
                                val isSelected = pictureMode == mode
                                Surface(
                                    onClick = {
                                        pictureMode = mode
                                        if (mode == VideoPictureMode.FIT) videoZoom = 1.0f
                                        aspectRatioToastMessage = mode.toastLabel
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = mode.title,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Video Zoom",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${(videoZoom * 100).toInt()}%",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Slider(
                                value = videoZoom,
                                onValueChange = { videoZoom = it },
                                valueRange = 1.0f..1.5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                    }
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
                Surface(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(vertical = 4.dp)
                                .size(width = 44.dp, height = 4.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Anime4K Shaders",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        animeEnhancementStatus?.let { status ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Active: ${status.detailLabel()}",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Anime4K 2x Upscaler",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = animeUpscaleEnabled,
                                onCheckedChange = {
                                    CatalogConfig.setAnimeUpscaleEnabled(it)
                                    aspectRatioToastMessage = if (it) "Anime4K 2x (${animeUpscaleQuality.shortLabel}): ON" else "Anime4K 2x Upscaler: OFF"
                                }
                            )
                        }

                        if (animeUpscaleEnabled || lineSharpeningEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "CNN Quality Model",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnimeUpscaleQuality.entries.forEach { preset ->
                                        val selected = animeUpscaleQuality == preset
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                CatalogConfig.setAnimeUpscaleQuality(preset)
                                                aspectRatioToastMessage = "Anime4K Model: ${preset.label}"
                                            },
                                            label = { Text(preset.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                labelColor = MaterialTheme.colorScheme.onSurface
                                            ),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = animeUpscaleQuality.description,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Anime Line Sharpening",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = lineSharpeningEnabled,
                                onCheckedChange = {
                                    CatalogConfig.setAnimeLineSharpening(it)
                                    aspectRatioToastMessage = if (it) "Anime Line Sharpening (${animeSharpenStrength.label}): ON" else "Anime Line Sharpening: OFF"
                                }
                            )
                        }

                        if (lineSharpeningEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Line Sharpening Intensity",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AnimeSharpenStrength.entries.forEach { level ->
                                        val selected = animeSharpenStrength == level
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                CatalogConfig.setAnimeSharpenStrength(level)
                                                aspectRatioToastMessage = "Line Sharpening: ${level.label}"
                                            },
                                            label = { Text(level.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                labelColor = MaterialTheme.colorScheme.onSurface
                                            ),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pre-Deband",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = animeDebandEnabled,
                                onCheckedChange = {
                                    CatalogConfig.setAnimeDebandEnabled(it)
                                    aspectRatioToastMessage = if (it) "Pre-Deband: ON" else "Pre-Deband: OFF"
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "4K Target (2160p)",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = animeTarget4kEnabled,
                                onCheckedChange = {
                                    CatalogConfig.setAnimeTarget4kEnabled(it)
                                    aspectRatioToastMessage = if (it) "4K Target (2160p): ON" else "1440p Target: Default"
                                }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Anime Color Profile",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnimeColorProfile.entries.forEach { profile ->
                                    val selected = animeColorProfile == profile
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            CatalogConfig.setAnimeColorProfile(profile)
                                            aspectRatioToastMessage = "Color: ${profile.label}"
                                        },
                                        label = { Text(profile.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            labelColor = MaterialTheme.colorScheme.onSurface
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            }
                            Text(
                                text = animeColorProfile.description,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Before / After Split Compare",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Left: Original • Right: Anime4K + Color",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = splitCompareEnabled,
                                onCheckedChange = { enabled ->
                                    splitCompareEnabled = enabled
                                    if (enabled) splitCompareRatio = 0.5f
                                }
                            )
                        }

                        if (splitCompareEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                            }
                            TextButton(
                                onClick = { showEnhanceSheet = false },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Inspect Fullscreen")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Match Display Refresh Rate",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        "Sync 24fps anime motion to reduce panning stutter"
                                    } else {
                                        "Requires Android 11+ (API 30)"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = matchDisplayFrameRate,
                                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                                onCheckedChange = { enabled ->
                                    CatalogConfig.setMatchDisplayFrameRate(enabled)
                                    aspectRatioToastMessage = if (enabled) "Display frame-rate match: ON" else "Display frame-rate match: OFF"
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }

            // Floating compact Split-Screen Compare slider pill when inspecting fullscreen
            if (!effectiveInPip && splitCompareEnabled && !showEnhanceSheet) {
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .widthIn(max = 420.dp)
                        .zIndex(14f)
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
                        IconButton(
                            onClick = { splitCompareEnabled = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close compare", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@Composable
private fun PlayerSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp)
            )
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

    fun update(
        pipelineConfigured: Boolean,
        upscaleEnabled: Boolean,
        lineSharpenEnabled: Boolean,
        quality: AnimeUpscaleQuality,
        sharpenStrength: AnimeSharpenStrength,
        debandEnabled: Boolean,
        target4kEnabled: Boolean,
        colorGradingEnabled: Boolean,
    ) {
        this.pipelineConfigured = pipelineConfigured
        this.upscaleEnabled = upscaleEnabled
        this.lineSharpenEnabled = lineSharpenEnabled
        this.quality = quality
        this.sharpenStrength = sharpenStrength
        this.debandEnabled = debandEnabled
        this.target4kEnabled = target4kEnabled
        this.colorGradingEnabled = colorGradingEnabled
    }

    fun matches(
        upscaleEnabled: Boolean,
        lineSharpenEnabled: Boolean,
        quality: AnimeUpscaleQuality,
        sharpenStrength: AnimeSharpenStrength,
        debandEnabled: Boolean,
        target4kEnabled: Boolean,
        colorGradingEnabled: Boolean,
    ): Boolean =
        this.upscaleEnabled == upscaleEnabled &&
            this.lineSharpenEnabled == lineSharpenEnabled &&
            this.quality == quality &&
            this.sharpenStrength == sharpenStrength &&
            this.debandEnabled == debandEnabled &&
            this.target4kEnabled == target4kEnabled &&
            this.colorGradingEnabled == colorGradingEnabled
}

@Composable
private fun SecondarySubtitleBanner(
    text: String,
    textColor: Color,
    backgroundArgb: Int,
    isBold: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (backgroundArgb == android.graphics.Color.TRANSPARENT) {
        Color.Black.copy(alpha = 0.56f)
    } else {
        Color(backgroundArgb)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 3.dp else 5.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = GeistFontFamily,
            fontSize = if (compact) 11.5.sp else 14.5.sp,
            fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall.copy(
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
        Surface(
            onClick = { onUndo(current) },
            shape = PillShape,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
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
        Surface(
            onClick = { onSkip(current) },
            shape = PillShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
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
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(if (compact) 18.dp else 22.dp)
                )
                Text(
                    text = current.label,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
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
        Surface(
            shape = PillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            contentColor = MaterialTheme.colorScheme.onSurface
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
                    tint = MaterialTheme.colorScheme.primary,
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
    val trackGroup: TrackGroup
)

private data class EmbeddedVideoTrack(
    val key: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val shortLabel: String,
    val isSelected: Boolean,
    val trackGroup: TrackGroup
)

private fun serverQualityRank(srv: PluginServer): Int {
    val label = "${srv.name} ${srv.sourceId}".lowercase()
    return when {
        Regex("""\b(2160p?|4k)\b|::2160""").containsMatchIn(label) -> 100
        Regex("""\b1080p?\b|::1080|full\s*hd|\bfhd\b""").containsMatchIn(label) -> 90
        label.contains("vidstream") || label.contains("megacloud") ||
            label.contains("hd-2") || label.contains("hd-1") ||
            label.contains("ok.ru") || label.contains("okru::") ||
            label.contains("google drive") || label.contains("gdrive::") ||
            label.contains("archive") || label.contains("blogger") -> 78
        Regex("""\b720p?\b|::720""").containsMatchIn(label) -> 68
        Regex("""\b480p?\b|\bsd\b""").containsMatchIn(label) -> 50
        label.contains("kiwi") -> 45
        Regex("""\b360p?\b|::360""").containsMatchIn(label) -> 30
        else -> 70
    }
}

private fun extractEmbeddedVideoTracks(tracks: Tracks): List<EmbeddedVideoTrack> {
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
            val shortLabel = when {
                h >= 2160 -> "4K"
                h > 0 -> "${h}p"
                w >= 3840 -> "4K"
                w >= 1920 -> "1080p"
                w >= 1280 -> "720p"
                else -> "${w}w"
            }
            candidates.add(
                EmbeddedVideoTrack(
                    key = "${groupIdx}_${trackIdx}_${h}_${fmt.bitrate}",
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    width = w,
                    height = h,
                    bitrate = fmt.bitrate.coerceAtLeast(0),
                    shortLabel = shortLabel,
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
                    trackGroup = mediaGroup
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
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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

private fun ensureSubtitleParentForMode(playerView: PlayerView, useFullViewportOverlay: Boolean) {
    val subtitleView = playerView.subtitleView ?: return
    val contentFrame = playerView.findViewById<ViewGroup>(androidx.media3.ui.R.id.exo_content_frame)
    val overlayFrame = playerView.overlayFrameLayout
    val targetParent: ViewGroup? = if (useFullViewportOverlay) overlayFrame else contentFrame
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

private enum class VideoPictureMode(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
    val toastLabel: String,
    val exoResizeMode: Int
) {
    FIT(
        shortLabel = "Fit",
        title = "Fit (Original 16:9)",
        subtitle = "Keep original video ratio with no cropping",
        toastLabel = "Picture: Fit (Original)",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    ),
    COVER(
        shortLabel = "Cover",
        title = "Cover (Zoom to Fill)",
        subtitle = "Crop edges to fill wide displays without black bars",
        toastLabel = "Picture: Cover (Fill)",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    ),
    STRETCH(
        shortLabel = "Stretch",
        title = "Stretch (Full Screen)",
        subtitle = "Stretch frame to fill entire viewport",
        toastLabel = "Picture: Stretch (Full)",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
    ),
    CLASSIC_4_3(
        shortLabel = "4:3",
        title = "Classic 4:3",
        subtitle = "Retro 4:3 framing for classic anime",
        toastLabel = "Picture: Classic 4:3",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    );

    companion object {
        fun fromName(name: String?): VideoPictureMode =
            entries.firstOrNull { it.name == name } ?: FIT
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
