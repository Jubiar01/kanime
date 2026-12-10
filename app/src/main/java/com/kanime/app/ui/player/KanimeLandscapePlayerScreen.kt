package com.kanime.app.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FeaturedVideo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanime.app.R
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay

/** Theme-matched dark M3 tonal tokens for full-screen video player HUD overlays and modal. */
private object LandscapeHudTokens {
    val SurfaceContainer: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f)
    val SurfaceContainerHigh: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    val ModalSurface: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
    val SubtleDivider: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val Accent: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.primary
    val AccentContainer: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
    val AccentContainerContent: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onPrimaryContainer
    val AccentInk: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onPrimary
    val TextPrimary: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurface
    val TextMuted: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurfaceVariant
    val ChipInactive: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHighest
    val TrackInactive: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val TrackBuffered: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.44f)
    val SegmentHighlight: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
}

data class LandscapePillOption(
    val id: String,
    val label: String,
    val isSelected: Boolean
)

data class KanimeLandscapeUiState(
    val episodeHeading: String,
    val animeTitle: String,
    val qualityBadgeText: String,
    val isVideoEnhanced: Boolean,
    val isPlaying: Boolean,
    val showControls: Boolean,
    val isControlsLocked: Boolean,
    val showPlaybackSettings: Boolean,
    val currentPositionMs: Long,
    val durationMs: Long,
    val bufferedPositionMs: Long = 0L,
    val seekSegments: List<LongRange> = emptyList(),
    val qualityLabel: String = "Quality",
    val subtitleLabel: String = "Subtitles",
    val playbackSpeed: Float = 1.0f,
    val hasPreviousEpisode: Boolean = false,
    val hasNextEpisode: Boolean = false,
    val isSubtitlesEnabled: Boolean = true,
    val showSyncSubtitlePill: Boolean = false,
    val syncSubtitleLabel: String = "Sync line",
    val isAspectRatioModified: Boolean = false,
    val qualityOptions: List<LandscapePillOption> = emptyList(),
    val subtitleOptions: List<LandscapePillOption> = emptyList(),
    val speedOptions: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f),
    val audioOptions: List<LandscapePillOption> = emptyList(),
    val enhancementSubtitle: String = "Improve video quality (if available)",
    val gestureType: String? = null,
    val gestureLevel: Float = 0f,
    val nextAiringEpisode: Int? = null,
    val nextAiringAtSec: Long? = null
)

private data class LandscapeResponsiveMetrics(
    val isPortrait: Boolean,
    val isCompact: Boolean,
    val isTablet: Boolean,
    val stackTopBar: Boolean,
    val stackBottomDock: Boolean,
    val useScrollableBottomBar: Boolean,
    val stackModalRows: Boolean,
    val horizontalPadding: Dp,
    val topVerticalPadding: Dp,
    val bottomVerticalPadding: Dp,
    val iconCircleSize: Dp,
    val iconSize: Dp,
    val bottomPillHeight: Dp,
    val centerPlaySize: Dp,
    val centerSpacing: Dp,
    val modalMaxWidth: Dp,
    val modalMaxHeight: Dp
)

@Composable
private fun rememberLandscapeMetrics(maxWidth: Dp, maxHeight: Dp): LandscapeResponsiveMetrics {
    val fontScale = LocalDensity.current.fontScale
    val isPortrait = maxHeight > maxWidth
    val isCompact = maxWidth < 680.dp || maxHeight < 370.dp
    val isTablet = (if (isPortrait) maxWidth else maxHeight) >= 600.dp && maxWidth >= 600.dp
    val stackTopBar = isPortrait && maxWidth < 560.dp
    val stackBottomDock = isPortrait && maxWidth < 680.dp
    val useScrollableBottomBar = !stackBottomDock && (maxWidth < 760.dp || fontScale >= 1.15f)
    val stackModalRows = maxWidth < 560.dp || fontScale >= 1.25f

    return LandscapeResponsiveMetrics(
        isPortrait = isPortrait,
        isCompact = isCompact,
        isTablet = isTablet,
        stackTopBar = stackTopBar,
        stackBottomDock = stackBottomDock,
        useScrollableBottomBar = useScrollableBottomBar,
        stackModalRows = stackModalRows,
        horizontalPadding = when {
            isTablet -> 32.dp
            maxWidth < 400.dp -> 12.dp
            isCompact -> 14.dp
            else -> 22.dp
        },
        topVerticalPadding = when {
            isPortrait -> 14.dp
            isCompact -> 10.dp
            else -> 16.dp
        },
        bottomVerticalPadding = when {
            isPortrait -> 18.dp
            isCompact -> 10.dp
            else -> 18.dp
        },
        iconCircleSize = when {
            maxWidth < 400.dp -> 34.dp
            isCompact -> 36.dp
            isTablet -> 46.dp
            else -> 42.dp
        },
        iconSize = when {
            maxWidth < 400.dp -> 17.dp
            isCompact -> 18.dp
            isTablet -> 22.dp
            else -> 20.dp
        },
        bottomPillHeight = if (isCompact) 38.dp else 44.dp,
        centerPlaySize = when {
            maxWidth < 400.dp -> 56.dp
            isCompact -> 60.dp
            isTablet -> 78.dp
            else -> 68.dp
        },
        centerSpacing = when {
            maxWidth < 400.dp -> 10.dp
            isCompact -> 18.dp
            isTablet -> 44.dp
            else -> 34.dp
        },
        modalMaxWidth = if (isPortrait) (maxWidth * 0.94f) else if (isTablet) 700.dp else 640.dp,
        modalMaxHeight = if (isPortrait) {
            (maxHeight * 0.62f).coerceAtLeast(240.dp)
        } else {
            (maxHeight - if (isCompact) 118.dp else 150.dp).coerceAtLeast(190.dp)
        }
    )
}

