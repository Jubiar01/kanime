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

/**
 * Full-viewport buffering overlay: a soft radial vignette keeps the spinner readable on bright
 * scenes, a glassy centered spinner replaces the frozen frame feeling, and the pill below counts
 * animated dots plus how much of the episode is already buffered ahead ("· 24s ready"). If a
 * stall drags on, the pill quietly suggests trying another server instead of spinning forever.
 */
@Composable
internal fun BoxScope.PlayerBufferingOverlay(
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
                    text = stringResource(R.string.ui_slow_connection_try_another_server),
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
internal fun SecondarySubtitleOverlay(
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
    // No box by default, matching the primary captions' outline.
    val bgColor = Color(backgroundArgb)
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
        val outline = backgroundArgb == android.graphics.Color.TRANSPARENT
        val strokePx = with(LocalDensity.current) { fontSize.toPx() } * CAPTION_STROKE_RATIO
        if (outline) {
            Text(
                text = text,
                color = Color.Black,
                fontFamily = FontFamily(Font(R.font.fira_sans_bold, FontWeight.Bold)),
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall.copy(
                    lineHeight = (fontSize.value * 1.32f).sp,
                    drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round)
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
        Text(
            text = text,
            color = textColor,
            fontFamily = FontFamily(Font(R.font.fira_sans_bold, FontWeight.Bold)),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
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
internal fun BoxScope.AutoSkipUndoOverlay(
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
                    text = stringResource(R.string.ui_undo_skip),
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun BoxScope.SkipSegmentOverlay(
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
internal fun BoxScope.DoubleTapSeekOverlay(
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
