package com.kanime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.model.Anime
import com.kanime.app.ui.components.AnimeDateFormatter
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.LocalEpisodeSpoilers
import com.kanime.app.ui.components.kanimePressable
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.LocalClassicTheme
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.liquidHudGlass
import com.kanime.app.ui.theme.rememberBoundedImageRequest

internal enum class LibrarySort(val label: String) {
    RECENT("Recently added"), TITLE("Title A–Z"), RATING("Highest rated"), YEAR("Newest release");

    fun order(titles: List<Anime>): List<Anime> = when (this) {
        RECENT -> titles // The store already prepends new bookmarks and restores undone items in place.
        TITLE -> titles.sortedWith { left, right -> left.title.compareTo(right.title, ignoreCase = true) }
        RATING -> titles.sortedByDescending { it.score }
        YEAR -> titles.sortedByDescending { it.year }
    }
}

internal fun Anime.matchesLibraryQuery(query: String): Boolean =
    query.isEmpty() || title.contains(query, ignoreCase = true) || japaneseTitle.contains(query, ignoreCase = true) ||
        englishTitle?.contains(query, ignoreCase = true) == true || romajiTitle?.contains(query, ignoreCase = true) == true

internal fun savedLibraryResults(titles: List<Anime>, query: String, filter: LibraryFilter): List<Anime> {
    if (query.isEmpty() && filter == LibraryFilter.ALL) return titles
    return titles.filter { anime ->
        anime.matchesLibraryQuery(query) && when (filter) {
            LibraryFilter.UPCOMING -> AnimeDateFormatter.isUpcomingStatus(anime.status)
            LibraryFilter.AIRING -> anime.status.equals("Airing", true) || anime.status.equals("Currently Airing", true)
            LibraryFilter.COMPLETED -> anime.status.equals("Completed", true) || anime.status.equals("Finished Airing", true)
            else -> true
        }
    }
}

internal fun latestResumableEpisode(history: List<WatchHistoryEntry>): WatchHistoryEntry? =
    history.asSequence().filter { it.positionMs > 0L && !it.isNearlyFinished }.maxByOrNull { it.watchedAtMs }

