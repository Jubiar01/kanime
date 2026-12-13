package com.kanime.app.ui.player

import com.kanime.app.ui.components.KanimeTonalButton
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeControlChip
import com.kanime.app.ui.components.KanimeIconButton
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.R
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.ui.components.EpisodeActionsSheet
import com.kanime.app.ui.components.EpisodeCountdownChip
import com.kanime.app.ui.components.KanimeSlider
import com.kanime.app.ui.components.RevealEpisodeButton
import com.kanime.app.ui.components.UpcomingEpisodeCountdownCard
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import kotlinx.coroutines.launch
import androidx.compose.material3.LocalContentColor

data class PlayerEpisodeUiItem(
    val id: String,
    val number: Int,
    val title: String,
    val durationLabel: String,
    val airDateLabel: String,
    val thumbnailUrl: String,
    val hidden: Boolean = false
)

data class KanimePlayerUiState(
    val animeTitle: String,
    val animePosterUrl: String,
    val rating: String,
    val currentEpisode: PlayerEpisodeUiItem,
    val episodes: List<PlayerEpisodeUiItem>,
    val isPlaying: Boolean,
    val showControls: Boolean,
    val currentPositionMs: Long,
    val durationMs: Long,
    val currentQualityLabel: String = "Quality",
    val currentSubtitleLabel: String = "Subtitles",
    val playbackSpeed: Float = 1.0f,
    val hasNextEpisode: Boolean = true,
    val animeId: String = "",
    val nextAiringEpisode: Int? = null,
    val nextAiringAtSec: Long? = null,
    val nextAiringTitle: String? = null,
    val nextAiringSummary: String? = null,
    val nextAiringThumbnailUrl: String = "",
    val totalEpisodes: Int? = null,
    val animeDuration: String = "",
    val animeStudio: String = "",
    val isUpcomingSeries: Boolean = false
)

/**
 * Adaptive layout metrics derived from real available window constraints
 * (handles small phones, foldables, tablets, split-screen, and accessibility font scaling).
 */
private data class PlayerResponsiveMetrics(
    val isCompactWidth: Boolean,
    val isMediumWidth: Boolean,
    val isExpandedTwoPane: Boolean,
    val isShortHeight: Boolean,
    val isLargeFont: Boolean,
    val horizontalPadding: Dp,
    val topBarIconSize: Dp,
    val episodeThumbWidth: Dp,
    val episodeThumbHeight: Dp,
    val episodePlayButtonSize: Dp,
    val titleFontSize: TextUnit,
    val singleColumnVideoHeight: Dp
)

@Composable
private fun rememberResponsiveMetrics(maxWidth: Dp, maxHeight: Dp): PlayerResponsiveMetrics {
    val fontScale = LocalDensity.current.fontScale
    val isCompactWidth = maxWidth < 360.dp
    val isExpandedTwoPane = maxWidth >= 720.dp && maxHeight >= 460.dp
    val isMediumWidth = maxWidth >= 600.dp && !isExpandedTwoPane
    val isShortHeight = maxHeight < 520.dp
    val isLargeFont = fontScale >= 1.15f

    // Cap single-column video height so tablets & split-screen always keep room for controls/list
    val natural16by9Height = (maxWidth * 9f) / 16f
    val maxAllowedVideoHeight = maxHeight * if (isShortHeight) 0.40f else 0.44f
    val boundedVideoHeight = minOf(natural16by9Height, maxAllowedVideoHeight).coerceAtLeast(156.dp)

    return PlayerResponsiveMetrics(
        isCompactWidth = isCompactWidth,
        isMediumWidth = isMediumWidth,
        isExpandedTwoPane = isExpandedTwoPane,
        isShortHeight = isShortHeight,
        isLargeFont = isLargeFont,
        horizontalPadding = when {
            isExpandedTwoPane || isMediumWidth -> 20.dp
            isCompactWidth -> 12.dp
            else -> 16.dp
        },
        topBarIconSize = when {
            isCompactWidth -> 36.dp
            isExpandedTwoPane -> 42.dp
            else -> 40.dp
        },
        episodeThumbWidth = when {
            isCompactWidth -> 96.dp
            isExpandedTwoPane || isMediumWidth -> 132.dp
            else -> 122.dp
        },
        episodeThumbHeight = when {
            isCompactWidth -> 56.dp
            isExpandedTwoPane || isMediumWidth -> 76.dp
            else -> 70.dp
        },
        episodePlayButtonSize = when {
            isCompactWidth -> 34.dp
            isExpandedTwoPane -> 40.dp
            else -> 38.dp
        },
        titleFontSize = when {
            isCompactWidth -> 18.sp
            isExpandedTwoPane -> 23.sp
            else -> 21.sp
        },
        singleColumnVideoHeight = boundedVideoHeight
    )
}

