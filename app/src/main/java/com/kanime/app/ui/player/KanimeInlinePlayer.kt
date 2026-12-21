package com.kanime.app.ui.player

import com.kanime.app.ui.theme.liquidControlBackground
import com.kanime.app.ui.theme.liquidPanelGlass
import com.kanime.app.ui.theme.liquidControlColor
import com.kanime.app.ui.theme.GlassTone
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanime.app.R
import com.kanime.app.ui.components.EpisodeCountdownChip
import com.kanime.app.ui.components.chipRowScroll
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.PillShape

/**
 * Slots supplied by [com.kanime.app.ui.screens.PlayerSessionHost] to [com.kanime.app.ui.screens.DetailScreen]
 * so playback stays docked inside the details view until the user explicitly requests fullscreen.
 */
@Immutable
class InlinePlayerSlots(
    val playingEpisodeNumber: Int,
    val pauseForReading: () -> Unit = {},
    val viewport: @Composable (Modifier) -> Unit,
    val controlsBar: @Composable () -> Unit
)

sealed interface InlinePlayerStatus {
    data class Loading(val message: String, val pluginLabel: String) : InlinePlayerStatus
    data class Error(val message: String, val hasServers: Boolean) : InlinePlayerStatus
    data object Ready : InlinePlayerStatus
}

@Immutable
data class InlinePlayerUiState(
    val episodeNumber: Int,
    val episodeHeading: String,
    val animeTitle: String,
    val isPlaying: Boolean,
    val showControls: Boolean,
    val currentPositionMs: Long,
    val durationMs: Long,
    val bufferedPositionMs: Long = 0L,
    val seekSegments: List<LongRange> = emptyList(),
    val qualityLabel: String = "Quality",
    val subtitleLabel: String = "Subtitles",
    val audioLabel: String = "Japanese",
    val enhanceLabel: String = "Enhance",
    val isVideoEnhanced: Boolean = false,
    val subtitlesEnabled: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val hasPreviousEpisode: Boolean = false,
    val hasNextEpisode: Boolean = false,
    val nextAiringEpisode: Int? = null,
    val nextAiringAtSec: Long? = null,
    val status: InlinePlayerStatus = InlinePlayerStatus.Ready
)

@Composable
fun InlinePlayerViewport(
    state: InlinePlayerUiState,
    dynamicColor: Boolean,
    videoSurface: @Composable BoxScope.() -> Unit,
    onCloseClick: () -> Unit,
    onFullscreenClick: () -> Unit,
    onPipClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onToggleControls: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onRewind10: () -> Unit,
    onForward10: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryClick: () -> Unit,
    onSwitchSourceClick: () -> Unit,
    onServersClick: () -> Unit,
    modifier: Modifier = Modifier,
    onScrubbingChanged: (Boolean) -> Unit = {},
    videoOverlayExtras: @Composable BoxScope.() -> Unit = {}
) {
    val reducedMotion = LocalReducedMotion.current

    // Keep the video viewport itself in dark media colors regardless of the surrounding DetailScreen theme.
    KAnimeTheme(
        darkTheme = true,
        dynamicColor = dynamicColor,
        updateSystemBars = false,
        animateTransition = false
    ) {
        Box(
            modifier = modifier.background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            when (val status = state.status) {
                is InlinePlayerStatus.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 36.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.8.dp,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = state.episodeHeading,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = status.message,
                            color = Color.White.copy(alpha = 0.74f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 300.dp)
                        )
                        if (status.pluginLabel.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                shape = PillShape
                            ) {
                                Text(
                                    text = status.pluginLabel,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    InlineTopChromeRow(
                        onCloseClick = onCloseClick,
                        onFullscreenClick = onFullscreenClick,
                        showFullscreenInTop = true,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }

                is InlinePlayerStatus.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 36.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_unavailable),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = status.message,
                            color = Color.White.copy(alpha = 0.74f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 320.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.chipRowScroll(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InlineErrorActionChip(
                                icon = Icons.Rounded.Refresh,
                                label = stringResource(R.string.player_retry),
                                primary = false,
                                onClick = onRetryClick
                            )
                            InlineErrorActionChip(
                                icon = Icons.Rounded.SwapHoriz,
                                label = stringResource(R.string.action_switch_source),
                                primary = true,
                                onClick = onSwitchSourceClick
                            )
                            if (status.hasServers) {
                                InlineErrorActionChip(
                                    icon = Icons.Rounded.Dns,
                                    label = stringResource(R.string.player_servers),
                                    primary = false,
                                    onClick = onServersClick
                                )
                            }
                        }
                    }

                    InlineTopChromeRow(
                        onCloseClick = onCloseClick,
                        onFullscreenClick = onFullscreenClick,
                        showFullscreenInTop = false,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }

                InlinePlayerStatus.Ready -> {
                    videoSurface()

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

                    AnimatedVisibility(
                        visible = state.showControls,
                        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(180)),
                        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(150)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PlayerScrims()

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlayerIconButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.player_close),
                                    tint = IconTint.CORAL.onVideo,
                                    size = 40.dp,
                                    iconSize = 20.dp,
                                    onClick = onCloseClick
                                )
                                Text(
                                    text = state.episodeHeading,
                                    color = Color.White.copy(alpha = 0.92f),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 4.dp)
                                )
                                PlayerIconButton(
                                    icon = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = stringResource(R.string.player_pip),
                                    tint = IconTint.BLUE.onVideo,
                                    size = 40.dp,
                                    iconSize = 19.dp,
                                    onClick = onPipClick
                                )
                                PlayerIconButton(
                                    icon = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.settings_title),
                                    tint = IconTint.INDIGO.onVideo,
                                    size = 40.dp,
                                    iconSize = 20.dp,
                                    onClick = onSettingsClick
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(26.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlayerIconButton(
                                    icon = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.player_rewind),
                                    tint = IconTint.AMBER.onVideo,
                                    size = 44.dp,
                                    iconSize = 26.dp,
                                    onClick = onRewind10
                                )

                                Surface(
                                    onClick = onPlayPauseToggle,
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.56f),
                                    contentColor = Color.White,
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = stringResource(
                                                if (state.isPlaying) R.string.action_pause else R.string.action_play
                                            ),
                                            tint = IconTint.GREEN.onVideo,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }

                                PlayerIconButton(
                                    icon = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.player_forward),
                                    tint = IconTint.AMBER.onVideo,
                                    size = 44.dp,
                                    iconSize = 26.dp,
                                    onClick = onForward10
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                PlayerSeekBar(
                                    positionProvider = { state.currentPositionMs },
                                    durationProvider = { state.durationMs },
                                    bufferedProvider = { state.bufferedPositionMs },
                                    segments = state.seekSegments,
                                    onSeek = onSeekTo,
                                    onScrubbingChanged = onScrubbingChanged,
                                    modifier = Modifier.weight(1f)
                                )
                                PlayerIconButton(
                                    icon = Icons.Rounded.Fullscreen,
                                    contentDescription = stringResource(R.string.player_fullscreen),
                                    tint = IconTint.GREEN.onVideo,
                                    size = 40.dp,
                                    iconSize = 22.dp,
                                    onClick = onFullscreenClick
                                )
                            }
                        }
                    }

                    videoOverlayExtras()
                }
            }
        }
    }
}

