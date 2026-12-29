package com.kanime.app.ui.player

import com.kanime.app.ui.components.KanimePillChip
import com.kanime.app.ui.components.KanimeControlChip
import com.kanime.app.ui.components.chipRowScroll
import com.kanime.app.ui.components.KanimeIconButton
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import kotlinx.coroutines.launch
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kanime.app.R
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.liquidHudGlass
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
    val TrackInactive: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    val ChipInactive: Color
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.colorScheme.surfaceContainerHighest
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
    val stackTopBar = isPortrait && maxWidth < 680.dp
    val stackBottomDock = isPortrait && maxWidth < 840.dp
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
            stackTopBar -> 48.dp
            maxWidth < 400.dp -> 34.dp
            isCompact -> 36.dp
            isTablet -> 46.dp
            else -> 42.dp
        },
        iconSize = when {
            stackBottomDock -> 20.dp
            maxWidth < 400.dp -> 17.dp
            isCompact -> 18.dp
            isTablet -> 22.dp
            else -> 20.dp
        },
        bottomPillHeight = if (stackBottomDock) 48.dp else if (isCompact) 38.dp else 44.dp,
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
    onSpeedLongPress: (PlaybackHold?) -> Unit = {},
    onVerticalDragEnd: () -> Unit = {},
    videoOverlayExtras: @Composable BoxScope.() -> Unit = {},
    onUnlockHoldChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val metrics = rememberLandscapeMetrics(maxWidth = maxWidth, maxHeight = maxHeight)

        // Keep the movable Android video and subtitle views behind the touch targets on reattach.
        Box(
            modifier = Modifier.fillMaxSize().zIndex(-1f),
            contentAlignment = Alignment.Center
        ) {
            videoSurface()
        }

        // Rotation cancels any in-flight press, seek or drag. Keep the video surface mounted.
        key(metrics.isPortrait) {
            // Keep the meter on its physical side throughout the exit animation.
            var brightnessSide by remember { mutableStateOf(false) }
            DisposableEffect(state.isControlsLocked, state.showPlaybackSettings) {
                onDispose { onVerticalDragEnd() }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .playerTapGestures(
                        onTap = if (state.showPlaybackSettings) onDismissPlaybackSettings else onToggleControls,
                        onDoubleTapLeft = onDoubleTapLeft,
                        onDoubleTapRight = onDoubleTapRight,
                        onPlayPauseToggle = onPlayPauseToggle,
                        onSpeedLongPress = onSpeedLongPress,
                        playbackGesturesEnabled = !state.isControlsLocked && !state.showPlaybackSettings
                    )
                    .pointerInput(state.isControlsLocked, state.showPlaybackSettings) {
                        if (state.isControlsLocked || state.showPlaybackSettings) return@pointerInput
                        var adjusting = false
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                adjusting = offset.x < size.width * 0.45f || offset.x > size.width * 0.55f
                                if (adjusting) {
                                    brightnessSide = offset.x < size.width / 2f
                                    onVerticalDragStart(brightnessSide)
                                }
                            },
                            onDragEnd = onVerticalDragEnd,
                            onDragCancel = onVerticalDragEnd,
                            onVerticalDrag = { change, dragAmount ->
                                if (!adjusting) return@detectVerticalDragGestures
                                change.consume()
                                onVerticalDragDelta(dragAmount / (size.height * 0.65f).coerceAtLeast(1f))
                            }
                        )
                    }
            )

            val hudCutoutInsets = if (metrics.isPortrait) {
                WindowInsets.safeDrawing
            } else {
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
            }

            val reducedMotion = LocalReducedMotion.current
            androidx.compose.animation.AnimatedVisibility(
                visible = state.gestureType != null,
                enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(140)),
                exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(140)),
                modifier = Modifier
                    .zIndex(1f)
                    .align(if (brightnessSide) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
                    .windowInsetsPadding(hudCutoutInsets)
                    .padding(horizontal = if (metrics.isCompact) 20.dp else 40.dp)
            ) {
                LandscapeGestureIndicator(
                    isBrightness = brightnessSide,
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
                        .background(
                            Color.Black.copy(
                                // Locked means watching: never dim the picture.
                                alpha = when {
                                    state.isControlsLocked -> 0f
                                    state.showPlaybackSettings -> 0.56f
                                    else -> 0.40f
                                }
                            )
                        )
                ) {
                    if (state.isControlsLocked) {
                        HoldToUnlockPill(
                            onUnlock = onToggleLock,
                            onHoldChanged = onUnlockHoldChanged,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .windowInsetsPadding(hudCutoutInsets)
                                .padding(bottom = metrics.bottomVerticalPadding + 12.dp)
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
                            onLockClick = onToggleLock,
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
                            visible = !state.showPlaybackSettings && state.gestureType == null,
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
                            PlayerSeekBar(
                                positionProvider = { state.currentPositionMs },
                                durationProvider = { state.durationMs },
                                bufferedProvider = { state.bufferedPositionMs },
                                segments = state.seekSegments,
                                onSeek = onSeekTo,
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
    onLockClick: () -> Unit,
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
            val liquid = LocalLiquidGlass.current
            LandscapeCircleButton(
                icon = Icons.Rounded.LockOpen,
                iconTint = IconTint.AMBER,
                contentDescription = "Lock screen controls",
                onClick = onLockClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize
            )

            Surface(
                onClick = onQualityBadgeClick,
                modifier = Modifier
                    .height(metrics.iconCircleSize.coerceAtLeast(34.dp))
                    .liquidHudGlass(CircleShape, isVideoEnhanced),
                shape = CircleShape,
                color = when {
                    liquid -> Color.Transparent
                    isVideoEnhanced -> LandscapeHudTokens.AccentContainer
                    else -> LandscapeHudTokens.SurfaceContainer
                },
                contentColor = when {
                    liquid -> Color.White
                    isVideoEnhanced -> LandscapeHudTokens.AccentContainerContent
                    else -> LandscapeHudTokens.TextPrimary
                }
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
                iconTint = IconTint.AMBER,
                contentDescription = "Anime4K Enhancement",
                onClick = onEnhanceIconClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize,
                highlighted = isVideoEnhanced
            )

            LandscapeCircleButton(
                icon = Icons.AutoMirrored.Rounded.FeaturedVideo,
                iconTint = IconTint.BLUE,
                contentDescription = "Picture & Aspect Ratio",
                onClick = onPictureSheetClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize,
                highlighted = isAspectRatioModified
            )

            LandscapeCircleButton(
                icon = Icons.Rounded.CropFree,
                iconTint = IconTint.TEAL,
                contentDescription = "Cycle Aspect Ratio",
                onClick = onCycleAspectRatioClick,
                size = metrics.iconCircleSize,
                iconSize = metrics.iconSize
            )

            if (onWatchTogetherClick != null) {
                LandscapeCircleButton(
                    icon = Icons.Rounded.Group,
                    iconTint = IconTint.ROSE,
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
                contentAlignment = Alignment.Center
            ) {
                TopActionsRow(
                    modifier = Modifier.chipRowScroll()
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
    val liquid = LocalLiquidGlass.current
    Surface(
        onClick = onClick,
        modifier = Modifier.liquidHudGlass(CircleShape),
        shape = CircleShape,
        color = if (liquid) Color.Transparent else LandscapeHudTokens.AccentContainer,
        contentColor = if (liquid) Color.White else LandscapeHudTokens.AccentContainerContent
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
                tint = if (liquid) IconTint.AMBER.onVideo else IconTint.AMBER.color,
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
        modifier = if (metrics.isPortrait) Modifier.widthIn(max = 420.dp).fillMaxWidth() else Modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (metrics.isPortrait) Arrangement.SpaceEvenly else Arrangement.spacedBy(metrics.centerSpacing)
    ) {
        KanimeIconButton(
            onClick = onPreviousEpisode,
            enabled = hasPreviousEpisode
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous episode",
                tint = IconTint.TEAL.onVideo.copy(alpha = if (hasPreviousEpisode) 0.92f else 0.34f),
                modifier = Modifier.size(sideIconSize)
            )
        }

        KanimeIconButton(onClick = onRewind10) {
            Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = "Rewind 10 seconds",
                tint = IconTint.AMBER.onVideo,
                modifier = Modifier.size(sideIconSize)
            )
        }

        val liquid = LocalLiquidGlass.current
        Surface(
            onClick = onPlayPauseToggle,
            modifier = Modifier
                .size(metrics.centerPlaySize)
                .liquidHudGlass(CircleShape, highlighted = true),
            shape = CircleShape,
            color = if (liquid) Color.Transparent else LandscapeHudTokens.SurfaceContainerHigh,
            contentColor = if (liquid) Color.White else LandscapeHudTokens.TextPrimary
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
                        tint = if (liquid) Color.White else IconTint.GREEN.color,
                        modifier = Modifier.size(if (metrics.isCompact) 30.dp else 38.dp)
                    )
                }
            }
        }

        KanimeIconButton(onClick = onForward10) {
            Icon(
                imageVector = Icons.Rounded.Forward10,
                contentDescription = "Forward 10 seconds",
                tint = IconTint.AMBER.onVideo,
                modifier = Modifier.size(sideIconSize)
            )
        }

        KanimeIconButton(
            onClick = onNextEpisode,
            enabled = hasNextEpisode
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next episode",
                tint = IconTint.TEAL.onVideo.copy(alpha = if (hasNextEpisode) 0.92f else 0.34f),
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
                        tint = IconTint.INDIGO.color,
                        modifier = Modifier.size(if (metrics.isCompact) 22.dp else 24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.ui_playback_settings),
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
                        iconTint = IconTint.AMBER,
                        contentDescription = "Lock screen controls",
                        onClick = onLockControls,
                        size = 34.dp,
                        iconSize = 17.dp
                    )
                    LandscapeCircleButton(
                        icon = Icons.Rounded.Close,
                        iconTint = IconTint.CORAL,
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
                            tint = IconTint.AMBER.color,
                            modifier = Modifier.size(if (metrics.isCompact) 20.dp else 22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.ui_enhancement),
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
                                tint = if (watchTogetherActive) IconTint.GREEN.color else IconTint.ROSE.color,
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
                            tint = IconTint.GREEN.color,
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
                    tint = IconTint.BLUE.color,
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
                    tint = IconTint.BLUE.color,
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
    KanimePillChip(
        label = label,
        selected = selected,
        onClick = onClick,
        compact = compact,
        containerColor = LandscapeHudTokens.ChipInactive,
        contentColor = LandscapeHudTokens.TextPrimary,
        selectedContainerColor = LandscapeHudTokens.Accent,
        selectedContentColor = LandscapeHudTokens.AccentInk
    )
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
    fun LeftControlsGroup() {
        Row(
            modifier = Modifier.fillMaxWidth().chipRowScroll(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(pillSpacing)
        ) {
            Row(
                modifier = Modifier
                    .height(metrics.bottomPillHeight)
                    .hudGroup(),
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
                        tint = if (state.showPlaybackSettings) IconTint.GREEN.forHud() else IconTint.INDIGO.forHud(),
                        modifier = Modifier.size(metrics.iconSize)
                    )
                }

                KanimeControlChip(
                    icon = Icons.Rounded.Tv,
                    label = state.qualityLabel,
                    onClick = onQualityChipClick,
                    compact = metrics.isCompact,
                    active = true,
                    height = metrics.bottomPillHeight,
                    bordered = false,
                    activeContainerColor = if (LocalLiquidGlass.current) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
                    } else LandscapeHudTokens.AccentContainer,
                    activeContentColor = if (LocalLiquidGlass.current) Color.White else LandscapeHudTokens.AccentContainerContent,
                    shapeOverride = if (LocalLiquidGlass.current) CircleShape else null
                )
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
                KanimeControlChip(
                    icon = Icons.Rounded.TouchApp,
                    label = state.syncSubtitleLabel,
                    onClick = onSyncSubtitleClick,
                    compact = metrics.isCompact,
                    active = true,
                    showChevron = false,
                    height = metrics.bottomPillHeight,
                    bordered = false,
                    modifier = Modifier.liquidHudGlass(CircleShape, highlighted = true),
                    activeContainerColor = if (LocalLiquidGlass.current) Color.Transparent else LandscapeHudTokens.AccentContainer,
                    activeContentColor = if (LocalLiquidGlass.current) Color.White else LandscapeHudTokens.AccentContainerContent,
                    shapeOverride = if (LocalLiquidGlass.current) CircleShape else null
                )
            }
        }
    }

    @Composable
    fun RightControlsGroup(fillWidth: Boolean = false) {
        Row(
            modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(pillSpacing, Alignment.CenterHorizontally)
        ) {
            KanimeControlChip(
                icon = Icons.Rounded.SkipNext,
                label = "Next",
                onClick = onNextEpisodeClick,
                enabled = state.hasNextEpisode,
                compact = metrics.isCompact,
                showChevron = false,
                height = metrics.bottomPillHeight,
                bordered = false,
                modifier = (if (fillWidth) Modifier.weight(1f) else Modifier).liquidHudGlass(CircleShape),
                containerColor = if (LocalLiquidGlass.current) Color.Transparent else LandscapeHudTokens.SurfaceContainer,
                contentColor = if (LocalLiquidGlass.current) Color.White else LandscapeHudTokens.TextPrimary,
                shapeOverride = if (LocalLiquidGlass.current) CircleShape else null
            )

            Row(
                modifier = Modifier
                    .height(metrics.bottomPillHeight)
                    .hudGroup()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val actionSize = if (fillWidth) 48.dp else if (metrics.isCompact) 34.dp else 38.dp

                if (fillWidth && state.showSyncSubtitlePill) {
                    KanimeIconButton(onClick = onSyncSubtitleClick, modifier = Modifier.size(actionSize)) {
                        Icon(Icons.Rounded.TouchApp, state.syncSubtitleLabel, Modifier.size(metrics.iconSize),
                            tint = IconTint.AMBER.forHud())
                    }
                }

                KanimeIconButton(
                    onClick = onPipClick,
                    modifier = Modifier.size(actionSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Picture-in-Picture",
                        tint = IconTint.BLUE.forHud(),
                        modifier = Modifier.size(metrics.iconSize)
                    )
                }

                KanimeIconButton(
                    onClick = onRotateScreenClick,
                    modifier = Modifier.size(actionSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = "Rotate screen",
                        tint = IconTint.TEAL.forHud(),
                        modifier = Modifier.size(metrics.iconSize)
                    )
                }

                KanimeIconButton(
                    onClick = onExitFullscreenClick,
                    modifier = Modifier.size(actionSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = "Exit Fullscreen",
                        tint = IconTint.GREEN.forHud(),
                        modifier = Modifier.size(metrics.iconSize + 2.dp)
                    )
                }
            }
        }
    }

    when {
        metrics.stackBottomDock -> {
            Column(
                modifier = Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().height(metrics.bottomPillHeight).hudGroup(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KanimeIconButton(onClick = onTogglePlaybackSettings, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Tune, "Playback Settings", Modifier.size(metrics.iconSize),
                            tint = IconTint.INDIGO.forHud())
                    }
                    PortraitDockAction(Icons.Rounded.Tv, "Quality", state.qualityLabel, onQualityChipClick)
                    PortraitDockAction(Icons.Rounded.ClosedCaption, "Subtitles", state.subtitleLabel, onSubtitlesChipClick)
                    PortraitDockAction(Icons.Rounded.Speed, "Speed", "${trimLandscapeSpeed(state.playbackSpeed)}x", onSpeedChipClick)
                }
                RightControlsGroup(fillWidth = true)
            }
        }
        else -> {
            // Next / PiP / rotate / exit stay pinned and always reachable. Only the chip group on the
            // left scrolls (with fading edges) when the window can't fit everything, e.g. sync pill
            // showing on a 760-900dp landscape phone or with a large system font.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pillSpacing)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    LeftControlsGroup()
                }
                RightControlsGroup()
            }
        }
    }
}

