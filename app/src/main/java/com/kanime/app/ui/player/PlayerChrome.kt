package com.kanime.app.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.ui.theme.ChristmasSeekBuffered
import com.kanime.app.ui.theme.ChristmasSeekGradientEnd
import com.kanime.app.ui.theme.ChristmasSeekGradientStart
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalChristmasTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.liquidHudGlass
import java.util.Locale
import kotlin.math.abs

enum class PlaybackHold { FORWARD, REWIND }

internal fun rewindPosition(startMs: Long, elapsedMs: Long): Long =
    (startMs - 2L * elapsedMs.coerceAtLeast(0L)).coerceAtLeast(0L)

/** Shared physical left/right zones for inline, portrait and fullscreen playback. */
@Composable
internal fun Modifier.playerTapGestures(
    onTap: () -> Unit,
    onDoubleTapLeft: () -> Unit,
    onDoubleTapRight: () -> Unit,
    onPlayPauseToggle: () -> Unit,
    onSpeedLongPress: (PlaybackHold?) -> Unit,
    playbackGesturesEnabled: Boolean = true
): Modifier {
    val tap by rememberUpdatedState(onTap)
    val seekBack by rememberUpdatedState(onDoubleTapLeft)
    val seekForward by rememberUpdatedState(onDoubleTapRight)
    val toggle by rememberUpdatedState(onPlayPauseToggle)
    val changeSpeed by rememberUpdatedState(onSpeedLongPress)
    return pointerInput(playbackGesturesEnabled) {
        var holding = false
        fun releaseHold() {
            if (holding) {
                holding = false
                changeSpeed(null)
            }
        }
        try {
            detectTapGestures(
                onPress = {
                    try {
                        tryAwaitRelease()
                    } finally {
                        releaseHold()
                    }
                },
                onTap = { tap() },
                onLongPress = { offset ->
                    if (playbackGesturesEnabled) {
                        val direction = when {
                            offset.x < size.width * 0.45f -> PlaybackHold.REWIND
                            offset.x > size.width * 0.55f -> PlaybackHold.FORWARD
                            else -> null
                        }
                        if (direction != null) {
                            holding = true
                            changeSpeed(direction)
                        }
                    }
                },
                onDoubleTap = { offset ->
                    if (playbackGesturesEnabled) {
                        when {
                            offset.x < size.width * 0.45f -> seekBack()
                            offset.x > size.width * 0.55f -> seekForward()
                            else -> toggle()
                        }
                    }
                }
            )
        } finally {
            releaseHold()
        }
    }
}

/**
 * Soft top + bottom gradient scrims for the player HUD. Replaces the old flat 40% black wash so the
 * video stays visible in the middle while the glass controls keep their contrast at the edges.
 */
@Composable
fun PlayerScrims(
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    val scrim = MaterialTheme.colorScheme.scrim
    val strength = if (locked) 0.08f else 1f
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to scrim.copy(alpha = 0.70f * strength),
                            0.28f to scrim.copy(alpha = 0.12f * strength),
                            0.50f to Color.Transparent,
                            0.66f to scrim.copy(alpha = 0.10f * strength),
                            1.00f to scrim.copy(alpha = 0.82f * strength)
                        )
                    )
                )
            }
    )
}

/**
 * Round icon button for the HUD. Sits flat on glass (no extra container) and gets a soft primary
 * tint when [active]. Always at least 44dp wide for comfortable touch.
 */
