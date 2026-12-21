package com.kanime.app.ui.components

import com.kanime.app.ui.theme.liquidControlBackground
import com.kanime.app.ui.theme.GlassTone
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.offline.Download
import com.kanime.app.R
import com.kanime.app.data.download.computeDownloadFraction
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion

/**
 * Compact circular download indicator shared across episode cards and Library downloads.
 *
 * Renders an animated circular progress ring with crisp tabular percentage during active
 * transfers, an indeterminate ring + icon while preparing/queued at 0%, tonal completion/failure
 * badges, and an idle download button when unqueued.
 */
@Composable
fun EpisodeDownloadProgressIndicator(
    download: Download?,
    isPreparing: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    EpisodeDownloadProgressIndicatorContent(
        state = download?.state,
        percentDownloaded = download?.percentDownloaded ?: -1f,
        bytesDownloaded = download?.bytesDownloaded ?: 0L,
        contentLength = download?.contentLength ?: -1L,
        isPreparing = isPreparing,
        onClick = onClick,
        modifier = modifier,
        size = size,
    )
}

@Composable
internal fun EpisodeDownloadProgressIndicatorContent(
    state: Int?,
    percentDownloaded: Float,
    bytesDownloaded: Long = 0L,
    contentLength: Long = -1L,
    isPreparing: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    val colorScheme = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current

    val isDownloading = state == Download.STATE_DOWNLOADING
    val isQueuedOrRestarting = state == Download.STATE_QUEUED || state == Download.STATE_RESTARTING
    val active = isPreparing || isDownloading || isQueuedOrRestarting

    val rawFraction = computeDownloadFraction(
        percentDownloaded = percentDownloaded,
        bytesDownloaded = bytesDownloaded,
        contentLength = contentLength,
    )
    val pctInt = rawFraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
    val showDeterminatePercentage = rawFraction != null && (
        (isDownloading && (bytesDownloaded > 0L || (pctInt ?: 0) > 0)) ||
            ((isQueuedOrRestarting || state == Download.STATE_STOPPED) && (pctInt ?: 0) > 0)
        )

    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction ?: 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 250),
        label = "EpisodeDownloadRingProgress",
    )

    val containerColor = when {
        state == Download.STATE_COMPLETED -> colorScheme.primaryContainer
        state == Download.STATE_FAILED -> colorScheme.errorContainer.copy(alpha = 0.88f)
        isDownloading -> colorScheme.primaryContainer.copy(alpha = 0.36f)
        active -> colorScheme.primaryContainer.copy(alpha = 0.22f)
        else -> colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .liquidControlBackground(
                CircleShape,
                if (state == Download.STATE_COMPLETED || active) GlassTone.Strong else GlassTone.Normal,
                containerColor
            )
            .then(clickableModifier),
        contentAlignment = Alignment.Center,
    ) {
        when {
            active && showDeterminatePercentage -> {
                val ringColor = if (isDownloading) colorScheme.primary else colorScheme.primary.copy(alpha = 0.65f)
                CircularProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier.fillMaxSize(),
                    color = ringColor,
                    trackColor = colorScheme.primary.copy(alpha = 0.18f),
                    strokeWidth = 3.dp,
                    strokeCap = StrokeCap.Round,
                )
                val displayPct = pctInt ?: 0
                Text(
                    text = "$displayPct%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (displayPct >= 100) 9.sp else 10.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isDownloading) colorScheme.primary else colorScheme.onSurfaceVariant,
                    softWrap = false,
                    maxLines = 1,
                )
            }

            active -> {
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize(),
                    color = colorScheme.primary,
                    trackColor = colorScheme.primary.copy(alpha = 0.18f),
                    strokeWidth = 2.5.dp,
                    strokeCap = StrokeCap.Round,
                )
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.detail_download_episode),
                    tint = IconTint.GREEN.color,
                    modifier = Modifier.size(16.dp),
                )
            }

            state == Download.STATE_COMPLETED -> {
                Icon(
                    imageVector = Icons.Default.DownloadDone,
                    contentDescription = stringResource(R.string.detail_download_episode),
                    tint = IconTint.GREEN.color,
                    modifier = Modifier.size(20.dp),
                )
            }

            state == Download.STATE_FAILED -> {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.library_retry_failed),
                    tint = colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }

            state == Download.STATE_STOPPED -> {
                if (rawFraction != null && (pctInt ?: 0) > 0) {
                    CircularProgressIndicator(
                        progress = { animatedFraction },
                        modifier = Modifier.fillMaxSize(),
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        trackColor = colorScheme.outlineVariant.copy(alpha = 0.25f),
                        strokeWidth = 2.5.dp,
                        strokeCap = StrokeCap.Round,
                    )
                }
                Icon(
                    imageVector = Icons.Default.DownloadForOffline,
                    contentDescription = stringResource(R.string.detail_download_episode),
                    tint = IconTint.TEAL.color,
                    modifier = Modifier.size(19.dp),
                )
            }

            else -> {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.detail_download_episode),
                    tint = IconTint.BLUE.color,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Preview(name = "Download States Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Download States Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EpisodeDownloadProgressIndicatorPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EpisodeDownloadProgressIndicatorContent(null, -1f, isPreparing = false, onClick = {})
                EpisodeDownloadProgressIndicatorContent(Download.STATE_QUEUED, 0f, isPreparing = true, onClick = {})
                EpisodeDownloadProgressIndicatorContent(Download.STATE_DOWNLOADING, 64f, bytesDownloaded = 240_000_000L, isPreparing = false, onClick = {})
                EpisodeDownloadProgressIndicatorContent(Download.STATE_COMPLETED, 100f, isPreparing = false, onClick = {})
                EpisodeDownloadProgressIndicatorContent(Download.STATE_FAILED, 12f, isPreparing = false, onClick = {})
            }
        }
    }
}