@Composable
fun KanimeLandscapePlayerScreen(
    state: KanimeLandscapeUiState,
    videoSurface: @Composable BoxScope.() -> Unit,
    onBack: () -> Unit,
    onToggleControls: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onVerticalDragStart: (isLeftSide: Boolean) -> Unit,
    onVerticalDragDelta: (dragAmount: Float) -> Unit,
    onPlayPauseToggle: () -> Unit,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLock: () -> Unit,
    onTogglePlaybackSettings: () -> Unit,
    onDismissPlaybackSettings: () -> Unit,
    onQualityBadgeClick: () -> Unit,
    onEnhanceIconClick: () -> Unit,
    onPictureSheetClick: () -> Unit,
    onCycleAspectRatioClick: () -> Unit,
    onQualityChipClick: () -> Unit,
    onSubtitlesChipClick: () -> Unit,
    onSpeedChipClick: () -> Unit,
    onAudioRowClick: () -> Unit,
    onSyncSubtitleClick: () -> Unit,
    onPipClick: () -> Unit,
    onExitFullscreenClick: () -> Unit,
    onSelectQualityOption: (LandscapePillOption) -> Unit,
    onSelectSubtitleOption: (LandscapePillOption) -> Unit,
    onSelectSpeedOption: (Float) -> Unit,
    onSelectAudioOption: (LandscapePillOption) -> Unit,
    onToggleEnhancementSwitch: (Boolean) -> Unit,
    onRotateScreenClick: () -> Unit = {},
    onNextAiringClick: () -> Unit = {},
    watchTogetherActive: Boolean = false,
    watchTogetherSubtitle: String = "Watch in sync",
    onWatchTogetherClick: (() -> Unit)? = null,
    onScrubbingChanged: (Boolean) -> Unit = {},
    videoOverlayExtras: @Composable BoxScope.() -> Unit = {},
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val metrics = rememberLandscapeMetrics(maxWidth = maxWidth, maxHeight = maxHeight)

        // 1. Dead-centered full-bleed video surface across all aspect ratios
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            videoSurface()
        }

        // 2. Gesture capture layer (tap, double-tap seek, brightness & volume swipe)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.isControlsLocked, state.showPlaybackSettings) {
                    detectTapGestures(
                        onTap = {
                            when {
                                state.showPlaybackSettings -> onDismissPlaybackSettings()
                                else -> onToggleControls()
                            }
                        },
                        onDoubleTap = { offset ->
                            if (!state.isControlsLocked && !state.showPlaybackSettings) {
                                when {
                                    offset.x < size.width * 0.45f -> onDoubleTapLeft()
                                    offset.x > size.width * 0.55f -> onDoubleTapRight()
                                    else -> onPlayPauseToggle()
                                }
                            }
                        }
                    )
                }
                .pointerInput(state.isControlsLocked, state.showPlaybackSettings) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            if (state.isControlsLocked || state.showPlaybackSettings) return@detectVerticalDragGestures
                            if (offset.x < size.width * 0.45f) {
                                onVerticalDragStart(true)
                            } else if (offset.x > size.width * 0.55f) {
                                onVerticalDragStart(false)
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (state.isControlsLocked || state.showPlaybackSettings) return@detectVerticalDragGestures
                            change.consume()
                            onVerticalDragDelta(dragAmount)
                        }
                    )
                }
        )

        val hudCutoutInsets = if (metrics.isPortrait) {
            WindowInsets.displayCutout
        } else {
            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
        }

        val reducedMotion = LocalReducedMotion.current
        androidx.compose.animation.AnimatedVisibility(
            visible = state.gestureType != null,
            enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(140)),
            exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(180)),
            modifier = Modifier
                .align(if (state.gestureType == "brightness") Alignment.CenterStart else Alignment.CenterEnd)
                .windowInsetsPadding(hudCutoutInsets)
                .padding(horizontal = if (metrics.isCompact) 20.dp else 40.dp)
        ) {
            LandscapeGestureIndicator(
                isBrightness = state.gestureType == "brightness",
                level = state.gestureLevel,
                compact = metrics.isCompact
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = state.showControls || state.showPlaybackSettings,
            enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(200)),
            exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (state.showPlaybackSettings) 0.56f else 0.40f))
            ) {
                if (state.isControlsLocked) {
                    LandscapeCircleButton(
                        icon = Icons.Rounded.Lock,
                        contentDescription = "Unlock controls",
                        onClick = onToggleLock,
                        size = 48.dp,
                        iconSize = 22.dp,
                        highlighted = true,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(hudCutoutInsets)
                            .padding(top = metrics.topVerticalPadding, end = metrics.horizontalPadding)
                    )
                } else {
                    LandscapeTopBar(
                        episodeHeading = state.episodeHeading,
                        animeTitle = state.animeTitle,
                        qualityBadgeText = state.qualityBadgeText,
                        isVideoEnhanced = state.isVideoEnhanced,
                        isAspectRatioModified = state.isAspectRatioModified,
                        nextAiringEpisode = state.nextAiringEpisode,
                        nextAiringAtSec = state.nextAiringAtSec,
                        metrics = metrics,
                        onBack = onBack,
                        onQualityBadgeClick = onQualityBadgeClick,
                        onEnhanceIconClick = onEnhanceIconClick,
                        onPictureSheetClick = onPictureSheetClick,
                        onCycleAspectRatioClick = onCycleAspectRatioClick,
                        onNextAiringClick = onNextAiringClick,
                        watchTogetherActive = watchTogetherActive,
                        onWatchTogetherClick = onWatchTogetherClick,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(hudCutoutInsets)
                            .padding(
                                horizontal = metrics.horizontalPadding,
                                vertical = metrics.topVerticalPadding
                            )
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = !state.showPlaybackSettings,
                        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
                        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(140)),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        LandscapeCenterTransport(
                            isPlaying = state.isPlaying,
                            hasPreviousEpisode = state.hasPreviousEpisode,
                            hasNextEpisode = state.hasNextEpisode,
                            metrics = metrics,
                            reducedMotion = reducedMotion,
                            onPreviousEpisode = onPreviousEpisode,
                            onRewind10 = onRewind10,
                            onPlayPauseToggle = onPlayPauseToggle,
                            onForward10 = onForward10,
                            onNextEpisode = onNextEpisode
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.showPlaybackSettings,
                        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(190)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190)),
                        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(150)) + scaleOut(targetScale = 0.97f, animationSpec = tween(150)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .windowInsetsPadding(hudCutoutInsets)
                            .padding(
                                horizontal = metrics.horizontalPadding,
                                vertical = if (metrics.isCompact) 42.dp else 64.dp
                            )
                    ) {
                        PlaybackSettingsModal(
                            state = state,
                            metrics = metrics,
                            onDismiss = onDismissPlaybackSettings,
                            onLockControls = onToggleLock,
                            onOpenStreamsSheet = onQualityChipClick,
                            onOpenSubtitlesSheet = onSubtitlesChipClick,
                            onOpenAudioSheet = onAudioRowClick,
                            onOpenEnhanceSheet = onEnhanceIconClick,
                            onSelectQualityOption = onSelectQualityOption,
                            onSelectSubtitleOption = onSelectSubtitleOption,
                            onSelectSpeedOption = onSelectSpeedOption,
                            onSelectAudioOption = onSelectAudioOption,
                            onToggleEnhancementSwitch = onToggleEnhancementSwitch,
                            watchTogetherActive = watchTogetherActive,
                            watchTogetherSubtitle = watchTogetherSubtitle,
                            onOpenWatchTogether = onWatchTogetherClick
                        )
                    }

                    // 4D. Bottom Scrubber + Floating Action Pill Dock
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsPadding(hudCutoutInsets)
                            .padding(
                                start = metrics.horizontalPadding,
                                end = metrics.horizontalPadding,
                                bottom = metrics.bottomVerticalPadding
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (metrics.isCompact) 8.dp else 12.dp)
                    ) {
                        LandscapeSeekBar(
                            currentPositionMs = state.currentPositionMs,
                            durationMs = state.durationMs,
                            bufferedPositionMs = state.bufferedPositionMs,
                            segments = state.seekSegments,
                            compact = metrics.isCompact,
                            onSeekTo = onSeekTo,
                            onScrubbingChanged = onScrubbingChanged
                        )

                        LandscapeBottomActionRow(
                            state = state,
                            metrics = metrics,
                            onTogglePlaybackSettings = onTogglePlaybackSettings,
                            onQualityChipClick = onQualityChipClick,
                            onSubtitlesChipClick = onSubtitlesChipClick,
                            onSpeedChipClick = onSpeedChipClick,
                            onSyncSubtitleClick = onSyncSubtitleClick,
                            onNextEpisodeClick = onNextEpisode,
                            onPipClick = onPipClick,
                            onRotateScreenClick = onRotateScreenClick,
                            onExitFullscreenClick = onExitFullscreenClick
                        )
                    }
                }
            }
        }

        // 5. Extras slot (DoubleTapSeekOverlay & AniSkip SkipSegmentOverlay)
        videoOverlayExtras()
    }
}

