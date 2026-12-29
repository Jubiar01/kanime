package com.kanime.app.ui.components

import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Compact hero chip showing "Ep N in Xd Yh" for ongoing/upcoming anime.
 * Isolates its own minute-level ticker so the surrounding hero does not recompose.
 */
@Composable
fun EpisodeCountdownChip(
    episodeNumber: Int,
    airingAtSec: Long,
    modifier: Modifier = Modifier
) {
    val nowMs by produceState(initialValue = System.currentTimeMillis(), key1 = airingAtSec) {
        value = System.currentTimeMillis()
        while (value < airingAtSec * 1000L) {
            val remainingMs = (airingAtSec * 1000L) - value
            delay(if (remainingMs <= 120_000L) 1_000L else 30_000L)
            value = System.currentTimeMillis()
        }
    }
    val compact = EpisodeCountdownFormatter.formatCompactCountdown(airingAtSec, nowMs) ?: return

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = PillShape,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = IconTint.AMBER.color,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = stringResource(R.string.detail_ep_countdown_chip, episodeNumber, compact),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1
            )
        }
    }
}

/**
 * Rich, multi-device Material 3 card shown in the Episodes tab for ongoing/upcoming anime.
 * Adapts to its actual container width across small phones, foldables, two-pane tablets, and
 * landscape viewports so thumbnails, episode details, full release dates, and 1-second
 * segmented countdown tiles never clip or overlap.
 */
@Composable
fun UpcomingEpisodeCountdownCard(
    episodeNumber: Int,
    airingAtSec: Long,
    onCountdownElapsed: () -> Unit,
    modifier: Modifier = Modifier,
    animeTitle: String = "",
    thumbnailUrl: String = "",
    coverUrl: String = "",
    episodeTitle: String? = null,
    episodeSummary: String? = null,
    totalEpisodes: Int? = null,
    duration: String? = null,
    studio: String? = null,
    isUpcomingSeries: Boolean = false,
    onWatchPreview: (() -> Unit)? = null
) {
    val configuration = LocalConfiguration.current
    val windowSize = LocalWindowSizeClass.current
    val locale = remember(configuration) { configuration.locales[0] ?: Locale.getDefault() }

    val fullDateAndZone = remember(airingAtSec, locale) {
        EpisodeCountdownFormatter.formatReleaseDateAndZone(airingAtSec, locale)
    }
    val resolvedThumbUrl = remember(thumbnailUrl, coverUrl) {
        thumbnailUrl.ifBlank { coverUrl }
    }
    val meaningfulEpTitle = remember(episodeTitle, episodeNumber, animeTitle) {
        EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle(episodeTitle, episodeNumber, animeTitle)
    }

    val nowMs by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = episodeNumber,
        key2 = airingAtSec
    ) {
        value = System.currentTimeMillis()
        while (value < airingAtSec * 1000L) {
            delay(1_000L)
            value = System.currentTimeMillis()
        }
    }

    val parts = EpisodeCountdownFormatter.computeParts(airingAtSec, nowMs)
    val isElapsed = parts == null

    LaunchedEffect(isElapsed, episodeNumber, airingAtSec) {
        if (isElapsed) {
            delay(2_000L)
            onCountdownElapsed()
        }
    }

    val statusLabel = when {
        episodeNumber == 1 && isUpcomingSeries -> stringResource(R.string.detail_premiere_badge)
        isUpcomingSeries -> stringResource(R.string.detail_upcoming_badge)
        else -> stringResource(R.string.detail_airing_badge)
    }
    val headerLabel = if (totalEpisodes != null && totalEpisodes > 0) {
        stringResource(R.string.detail_next_episode_of, episodeNumber, totalEpisodes)
    } else {
        stringResource(R.string.detail_next_episode_badge, episodeNumber)
    }

    val colorScheme = MaterialTheme.colorScheme
    KanimeCard(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cardWidth = maxWidth
            val isNarrow = cardWidth < 340.dp || windowSize.isCompactWidth
            val useHorizontalSplit = cardWidth >= 460.dp
            val inlineCountdownInSplit = cardWidth >= 620.dp
            val cardPadding = if (isNarrow) KanimeSpacing.md else KanimeSpacing.lg

            if (!useHorizontalSplit) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(cardPadding),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                ) {
                    UpcomingEpisodeThumbnail(
                        imageUrl = resolvedThumbUrl,
                        episodeNumber = episodeNumber,
                        totalEpisodes = totalEpisodes,
                        statusLabel = statusLabel,
                        duration = duration,
                        decodeWidth = (cardWidth - (cardPadding * 2)).coerceIn(180.dp, 480.dp),
                        decodeHeight = 188.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .heightIn(max = if (isNarrow) 164.dp else 196.dp)
                    )

                    UpcomingEpisodeDetailBlock(
                        headerLabel = headerLabel,
                        animeTitle = animeTitle,
                        episodeNumber = episodeNumber,
                        episodeTitle = meaningfulEpTitle,
                        episodeSummary = episodeSummary,
                        duration = duration,
                        studio = studio,
                        summaryMaxLines = 3
                    )

                    UpcomingReleaseDateBanner(fullDateAndZone = fullDateAndZone)

                    onWatchPreview?.let { WatchPreviewButton(onClick = it) }

                    UpcomingCountdownTimerStrip(
                        parts = parts,
                        compactTiles = isNarrow
                    )
                }
            } else {
                val thumbWidth = if (inlineCountdownInSplit) 212.dp else 172.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(cardPadding),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.lg),
                        verticalAlignment = Alignment.Top
                    ) {
                        UpcomingEpisodeThumbnail(
                            imageUrl = resolvedThumbUrl,
                            episodeNumber = episodeNumber,
                            totalEpisodes = totalEpisodes,
                            statusLabel = statusLabel,
                            duration = duration,
                            decodeWidth = thumbWidth,
                            decodeHeight = 120.dp,
                            modifier = Modifier
                                .width(thumbWidth)
                                .aspectRatio(16f / 9f)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                        ) {
                            UpcomingEpisodeDetailBlock(
                                headerLabel = headerLabel,
                                animeTitle = animeTitle,
                                episodeNumber = episodeNumber,
                                episodeTitle = meaningfulEpTitle,
                                episodeSummary = episodeSummary,
                                duration = duration,
                                studio = studio,
                                summaryMaxLines = 2
                            )

                            UpcomingReleaseDateBanner(fullDateAndZone = fullDateAndZone)

                            onWatchPreview?.let { WatchPreviewButton(onClick = it) }

                            if (inlineCountdownInSplit) {
                                UpcomingCountdownTimerStrip(
                                    parts = parts,
                                    compactTiles = false
                                )
                            }
                        }
                    }

                    if (!inlineCountdownInSplit) {
                        UpcomingCountdownTimerStrip(
                            parts = parts,
                            compactTiles = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchPreviewButton(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.detail_watch_preview))
    }
}