@Composable
fun PlayerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    active: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null
) {
    val scheme = MaterialTheme.colorScheme
    val liquid = LocalLiquidGlass.current
    val targetTint = when {
        !enabled -> if (liquid) Color.White.copy(alpha = 0.34f) else scheme.onSurface.copy(alpha = 0.32f)
        tint != null -> tint
        active -> IconTint.GREEN.onVideo
        else -> IconTint.BLUE.onVideo
    }
    // Liquid Glass paints its own glass (and active spectrum) behind the button instead.
    val targetBg = if (active && enabled && !liquid) scheme.primary.copy(alpha = 0.22f) else Color.Transparent
    val resolvedTint by animateColorAsState(targetTint, label = "PlayerIconTint")
    val background by animateColorAsState(targetBg, label = "PlayerIconBg")

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.88f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "PlayerIconPress"
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidHudGlass(CircleShape, highlighted = active && enabled)
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = resolvedTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

private val SeekInset = 2.dp
private val SeekTrackCenter = 16.dp

private fun seekFraction(x: Float, width: Int, inset: Float): Float =
    ((x - inset) / (width - 2f * inset).coerceAtLeast(1f)).coerceIn(0f, 1f)

/** Shared timeline. The preview follows the finger, but playback seeks only on release. */
@Composable
fun PlayerSeekBar(
    positionProvider: () -> Long,
    durationProvider: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    segments: List<LongRange> = emptyList(),
    bufferedProvider: () -> Long = { 0L },
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val duration = durationProvider().coerceAtLeast(0L)
    val position = positionProvider().coerceIn(0L, duration)
    val buffered = bufferedProvider().coerceIn(0L, duration)
    var scrub by remember { mutableStateOf<Float?>(null) }
    var showRemaining by remember { mutableStateOf(false) }
    val active = scrub != null
    val haptic = LocalHapticFeedback.current
    val latestDuration by rememberUpdatedState(duration)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    DisposableEffect(Unit) {
        onDispose { if (scrub != null) latestOnScrubbingChanged(false) }
    }

    val fraction = scrub ?: (position.toFloat() / duration.coerceAtLeast(1L))
    val shownMs = scrub?.let { (it * duration).toLong() } ?: position
    val deltaMs = shownMs - position
    val elapsedText = remember(shownMs / 1000L) { formatPlayerTime(shownMs) }
    val scheme = MaterialTheme.colorScheme
    val accent = if (scheme.surface.luminance() < 0.5f) scheme.primary else scheme.inversePrimary
    val timeStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val description = stringResource(R.string.player_seek_bar)
    val rightText = when {
        active -> (if (deltaMs >= 0L) "+" else "\u2212") + formatPlayerTime(abs(deltaMs))
        showRemaining -> "\u2212" + formatPlayerTime((duration - shownMs).coerceAtLeast(0L))
        else -> remember(duration) { formatPlayerTime(duration) }
    }

    val progressState = rememberUpdatedState(fraction)
    val bufferState = rememberUpdatedState(buffered.toFloat() / duration.coerceAtLeast(1L))
    val christmas = LocalChristmasTheme.current
    val track = remember(duration, segments, accent, christmas, active) {
        Modifier.timelineTrack(progressState, bufferState, duration, segments, accent, christmas, active)
    }

    // Keep media time left-to-right, including the labels and gesture coordinates.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Box(
                Modifier
                    .matchParentSize()
                    .semantics {
                        contentDescription = description
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                        setProgress { target ->
                            if (duration <= 0L || !target.isFinite()) return@setProgress false
                            latestOnSeek((target.coerceIn(0f, 1f) * duration).toLong())
                            true
                        }
                    }
                    .pointerInput(duration > 0L) {
                        if (latestDuration == 0L) return@pointerInput
                        val inset = SeekInset.toPx()
                        detectTapGestures { offset ->
                            latestOnSeek((seekFraction(offset.x, size.width, inset) * latestDuration).toLong())
                        }
                    }
                    .pointerInput(duration > 0L) {
                        if (latestDuration == 0L) return@pointerInput
                        val inset = SeekInset.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnScrubbingChanged(true)
                                scrub = seekFraction(offset.x, size.width, inset)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                scrub = seekFraction(change.position.x, size.width, inset)
                            },
                            onDragEnd = {
                                scrub?.let { latestOnSeek((it * latestDuration).toLong()) }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scrub = null
                                latestOnScrubbingChanged(false)
                            },
                            onDragCancel = {
                                scrub = null
                                latestOnScrubbingChanged(false)
                            }
                        )
                    }
                    .then(track)
            )
            Row(
                Modifier.fillMaxWidth().padding(top = SeekTrackCenter * 2),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = elapsedText,
                    style = timeStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) accent else Color.White,
                    maxLines = 1
                )
                Text(
                    text = rightText,
                    style = timeStyle,
                    color = if (active) accent else Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .clickable(enabled = !active, role = Role.Button) { showRemaining = !showRemaining }
                )
            }
        }
    }
}

/** Cache a full-width wave and reveal the played portion without a frame loop or a new path per tick. */
private fun Modifier.timelineTrack(
    progress: State<Float>,
    buffered: State<Float>,
    duration: Long,
    segments: List<LongRange>,
    accent: Color,
    christmas: Boolean,
    scrubbing: Boolean
) = drawWithCache {
    val inset = SeekInset.toPx()
    val end = size.width - inset
    val width = (end - inset).coerceAtLeast(0f)
    val y = SeekTrackCenter.toPx()
    val stroke = 4.dp.toPx()
    val gap = 7.dp.toPx()
    val halfWave = 11.dp.toPx()
    val wave = Path().apply {
        moveTo(inset, y)
        var x = inset
        var offset = 2.5.dp.toPx()
        while (x < end) {
            cubicTo(x + halfWave / 3f, y + offset, x + halfWave * 2f / 3f, y + offset, x + halfWave, y)
            x += halfWave
            offset = -offset
        }
    }
    val waveStroke = Stroke(width = stroke, cap = StrokeCap.Round)
    val played = if (christmas) {
        Brush.horizontalGradient(listOf(ChristmasSeekGradientStart, ChristmasSeekGradientEnd))
    } else SolidColor(accent)
    val thumbColor = if (christmas) ChristmasSeekGradientEnd else accent
    val bufferColor = if (christmas) ChristmasSeekBuffered else accent.copy(alpha = 0.48f)

    onDrawBehind {
        if (width <= 0f) return@onDrawBehind
        val thumb = inset + width * progress.value
        if (thumb - gap > inset) {
            clipRect(right = thumb - gap) {
                drawPath(wave, played, style = waveStroke)
            }
        }
        val remaining = thumb + gap
        if (remaining < end) {
            drawLine(accent.copy(alpha = 0.24f), Offset(remaining, y), Offset(end, y), stroke, StrokeCap.Round)
            val bufferEnd = inset + width * buffered.value
            if (bufferEnd > remaining) {
                drawLine(bufferColor, Offset(remaining, y), Offset(bufferEnd, y), stroke, StrokeCap.Round)
            }
            if (duration > 0) {
                segments.forEach { segment ->
                    val start = (inset + width * (segment.first.toFloat() / duration)).coerceAtLeast(remaining)
                    val stop = (inset + width * (segment.last.toFloat() / duration)).coerceAtMost(end)
                    if (stop > start) {
                        drawLine(Color.White.copy(alpha = 0.7f), Offset(start, y), Offset(stop, y), stroke)
                    }
                }
            }
            drawCircle(thumbColor, 1.5.dp.toPx(), Offset(end, y))
        }
        val height = if (scrubbing) 30.dp.toPx() else 26.dp.toPx()
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(thumb - inset, y - height / 2f),
            size = Size(stroke, height),
            cornerRadius = CornerRadius(inset)
        )
    }
}

/** 05:07 for short videos, 1:05:07 once past an hour. */
fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