@Composable
internal fun SavedLibraryGrid(
    titles: List<Anime>,
    resume: WatchHistoryEntry?,
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    state: LazyGridState,
    horizontalPad: Dp,
    bottomPad: Dp,
    onOpen: (Anime) -> Unit,
    onRemove: ((Anime) -> Unit)?,
    onResume: (WatchHistoryEntry) -> Unit,
    onExplore: () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val available = maxWidth - horizontalPad * 2
        val largeText = LocalDensity.current.fontScale > 1.25f
        val gap = if (available < 560.dp) 8.dp else 14.dp
        val columns = when {
            available < 280.dp || (largeText && available < 420.dp) -> 2
            available < 510.dp -> 3
            else -> ((available + gap) / (if (largeText) 166.dp else 138.dp)).toInt().coerceAtLeast(3)
        }
        val posterWidth = (available - gap * (columns - 1)) / columns
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            contentPadding = PaddingValues(start = horizontalPad, end = horizontalPad, top = 4.dp, bottom = bottomPad),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (resume != null) {
                item(key = "resume", span = { GridItemSpan(maxLineSpan) }, contentType = "resume") {
                    LibraryResumeBanner(resume, available, onResume)
                }
            }
            if (titles.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                    EmptyStateView(
                        icon = Icons.Default.BookmarkBorder,
                        title = stringResource(R.string.library_empty_saved_title),
                        actionLabel = stringResource(R.string.library_empty_saved_cta),
                        onAction = onExplore
                    )
                }
            } else {
                item(key = "sort", span = { GridItemSpan(maxLineSpan) }, contentType = "sort") {
                    LibrarySortRow(sort, onSort)
                }
                items(titles, key = { "saved:${it.id}" }, contentType = { "poster" }) { anime ->
                    SavedPoster(anime, posterWidth, onOpen, onRemove)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibrarySortRow(sort: LibrarySort, onSort: (LibrarySort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            stringResource(R.string.ui_saved_anime), Modifier.align(Alignment.CenterVertically).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
        )
        Box(Modifier.align(Alignment.CenterVertically)) {
            KanimeTextButton(
                onClick = { expanded = true },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Text(sort.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(Icons.Rounded.KeyboardArrowDown, "Sort saved anime", Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                LibrarySort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = if (option == sort) {
                            { Icon(Icons.Default.Check, "Selected") }
                        } else null,
                        onClick = {
                            expanded = false
                            onSort(option)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryResumeBanner(entry: WatchHistoryEntry, width: Dp, onResume: (WatchHistoryEntry) -> Unit) {
    val anime = entry.anime
    val hidden = LocalEpisodeSpoilers.current.hides(anime.id, entry.episodeNumber)
    val artwork = anime.bannerUrl.ifBlank {
        if (hidden) anime.coverUrl else entry.episodeThumbnail.ifBlank { anime.coverUrl }
    }
    val height = (width * 0.48f).coerceIn(166.dp, 298.dp)
    val request = rememberBoundedImageRequest(artwork, width, height)
    val scheme = MaterialTheme.colorScheme
    val glass = LocalGlassTheme.current
    val isDark = scheme.background.luminance() < 0.5f
    val accent = when {
        glass -> if (isDark) scheme.tertiary else scheme.tertiaryContainer
        isDark -> scheme.primary
        else -> scheme.inversePrimary
    }
    val gradient = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.4f to Color.Black.copy(alpha = 0.35f),
            1f to Color.Black.copy(alpha = 0.9f)
        )
    }
    val titleShade = remember {
        Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.82f to Color.Transparent)
    }
    val detail = if (entry.durationMs > entry.positionMs) {
        val minutes = (entry.durationMs - entry.positionMs + 59_999L) / 60_000L
        "Episode ${entry.episodeNumber}  ·  $minutes min left"
    } else "Episode ${entry.episodeNumber}"
    KanimeCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (LocalClassicTheme.current) 16.dp else 22.dp),
        onClick = { onResume(entry) }
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = height).background(scheme.surfaceContainerHighest)) {
            AsyncImage(request, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(gradient).background(titleShade))
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(R.string.home_continue_watching).uppercase(),
                            color = accent, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            anime.title, color = Color.White, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        Text(detail, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                    Box(
                        Modifier.size(48.dp).liquidHudGlass(CircleShape, highlighted = true)
                            .background(if (LocalLiquidGlass.current) Color.Transparent else scheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, stringResource(R.string.action_resume), Modifier.size(28.dp),
                            tint = if (LocalLiquidGlass.current) Color.White else scheme.onPrimary)
                    }
                }
                if (entry.durationMs > 0L) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.32f))) {
                        Box(Modifier.fillMaxWidth(entry.progressFraction).fillMaxHeight().background(accent, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SavedPoster(
    anime: Anime,
    width: Dp,
    onOpen: (Anime) -> Unit,
    onRemove: ((Anime) -> Unit)?,
    caption: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (LocalClassicTheme.current) 10.dp else 14.dp)
    val outline = if (LocalGlassTheme.current) glassBorder()
        else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f))
    val request = rememberBoundedImageRequest(anime.coverUrl.ifBlank { anime.bannerUrl }, width, width * 1.5f)
    Column(Modifier.fillMaxWidth().kanimePressable(onClick = { onOpen(anime) })) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(shape)
                .christmasCardFrame(shape, ChristmasCardStyle.Poster)
                .background(scheme.surfaceContainerHigh).border(outline, shape)
        ) {
            AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (onRemove != null) {
                Surface(
                    onClick = { onRemove(anime) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(32.dp).liquidHudGlass(CircleShape),
                    shape = CircleShape,
                    color = if (LocalLiquidGlass.current) Color.Transparent else Color.Black.copy(alpha = 0.62f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Bookmark, stringResource(R.string.cd_remove_watchlist),
                            Modifier.size(17.dp), tint = Color.White)
                    }
                }
            }
        }
        Text(
            anime.title, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(
            caption ?: if (anime.episodes > 0) pluralStringResource(R.plurals.detail_available_episodes, anime.episodes, anime.episodes)
            else anime.status.ifBlank { "Episode count unknown" },
            style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            maxLines = if (caption == null) 1 else 2, overflow = TextOverflow.Ellipsis
        )
    }
}