@Composable
private fun LandscapeTopBar(
    episodeHeading: String,
    animeTitle: String,
    qualityBadgeText: String,
    isVideoEnhanced: Boolean,
    isAspectRatioModified: Boolean,
    nextAiringEpisode: Int?,
    nextAiringAtSec: Long?,
    metrics: LandscapeResponsiveMetrics,
    onBack: () -> Unit,
    onQualityBadgeClick: () -> Unit,
    onEnhanceIconClick: () -> Unit,
    onPictureSheetClick: () -> Unit,
    onCycleAspectRatioClick: () -> Unit,
    onNextAiringClick: () -> Unit,
    watchTogetherActive: Boolean = false,
    onWatchTogetherClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    @Composable
    fun TopActionsRow(modifier: Modifier = Modifier) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (metrics.isCompact) 6.dp else 9.dp)
        ) {
            Surface(
                onClick = onQualityBadgeClick,
                modifier = Modifier.height(metrics.iconCircleSize.coerceAtLeast(34.dp)),
                shape = CircleShape,
                color = if (isVideoEnhanced) LandscapeHudTokens.AccentContainer else LandscapeHudTokens.SurfaceContainer,
                contentColor = if (isVideoEnhanced) LandscapeHudTokens.AccentContainerContent else LandscapeHudTokens.TextPrimary
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = if (metrics.isCompact) 11.dp else 15.dp)
                ) {
                    Text(
                        text = qualityBadgeText,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompact) 11.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            LandscapeCircleButton(
                icon = Icons.Rounded.AutoAwesome,
                contentDescription = "Anime4K Enhancement",
                onClick = onEnhanceIconClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize,
                highlighted = isVideoEnhanced
            )

            LandscapeCircleButton(
                icon = Icons.AutoMirrored.Rounded.FeaturedVideo,
                contentDescription = "Picture & Aspect Ratio",
                onClick = onPictureSheetClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize,
                highlighted = isAspectRatioModified
            )

            LandscapeCircleButton(
                icon = Icons.Rounded.CropFree,
                contentDescription = "Cycle Aspect Ratio",
                onClick = onCycleAspectRatioClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize
            )

            if (onWatchTogetherClick != null) {
                LandscapeCircleButton(
                    icon = Icons.Rounded.Group,
                    contentDescription = stringResource(R.string.watch_together_title),
                    onClick = onWatchTogetherClick,
                    size = metrics.iconCircleSize,
                    iconSize = metrics.iconSize,
                    highlighted = watchTogetherActive
                )
            }
        }
    }

    @Composable
    fun TitleBlock(modifier: Modifier = Modifier) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LandscapeCircleButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Exit fullscreen",
                onClick = onBack,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize
            )

            Spacer(modifier = Modifier.width(if (metrics.isCompact) 10.dp else 14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = episodeHeading,
                    color = LandscapeHudTokens.TextPrimary,
                    fontFamily = GeistFontFamily,
                    fontSize = if (metrics.isCompact) 15.sp else 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = animeTitle,
                        color = LandscapeHudTokens.TextMuted,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompact) 11.sp else 13.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .basicMarquee(iterations = Int.MAX_VALUE)
                    )
                    if (nextAiringEpisode != null && nextAiringAtSec != null) {
                        LandscapeCountdownPill(
                            episodeNumber = nextAiringEpisode,
                            airingAtSec = nextAiringAtSec,
                            compact = metrics.isCompact,
                            onClick = onNextAiringClick
                        )
                    }
                }
            }
        }
    }

    if (metrics.stackTopBar) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TitleBlock(modifier = Modifier.fillMaxWidth())
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                TopActionsRow(
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TitleBlock(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            TopActionsRow()
        }
    }
}