@Composable
private fun InlineTopChromeRow(
    onCloseClick: () -> Unit,
    onFullscreenClick: () -> Unit,
    showFullscreenInTop: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.player_close),
            tint = IconTint.CORAL.onVideo,
            size = 40.dp,
            iconSize = 20.dp,
            onClick = onCloseClick
        )
        if (showFullscreenInTop) {
            PlayerIconButton(
                icon = Icons.Rounded.Fullscreen,
                contentDescription = stringResource(R.string.player_fullscreen),
                tint = IconTint.GREEN.onVideo,
                size = 40.dp,
                iconSize = 22.dp,
                onClick = onFullscreenClick
            )
        }
    }
}

@Composable
private fun InlineErrorActionChip(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val bg = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = bg,
        contentColor = fg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) IconTint.onPrimary else IconTint.TEAL.color,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun InlinePlayerControlsBar(
    state: InlinePlayerUiState,
    onQualityClick: () -> Unit,
    onSubtitlesClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onEnhanceClick: () -> Unit,
    onPreviousEpisodeClick: () -> Unit,
    onNextEpisodeClick: () -> Unit,
    modifier: Modifier = Modifier,
    watchTogetherActive: Boolean = false,
    onWatchTogetherClick: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = liquidControlColor(colorScheme.primaryContainer),
                shape = PillShape,
                modifier = Modifier.liquidPanelGlass(PillShape, GlassTone.Strong)
            ) {
                Text(
                    text = stringResource(R.string.episode_playing),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = state.episodeHeading,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (state.nextAiringEpisode != null && state.nextAiringAtSec != null) {
                EpisodeCountdownChip(
                    episodeNumber = state.nextAiringEpisode,
                    airingAtSec = state.nextAiringAtSec
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .chipRowScroll(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InlineControlPill(
                icon = Icons.Rounded.Hd,
                label = state.qualityLabel,
                onClick = onQualityClick
            )
            InlineControlPill(
                icon = Icons.Rounded.ClosedCaption,
                label = state.subtitleLabel,
                active = state.subtitlesEnabled,
                onClick = onSubtitlesClick
            )
            InlineControlPill(
                icon = Icons.Rounded.Headphones,
                label = state.audioLabel,
                onClick = onAudioClick
            )
            InlineControlPill(
                icon = Icons.Rounded.Speed,
                label = "${trimInlineSpeed(state.playbackSpeed)}x",
                active = kotlin.math.abs(state.playbackSpeed - 1.0f) > 0.01f,
                onClick = onSpeedClick
            )
            InlineControlPill(
                icon = Icons.Rounded.AutoAwesome,
                label = state.enhanceLabel,
                active = state.isVideoEnhanced,
                onClick = onEnhanceClick
            )
            if (onWatchTogetherClick != null) {
                InlineControlPill(
                    icon = Icons.Rounded.Group,
                    label = stringResource(R.string.watch_together_title),
                    active = watchTogetherActive,
                    onClick = onWatchTogetherClick
                )
            }
            if (state.hasPreviousEpisode) {
                InlineControlPill(
                    icon = Icons.Rounded.SkipPrevious,
                    label = stringResource(R.string.player_previous),
                    onClick = onPreviousEpisodeClick
                )
            }
            InlineControlPill(
                icon = Icons.Rounded.SkipNext,
                label = stringResource(R.string.player_next),
                enabled = state.hasNextEpisode,
                onClick = onNextEpisodeClick
            )
        }
    }
}

@Composable
private fun InlineControlPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
    enabled: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when {
        !enabled -> colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
        active -> colorScheme.secondaryContainer
        else -> colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        !enabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        active -> colorScheme.onSecondaryContainer
        else -> colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .liquidControlBackground(
                RoundedCornerShape(50),
                if (active && enabled) GlassTone.Strong else GlassTone.Normal,
                containerColor
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> contentColor
                active -> IconTint.GREEN.color
                else -> IconTint.BLUE.color
            },
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 168.dp)
        )
    }
}

private fun trimInlineSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "%.1f".format(speed) else speed.toString()
}
