package com.kanime.app.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.download.computeDownloadFraction
import com.kanime.app.data.download.formatDownloadBytes
import com.kanime.app.data.model.Episode
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest

private val EPISODE_MINUTES_REGEX = Regex("^(\\d+)\\s*m(in)?$", RegexOption.IGNORE_CASE)

/**
 * Minimalist Material 3 episode row card with bounded Coil decoding,
 * runtime/progress badges, and spoiler-free masking support.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpisodeCard(
    episode: Episode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: EpisodeProgress? = null,
    animeId: String = "",
    isPlaying: Boolean = false,
    download: Download? = null,
    isDownloadPending: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val hidden = LocalEpisodeSpoilers.current.hides(animeId, episode.episodeNumber)
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val windowSize = LocalWindowSizeClass.current
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 0.985f else 1f,
        animationSpec = KanimeMotion.pressSpring(),
        label = "EpisodeCardScale"
    )

    val isWatched = progress?.isWatched == true
    val inProgress = progress != null && progress.isInProgress
    val minutesLeft = if (progress != null && inProgress) {
        (progress.remainingMs / 60_000L).toInt().coerceAtLeast(1)
    } else {
        0
    }

    // "24m" -> "24:00"
    val durationBadge = remember(episode.duration) {
        val raw = episode.duration.trim()
        val mins = EPISODE_MINUTES_REGEX.find(raw)?.groupValues?.get(1)
        when {
            raw.isBlank() -> null
            mins != null -> "$mins:00"
            else -> raw
        }
    }

    val playBadgeBg = if (isDark) {
        colorScheme.surfaceContainerLowest.copy(alpha = 0.84f)
    } else {
        colorScheme.inverseSurface.copy(alpha = 0.82f)
    }
    val playBadgeFg = if (isDark) colorScheme.onSurface else colorScheme.inverseOnSurface
    val thumbWidth = if (windowSize.isCompactWidth) 108.dp else 124.dp

    val dlState = download?.state
    val isDlActive = isDownloadPending ||
        dlState == Download.STATE_DOWNLOADING ||
        dlState == Download.STATE_QUEUED ||
        dlState == Download.STATE_RESTARTING
    val dlFraction = if (download != null) {
        computeDownloadFraction(
            percentDownloaded = download.percentDownloaded,
            bytesDownloaded = download.bytesDownloaded,
            contentLength = download.contentLength,
        )
    } else {
        null
    }
    val animatedDlProgress by animateFloatAsState(
        targetValue = dlFraction ?: 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 250),
        label = "EpisodeCardDownloadProgress",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colorScheme.primary),
                role = Role.Button,
                onClick = onClick
            )
            .christmasCardFrame(MaterialTheme.shapes.medium),
        shape = MaterialTheme.shapes.medium,
        color = if (isPlaying) colorScheme.primaryContainer else colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(KanimeSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(thumbWidth)
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.small)
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                if (hidden) {
                    RevealEpisodeButton(animeId, episode.episodeNumber, Modifier.align(Alignment.Center))
                } else {
                    AsyncImage(
                        model = rememberBoundedImageRequest(episode.thumbnail, widthDp = thumbWidth, heightDp = 70.dp),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }

                if (isWatched) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colorScheme.scrim.copy(alpha = 0.50f))
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primaryContainer.copy(alpha = 0.94f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.episode_watched),
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (durationBadge != null && !hidden) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(start = 6.dp, end = 6.dp, bottom = if (inProgress) 8.dp else 6.dp)
                            .clip(PillShape)
                            .background(playBadgeBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = durationBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = playBadgeFg
                        )
                    }
                }

                if (progress != null && progress.isInProgress) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(colorScheme.scrim.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress.fraction.coerceIn(0f, 1f))
                                .background(colorScheme.primary)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(KanimeSpacing.md))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                FlowRow(
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(if (hidden) R.string.episode_number else R.string.episode_label, episode.episodeNumber),
                        style = if (hidden) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                        color = if (isPlaying) colorScheme.onPrimaryContainer else colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isPlaying) {
                        Surface(
                            color = colorScheme.primary,
                            shape = PillShape
                        ) {
                            Text(
                                text = stringResource(R.string.episode_playing),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (inProgress) {
                        Text(
                            text = stringResource(R.string.episode_minutes_left, minutesLeft),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPlaying) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant
                        )
                    }
                    val dlStatusPill: Pair<String, Boolean>? = when {
                        dlState == Download.STATE_DOWNLOADING -> {
                            val pct = dlFraction?.let { "${(it * 100f).toInt().coerceIn(0, 100)}%" }
                            val size = download.bytesDownloaded.takeIf { it > 0L }?.let { formatDownloadBytes(it) }
                            val label = listOfNotNull(pct, size).joinToString(" · ").ifBlank { "Downloading…" }
                            label to false
                        }
                        dlState == Download.STATE_RESTARTING -> "Resuming…" to false
                        dlState == Download.STATE_QUEUED -> {
                            val pct = dlFraction?.takeIf { it >= 0.01f }?.let { " ${(it * 100f).toInt()}%" }.orEmpty()
                            "Queued$pct" to false
                        }
                        isDownloadPending -> "Preparing…" to false
                        dlState == Download.STATE_FAILED -> "Failed" to true
                        dlState == Download.STATE_STOPPED -> {
                            val pct = dlFraction?.takeIf { it >= 0.01f }?.let { " ${(it * 100f).toInt()}%" }.orEmpty()
                            "Paused$pct" to false
                        }
                        else -> null
                    }
                    if (dlStatusPill != null) {
                        val (pillText, isErr) = dlStatusPill
                        Surface(
                            color = if (isErr) colorScheme.errorContainer else colorScheme.primaryContainer.copy(alpha = 0.72f),
                            shape = PillShape
                        ) {
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = if (isErr) colorScheme.onErrorContainer else colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!hidden && episode.isFiller) {
                        Surface(
                            color = colorScheme.tertiaryContainer,
                            shape = PillShape
                        ) {
                            Text(
                                text = stringResource(R.string.badge_filler),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!hidden && episode.isRecap) {
                        Surface(
                            color = colorScheme.secondaryContainer,
                            shape = PillShape
                        ) {
                            Text(
                                text = stringResource(R.string.badge_recap),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                if (!hidden) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            isPlaying -> colorScheme.onPrimaryContainer
                            isWatched -> colorScheme.onSurfaceVariant
                            else -> colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!episode.summary.isNullOrBlank()) {
                        Text(
                            text = episode.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isPlaying) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (trailingAction != null) {
                Spacer(modifier = Modifier.width(KanimeSpacing.sm))
                trailingAction()
            }

            Spacer(modifier = Modifier.width(KanimeSpacing.sm))

            Surface(
                modifier = Modifier.size(38.dp),
                shape = CircleShape,
                color = if (isPlaying) colorScheme.primary else colorScheme.surfaceContainerHigh
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        tint = if (isPlaying) colorScheme.onPrimary else colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (isDlActive || dlState == Download.STATE_STOPPED) {
            if (dlFraction != null && (dlFraction > 0f || (download?.bytesDownloaded ?: 0L) > 0L)) {
                LinearProgressIndicator(
                    progress = { animatedDlProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = if (dlState == Download.STATE_DOWNLOADING) colorScheme.primary else colorScheme.primary.copy(alpha = 0.6f),
                    trackColor = colorScheme.primary.copy(alpha = 0.14f),
                    strokeCap = StrokeCap.Butt,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = colorScheme.primary,
                    trackColor = colorScheme.primary.copy(alpha = 0.14f),
                )
            }
        }
        }
    }
}

@Preview(name = "EpisodeCard Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "EpisodeCard Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Composable
private fun EpisodeCardPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp)) {
                EpisodeCard(
                    episode = Episode(
                        id = "ep_1",
                        episodeNumber = 1,
                        title = "The Journey's End",
                        duration = "24m",
                        thumbnail = "",
                        aired = "2023-09-29",
                        isFiller = true
                    ),
                    onClick = {}
                )
            }
        }
    }
}