@Composable
private fun LandscapeCountdownPill(
    episodeNumber: Int,
    airingAtSec: Long,
    compact: Boolean,
    onClick: () -> Unit
) {
    val nowMs by produceState(initialValue = System.currentTimeMillis(), key1 = airingAtSec) {
        value = System.currentTimeMillis()
        while (value < airingAtSec * 1000L) {
            val remaining = (airingAtSec * 1000L) - value
            delay(if (remaining <= 120_000L) 1_000L else 30_000L)
            value = System.currentTimeMillis()
        }
    }
    val compactTime = EpisodeCountdownFormatter.formatCompactCountdown(airingAtSec, nowMs) ?: return
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = LandscapeHudTokens.AccentContainer,
        contentColor = LandscapeHudTokens.AccentContainerContent
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 9.dp,
                vertical = if (compact) 2.dp else 3.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 11.dp else 13.dp)
            )
            Text(
                text = "Ep $episodeNumber in $compactTime",
                fontFamily = GeistFontFamily,
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LandscapeCenterTransport(
    isPlaying: Boolean,
    hasPreviousEpisode: Boolean,
    hasNextEpisode: Boolean,
    metrics: LandscapeResponsiveMetrics,
    reducedMotion: Boolean,
    onPreviousEpisode: () -> Unit,
    onRewind10: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onForward10: () -> Unit,
    onNextEpisode: () -> Unit
) {
    val sideIconSize = if (metrics.isCompact) 24.dp else 32.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.centerSpacing)
    ) {
        IconButton(
            onClick = onPreviousEpisode,
            enabled = hasPreviousEpisode
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous episode",
                tint = Color.White.copy(alpha = if (hasPreviousEpisode) 0.92f else 0.34f),
                modifier = Modifier.size(sideIconSize)
            )
        }

        IconButton(onClick = onRewind10) {
            Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = "Rewind 10 seconds",
                tint = Color.White,
                modifier = Modifier.size(sideIconSize)
            )
        }

        Surface(
            onClick = onPlayPauseToggle,
            modifier = Modifier.size(metrics.centerPlaySize),
            shape = CircleShape,
            color = LandscapeHudTokens.SurfaceContainerHigh,
            contentColor = LandscapeHudTokens.TextPrimary
        ) {
            Box(contentAlignment = Alignment.Center) {
                Crossfade(
                    targetState = isPlaying,
                    animationSpec = if (reducedMotion) snap() else tween(160),
                    label = "LandscapePlayPause"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        modifier = Modifier.size(if (metrics.isCompact) 30.dp else 38.dp)
                    )
                }
            }
        }

        IconButton(onClick = onForward10) {
            Icon(
                imageVector = Icons.Rounded.Forward10,
                contentDescription = "Forward 10 seconds",
                tint = Color.White,
                modifier = Modifier.size(sideIconSize)
            )
        }

        IconButton(
            onClick = onNextEpisode,
            enabled = hasNextEpisode
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next episode",
                tint = Color.White.copy(alpha = if (hasNextEpisode) 0.92f else 0.34f),
                modifier = Modifier.size(sideIconSize)
            )
        }
    }
}