@Composable
private fun RowScope.PortraitDockAction(icon: ImageVector, name: String, label: String, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        Icon(icon, name, Modifier.size(18.dp), tint = LandscapeHudTokens.TextPrimary)
        Text(
            label, Modifier.weight(1f, fill = false), color = LandscapeHudTokens.TextPrimary,
            fontFamily = GeistFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Rounded HUD cluster: solid tonal pill normally, shared glass capsule on Liquid Glass. */
@Composable
private fun Modifier.hudGroup(): Modifier =
    if (LocalLiquidGlass.current) liquidHudGlass(CircleShape).clip(CircleShape)
    else clip(CircleShape).background(LandscapeHudTokens.SurfaceContainer)

@Composable
private fun IconTint.forHud(): Color = if (LocalLiquidGlass.current) onVideo else color

@Composable
private fun LandscapeDropdownPill(
    icon: ImageVector,
    label: String,
    height: Dp,
    compact: Boolean,
    active: Boolean,
    onClick: () -> Unit
) {
    if (LocalLiquidGlass.current) {
        KanimeControlChip(
            icon = icon,
            label = label,
            onClick = onClick,
            modifier = Modifier.liquidHudGlass(CircleShape, highlighted = active),
            compact = compact,
            active = active,
            height = height,
            bordered = false,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            activeContainerColor = Color.Transparent,
            activeContentColor = Color.White,
            shapeOverride = CircleShape
        )
        return
    }
    KanimeControlChip(
        icon = icon,
        label = label,
        onClick = onClick,
        compact = compact,
        active = active,
        height = height,
        bordered = false,
        containerColor = LandscapeHudTokens.SurfaceContainer,
        contentColor = LandscapeHudTokens.TextPrimary,
        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
}

@Composable
private fun LandscapeCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp,
    iconSize: Dp,
    highlighted: Boolean = false,
    iconTint: IconTint = IconTint.GREEN,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidGlass.current
    Surface(
        onClick = onClick,
        modifier = modifier.size(size).liquidHudGlass(CircleShape, highlighted),
        shape = CircleShape,
        color = when {
            liquid -> Color.Transparent
            highlighted -> LandscapeHudTokens.AccentContainer
            else -> LandscapeHudTokens.SurfaceContainer
        },
        contentColor = when {
            liquid -> Color.White
            highlighted -> LandscapeHudTokens.AccentContainerContent
            else -> LandscapeHudTokens.TextPrimary
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    liquid && highlighted -> Color.White
                    liquid -> iconTint.onVideo
                    highlighted -> IconTint.GREEN.color
                    else -> iconTint.color
                },
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

private const val UNLOCK_HOLD_MS = 700L

/** A deliberate hold, so a pocket or palm touch cannot unlock the player. */
@Composable
private fun HoldToUnlockPill(
    onUnlock: () -> Unit,
    onHoldChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestUnlock by rememberUpdatedState(onUnlock)
    val latestHoldChanged by rememberUpdatedState(onHoldChanged)
    val haptics = LocalHapticFeedback.current
    val progress = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    val label = stringResource(R.string.player_hold_to_unlock)

    // The timer is separate from the fill, so disabled system animations cannot shorten the hold.
    LaunchedEffect(holding) {
        if (!holding) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        launch { progress.animateTo(1f, tween(UNLOCK_HOLD_MS.toInt(), easing = LinearEasing)) }
        delay(UNLOCK_HOLD_MS)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        latestUnlock()
    }
    DisposableEffect(Unit) { onDispose { latestHoldChanged(false) } }

    Row(
        modifier = modifier
            .height(52.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .drawBehind {
                drawRect(
                    color = Color.White.copy(alpha = 0.28f),
                    size = size.copy(width = size.width * progress.value)
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        latestHoldChanged(true)
                        try {
                            tryAwaitRelease()
                        } finally {
                            holding = false
                            latestHoldChanged(false)
                        }
                    }
                )
            }
            // Screen readers activate directly; a timed hold is hard to perform with them.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Unlock controls") {
                    latestUnlock()
                    true
                }
            }
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            color = Color.White,
            fontFamily = GeistFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun LandscapeGestureIndicator(
    isBrightness: Boolean,
    level: Float,
    compact: Boolean
) {
    val liquid = LocalLiquidGlass.current
    val fraction = level.coerceIn(0f, 1f)
    val accent = if (liquid) Color.White else LandscapeHudTokens.Accent
    val shape = if (liquid) CircleShape else RoundedCornerShape(22.dp)
    Surface(
        modifier = Modifier.liquidHudGlass(shape).semantics(mergeDescendants = true) {
            contentDescription = if (isBrightness) "Brightness" else "Volume"
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
        },
        shape = shape,
        color = if (liquid) Color.Transparent else LandscapeHudTokens.SurfaceContainerHigh
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(min = 56.dp).padding(vertical = 16.dp, horizontal = 10.dp)
        ) {
            Icon(
                imageVector = if (isBrightness) Icons.Rounded.BrightnessMedium else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(if (compact) 96.dp else 132.dp)
                    .clip(CircleShape)
                    .background(if (liquid) Color.Black.copy(alpha = 0.34f) else LandscapeHudTokens.TrackInactive),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(fraction)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${(fraction * 100).roundToInt()}%",
                color = if (liquid) Color.White else LandscapeHudTokens.TextPrimary,
                fontFamily = GeistFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun trimLandscapeSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "%.1f".format(speed) else speed.toString()
}