@Composable
fun KanimePortraitPlayerScreen(
    state: KanimePlayerUiState,
    videoSurface: @Composable BoxScope.() -> Unit,
    onBack: () -> Unit,
    onCastClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onFullscreenClick: () -> Unit,
    onToggleControls: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onQualityClick: () -> Unit,
    onSubtitlesClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onEpisodeListClick: () -> Unit = {},
    onNextEpisodeClick: () -> Unit,
    onEpisodeSelect: (PlayerEpisodeUiItem) -> Unit,
    onEpisodeCompletionChange: (Int, Boolean) -> Unit,
    onOpenHistory: (() -> Unit)? = null,
    onDoubleTapLeft: () -> Unit = onRewind10,
    onDoubleTapRight: () -> Unit = onForward10,
    onRatingBadgeClick: () -> Unit = {},
    onCountdownElapsed: () -> Unit = {},
    onScrubbingChanged: (Boolean) -> Unit = {},
    watchTogetherActive: Boolean = false,
    onWatchTogetherClick: (() -> Unit)? = null,
    videoOverlayExtras: @Composable BoxScope.() -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val allProgress by WatchHistoryStore.episodeProgressFlow.collectAsStateWithLifecycle()
    val progress = remember(allProgress, state.animeId) {
        WatchHistoryStore.progressByEpisode(allProgress, state.animeId)
    }
    var selectedNumber by remember(state.animeId, state.currentEpisode.number) { mutableStateOf<Int?>(null) }
    selectedNumber?.let { number ->
        state.episodes.firstOrNull { it.number == number }?.let { selected ->
            val current = number == state.currentEpisode.number
            EpisodeActionsSheet(
                animeId = state.animeId,
                animeTitle = state.animeTitle,
                number = number,
                title = selected.title,
                progress = progress[number],
                onSetCompleted = { onEpisodeCompletionChange(number, it) },
                onOpenHistory = onOpenHistory,
                onDismiss = { selectedNumber = null },
                onPlayback = if (current) onPlayPauseToggle else ({ onEpisodeSelect(selected) }),
                playing = state.isPlaying.takeIf { current }
            )
        }
    }
    val coroutineScope = rememberCoroutineScope()
    val reducedMotion = LocalReducedMotion.current
    val colorScheme = MaterialTheme.colorScheme

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background)
    ) {
        val metrics = rememberResponsiveMetrics(maxWidth = maxWidth, maxHeight = maxHeight)
        val listBottomPadding = 24.dp

        @Composable
        fun VideoViewport(viewportModifier: Modifier) {
            Box(
                modifier = viewportModifier.background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                videoSurface()

                // Tap to toggle controls, double-tap left/right to seek -10s/+10s
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { onToggleControls() },
                                onDoubleTap = { offset ->
                                    when {
                                        offset.x < size.width * 0.45f -> onDoubleTapLeft()
                                        offset.x > size.width * 0.55f -> onDoubleTapRight()
                                        else -> onPlayPauseToggle()
                                    }
                                }
                            )
                        }
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = state.showControls,
                    enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(200)),
                    exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    VideoControlsOverlay(
                        isPlaying = state.isPlaying,
                        currentPositionMs = state.currentPositionMs,
                        durationMs = state.durationMs,
                        onPlayPauseToggle = onPlayPauseToggle,
                        onRewind10 = onRewind10,
                        onForward10 = onForward10,
                        onSeekTo = onSeekTo,
                        onScrubbingChanged = onScrubbingChanged
                    )
                }

                // Slot for DoubleTapSeekOverlay & SkipSegmentOverlay (AniSkip)
                videoOverlayExtras()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        ) {
            PlayerTopAppBar(
                title = state.animeTitle.ifBlank { "Episode ${state.currentEpisode.number}" },
                metrics = metrics,
                onBack = onBack,
                onCastClick = onCastClick,
                onSettingsClick = onSettingsClick,
                onFullscreenClick = onFullscreenClick,
                watchTogetherActive = watchTogetherActive,
                onWatchTogetherClick = onWatchTogetherClick,
                modifier = Modifier.padding(
                    horizontal = metrics.horizontalPadding,
                    vertical = if (metrics.isShortHeight) 4.dp else 6.dp
                )
            )

            if (metrics.isExpandedTwoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = metrics.horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(bottom = listBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        VideoViewport(
                            viewportModifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(16.dp))
                        )

                        EpisodeHeaderSection(
                            episodeNumber = state.currentEpisode.number,
                            episodeTitle = state.currentEpisode.title,
                            animeTitle = state.animeTitle,
                            rating = state.rating,
                            nextAiringEpisode = state.nextAiringEpisode,
                            nextAiringAtSec = state.nextAiringAtSec,
                            metrics = metrics,
                            onRatingBadgeClick = onRatingBadgeClick
                        )

                        QuickControlChipsRow(
                            qualityLabel = state.currentQualityLabel,
                            subtitleLabel = state.currentSubtitleLabel,
                            speedLabel = "${trimSpeed(state.playbackSpeed)}x",
                            compactSpeedLabel = "${trimSpeed(state.playbackSpeed)}x",
                            metrics = metrics,
                            onQualityClick = onQualityClick,
                            onSubtitlesClick = onSubtitlesClick,
                            onSpeedClick = onSpeedClick,
                            subtitlesActive = state.currentSubtitleLabel != "Off",
                            speedActive = kotlin.math.abs(state.playbackSpeed - 1f) > 0.01f
                        )

                        PrimaryActionButtonsRow(
                            hasNextEpisode = state.hasNextEpisode,
                            metrics = metrics,
                            onEpisodeListClick = {
                                onEpisodeListClick()
                                coroutineScope.launch {
                                    val activeIdx = state.episodes.indexOfFirst { it.number == state.currentEpisode.number }
                                    listState.animateScrollToItem((activeIdx + 1).coerceAtLeast(0))
                                }
                            },
                            onNextEpisodeClick = onNextEpisodeClick
                        )
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "episodes_header") {
                            EpisodesSectionHeader(count = state.episodes.size)
                        }

                        portraitUpcomingCountdownItem(
                            state = state,
                            onCountdownElapsed = onCountdownElapsed
                        )

                        items(
                            items = state.episodes,
                            key = { it.id },
                            contentType = { "episode" }
                        ) { episode ->
                            EpisodeRowCard(
                                episode = episode,
                                animeId = state.animeId,
                                isPlaying = episode.number == state.currentEpisode.number,
                                watched = progress[episode.number]?.isWatched == true,
                                metrics = metrics,
                                onLongClick = { selectedNumber = episode.number },
                                onClick = { onEpisodeSelect(episode) }
                            )
                        }
                    }
                }
            } else {
                VideoViewport(
                    viewportModifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.singleColumnVideoHeight)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = metrics.horizontalPadding,
                            end = metrics.horizontalPadding,
                            top = if (metrics.isShortHeight) 12.dp else 16.dp,
                            bottom = listBottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "header") {
                            EpisodeHeaderSection(
                                episodeNumber = state.currentEpisode.number,
                                episodeTitle = state.currentEpisode.title,
                                animeTitle = state.animeTitle,
                                rating = state.rating,
                                nextAiringEpisode = state.nextAiringEpisode,
                                nextAiringAtSec = state.nextAiringAtSec,
                                metrics = metrics,
                                onRatingBadgeClick = onRatingBadgeClick
                            )
                        }

                        item(key = "quick_chips") {
                            QuickControlChipsRow(
                                qualityLabel = state.currentQualityLabel,
                                subtitleLabel = state.currentSubtitleLabel,
                                speedLabel = "${trimSpeed(state.playbackSpeed)}x",
                                compactSpeedLabel = "${trimSpeed(state.playbackSpeed)}x",
                                metrics = metrics,
                                onQualityClick = onQualityClick,
                                onSubtitlesClick = onSubtitlesClick,
                                onSpeedClick = onSpeedClick,
                                subtitlesActive = state.currentSubtitleLabel != "Off",
                                speedActive = kotlin.math.abs(state.playbackSpeed - 1f) > 0.01f
                            )
                        }

                        item(key = "primary_actions") {
                            PrimaryActionButtonsRow(
                                hasNextEpisode = state.hasNextEpisode,
                                metrics = metrics,
                                onEpisodeListClick = {
                                    onEpisodeListClick()
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(3)
                                    }
                                },
                                onNextEpisodeClick = onNextEpisodeClick
                            )
                        }

                        item(key = "episodes_header") {
                            EpisodesSectionHeader(
                                count = state.episodes.size,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }

                        portraitUpcomingCountdownItem(
                            state = state,
                            onCountdownElapsed = onCountdownElapsed
                        )

                        items(
                            items = state.episodes,
                            key = { it.id },
                            contentType = { "episode" }
                        ) { episode ->
                            EpisodeRowCard(
                                episode = episode,
                                animeId = state.animeId,
                                isPlaying = episode.number == state.currentEpisode.number,
                                watched = progress[episode.number]?.isWatched == true,
                                metrics = metrics,
                                onLongClick = { selectedNumber = episode.number },
                                onClick = { onEpisodeSelect(episode) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.portraitUpcomingCountdownItem(
    state: KanimePlayerUiState,
    onCountdownElapsed: () -> Unit
) {
    val nextEp = state.nextAiringEpisode
    val nextAtSec = state.nextAiringAtSec
    if (nextEp != null && nextAtSec != null) {
        item(key = "player_upcoming_countdown_${nextEp}_${nextAtSec}", contentType = "upcoming_countdown") {
            UpcomingEpisodeCountdownCard(
                episodeNumber = nextEp,
                airingAtSec = nextAtSec,
                animeTitle = state.animeTitle,
                thumbnailUrl = state.nextAiringThumbnailUrl.ifBlank { state.animePosterUrl },
                coverUrl = state.animePosterUrl,
                episodeTitle = state.nextAiringTitle,
                episodeSummary = state.nextAiringSummary,
                totalEpisodes = state.totalEpisodes,
                duration = state.animeDuration,
                studio = state.animeStudio,
                isUpcomingSeries = state.isUpcomingSeries,
                onCountdownElapsed = onCountdownElapsed
            )
        }
    }
}

@Composable
private fun EpisodesSectionHeader(
    count: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Episodes",
            color = MaterialTheme.colorScheme.onBackground,
            fontFamily = GeistFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape
        ) {
            Text(
                text = count.toString(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = GeistFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun PlayerTopAppBar(
    title: String,
    metrics: PlayerResponsiveMetrics,
    onBack: () -> Unit,
    onCastClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onFullscreenClick: () -> Unit,
    watchTogetherActive: Boolean = false,
    onWatchTogetherClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val iconSpacing = if (metrics.isCompactWidth) 2.dp else 4.dp
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KanimeIconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = IconTint.GREEN.color
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontFamily = GeistFontFamily,
            fontSize = if (metrics.isCompactWidth) 15.sp else 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(iconSpacing)) {
            if (onWatchTogetherClick != null) {
                KanimeIconButton(onClick = onWatchTogetherClick) {
                    Icon(
                        imageVector = Icons.Rounded.Group,
                        contentDescription = stringResource(R.string.watch_together_title),
                        tint = if (watchTogetherActive) IconTint.GREEN.color else IconTint.ROSE.color
                    )
                }
            }
            KanimeIconButton(onClick = onCastClick) {
                Icon(
                    imageVector = Icons.Rounded.Cast,
                    contentDescription = "Cast",
                    tint = IconTint.BLUE.color
                )
            }
            KanimeIconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = IconTint.INDIGO.color
                )
            }
            KanimeIconButton(onClick = onFullscreenClick) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "Fullscreen",
                    tint = IconTint.GREEN.color
                )
            }
        }
    }
}

@Composable
private fun VideoControlsOverlay(
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onPlayPauseToggle: () -> Unit,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    DisposableEffect(Unit) {
        onDispose { latestOnScrubbingChanged(false) }
    }
    val liveProgress = (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayedProgress = if (isScrubbing) scrubFraction else liveProgress
    val displayedPositionMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else currentPositionMs

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
    ) {
        val isCompactBox = maxHeight < 195.dp || maxWidth < 340.dp
        val playCircleSize = if (isCompactBox) 52.dp else 64.dp
        val playIconSize = if (isCompactBox) 28.dp else 34.dp
        val seekIconSize = if (isCompactBox) 26.dp else 32.dp
        val transportSpacing = if (isCompactBox) 24.dp else 38.dp

        // Center transport controls
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = if (isCompactBox) 18.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(transportSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KanimeIconButton(onClick = onRewind10) {
                Icon(
                    imageVector = Icons.Rounded.Replay10,
                    contentDescription = "Rewind 10 seconds",
                    tint = IconTint.AMBER.onVideo,
                    modifier = Modifier.size(seekIconSize)
                )
            }

            Surface(
                onClick = onPlayPauseToggle,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(playCircleSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = IconTint.GREEN.color,
                        modifier = Modifier.size(playIconSize)
                    )
                }
            }

            KanimeIconButton(onClick = onForward10) {
                Icon(
                    imageVector = Icons.Rounded.Forward10,
                    contentDescription = "Forward 10 seconds",
                    tint = IconTint.AMBER.onVideo,
                    modifier = Modifier.size(seekIconSize)
                )
            }
        }

        // Bottom timeline scrubber
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = if (isCompactBox) 10.dp else 14.dp, vertical = if (isCompactBox) 2.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatPlaybackTime(displayedPositionMs),
                color = Color.White,
                fontFamily = GeistFontFamily,
                fontSize = if (isCompactBox) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium
            )

            KanimeSlider(
                value = displayedProgress,
                onValueChange = { fraction ->
                    if (!isScrubbing) latestOnScrubbingChanged(true)
                    isScrubbing = true
                    scrubFraction = fraction
                },
                onValueChangeFinished = {
                    isScrubbing = false
                    latestOnScrubbingChanged(false)
                    onSeekTo((scrubFraction * safeDuration).toLong())
                },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                )
            )

            Text(
                text = formatPlaybackTime(durationMs),
                color = Color.White,
                fontFamily = GeistFontFamily,
                fontSize = if (isCompactBox) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun EpisodeHeaderSection(
    episodeNumber: Int,
    episodeTitle: String,
    animeTitle: String,
    rating: String,
    nextAiringEpisode: Int?,
    nextAiringAtSec: Long?,
    metrics: PlayerResponsiveMetrics,
    onRatingBadgeClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = formatPortraitEpisodeHeading(episodeNumber, episodeTitle),
                color = MaterialTheme.colorScheme.onBackground,
                fontFamily = GeistFontFamily,
                fontSize = metrics.titleFontSize,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = animeTitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = GeistFontFamily,
                fontSize = if (metrics.isCompactWidth) 13.sp else 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (nextAiringEpisode != null && nextAiringAtSec != null) {
                Spacer(modifier = Modifier.height(6.dp))
                EpisodeCountdownChip(
                    episodeNumber = nextAiringEpisode,
                    airingAtSec = nextAiringAtSec
                )
            }
        }

        if (rating.isNotBlank()) {
            Surface(
                onClick = onRatingBadgeClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (metrics.isCompactWidth) 9.dp else 11.dp,
                        vertical = 6.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = IconTint.AMBER.color,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = rating,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompactWidth) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickControlChipsRow(
    qualityLabel: String,
    subtitleLabel: String,
    speedLabel: String,
    compactSpeedLabel: String,
    metrics: PlayerResponsiveMetrics,
    onQualityClick: () -> Unit,
    onSubtitlesClick: () -> Unit,
    onSpeedClick: () -> Unit,
    subtitlesActive: Boolean = false,
    speedActive: Boolean = false
) {
    val compact = metrics.isCompactWidth
    // FlowRow instead of "weighted row OR hidden horizontal scroll": chips share the line equally
    // when they fit, and wrap onto a second line (all visible, nothing clipped) on narrow windows,
    // split-screen, or large system fonts.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ControlDropdownChip(
            icon = Icons.Rounded.Hd,
            label = qualityLabel,
            onClick = onQualityClick,
            compact = compact,
            active = true,
            modifier = Modifier.weight(1f)
        )
        ControlDropdownChip(
            icon = Icons.Rounded.ClosedCaption,
            label = subtitleLabel,
            onClick = onSubtitlesClick,
            compact = compact,
            active = subtitlesActive,
            modifier = Modifier.weight(1.08f)
        )
        ControlDropdownChip(
            icon = Icons.Rounded.Speed,
            label = if (compact) compactSpeedLabel else speedLabel,
            onClick = onSpeedClick,
            compact = compact,
            active = speedActive,
            modifier = Modifier.weight(1.12f)
        )
    }
}

