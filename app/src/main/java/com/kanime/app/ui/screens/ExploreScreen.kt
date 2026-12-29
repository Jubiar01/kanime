package com.kanime.app.ui.screens

import com.kanime.app.data.anilist.target
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import com.kanime.app.ui.viewmodel.NavTab
import com.kanime.app.ui.components.KanimeCardDefaults
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeChoiceChip
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.ExploreSort
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeCard
import com.kanime.app.ui.components.AnimeCardSkeleton
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.rememberSharedShimmerPhase
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.glassSheen
import com.kanime.app.ui.theme.glassTint
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel

@Composable
fun ExploreScreen(
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp
) {
    val isQueryActive = uiState.searchQuery.isNotBlank()
    val baseCatalog = if (uiState.exploreCatalog.isNotEmpty()) uiState.exploreCatalog else viewModel.allAnime
    val catalog = if (isQueryActive) uiState.searchResults else baseCatalog
    val account = LocalLists.current?.account?.collectAsStateWithLifecycle()?.value
    var listOnly by remember(account?.viewer) { mutableStateOf(false) }
    var hideCompleted by remember(account?.viewer) { mutableStateOf(false) }
    val displayList = remember(catalog, account?.entries, account?.matches, listOnly, hideCompleted) {
        if (account == null || (!listOnly && !hideCompleted)) catalog else catalog.filter { anime ->
            val entry = account.match(anime.target())?.let { account.entries[it.key] }
            (!listOnly || entry != null) && (!hideCompleted || entry?.status != "COMPLETED")
        }
    }
    val isLoading = if (isQueryActive) uiState.isSearching else uiState.isBrowsingCatalog
    val suggestionPool = remember(
        uiState.trendingAnime,
        uiState.topAiringAnime,
        uiState.seasonalAnime,
        uiState.exploreCatalog,
        uiState.searchResults,
        viewModel.allAnime
    ) {
        ExploreSearchHelper.buildSuggestionPool(
            trending = uiState.trendingAnime,
            topAiring = uiState.topAiringAnime,
            seasonal = uiState.seasonalAnime,
            catalog = uiState.exploreCatalog,
            searchResults = uiState.searchResults,
            allKnown = viewModel.allAnime
        )
    }

    ExploreScreenContent(
        isTabActive = uiState.currentTab == NavTab.EXPLORE,
        searchQuery = uiState.searchQuery,
        selectedGenre = uiState.selectedGenre,
        selectedStatus = uiState.selectedStatus,
        selectedSort = uiState.selectedExploreSort,
        genres = viewModel.genres,
        displayList = displayList,
        listFilters = if (account == null || account.viewer == 0) null else ({
            KanimeFilterChip(label = "On my list", selected = listOnly, onClick = { listOnly = !listOnly })
            KanimeFilterChip(label = "Hide completed", selected = hideCompleted, onClick = { hideCompleted = !hideCompleted })
        }),
        isLoading = isLoading,
        isLoadingMore = uiState.isLoadingMoreExplore,
        canLoadMore = uiState.canLoadMoreExplore,
        recentSearches = uiState.recentSearches,
        suggestionPool = suggestionPool,
        onQueryChange = { viewModel.updateSearch(it) },
        onSubmitSearch = { viewModel.submitSearch(it) },
        onRemoveRecentSearch = { viewModel.removeRecentSearch(it) },
        onClearRecentSearches = { viewModel.clearRecentSearches() },
        onSelectGenre = { viewModel.selectGenre(it) },
        onSelectStatus = { viewModel.selectStatus(it) },
        onSelectSort = { viewModel.selectExploreSort(it) },
        onResetFilters = { viewModel.resetExploreFilters() },
        onLoadMore = { viewModel.loadMoreExplore() },
        onOpenAnime = { viewModel.openAnime(it) },
        topContentPadding = topContentPadding,
        bottomContentPadding = bottomContentPadding
    )
}