@Composable
private fun PlaybackSettingsModal(
    state: KanimeLandscapeUiState,
    metrics: LandscapeResponsiveMetrics,
    onDismiss: () -> Unit,
    onLockControls: () -> Unit,
    onOpenStreamsSheet: () -> Unit,
    onOpenSubtitlesSheet: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenEnhanceSheet: () -> Unit,
    onSelectQualityOption: (LandscapePillOption) -> Unit,
    onSelectSubtitleOption: (LandscapePillOption) -> Unit,
    onSelectSpeedOption: (Float) -> Unit,
    onSelectAudioOption: (LandscapePillOption) -> Unit,
    onToggleEnhancementSwitch: (Boolean) -> Unit,
    watchTogetherActive: Boolean = false,
    watchTogetherSubtitle: String = "Watch in sync",
    onOpenWatchTogether: (() -> Unit)? = null
) {
    val modalShape = RoundedCornerShape(24.dp)
    val contentPadding = if (metrics.isCompact) 14.dp else 20.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth(if (metrics.isCompact) 0.96f else 0.88f)
            .widthIn(max = metrics.modalMaxWidth)
            .heightIn(max = metrics.modalMaxHeight)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        shape = modalShape,
        color = LandscapeHudTokens.ModalSurface,
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = contentPadding, vertical = if (metrics.isCompact) 12.dp else 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = LandscapeHudTokens.Accent,
                        modifier = Modifier.size(if (metrics.isCompact) 22.dp else 24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Playback Settings",
                        color = LandscapeHudTokens.TextPrimary,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompact) 16.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LandscapeCircleButton(
                        icon = Icons.Rounded.LockOpen,
                        contentDescription = "Lock screen controls",
                        onClick = onLockControls,
                        size = 34.dp,
                        iconSize = 17.dp
                    )
                    LandscapeCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close playback settings",
                        onClick = onDismiss,
                        size = 34.dp,
                        iconSize = 18.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (metrics.isCompact) 10.dp else 14.dp))
            HorizontalDivider(color = LandscapeHudTokens.SubtleDivider, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                SettingsOptionRow(
                    icon = Icons.Rounded.Tv,
                    title = "Quality",
                    stacked = metrics.stackModalRows,
                    compact = metrics.isCompact,
                    onLabelClick = onOpenStreamsSheet
                ) {
                    state.qualityOptions.forEach { option ->
                        SettingsChoicePill(
                            label = option.label,
                            selected = option.isSelected,
                            compact = metrics.isCompact,
                            onClick = { onSelectQualityOption(option) }
                        )
                    }
                }

                HorizontalDivider(color = LandscapeHudTokens.SubtleDivider, thickness = 0.8.dp)

                SettingsOptionRow(
                    icon = Icons.Rounded.ClosedCaption,
                    title = "Subtitles",
                    stacked = metrics.stackModalRows,
                    compact = metrics.isCompact,
                    onLabelClick = onOpenSubtitlesSheet
                ) {
                    state.subtitleOptions.forEach { option ->
                        SettingsChoicePill(
                            label = option.label,
                            selected = option.isSelected,
                            compact = metrics.isCompact,
                            onClick = { onSelectSubtitleOption(option) }
                        )
                    }
                }

                HorizontalDivider(color = LandscapeHudTokens.SubtleDivider, thickness = 0.8.dp)

                SettingsOptionRow(
                    icon = Icons.Rounded.Speed,
                    title = "Speed",
                    stacked = metrics.stackModalRows,
                    compact = metrics.isCompact
                ) {
                    state.speedOptions.forEach { speed ->
                        val isSelected = kotlin.math.abs(state.playbackSpeed - speed) < 0.01f
                        SettingsChoicePill(
                            label = "${trimLandscapeSpeed(speed)}x",
                            selected = isSelected,
                            compact = metrics.isCompact,
                            onClick = { onSelectSpeedOption(speed) }
                        )
                    }
                }

                HorizontalDivider(color = LandscapeHudTokens.SubtleDivider, thickness = 0.8.dp)

                SettingsOptionRow(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.player_audio),
                    stacked = metrics.stackModalRows,
                    compact = metrics.isCompact,
                    onLabelClick = onOpenAudioSheet
                ) {
                    state.audioOptions.forEach { option ->
                        SettingsChoicePill(
                            label = option.label,
                            selected = option.isSelected,
                            compact = metrics.isCompact,
                            onClick = { onSelectAudioOption(option) }
                        )
                    }
                }

                HorizontalDivider(color = LandscapeHudTokens.SubtleDivider, thickness = 0.8.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenEnhanceSheet)
                        .padding(vertical = if (metrics.isCompact) 9.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = LandscapeHudTokens.Accent,
                            modifier = Modifier.size(if (metrics.isCompact) 20.dp else 22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Enhancement",
                            color = LandscapeHudTokens.TextPrimary,
                            fontFamily = GeistFontFamily,
                            fontSize = if (metrics.isCompact) 13.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Switch(
                        checked = state.isVideoEnhanced,
                        onCheckedChange = onToggleEnhancementSwitch,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LandscapeHudTokens.AccentInk,
                            checkedTrackColor = LandscapeHudTokens.Accent,
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                            uncheckedTrackColor = LandscapeHudTokens.ChipInactive,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }

                if (onOpenWatchTogether != null) {
                    HorizontalDivider(color = LandscapeHudTokens.SubtleDivider, thickness = 0.8.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenWatchTogether)
                            .padding(vertical = if (metrics.isCompact) 9.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Group,
                                contentDescription = null,
                                tint = if (watchTogetherActive) LandscapeHudTokens.Accent else LandscapeHudTokens.TextPrimary,
                                modifier = Modifier.size(if (metrics.isCompact) 20.dp else 22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.watch_together_title),
                                    color = LandscapeHudTokens.TextPrimary,
                                    fontFamily = GeistFontFamily,
                                    fontSize = if (metrics.isCompact) 13.sp else 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = watchTogetherSubtitle,
                                    color = if (watchTogetherActive) LandscapeHudTokens.Accent else LandscapeHudTokens.TextMuted,
                                    fontFamily = GeistFontFamily,
                                    fontSize = if (metrics.isCompact) 11.sp else 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = LandscapeHudTokens.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOptionRow(
    icon: ImageVector,
    title: String,
    stacked: Boolean,
    compact: Boolean,
    onLabelClick: (() -> Unit)? = null,
    pillsContent: @Composable RowScope.() -> Unit
) {
    val vPad = if (compact) 9.dp else 12.dp
    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = vPad),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (onLabelClick != null) it.clickable(onClick = onLabelClick) else it }
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = LandscapeHudTokens.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    color = LandscapeHudTokens.TextPrimary,
                    fontFamily = GeistFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = pillsContent
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = vPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(0.40f)
                    .padding(end = 12.dp)
                    .let { if (onLabelClick != null) it.clickable(onClick = onLabelClick) else it }
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = LandscapeHudTokens.TextPrimary,
                    modifier = Modifier.size(if (compact) 20.dp else 22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    color = LandscapeHudTokens.TextPrimary,
                    fontFamily = GeistFontFamily,
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .weight(0.60f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = pillsContent
            )
        }
    }
}

@Composable
private fun SettingsChoicePill(
    label: String,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (selected) LandscapeHudTokens.Accent else LandscapeHudTokens.ChipInactive
    val contentColor = if (selected) LandscapeHudTokens.AccentInk else LandscapeHudTokens.TextPrimary

    Row(
        modifier = Modifier
            .heightIn(min = if (compact) 30.dp else 34.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 11.dp else 14.dp,
                vertical = if (compact) 5.dp else 7.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(if (compact) 13.dp else 15.dp)
            )
        }
        Text(
            text = label,
            color = contentColor,
            fontFamily = GeistFontFamily,
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun LandscapeSeekBar(
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    segments: List<LongRange>,
    compact: Boolean,
    onSeekTo: (Long) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    DisposableEffect(Unit) {
        onDispose { latestOnScrubbingChanged(false) }
    }

    val liveFraction = (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val bufferedFraction = (bufferedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayedFraction = if (isDragging) dragFraction else liveFraction
    val displayedPosMs = if (isDragging) (dragFraction * safeDuration).toLong() else currentPositionMs

    val timeStyle = TextStyle(
        fontFamily = GeistFontFamily,
        fontSize = if (compact) 11.sp else 13.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)
    ) {
        Text(
            text = formatLandscapeTime(displayedPosMs),
            color = LandscapeHudTokens.TextPrimary,
            style = timeStyle,
            maxLines = 1
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
                .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        onSeekTo((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            latestOnScrubbingChanged(true)
                            dragFraction = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            isDragging = false
                            latestOnScrubbingChanged(false)
                            onSeekTo((dragFraction * safeDuration).toLong())
                        },
                        onDragCancel = {
                            isDragging = false
                            latestOnScrubbingChanged(false)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val trackInactive = LandscapeHudTokens.TrackInactive
            val trackBuffered = LandscapeHudTokens.TrackBuffered
            val segmentHighlight = LandscapeHudTokens.SegmentHighlight
            val accentColor = LandscapeHudTokens.Accent

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isDragging) 6.dp else 4.dp)
            ) {
                val trackHeight = size.height
                val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                drawRoundRect(
                    color = trackInactive,
                    size = size,
                    cornerRadius = radius
                )

                if (bufferedFraction > 0f) {
                    drawRoundRect(
                        color = trackBuffered,
                        size = Size(size.width * bufferedFraction, trackHeight),
                        cornerRadius = radius
                    )
                }

                segments.forEach { range ->
                    val startFrac = (range.first.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (range.last.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    if (endFrac > startFrac) {
                        drawRoundRect(
                            color = segmentHighlight,
                            topLeft = Offset(size.width * startFrac, 0f),
                            size = Size(size.width * (endFrac - startFrac), trackHeight),
                            cornerRadius = radius
                        )
                    }
                }

                val activeWidth = (size.width * displayedFraction).coerceIn(0f, size.width)
                drawRoundRect(
                    color = accentColor,
                    size = Size(activeWidth, trackHeight),
                    cornerRadius = radius
                )

                val thumbRadius = if (isDragging) 8.dp.toPx() else 5.5.dp.toPx()
                drawCircle(
                    color = accentColor,
                    radius = thumbRadius,
                    center = Offset(activeWidth, trackHeight / 2f)
                )
            }
        }

        Text(
            text = formatLandscapeTime(durationMs),
            color = LandscapeHudTokens.TextMuted,
            style = timeStyle,
            maxLines = 1
        )
    }
}

@Composable
private fun LandscapeBottomActionRow(
    state: KanimeLandscapeUiState,
    metrics: LandscapeResponsiveMetrics,
    onTogglePlaybackSettings: () -> Unit,
    onQualityChipClick: () -> Unit,
    onSubtitlesChipClick: () -> Unit,
    onSpeedChipClick: () -> Unit,
    onSyncSubtitleClick: () -> Unit,
    onNextEpisodeClick: () -> Unit,
    onPipClick: () -> Unit,
    onRotateScreenClick: () -> Unit,
    onExitFullscreenClick: () -> Unit
) {
    val pillSpacing = if (metrics.isCompact) 8.dp else 10.dp

    @Composable
    fun LeftControlsGroup(scrollable: Boolean = false) {
        Row(
            modifier = if (scrollable) {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            } else {
                Modifier
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(pillSpacing)
        ) {
            Row(
                modifier = Modifier
                    .height(metrics.bottomPillHeight)
                    .clip(CircleShape)
                    .background(LandscapeHudTokens.SurfaceContainer),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            if (state.showPlaybackSettings) LandscapeHudTokens.Accent.copy(alpha = 0.22f)
                            else Color.Transparent
                        )
                        .clickable(onClick = onTogglePlaybackSettings)
                        .padding(horizontal = if (metrics.isCompact) 12.dp else 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Playback Settings",
                        tint = if (state.showPlaybackSettings) LandscapeHudTokens.Accent else LandscapeHudTokens.TextPrimary,
                        modifier = Modifier.size(metrics.iconSize)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(LandscapeHudTokens.AccentContainer)
                        .clickable(onClick = onQualityChipClick)
                        .padding(horizontal = if (metrics.isCompact) 12.dp else 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tv,
                        contentDescription = null,
                        tint = LandscapeHudTokens.AccentContainerContent,
                        modifier = Modifier.size(if (metrics.isCompact) 16.dp else 18.dp)
                    )
                    Text(
                        text = state.qualityLabel,
                        color = LandscapeHudTokens.AccentContainerContent,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompact) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = LandscapeHudTokens.AccentContainerContent.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            LandscapeDropdownPill(
                icon = Icons.Rounded.ClosedCaption,
                label = state.subtitleLabel,
                height = metrics.bottomPillHeight,
                compact = metrics.isCompact,
                active = state.isSubtitlesEnabled,
                onClick = onSubtitlesChipClick
            )

            LandscapeDropdownPill(
                icon = Icons.Rounded.Speed,
                label = "${trimLandscapeSpeed(state.playbackSpeed)}x",
                height = metrics.bottomPillHeight,
                compact = metrics.isCompact,
                active = kotlin.math.abs(state.playbackSpeed - 1.0f) > 0.01f,
                onClick = onSpeedChipClick
            )

            if (state.showSyncSubtitlePill) {
                Row(
                    modifier = Modifier
                        .height(metrics.bottomPillHeight)
                        .clip(CircleShape)
                        .background(LandscapeHudTokens.AccentContainer)
                        .clickable(onClick = onSyncSubtitleClick)
                        .padding(horizontal = if (metrics.isCompact) 11.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = LandscapeHudTokens.AccentContainerContent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = state.syncSubtitleLabel,
                        color = LandscapeHudTokens.AccentContainerContent,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompact) 11.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    @Composable
    fun RightControlsGroup(fillWidth: Boolean = false) {
        Row(
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (fillWidth) Arrangement.SpaceBetween else Arrangement.spacedBy(pillSpacing)
        ) {
            val nextAlpha = if (state.hasNextEpisode) 1f else 0.42f
            Row(
                modifier = Modifier
                    .height(metrics.bottomPillHeight)
                    .clip(CircleShape)
                    .background(LandscapeHudTokens.SurfaceContainer)
                    .clickable(enabled = state.hasNextEpisode, onClick = onNextEpisodeClick)
                    .padding(horizontal = if (metrics.isCompact) 13.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = LandscapeHudTokens.TextPrimary.copy(alpha = nextAlpha),
                    modifier = Modifier.size(if (metrics.isCompact) 18.dp else 20.dp)
                )
                Text(
                    text = "Next",
                    color = LandscapeHudTokens.TextPrimary.copy(alpha = nextAlpha),
                    fontFamily = GeistFontFamily,
                    fontSize = if (metrics.isCompact) 12.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .height(metrics.bottomPillHeight)
                    .clip(CircleShape)
                    .background(LandscapeHudTokens.SurfaceContainer)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(if (metrics.isCompact) 34.dp else 38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onPipClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Picture-in-Picture",
                        tint = LandscapeHudTokens.TextPrimary,
                        modifier = Modifier.size(metrics.iconSize)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(if (metrics.isCompact) 34.dp else 38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRotateScreenClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = "Rotate screen",
                        tint = LandscapeHudTokens.TextPrimary,
                        modifier = Modifier.size(metrics.iconSize)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(if (metrics.isCompact) 34.dp else 38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onExitFullscreenClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = "Exit Fullscreen",
                        tint = LandscapeHudTokens.TextPrimary,
                        modifier = Modifier.size(metrics.iconSize + 2.dp)
                    )
                }
            }
        }
    }

    when {
        metrics.stackBottomDock -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LeftControlsGroup(scrollable = true)
                RightControlsGroup(fillWidth = true)
            }
        }
        metrics.useScrollableBottomBar -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pillSpacing)
            ) {
                LeftControlsGroup()
                RightControlsGroup()
            }
        }
        else -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LeftControlsGroup()
                RightControlsGroup()
            }
        }
    }
}

@Composable
private fun LandscapeDropdownPill(
    icon: ImageVector,
    label: String,
    height: Dp,
    compact: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (active) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
    } else {
        LandscapeHudTokens.SurfaceContainer
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        LandscapeHudTokens.TextPrimary
    }
    val chevronColor = if (active) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
    } else {
        LandscapeHudTokens.TextMuted
    }

    Row(
        modifier = Modifier
            .height(height)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 11.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(if (compact) 16.dp else 18.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontFamily = GeistFontFamily,
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = chevronColor,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun LandscapeCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp,
    iconSize: Dp,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(size),
        shape = CircleShape,
        color = if (highlighted) LandscapeHudTokens.AccentContainer else LandscapeHudTokens.SurfaceContainer,
        contentColor = if (highlighted) LandscapeHudTokens.AccentContainerContent else LandscapeHudTokens.TextPrimary
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun LandscapeGestureIndicator(
    isBrightness: Boolean,
    level: Float,
    compact: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LandscapeHudTokens.SurfaceContainerHigh
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 14.dp)
        ) {
            Icon(
                imageVector = if (isBrightness) Icons.Rounded.BrightnessMedium else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                tint = LandscapeHudTokens.Accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(if (compact) 80.dp else 108.dp)
                    .clip(CircleShape)
                    .background(LandscapeHudTokens.TrackInactive),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level.coerceIn(0f, 1f))
                        .clip(CircleShape)
                        .background(LandscapeHudTokens.Accent)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${(level.coerceIn(0f, 1f) * 100).toInt()}%",
                color = LandscapeHudTokens.TextPrimary,
                fontFamily = GeistFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun formatLandscapeTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}

private fun trimLandscapeSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "%.1f".format(speed) else speed.toString()
}
