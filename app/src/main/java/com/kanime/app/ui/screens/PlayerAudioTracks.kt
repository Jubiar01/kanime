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

internal data class EmbeddedAudioTrack(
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

internal data class ServerAudioOption(
    val typeKey: String,
    val displayName: String,
    val shortName: String,
    val serverCount: Int
)

internal fun audioLanguageSortOrder(typeKey: String): Int = when (typeKey.lowercase()) {
    "sub", "ja", "jpn", "japanese" -> 0
    "dub", "en", "eng", "english" -> 1
    "id", "ind", "in", "indo", "indonesian" -> 2
    "raw" -> 3
    else -> 4
}

internal fun audioTypeShortLanguage(typeKey: String): String {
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

internal fun audioTypeDisplayName(typeKey: String): String {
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

internal fun extractEmbeddedAudioTracks(tracks: Tracks, fallbackAudioType: String): List<EmbeddedAudioTrack> {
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