@Composable
internal fun ExploreScreenContent(
    searchQuery: String,
    selectedGenre: String,
    selectedStatus: String,
    genres: List<String>,
    displayList: List<Anime>,
    isLoading: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectGenre: (String) -> Unit,
    onSelectStatus: (String) -> Unit,
    onOpenAnime: (Anime) -> Unit,
    selectedSort: ExploreSort = ExploreSort.POPULAR,
    onSelectSort: (ExploreSort) -> Unit = {},
    onResetFilters: (() -> Unit)? = null,
    recentSearches: List<String> = emptyList(),
    suggestionPool: List<Anime> = emptyList(),
    onSubmitSearch: (String) -> Unit = onQueryChange,
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    isLoadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    isTabActive: Boolean = true,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    listFilters: (@Composable () -> Unit)? = null
) {
    val windowSize = LocalWindowSizeClass.current
    val lowPowerDevice = LocalLowPowerDevice.current
    val horizontalPad = windowSize.horizontalPadding
    val minCellSize = windowSize.gridMinCellSize
    val isWideSuggestions = windowSize.widthSizeClass != KanimeWindowWidthSizeClass.Compact

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun dismissSearchKeyboard() {
        isSearchActive = false
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun submitQuery(rawQuery: String) {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return
        onSubmitSearch(clean)
        dismissSearchKeyboard()
    }

    LaunchedEffect(isTabActive) {
        if (!isTabActive && isSearchActive) dismissSearchKeyboard()
    }
    BackHandler(enabled = isTabActive && isSearchActive) {
        dismissSearchKeyboard()
    }

    val isQueryActive = searchQuery.isNotBlank()
    val statuses = remember { listOf("All", "Airing", "Completed", "Upcoming") }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = KanimeSpacing.maxContentWidth)
                .imePadding()
                .padding(top = topContentPadding)
        ) {
            ExploreSearchHeader(
                searchQuery = searchQuery,
                isSearchActive = isSearchActive,
                isLoading = isLoading,
                horizontalPad = horizontalPad,
                focusRequester = focusRequester,
                onActivateSearch = {
                    isSearchActive = true
                    focusRequester.requestFocus()
                },
                onBackOrExit = {
                    if (isSearchActive) {
                        dismissSearchKeyboard()
                    } else if (isQueryActive) {
                        onQueryChange("")
                        focusManager.clearFocus()
                    }
                },
                onQueryChange = {
                    isSearchActive = true
                    onQueryChange(it)
                },
                onClearQuery = {
                    onQueryChange("")
                    isSearchActive = true
                    focusRequester.requestFocus()
                },
                onSubmit = { submitQuery(searchQuery) },
                onFocusChanged = { focused ->
                    if (focused) isSearchActive = true
                }
            )

            if (isSearchActive) {
                val instantMatches = remember(searchQuery, suggestionPool, isWideSuggestions) {
                    ExploreSearchHelper.rankAnimeSuggestions(
                        query = searchQuery,
                        candidates = suggestionPool,
                        limit = if (isWideSuggestions) 10 else 8
                    )
                }
                val queryCompletions = remember(searchQuery, suggestionPool, recentSearches, genres) {
                    ExploreSearchHelper.buildQuerySuggestions(
                        query = searchQuery,
                        candidates = suggestionPool,
                        recentSearches = recentSearches,
                        genres = genres,
                        limit = 6
                    )
                }

                SearchSuggestionsPane(
                    searchQuery = searchQuery,
                    isSearchingOnline = isLoading,
                    recentSearches = recentSearches,
                    genres = genres,
                    queryCompletions = queryCompletions,
                    animeSuggestions = instantMatches,
                    twoColumnSuggestions = isWideSuggestions,
                    horizontalPad = horizontalPad,
                    bottomPad = bottomContentPadding,
                    onSubmitQuery = { submitQuery(it) },
                    onFillQuery = {
                        onQueryChange(it)
                        focusRequester.requestFocus()
                    },
                    onRemoveRecent = onRemoveRecentSearch,
                    onClearRecent = onClearRecentSearches,
                    onQuickCategory = { status, genre ->
                        status?.let(onSelectStatus)
                        genre?.let(onSelectGenre)
                        onQueryChange("")
                        dismissSearchKeyboard()
                    },
                    onSelectAnime = { anime ->
                        if (searchQuery.isNotBlank()) {
                            onSubmitSearch(anime.title)
                        }
                        dismissSearchKeyboard()
                        onOpenAnime(anime)
                    }
                )
            } else {
                if (listFilters != null) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                        listFilters()
                        if (!isQueryActive && displayList.isEmpty() && canLoadMore && !isLoadingMore) {
                            androidx.compose.material3.TextButton(onClick = onLoadMore) { Text(stringResource(R.string.ui_load_more)) }
                        }
                    }
                }
                if (!isQueryActive) {
                    Spacer(modifier = Modifier.height(KanimeSpacing.md))
                    val filteredGenres = remember(genres) { genres.filter { it != "All" } }
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "sort_menu") {
                            ExploreSortDropdownChip(
                                selectedSort = selectedSort,
                                onSelectSort = onSelectSort
                            )
                        }
                        item(key = "sort_divider") {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .width(1.dp)
                                    .height(20.dp)
                                    .clip(PillShape)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                        items(statuses, key = { "status_$it" }) { status ->
                            val label = when (status) {
                                "All" -> stringResource(R.string.filter_all)
                                "Airing" -> stringResource(R.string.filter_airing)
                                "Completed" -> stringResource(R.string.filter_completed)
                                "Upcoming" -> stringResource(R.string.filter_upcoming)
                                else -> status
                            }
                            KanimeFilterChip(
                                label = label,
                                selected = selectedStatus == status,
                                onClick = { onSelectStatus(status) }
                            )
                        }
                        item(key = "filter_divider") {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .width(1.dp)
                                    .height(20.dp)
                                    .clip(PillShape)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                        items(filteredGenres, key = { "genre_$it" }) { genre ->
                            KanimeFilterChip(
                                label = genre,
                                selected = selectedGenre == genre,
                                onClick = {
                                    onSelectGenre(if (selectedGenre == genre) "All" else genre)
                                }
                            )
                        }
                    }
                } else {
                    val relatedQueries = remember(searchQuery, displayList, suggestionPool) {
                        ExploreSearchHelper.findRelatedQueries(
                            query = searchQuery,
                            results = displayList,
                            pool = suggestionPool,
                            limit = 5
                        )
                    }
                    if (relatedQueries.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = horizontalPad),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item(key = "try_instead_label") {
                                Text(
                                    text = stringResource(R.string.explore_try_instead),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(relatedQueries, key = { "related_$it" }) { suggestion ->
                                KanimeFilterChip(
                                    label = suggestion,
                                    selected = false,
                                    onClick = { submitQuery(suggestion) }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(KanimeSpacing.md))

                when {
                    isLoading && displayList.isEmpty() -> {
                        val sharedShimmer = rememberSharedShimmerPhase()
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = minCellSize),
                            contentPadding = PaddingValues(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = KanimeSpacing.xs,
                                bottom = bottomContentPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(8, contentType = { "skeleton" }) {
                                AnimeCardSkeleton(
                                    modifier = Modifier.fillMaxWidth(),
                                    phaseState = sharedShimmer
                                )
                            }
                        }
                    }

                    displayList.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = bottomContentPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            val hasFilters = isQueryActive ||
                                selectedGenre != "All" ||
                                selectedStatus != "All" ||
                                selectedSort != ExploreSort.POPULAR
                            EmptyStateView(
                                icon = Icons.Outlined.SearchOff,
                                title = stringResource(R.string.explore_empty_title),
                                actionLabel = if (hasFilters) stringResource(R.string.explore_reset_filters) else null,
                                onAction = if (hasFilters) {
                                    {
                                        if (onResetFilters != null) {
                                            onResetFilters()
                                        } else {
                                            onQueryChange("")
                                            onSelectGenre("All")
                                            onSelectStatus("All")
                                            onSelectSort(ExploreSort.POPULAR)
                                        }
                                    }
                                } else null
                            )
                        }
                    }

                    else -> {
                        val pageSize = if (lowPowerDevice) 24 else 36
                        var visibleCount by remember(
                            isQueryActive,
                            selectedGenre,
                            selectedStatus,
                            selectedSort,
                            displayList.firstOrNull()?.id
                        ) {
                            mutableIntStateOf(pageSize)
                        }
                        val windowedList = if (displayList.size <= visibleCount) {
                            displayList
                        } else {
                            displayList.subList(0, visibleCount.coerceAtLeast(1))
                        }
                        val gridState = rememberLazyGridState()
                        LaunchedEffect(gridState, windowedList.size, displayList.size, canLoadMore, isLoadingMore, isQueryActive, isTabActive) {
                            if (!isTabActive) return@LaunchedEffect
                            snapshotFlow {
                                val info = gridState.layoutInfo
                                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                                lastVisible to info.totalItemsCount
                            }.collect { (lastVisible, total) ->
                                if (total > 0 && lastVisible >= total - 6) {
                                    if (visibleCount < displayList.size) {
                                        visibleCount = (visibleCount + pageSize).coerceAtMost(displayList.size)
                                    } else if (!isQueryActive && canLoadMore && !isLoadingMore) {
                                        onLoadMore()
                                    }
                                }
                            }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = minCellSize),
                            contentPadding = PaddingValues(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = KanimeSpacing.xs,
                                bottom = bottomContentPadding
                            ),
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(windowedList, key = { it.id }, contentType = { "anime_card" }) { anime ->
                                AnimeCard(
                                    anime = anime,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onOpenAnime(anime) }
                                )
                            }
                            if (isLoadingMore) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "explore_loading_more", contentType = { "loading_footer" }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = KanimeSpacing.md),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun exploreSortLabel(sort: ExploreSort): String = when (sort) {
    ExploreSort.POPULAR -> stringResource(R.string.explore_sort_popular)
    ExploreSort.TRENDING -> stringResource(R.string.explore_sort_trending)
    ExploreSort.SEASONAL -> stringResource(R.string.explore_sort_seasonal)
    ExploreSort.TOP_RATED -> stringResource(R.string.explore_sort_top_rated)
}

@Composable
private fun ExploreSortDropdownChip(
    selectedSort: ExploreSort,
    onSelectSort: (ExploreSort) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val isNonDefault = selectedSort != ExploreSort.POPULAR
    Box {
        KanimeChoiceChip(
            selected = isNonDefault,
            onClick = { expanded = true },
            label = {
                Text(
                    text = exploreSortLabel(selectedSort),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = IconTint.INDIGO.color,
                    modifier = Modifier.size(18.dp)
                )
            },
            showCheck = false,
            shape = PillShape,
            colors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isNonDefault,
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
            ),
            modifier = Modifier.heightIn(min = 38.dp)
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            ExploreSort.entries.forEach { option ->
                val isCurrent = option == selectedSort
                DropdownMenuItem(
                    text = {
                        Text(
                            text = exploreSortLabel(option),
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    trailingIcon = if (isCurrent) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = IconTint.GREEN.color,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        if (!isCurrent) onSelectSort(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun ExploreSearchHeader(
    searchQuery: String,
    isSearchActive: Boolean,
    isLoading: Boolean,
    horizontalPad: Dp,
    focusRequester: FocusRequester,
    onActivateSearch: () -> Unit,
    onBackOrExit: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSubmit: () -> Unit,
    onFocusChanged: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val barShape = if (isSearchActive) RoundedCornerShape(26.dp) else PillShape
    val barColor = if (isSearchActive) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad)
            .heightIn(min = 52.dp)
            .glassSheen(barShape)
            .clip(barShape)
            .clickable(onClick = onActivateSearch),
        shape = barShape,
        color = barColor.glassTint(floating = true),
        border = if (LocalGlassTheme.current) glassBorder() else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSearchActive || searchQuery.isNotBlank()) {
                KanimeIconButton(onClick = onBackOrExit) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = IconTint.GREEN.color
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = IconTint.TEAL.color,
                    modifier = Modifier
                        .padding(start = 10.dp, end = 12.dp)
                        .size(20.dp)
                )
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = stringResource(R.string.explore_search_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChanged(it.isFocused) }
                )
            }

            if (isLoading && !isSearchActive) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.primary
                )
            }
            if (searchQuery.isNotEmpty()) {
                KanimeIconButton(onClick = onClearQuery) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = IconTint.CORAL.color
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchSuggestionsPane(
    searchQuery: String,
    isSearchingOnline: Boolean,
    recentSearches: List<String>,
    genres: List<String>,
    queryCompletions: List<String>,
    animeSuggestions: List<Anime>,
    twoColumnSuggestions: Boolean,
    horizontalPad: Dp,
    bottomPad: Dp,
    onSubmitQuery: (String) -> Unit,
    onFillQuery: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onQuickCategory: (status: String?, genre: String?) -> Unit,
    onSelectAnime: (Anime) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val trimmed = searchQuery.trim()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = KanimeSpacing.sm),
        contentPadding = PaddingValues(
            start = horizontalPad,
            end = horizontalPad,
            top = KanimeSpacing.xs,
            bottom = bottomPad
        ),
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
    ) {
        if (trimmed.isBlank()) {
            if (recentSearches.isNotEmpty()) {
                item(key = "recent_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.explore_recent_searches),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        KanimeTextButton(onClick = onClearRecent) {
                            Text(
                                text = stringResource(R.string.explore_clear_recent),
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.primary
                            )
                        }
                    }
                }

                items(recentSearches, key = { "recent_$it" }) { query ->
                    RecentSearchSuggestionRow(
                        query = query,
                        onSelect = { onSubmitQuery(query) },
                        onFill = { onFillQuery(query) },
                        onRemove = { onRemoveRecent(query) }
                    )
                }

                item(key = "recent_divider") {
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }

            item(key = "quick_categories") {
                Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.explore_popular_categories),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    val quickGenres = remember(genres) {
                        genres.filter { it != "All" }.take(6)
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs)
                    ) {
                        KanimeFilterChip(
                            label = stringResource(R.string.filter_airing),
                            selected = false,
                            onClick = { onQuickCategory("Airing", "All") }
                        )
                        KanimeFilterChip(
                            label = stringResource(R.string.filter_upcoming),
                            selected = false,
                            onClick = { onQuickCategory("Upcoming", "All") }
                        )
                        quickGenres.forEach { genre ->
                            KanimeFilterChip(
                                label = genre,
                                selected = false,
                                onClick = { onQuickCategory("All", genre) }
                            )
                        }
                    }
                }
            }

            if (animeSuggestions.isNotEmpty()) {
                item(key = "trending_suggestions_header") {
                    Text(
                        text = stringResource(R.string.explore_trending_suggestions),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(top = KanimeSpacing.xs)
                    )
                }

                val rows = if (twoColumnSuggestions) animeSuggestions.chunked(2) else animeSuggestions.map { listOf(it) }
                items(rows, key = { row -> row.joinToString("_") { "trend_${it.id}" } }) { rowItems ->
                    AnimeSuggestionRowGroup(
                        items = rowItems,
                        twoColumns = twoColumnSuggestions,
                        onOpenAnime = onSelectAnime,
                        onFillTitle = null
                    )
                }
            }
        } else {
            item(key = "search_instead_action") {
                KanimeCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSubmitQuery(trimmed) },
                    shape = KanimeCardDefaults.shape(extra = (-2).dp),
                    containerColor = colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = IconTint.TEAL.color,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.explore_search_instead_for, trimmed),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isSearchingOnline) {
                item(key = "search_progress") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(PillShape),
                            color = colorScheme.primary,
                            trackColor = colorScheme.surfaceContainerHighest
                        )
                        Text(
                            text = stringResource(R.string.explore_searching_suggestions),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (queryCompletions.isNotEmpty()) {
                item(key = "query_completions") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs)
                    ) {
                        queryCompletions.forEach { completion ->
                            KanimeFilterChip(
                                label = completion,
                                selected = false,
                                leadingIcon = Icons.Default.Search,
                                onClick = { onSubmitQuery(completion) }
                            )
                        }
                    }
                }
            }

            if (animeSuggestions.isNotEmpty()) {
                item(key = "instant_matches_header") {
                    Text(
                        text = stringResource(R.string.explore_instant_matches),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                }

                val rows = if (twoColumnSuggestions) animeSuggestions.chunked(2) else animeSuggestions.map { listOf(it) }
                items(rows, key = { row -> row.joinToString("_") { "match_${it.id}" } }) { rowItems ->
                    AnimeSuggestionRowGroup(
                        items = rowItems,
                        twoColumns = twoColumnSuggestions,
                        onOpenAnime = onSelectAnime,
                        onFillTitle = { title -> onFillQuery(title) }
                    )
                }
            } else if (!isSearchingOnline && queryCompletions.isEmpty()) {
                item(key = "no_instant_matches") {
                    KanimeCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.explore_no_instant_matches, trimmed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(KanimeSpacing.md)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSearchSuggestionRow(
    query: String,
    onSelect: () -> Unit,
    onFill: () -> Unit,
    onRemove: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.History,
            contentDescription = null,
            tint = IconTint.INDIGO.color,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = query,
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        KanimeIconButton(onClick = onFill) {
            Icon(
                imageVector = Icons.Default.NorthWest,
                contentDescription = stringResource(R.string.explore_fill_query),
                tint = IconTint.BLUE.color,
                modifier = Modifier.size(18.dp)
            )
        }
        KanimeIconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.explore_remove_recent),
                tint = IconTint.CORAL.color,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AnimeSuggestionRowGroup(
    items: List<Anime>,
    twoColumns: Boolean,
    onOpenAnime: (Anime) -> Unit,
    onFillTitle: ((String) -> Unit)?
) {
    if (!twoColumns) {
        AnimeSearchSuggestionCard(
            anime = items.first(),
            onClick = { onOpenAnime(items.first()) },
            onFillTitle = onFillTitle,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
    ) {
        AnimeSearchSuggestionCard(
            anime = items[0],
            onClick = { onOpenAnime(items[0]) },
            onFillTitle = onFillTitle,
            modifier = Modifier.weight(1f)
        )
        if (items.size > 1) {
            AnimeSearchSuggestionCard(
                anime = items[1],
                onClick = { onOpenAnime(items[1]) },
                onFillTitle = onFillTitle,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AnimeSearchSuggestionCard(
    anime: Anime,
    onClick: () -> Unit,
    onFillTitle: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val compactCountdown = remember(anime.nextAiringEpisode, anime.nextAiringAtSec) {
        val ep = anime.nextAiringEpisode ?: return@remember null
        val atSec = anime.nextAiringAtSec ?: return@remember null
        val compact = EpisodeCountdownFormatter.formatCompactCountdown(atSec) ?: return@remember null
        "Ep $ep in $compact"
    }
    val subtitleParts = remember(anime.status, anime.year, anime.episodes) {
        buildList {
            if (anime.status.isNotBlank()) add(anime.status)
            if (anime.year > 0) add(anime.year.toString())
            if (anime.episodes > 0) add("${anime.episodes} Ep")
        }.joinToString(" · ")
    }

    KanimeCard(
        modifier = modifier,
        onClick = onClick,
        shape = KanimeCardDefaults.shape(extra = (-2).dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = rememberBoundedImageRequest(url = anime.coverUrl, widthDp = 46.dp, heightDp = 66.dp),
                contentDescription = anime.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(46.dp)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.small)
                    .background(colorScheme.surfaceContainerHighest)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = anime.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val altTitle = anime.englishTitle?.takeIf {
                    it.isNotBlank() && !it.equals(anime.title, ignoreCase = true)
                } ?: anime.romajiTitle?.takeIf {
                    it.isNotBlank() && !it.equals(anime.title, ignoreCase = true)
                }
                if (altTitle != null) {
                    Text(
                        text = altTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (anime.score > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = IconTint.AMBER.color,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = String.format("%.1f", anime.score),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface
                            )
                        }
                    }
                    if (subtitleParts.isNotBlank()) {
                        Text(
                            text = subtitleParts,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (compactCountdown != null) {
                    Surface(
                        shape = PillShape,
                        color = colorScheme.primaryContainer
                    ) {
                        Text(
                            text = compactCountdown,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (onFillTitle != null) {
                KanimeIconButton(onClick = { onFillTitle(anime.title) }) {
                    Icon(
                        imageVector = Icons.Default.NorthWest,
                        contentDescription = stringResource(R.string.explore_fill_query),
                        tint = IconTint.BLUE.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Preview(name = "Explore Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Explore Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Explore Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Preview(name = "Explore Dark Foldable", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.FOLDABLE)
@Composable
private fun ExploreScreenPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ExploreScreenContent(
                searchQuery = "",
                selectedGenre = "Action",
                selectedStatus = "All",
                genres = AnimeRepository.genres,
                displayList = AnimeRepository.sampleAnimes,
                isLoading = false,
                recentSearches = listOf("Frieren", "Jujutsu Kaisen"),
                suggestionPool = AnimeRepository.sampleAnimes,
                onQueryChange = {},
                onSelectGenre = {},
                onSelectStatus = {},
                onOpenAnime = {}
            )
        }
    }
}
