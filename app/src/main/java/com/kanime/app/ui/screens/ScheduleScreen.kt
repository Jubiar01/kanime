package com.kanime.app.ui.screens

import com.kanime.app.ui.components.KanimeCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.AniListApi
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.ShimmerBox
import com.kanime.app.ui.notify.rememberEpisodeAlertsToggle
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.ui.viewmodel.ScheduleViewModel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class ScheduleDay(val startMs: Long, val endMs: Long)

private fun buildScheduleDays(windowStartMs: Long): List<ScheduleDay> {
    val cal = Calendar.getInstance().apply { timeInMillis = windowStartMs }
    return List(7) {
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        ScheduleDay(start, cal.timeInMillis)
    }
}

private fun AniListApi.AniListAiringEntry.airingAtMs(): Long = airingAtSec * 1000L

/**
 * Release calendar: what airs each day this week (in local time), with saved anime highlighted.
 */
@Composable
fun ScheduleScreen(
    animeViewModel: AnimeViewModel,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true,
    isTabActive: Boolean = true,
    scheduleViewModel: ScheduleViewModel = viewModel()
) {
    val state by scheduleViewModel.state.collectAsStateWithLifecycle()
    val watchlist by WatchHistoryStore.watchlistFlow.collectAsStateWithLifecycle()
    val watchlistMalIds = remember(watchlist) { watchlist.mapNotNull { it.malId }.toSet() }
    val (alertsEnabled, setAlertsEnabled) = rememberEpisodeAlertsToggle()

    LaunchedEffect(isTabActive) {
        if (isTabActive) scheduleViewModel.refreshIfStale()
    }

    val windowSize = LocalWindowSizeClass.current
    val horizontalPad = windowSize.horizontalPadding

    var onlyMyList by rememberSaveable { mutableStateOf(false) }
    val account = LocalLists.current?.account?.collectAsStateWithLifecycle()?.value
    val tracked = remember(account?.entries) {
        account?.entries?.values?.filter { !it.media.manga && it.status in setOf("CURRENT", "REPEATING", "PLANNING") }
            ?.map { it.media.id }?.toSet().orEmpty()
    }
    var myWeek by androidx.compose.runtime.remember(account?.viewer) { mutableStateOf(false) }
    var selectedDay by rememberSaveable { mutableIntStateOf(0) }

    val days = remember(state.windowStartMs) { buildScheduleDays(state.windowStartMs) }
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) { configuration.locales[0] ?: Locale.getDefault() }
    val weekdayFormat = remember(locale) { SimpleDateFormat("EEE", locale) }
    val dayNumberFormat = remember(locale) { SimpleDateFormat("d", locale) }

    val nowMs by produceState(initialValue = System.currentTimeMillis(), key1 = isTabActive) {
        value = System.currentTimeMillis()
        if (!isTabActive) return@produceState
        while (true) {
            delay(60_000L)
            value = System.currentTimeMillis()
        }
    }

    val dayMs = 86_400_000L
    val entriesByDay = remember(state.entries, state.windowStartMs) {
        val start = state.windowStartMs
        if (start <= 0L || state.entries.isEmpty()) {
            emptyMap()
        } else {
            state.entries.groupBy { ((it.airingAtMs() - start) / dayMs).toInt() }
        }
    }

    val dayEntries = remember(entriesByDay, selectedDay, onlyMyList, watchlistMalIds, myWeek, tracked) {
        val raw = entriesByDay[selectedDay].orEmpty()
        if (myWeek) raw.filter { it.anilistId in tracked }
        else if (onlyMyList) raw.filter { it.malId in watchlistMalIds } else raw
    }
    val daysWithSaved = remember(entriesByDay, watchlistMalIds) {
        if (watchlistMalIds.isEmpty()) {
            emptySet()
        } else {
            entriesByDay.entries
                .filter { (_, list) -> list.any { it.malId in watchlistMalIds } }
                .map { it.key }
                .toSet()
        }
    }

    val alertsLabel = stringResource(if (alertsEnabled) R.string.schedule_alerts_on else R.string.schedule_alerts_off)
    val alertsIcon = if (alertsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = KanimeSpacing.maxContentWidth)
                .padding(top = topContentPadding)
        ) {
            if (showHeaderTitle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.schedule_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                    KanimeFilterChip(
                        label = alertsLabel,
                        selected = alertsEnabled,
                        onClick = { setAlertsEnabled(!alertsEnabled) },
                        leadingIcon = alertsIcon
                    )
                }
                Spacer(modifier = Modifier.height(KanimeSpacing.md))
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
            ) {
                itemsIndexed(days, key = { _, day -> day.startMs }) { index, day ->
                    val label = if (index == 0) {
                        stringResource(R.string.schedule_today)
                    } else {
                        weekdayFormat.format(Date(day.startMs))
                    }
                    ScheduleDayChip(
                        label = label,
                        dayNumber = dayNumberFormat.format(Date(day.startMs)),
                        selected = index == selectedDay,
                        hasSavedAnime = index in daysWithSaved,
                        onClick = { selectedDay = index }
                    )
                }
            }

            Spacer(modifier = Modifier.height(KanimeSpacing.md))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanimeFilterChip(
                    label = stringResource(R.string.schedule_filter_all),
                    selected = !onlyMyList && !myWeek,
                    onClick = { onlyMyList = false; myWeek = false }
                )
                KanimeFilterChip(
                    label = stringResource(R.string.schedule_filter_my_list),
                    selected = onlyMyList,
                    onClick = { onlyMyList = true; myWeek = false }
                )
                if (account != null && account.viewer > 0) KanimeFilterChip(
                    label = "My AniList week", selected = myWeek,
                    onClick = { myWeek = true; onlyMyList = false }
                )
                if (!showHeaderTitle) {
                    KanimeFilterChip(
                        label = alertsLabel,
                        selected = alertsEnabled,
                        onClick = { setAlertsEnabled(!alertsEnabled) },
                        leadingIcon = alertsIcon
                    )
                }
            }

            Spacer(modifier = Modifier.height(KanimeSpacing.md))

            val columns = when {
                windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact -> GridCells.Fixed(1)
                windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Medium -> GridCells.Adaptive(minSize = 300.dp)
                else -> GridCells.Adaptive(minSize = 340.dp)
            }

            when {
                state.isLoading && state.entries.isEmpty() -> {
                    LazyVerticalGrid(
                        columns = columns,
                        contentPadding = PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            bottom = bottomContentPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(6, contentType = { "skeleton" }) {
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            )
                        }
                    }
                }

                state.hasError && state.entries.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad, vertical = KanimeSpacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_error),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        KanimeButton(
                            text = stringResource(R.string.schedule_retry),
                            icon = Icons.Default.Refresh,
                            style = KanimeButtonStyle.Tonal,
                            onClick = { scheduleViewModel.load() }
                        )
                    }
                }

                dayEntries.isEmpty() -> {
                    Text(
                        text = stringResource(if (onlyMyList) R.string.schedule_empty_my_list else R.string.schedule_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPad, vertical = KanimeSpacing.xl)
                    )
                }

                else -> {
                    LazyVerticalGrid(
                        columns = columns,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            bottom = bottomContentPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        items(dayEntries, key = { "${it.anilistId}_${it.episode}" }, contentType = { "schedule_item" }) { entry ->
                            ScheduleItemCard(
                                entry = entry,
                                inWatchlist = entry.malId in watchlistMalIds,
                                nowMs = nowMs,
                                locale = locale,
                                onClick = { animeViewModel.openAnimeByMalId(entry.malId, entry.title, entry.cover) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleDayChip(
    label: String,
    dayNumber: String,
    selected: Boolean,
    hasSavedAnime: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    KanimeCard(
        onClick = onClick,
        role = Role.Tab,
        shape = shape,
        containerColor = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .width(62.dp)
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = dayNumber,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (hasSavedAnime) {
                            if (selected) colorScheme.onPrimaryContainer else colorScheme.primary
                        } else {
                            androidx.compose.ui.graphics.Color.Transparent
                        }
                    )
            )
        }
    }
}

@Composable
private fun ScheduleItemCard(
    entry: AniListApi.AniListAiringEntry,
    inWatchlist: Boolean,
    nowMs: Long,
    locale: Locale,
    onClick: () -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val colorScheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val airingMs = entry.airingAtMs()
    val hasAired = airingMs <= nowMs
    val fullScheduleDate = remember(entry.airingAtSec, locale) {
        EpisodeCountdownFormatter.formatScheduleDateTime(entry.airingAtSec, locale)
    }

    val coverWidth = when {
        windowSize.isCompactWidth -> 58.dp
        windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact -> 66.dp
        else -> 74.dp
    }
    val coverHeight = (coverWidth * 1.5f)
    val request = rememberBoundedImageRequest(url = entry.cover, widthDp = coverWidth, heightDp = coverHeight)

    val episodeText = entry.totalEpisodes
        ?.let { stringResource(R.string.schedule_episode_total, entry.episode, it) }
        ?: stringResource(R.string.episode_label, entry.episode)
    val horizontalGap = if (windowSize.isCompactWidth) KanimeSpacing.sm else KanimeSpacing.md

    KanimeCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(KanimeSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(coverWidth)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small)
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                AsyncImage(
                    model = request,
                    contentDescription = entry.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.5f to Color.Transparent,
                                1.0f to colorScheme.scrim.copy(alpha = 0.72f)
                            )
                        )
                )
                Text(
                    text = "EP ${entry.episode}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.width(horizontalGap))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.xs)
                ) {
                    Text(
                        text = episodeText,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        maxLines = 1
                    )
                    if (hasAired) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.schedule_aired),
                            tint = IconTint.GREEN.color,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        tint = IconTint.AMBER.color,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(13.dp)
                    )
                    Text(
                        text = fullScheduleDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        softWrap = true
                    )
                }

                val compactCountdown = if (!hasAired) {
                    EpisodeCountdownFormatter.formatCompactCountdown(entry.airingAtSec, nowMs)
                } else {
                    null
                }
                if (compactCountdown != null) {
                    Surface(
                        shape = PillShape,
                        color = colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_in_days_hours, compactCountdown),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (inWatchlist) {
                Spacer(modifier = Modifier.width(KanimeSpacing.sm))
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = null,
                    tint = IconTint.ROSE.color,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