@Composable
private fun UpcomingEpisodeThumbnail(
    imageUrl: String,
    episodeNumber: Int,
    totalEpisodes: Int?,
    statusLabel: String,
    duration: String?,
    decodeWidth: Dp,
    decodeHeight: Dp,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme() || colorScheme.background.red < 0.3f
    val scrimBadgeBg = if (isDark) {
        colorScheme.surfaceContainerLowest.copy(alpha = 0.84f)
    } else {
        colorScheme.inverseSurface.copy(alpha = 0.84f)
    }
    val scrimBadgeFg = if (isDark) colorScheme.onSurface else colorScheme.inverseOnSurface

    val cleanDuration = remember(duration) {
        val raw = duration?.trim().orEmpty()
        val mins = Regex("^(\\d+)\\s*m(in)?$", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.get(1)
        when {
            raw.isBlank() || raw.equals("unknown", ignoreCase = true) -> null
            mins != null -> "$mins:00"
            else -> raw
        }
    }
    val epBadge = if (totalEpisodes != null && totalEpisodes > 0) {
        "EP $episodeNumber / $totalEpisodes"
    } else {
        "EP $episodeNumber"
    }

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(colorScheme.surfaceContainerHighest)
    ) {
        if (imageUrl.isNotBlank()) {
            AsyncImage(
                model = rememberBoundedImageRequest(
                    url = imageUrl,
                    widthDp = decodeWidth.coerceAtLeast(120.dp),
                    heightDp = decodeHeight.coerceAtLeast(68.dp)
                ),
                contentDescription = epBadge,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to colorScheme.scrim.copy(alpha = 0.28f),
                        0.45f to Color.Transparent,
                        1.0f to colorScheme.scrim.copy(alpha = 0.78f)
                    )
                )
        )

        Surface(
            shape = PillShape,
            color = colorScheme.primaryContainer.copy(alpha = 0.94f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Surface(
            shape = CircleShape,
            color = scrimBadgeBg,
            modifier = Modifier
                .size(38.dp)
                .align(Alignment.Center)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = IconTint.AMBER.onVideo,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(PillShape)
                    .background(scrimBadgeBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = epBadge,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = scrimBadgeFg
                )
            }

            if (cleanDuration != null) {
                Box(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(scrimBadgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = cleanDuration,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = scrimBadgeFg
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpcomingEpisodeDetailBlock(
    headerLabel: String,
    animeTitle: String,
    episodeNumber: Int,
    episodeTitle: String?,
    episodeSummary: String?,
    duration: String?,
    studio: String?,
    summaryMaxLines: Int
) {
    val colorScheme = MaterialTheme.colorScheme
    val metaLine = remember(duration, studio) {
        buildList {
            duration?.trim()?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }?.let { add(it) }
            studio?.trim()?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }?.let { add(it) }
        }.joinToString(" · ")
    }
    val resolvedHeadline = when {
        !episodeTitle.isNullOrBlank() -> episodeTitle
        animeTitle.isNotBlank() -> animeTitle
        else -> stringResource(R.string.detail_upcoming_fallback_title, episodeNumber)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary
            )
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = resolvedHeadline,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (!episodeSummary.isNullOrBlank()) {
            Text(
                text = episodeSummary.trim(),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = summaryMaxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UpcomingReleaseDateBanner(
    fullDateAndZone: String
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = IconTint.AMBER.color,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp)
            )
            Text(
                text = stringResource(R.string.detail_releases_at, fullDateAndZone),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                softWrap = true
            )
        }
    }
}

@Composable
private fun UpcomingCountdownTimerStrip(
    parts: EpisodeCountdownParts?,
    compactTiles: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme
    if (parts == null) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = IconTint.AMBER.color,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.detail_airing_refreshing),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onPrimaryContainer
                )
            }
        }
        return
    }

    val daysLabel = stringResource(R.string.detail_countdown_days)
    val hrsLabel = stringResource(R.string.detail_countdown_hours)
    val minLabel = stringResource(R.string.detail_countdown_minutes)
    val secLabel = stringResource(R.string.detail_countdown_seconds)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compactTiles) 6.dp else 8.dp)
    ) {
        CountdownUnitTile(
            value = parts.days.toString().padStart(2, '0'),
            unitLabel = daysLabel,
            highlighted = parts.days > 0,
            compact = compactTiles,
            modifier = Modifier.weight(1f)
        )
        CountdownUnitTile(
            value = parts.hours.toString().padStart(2, '0'),
            unitLabel = hrsLabel,
            highlighted = true,
            compact = compactTiles,
            modifier = Modifier.weight(1f)
        )
        CountdownUnitTile(
            value = parts.minutes.toString().padStart(2, '0'),
            unitLabel = minLabel,
            highlighted = true,
            compact = compactTiles,
            modifier = Modifier.weight(1f)
        )
        CountdownUnitTile(
            value = parts.seconds.toString().padStart(2, '0'),
            unitLabel = secLabel,
            highlighted = true,
            compact = compactTiles,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CountdownUnitTile(
    value: String,
    unitLabel: String,
    highlighted: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val container = if (highlighted) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
    val valueColor = if (highlighted) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
    val labelColor = if (highlighted) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant.copy(alpha = 0.75f)

    Surface(
        shape = MaterialTheme.shapes.small,
        color = container,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) 8.dp else 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                    .copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp
                ),
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1
            )
        }
    }
}

@Preview(name = "UpcomingCountdown Phone Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "UpcomingCountdown Phone Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "UpcomingCountdown Tablet Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.TABLET)
@Composable
private fun UpcomingEpisodeCountdownCardPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp)) {
                UpcomingEpisodeCountdownCard(
                    episodeNumber = 10,
                    airingAtSec = (System.currentTimeMillis() / 1000L) + 195_272L,
                    animeTitle = "Frieren: Beyond Journey's End",
                    episodeTitle = "A Powerful Mage",
                    episodeSummary = "Frieren and Fern prepare for the First-Class Mage Exam as rivals gather in the northern city.",
                    totalEpisodes = 28,
                    duration = "24m",
                    studio = "Madhouse",
                    onCountdownElapsed = {}
                )
            }
        }
    }
}