@Composable
private fun ControlDropdownChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    active: Boolean = false
) {
    KanimeControlChip(
        icon = icon,
        label = label,
        onClick = onClick,
        modifier = modifier,
        compact = compact,
        active = active
    )
}

@Composable
private fun PrimaryActionButtonsRow(
    hasNextEpisode: Boolean,
    metrics: PlayerResponsiveMetrics,
    onEpisodeListClick: () -> Unit,
    onNextEpisodeClick: () -> Unit
) {
    val buttonSpacing = if (metrics.isCompactWidth) 8.dp else 12.dp
    val horizontalPadding = if (metrics.isCompactWidth) 12.dp else 16.dp
    val contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 8.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(buttonSpacing)
    ) {
        KanimeFilledButton(
            onClick = onEpisodeListClick,
            modifier = Modifier.weight(1f),
            contentPadding = contentPadding
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = null,
                tint = IconTint.onPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Episodes",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        KanimeTonalButton(
            onClick = onNextEpisodeClick,
            enabled = hasNextEpisode,
            modifier = Modifier.weight(1f),
            contentPadding = contentPadding
        ) {
            Icon(
                imageVector = Icons.Rounded.FastForward,
                contentDescription = null,
                tint = if (hasNextEpisode) IconTint.AMBER.color else LocalContentColor.current,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Next",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EpisodeRowCard(
    episode: PlayerEpisodeUiItem,
    animeId: String,
    isPlaying: Boolean,
    watched: Boolean,
    metrics: PlayerResponsiveMetrics,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(16.dp)
    val thumbRequest = rememberBoundedImageRequest(
        url = episode.thumbnailUrl,
        widthDp = metrics.episodeThumbWidth,
        heightDp = metrics.episodeThumbHeight
    )

    val metaLine = episode.durationLabel.trim()

    Surface(
        modifier = Modifier.fillMaxWidth().christmasCardFrame(cardShape),
        shape = cardShape,
        color = if (isPlaying) colorScheme.primaryContainer else colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClickLabel = stringResource(R.string.episode_actions),
                    onLongClick = onLongClick
                )
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(metrics.episodeThumbWidth, metrics.episodeThumbHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (episode.hidden) {
                    RevealEpisodeButton(animeId, episode.number)
                } else {
                    AsyncImage(
                        model = thumbRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (watched) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.episode_watched),
                        tint = IconTint.GREEN.on(colorScheme.surfaceContainerHigh),
                        modifier = Modifier.size(32.dp)
                            .background(colorScheme.surfaceContainerHigh, CircleShape)
                            .padding(6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(if (metrics.isCompactWidth) 10.dp else 12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(if (episode.hidden) R.string.episode_number else R.string.episode_label, episode.number),
                    color = if (isPlaying) colorScheme.onPrimaryContainer else colorScheme.primary,
                    fontFamily = GeistFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!episode.hidden) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = episode.title.ifBlank { "Episode ${episode.number}" },
                        color = if (isPlaying) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                        fontFamily = GeistFontFamily,
                        fontSize = if (metrics.isCompactWidth) 13.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (metaLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = metaLine,
                        color = if (isPlaying) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant,
                        fontFamily = GeistFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                modifier = Modifier.size(metrics.episodePlayButtonSize),
                shape = CircleShape,
                color = if (isPlaying) colorScheme.primary else colorScheme.surfaceContainerHigh,
                contentColor = if (isPlaying) colorScheme.onPrimary else colorScheme.onSurface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play episode ${episode.number}",
                        tint = if (isPlaying) IconTint.onPrimary else IconTint.CORAL.color,
                        modifier = Modifier.size(if (metrics.isCompactWidth) 18.dp else 20.dp)
                    )
                }
            }
        }
    }
}

private fun formatPortraitEpisodeHeading(episodeNumber: Int, rawTitle: String): String {
    val trimmed = rawTitle.trim()
    val isRedundant = trimmed.isBlank() ||
        trimmed.equals("Episode $episodeNumber", ignoreCase = true) ||
        trimmed.equals("Episode 0$episodeNumber", ignoreCase = true) ||
        trimmed.equals("Ep $episodeNumber", ignoreCase = true)
    return if (isRedundant) "Episode $episodeNumber" else "Ep $episodeNumber • $trimmed"
}

private fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}

private fun trimSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "%.1f".format(speed) else speed.toString()
}
