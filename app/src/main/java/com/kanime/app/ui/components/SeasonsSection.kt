package com.kanime.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.model.AnimeSeasonEntry
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest

/**
 * Seasons row for franchise navigation with poster/compact toggle.
 */
@Composable
fun SeasonsSection(
    seasons: List<AnimeSeasonEntry>,
    onSelect: (AnimeSeasonEntry) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = KanimeSpacing.lg
) {
    FranchiseEntriesSection(
        entries = seasons,
        title = stringResource(R.string.detail_seasons),
        compactContentDescription = stringResource(R.string.detail_seasons_compact),
        postersContentDescription = stringResource(R.string.detail_seasons_posters),
        scrollToCurrent = true,
        showYearOnPoster = false,
        onSelect = onSelect,
        modifier = modifier,
        horizontalPadding = horizontalPadding
    )
}

/**
 * Movies row for related anime movies in the franchise with poster/compact toggle.
 */
@Composable
fun MoviesSection(
    movies: List<AnimeSeasonEntry>,
    onSelect: (AnimeSeasonEntry) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = KanimeSpacing.lg
) {
    FranchiseEntriesSection(
        entries = movies,
        title = stringResource(R.string.detail_movies),
        compactContentDescription = stringResource(R.string.detail_movies_compact),
        postersContentDescription = stringResource(R.string.detail_movies_posters),
        scrollToCurrent = false,
        showYearOnPoster = true,
        onSelect = onSelect,
        modifier = modifier,
        horizontalPadding = horizontalPadding
    )
}

@Composable
private fun FranchiseEntriesSection(
    entries: List<AnimeSeasonEntry>,
    title: String,
    compactContentDescription: String,
    postersContentDescription: String,
    scrollToCurrent: Boolean,
    showYearOnPoster: Boolean,
    onSelect: (AnimeSeasonEntry) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = KanimeSpacing.lg
) {
    var showPosters by rememberSaveable { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val currentIndex = remember(entries) { entries.indexOfFirst { it.isCurrent }.coerceAtLeast(0) }

    LaunchedEffect(entries, scrollToCurrent) {
        if (scrollToCurrent && currentIndex > 0) {
            listState.scrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = KanimeSpacing.sm, bottom = KanimeSpacing.md)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            KanimeIconButton(onClick = { showPosters = !showPosters }) {
                Icon(
                    imageVector = if (showPosters) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                    contentDescription = if (showPosters) compactContentDescription else postersContentDescription,
                    tint = IconTint.INDIGO.color
                )
            }
        }

        Spacer(modifier = Modifier.height(KanimeSpacing.xs))

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(if (showPosters) KanimeSpacing.md else KanimeSpacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            items(entries, key = { it.malId }, contentType = { if (showPosters) "poster" else "chip" }) { entry ->
                if (showPosters) {
                    FranchisePosterCard(
                        entry = entry,
                        showYear = showYearOnPoster,
                        onClick = { onSelect(entry) }
                    )
                } else {
                    val chipText = if (showYearOnPoster && entry.year != null) {
                        "${entry.label} (${entry.year})"
                    } else {
                        entry.label
                    }
                    KanimeFilterChip(
                        label = chipText,
                        selected = entry.isCurrent,
                        onClick = { onSelect(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FranchisePosterCard(
    entry: AnimeSeasonEntry,
    showYear: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val windowSize = LocalWindowSizeClass.current
    val posterWidth = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> if (windowSize.isCompactWidth) 96.dp else 108.dp
        KanimeWindowWidthSizeClass.Medium -> 120.dp
        KanimeWindowWidthSizeClass.Expanded -> 132.dp
    }
    val shape = KanimeCardDefaults.shape(extra = (-2).dp)
    val selected = entry.isCurrent

    val labelColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        label = "FranchiseEntryLabel"
    )
    val request = rememberBoundedImageRequest(
        url = entry.coverUrl,
        widthDp = posterWidth,
        heightDp = posterWidth * 1.5f
    )

    Column(
        modifier = Modifier
            .width(posterWidth)
            .kanimePressable(onClick = onClick, role = Role.Button, pressedScale = 0.95f)
            .semantics(mergeDescendants = true) {
                contentDescription = "${entry.label}, ${entry.title}"
                this.selected = selected
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .christmasCardFrame(shape, ChristmasCardStyle.Poster)
                .background(colorScheme.surfaceContainerHigh)
                .border(
                    width = if (selected) 2.dp else 0.8.dp,
                    color = if (selected) colorScheme.primary else colorScheme.outlineVariant.copy(alpha = 0.35f),
                    shape = shape
                )
        ) {
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Spacer(modifier = Modifier.height(KanimeSpacing.sm))

        Text(
            text = entry.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = labelColor,
            textAlign = TextAlign.Center,
            minLines = 1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        )

        if (showYear && entry.year != null) {
            Text(
                text = entry.year.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
