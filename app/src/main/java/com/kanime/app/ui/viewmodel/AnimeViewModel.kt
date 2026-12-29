package com.kanime.app.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanime.app.data.api.CatalogCache
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.CatalogDiskCache
import com.kanime.app.data.api.RemovedHistorySnapshot
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.api.WatchlistToggleResult
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.SmartDownloadCleanup
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.AnimeFranchiseSections
import com.kanime.app.data.model.Episode
import com.kanime.app.data.model.ExploreSort
import com.kanime.app.data.model.HomeSection
import com.kanime.app.data.model.MalCharacterDetails
import com.kanime.app.data.model.MalPicture
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.data.watchtogether.WatchTogetherController
import com.kanime.app.data.watchtogether.WatchTogetherPhase
import com.kanime.app.data.watchtogether.WatchTogetherUiState
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NavTab {
    HOME, EXPLORE, SCHEDULE, WATCHLIST, SETTINGS
}

enum class LibraryTab {
    SAVED, HISTORY, DOWNLOADS
}

@Immutable
data class AnimeUiState(
    val currentTab: NavTab = NavTab.HOME,
    val selectedLibraryTab: LibraryTab = LibraryTab.SAVED,
    val selectedAnime: Anime? = null,
    val isOfflineDownloadsOnly: Boolean = false,
    val isLoadingDetails: Boolean = false,
    val isLoadingCatalogEpisodes: Boolean = false,
    val selectedAnimeExtras: AnimeExtras = AnimeExtras(),
    val isLoadingExtras: Boolean = false,
    val selectedCharacter: MalCharacterDetails? = null,
    val selectedCharacterPictures: List<MalPicture> = emptyList(),
    val isLoadingCharacter: Boolean = false,
    val showCharacterSheet: Boolean = false,
    val playingEpisode: Pair<Anime, Episode>? = null,
    val playingInitialPositionMs: Long = 0L,
    val isPlayerFullscreen: Boolean = false,
    val searchQuery: String = "",
    val searchSource: String = "AniList",
    val recentSearches: List<String> = emptyList(),
    val selectedGenre: String = "All",
    val selectedStatus: String = "All",
    val selectedExploreSort: ExploreSort = ExploreSort.POPULAR,
    val watchlistIds: Set<String> = emptySet(),
    val savedWatchlist: List<Anime> = emptyList(),
    val watchHistory: List<WatchHistoryEntry> = emptyList(),
    val isDarkTheme: Boolean = true,
    val isSearching: Boolean = false,
    val isBrowsingCatalog: Boolean = false,
    val isLoadingMoreExplore: Boolean = false,
    val canLoadMoreExplore: Boolean = true,
    val searchResults: List<Anime> = emptyList(),
    val exploreCatalog: List<Anime> = emptyList(),
    val isLoadingHome: Boolean = false,
    val isRefreshingHome: Boolean = false,
    val homeFeedOffline: Boolean = false,
    val trendingAnime: List<Anime> = emptyList(),
    val topAiringAnime: List<Anime> = emptyList(),
    val seasonalAnime: List<Anime> = emptyList(),
    val showPluginsScreen: Boolean = false,
    val openExtensions: Boolean = false,
    val openMangaPlugins: Boolean = false,
    val continuationChapter: String? = null
)

class AnimeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(AnimeUiState())
    val uiState: StateFlow<AnimeUiState> = _uiState.asStateFlow()

    val watchTogether: WatchTogetherController = WatchTogetherController()
    val watchTogetherState: StateFlow<WatchTogetherUiState> = watchTogether.state

    private val knownAnimeMap = LinkedHashMap<String, Anime>()
    private val _allAnime = MutableStateFlow<List<Anime>>(emptyList())
    val allAnimeFlow: StateFlow<List<Anime>> = _allAnime.asStateFlow()
    private var homeLoadJob: Job? = null
    private var searchJob: Job? = null
    private var browseJob: Job? = null
    private var loadMoreBrowseJob: Job? = null
    private var explorePage: Int = 1
    private var detailJob: Job? = null
    private var extrasJob: Job? = null
    private var characterJob: Job? = null
    private var seasonsJob: Job? = null

    val genres: List<String> = AnimeRepository.genres

    init {
        // Seed local offline fallback anime in lookup map
        AnimeRepository.sampleAnimes.forEach { knownAnimeMap[it.id] = it }
        _allAnime.value = knownAnimeMap.values.toList()

        // Sync persisted Watchlist & Watch History (starts empty — no auto-favorited defaults)
        viewModelScope.launch {
            WatchHistoryStore.watchlistFlow.collect { saved ->
                saved.forEach { if (it.id !in knownAnimeMap) knownAnimeMap[it.id] = it }
                _uiState.update { it.copy(savedWatchlist = saved, watchlistIds = saved.map { a -> a.id }.toSet()) }
            }
        }
        viewModelScope.launch {
            WatchHistoryStore.historyFlow.collect { history ->
                history.forEach { if (it.anime.id !in knownAnimeMap) knownAnimeMap[it.anime.id] = it.anime }
                _uiState.update { it.copy(watchHistory = history) }
            }
        }
        viewModelScope.launch {
            CatalogConfig.recentSearchesFlow.collect { recent ->
                _uiState.update { it.copy(recentSearches = recent) }
            }
        }

        loadHomeFeeds(isUserRefresh = false)
    }

    fun refreshHome(onResult: ((succeeded: Boolean) -> Unit)? = null) {
        loadHomeFeeds(isUserRefresh = true, onFinished = onResult)
    }

    private fun loadHomeFeeds(
        isUserRefresh: Boolean,
        onFinished: ((succeeded: Boolean) -> Unit)? = null
    ) {
        homeLoadJob?.cancel()
        homeLoadJob = viewModelScope.launch {
            _uiState.update { current ->
                val hasContent = current.trendingAnime.isNotEmpty() ||
                    current.topAiringAnime.isNotEmpty() ||
                    current.seasonalAnime.isNotEmpty()
                current.copy(
                    isLoadingHome = !isUserRefresh && !hasContent,
                    isRefreshingHome = isUserRefresh
                )
            }
            try {
                if (!isUserRefresh) {
                    val diskSnapshot = withContext(Dispatchers.IO) { CatalogDiskCache.readSnapshot() }
                    if (diskSnapshot != null) {
                        val cachedExplore = (diskSnapshot.trending + diskSnapshot.seasonal + diskSnapshot.topAiring)
                            .distinctBy { it.id }
                        rememberAnimeAll(cachedExplore)
                        _uiState.update { current ->
                            current.copy(
                                isLoadingHome = false,
                                trendingAnime = diskSnapshot.trending.ifEmpty { current.trendingAnime },
                                topAiringAnime = diskSnapshot.topAiring.ifEmpty { current.topAiringAnime },
                                seasonalAnime = diskSnapshot.seasonal.ifEmpty { current.seasonalAnime },
                                exploreCatalog = cachedExplore.ifEmpty { current.exploreCatalog }
                            )
                        }
                    }
                }

                val trendingDeferred = async { AnimeRepository.fetchTrendingFeed(forceRefresh = isUserRefresh) }
                val airingDeferred = async { AnimeRepository.fetchTopAiringFeed(forceRefresh = isUserRefresh) }
                val seasonalDeferred = async { AnimeRepository.fetchSeasonalFeed(forceRefresh = isUserRefresh) }

                val trendingRes = trendingDeferred.await()
                val airingRes = airingDeferred.await()
                val seasonalRes = seasonalDeferred.await()

                val anyLive = trendingRes.isLive || airingRes.isLive || seasonalRes.isLive
                if (anyLive) {
                    rememberAnimeAll(trendingRes.items)
                    rememberAnimeAll(airingRes.items)
                    rememberAnimeAll(seasonalRes.items)

                    _uiState.update { current ->
                        val nextTrending = trendingRes.items.ifEmpty { current.trendingAnime }
                        val nextAiring = airingRes.items.ifEmpty { current.topAiringAnime }
                        val nextSeasonal = seasonalRes.items.ifEmpty { current.seasonalAnime }
                        val isDefaultExplore = current.selectedGenre == "All" &&
                            current.selectedStatus == "All" &&
                            current.selectedExploreSort == ExploreSort.POPULAR &&
                            current.searchQuery.isBlank() &&
                            explorePage == 1
                        val combinedExplore = (nextTrending + nextSeasonal + nextAiring).distinctBy { it.id }
                        current.copy(
                            isLoadingHome = false,
                            isRefreshingHome = false,
                            homeFeedOffline = false,
                            trendingAnime = nextTrending,
                            topAiringAnime = nextAiring,
                            seasonalAnime = nextSeasonal,
                            exploreCatalog = if (isDefaultExplore && combinedExplore.isNotEmpty()) {
                                combinedExplore
                            } else {
                                current.exploreCatalog
                            }
                        )
                    }
                    val snapshotNow = _uiState.value
                    CatalogDiskCache.saveSnapshotAsync(
                        snapshotNow.trendingAnime,
                        snapshotNow.topAiringAnime,
                        snapshotNow.seasonalAnime
                    )
                    onFinished?.invoke(true)
                } else {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingHome = false,
                            isRefreshingHome = false,
                            homeFeedOffline = true
                        )
                    }
                    onFinished?.invoke(false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.update { current ->
                    current.copy(
                        isLoadingHome = false,
                        isRefreshingHome = false,
                        homeFeedOffline = true
                    )
                }
                onFinished?.invoke(false)
            }
        }
    }

    private fun rememberAnime(anime: Anime) {
        knownAnimeMap[anime.id] = anime
        _allAnime.value = knownAnimeMap.values.toList()
    }

    private fun rememberAnimeAll(items: Iterable<Anime>) {
        items.forEach { knownAnimeMap[it.id] = it }
        _allAnime.value = knownAnimeMap.values.toList()
    }

    val allAnime: List<Anime>
        get() = _allAnime.value

    fun selectTab(tab: NavTab) {
        leaveWatchTogetherIfActive()
        _uiState.update {
            it.copy(
                currentTab = tab,
                selectedAnime = null,
                isOfflineDownloadsOnly = false,
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false,
                showPluginsScreen = false,
                showCharacterSheet = false
            )
        }
    }

    fun selectLibraryTab(tab: LibraryTab) {
        _uiState.update { it.copy(selectedLibraryTab = tab) }
    }

    fun openDownloads() {
        _uiState.update {
            it.copy(
                currentTab = NavTab.WATCHLIST,
                selectedLibraryTab = LibraryTab.DOWNLOADS,
                selectedAnime = null,
                isOfflineDownloadsOnly = false,
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false,
                showPluginsScreen = false,
                showCharacterSheet = false
            )
        }
    }

    fun openWatchHistory() {
        _uiState.update {
            it.copy(
                currentTab = NavTab.WATCHLIST,
                selectedLibraryTab = LibraryTab.HISTORY,
                selectedAnime = null,
                isOfflineDownloadsOnly = false,
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false,
                showPluginsScreen = false,
                showCharacterSheet = false
            )
        }
    }

    fun openSavedWatchlist() {
        _uiState.update {
            it.copy(
                currentTab = NavTab.WATCHLIST,
                selectedLibraryTab = LibraryTab.SAVED,
                selectedAnime = null,
                isOfflineDownloadsOnly = false,
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false,
                showPluginsScreen = false,
                showCharacterSheet = false
            )
        }
    }

    fun openExploreSection(section: HomeSection) {
        val current = _uiState.value
        val (targetStatus, targetSort, seedList) = when (section) {
            HomeSection.TRENDING -> Triple("All", ExploreSort.TRENDING, current.trendingAnime)
            HomeSection.TOP_AIRING -> Triple("Airing", ExploreSort.POPULAR, current.topAiringAnime)
            HomeSection.SEASONAL -> Triple("All", ExploreSort.SEASONAL, current.seasonalAnime)
        }
        _uiState.update {
            it.copy(
                currentTab = NavTab.EXPLORE,
                selectedAnime = null,
                isOfflineDownloadsOnly = false,
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false,
                showPluginsScreen = false,
                showCharacterSheet = false,
                searchQuery = "",
                isSearching = false,
                searchResults = emptyList(),
                selectedGenre = "All",
                selectedStatus = targetStatus,
                selectedExploreSort = targetSort,
                exploreCatalog = seedList.ifEmpty { it.exploreCatalog }
            )
        }
        refreshExploreCatalog()
    }

    fun openPlugins(manga: Boolean = false, extensions: Boolean = false) {
        _uiState.update {
            it.copy(showPluginsScreen = true, openMangaPlugins = manga, openExtensions = extensions)
        }
    }

    fun closePlugins() {
        _uiState.update { it.copy(showPluginsScreen = false) }
    }

    fun requestChapter(chapter: String?) {
        _uiState.update { it.copy(continuationChapter = chapter) }
    }

    fun openAnime(anime: Anime) = openAnimeAtChapter(anime, null)

    internal fun openAnimeAtChapter(anime: Anime, chapter: String?) {
        val cached = knownAnimeMap[anime.id]
        val initial = if (cached != null && cached.isDetailsLoaded) cached else anime
        knownAnimeMap[initial.id] = initial

        detailJob?.cancel()
        extrasJob?.cancel()
        characterJob?.cancel()
        seasonsJob?.cancel()

        _uiState.update {
            val keepPlayback = it.playingEpisode?.first?.id == initial.id
            it.copy(
                selectedAnime = initial,
                continuationChapter = chapter,
                isOfflineDownloadsOnly = false,
                isLoadingDetails = !initial.isDetailsLoaded,
                isLoadingCatalogEpisodes = true,
                selectedAnimeExtras = AnimeExtras(
                    streamingPlatforms = initial.streamingPlatforms,
                    externalLinks = initial.externalLinks
                ),
                isLoadingExtras = false,
                selectedCharacter = null,
                selectedCharacterPictures = emptyList(),
                showCharacterSheet = false,
                playingEpisode = if (keepPlayback) it.playingEpisode else null,
                playingInitialPositionMs = if (keepPlayback) it.playingInitialPositionMs else 0L,
                isPlayerFullscreen = if (keepPlayback) it.isPlayerFullscreen else false
            )
        }

        detailJob = viewModelScope.launch {
            try {
                // 1) Enrich full MAL details + TMDB/Kitsu/AniList art fallback chain
                val baseEnriched = if (initial.isDetailsLoaded) {
                    initial
                } else {
                    AnimeRepository.enrichAnimeDetails(initial)
                }
                val nowSec = System.currentTimeMillis() / 1000L
                val isOngoing = baseEnriched.status.contains("air", ignoreCase = true) ||
                    baseEnriched.status.contains("upcom", ignoreCase = true) ||
                    baseEnriched.status.contains("not yet", ignoreCase = true)
                val needsCountdownRefresh = isOngoing && (
                    baseEnriched.nextAiringAtSec == null || baseEnriched.nextAiringAtSec <= nowSec
                )
                val enriched = if (initial.isDetailsLoaded && needsCountdownRefresh) {
                    val fresh = AnimeRepository.refreshNextAiring(baseEnriched, forceRefresh = baseEnriched.nextAiringAtSec != null)
                    if (fresh != null) {
                        baseEnriched.copy(nextAiringEpisode = fresh.first, nextAiringAtSec = fresh.second)
                    } else {
                        baseEnriched
                    }
                } else {
                    baseEnriched
                }
                knownAnimeMap[enriched.id] = enriched
                _uiState.update { current ->
                    if (current.selectedAnime?.id == initial.id) {
                        current.copy(
                            selectedAnime = enriched,
                            isLoadingDetails = false,
                            selectedAnimeExtras = current.selectedAnimeExtras.copy(
                                streamingPlatforms = enriched.streamingPlatforms.ifEmpty { current.selectedAnimeExtras.streamingPlatforms }
                            )
                        )
                    } else current
                }

                // 2) Resolve episodes via MAL + TMDB -> Kitsu -> AniList stills/titles
                val resolvedEpisodes = AnimeRepository.getResolvedEpisodes(enriched)
                if (resolvedEpisodes.isNotEmpty()) {
                    val withEps = enriched.copy(episodeList = resolvedEpisodes)
                    knownAnimeMap[withEps.id] = withEps
                    _uiState.update { current ->
                        val active = current.playingEpisode
                        val updatedPlaying = if (active != null && active.first.id == withEps.id) {
                            val updatedEp = withEps.episodeList.firstOrNull { it.episodeNumber == active.second.episodeNumber }
                                ?: active.second
                            withEps to updatedEp
                        } else {
                            active
                        }
                        if (current.selectedAnime?.id == initial.id) {
                            current.copy(
                                selectedAnime = withEps,
                                isLoadingCatalogEpisodes = false,
                                playingEpisode = updatedPlaying
                            )
                        } else {
                            current.copy(playingEpisode = updatedPlaying)
                        }
                    }
                } else {
                    _uiState.update { current ->
                        if (current.selectedAnime?.id == initial.id) {
                            current.copy(isLoadingCatalogEpisodes = false)
                        } else current
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                _uiState.update { current ->
                    if (current.selectedAnime?.id == initial.id) {
                        current.copy(isLoadingDetails = false, isLoadingCatalogEpisodes = false)
                    } else current
                }
            }
        }
    }

    fun openAnimeByMalId(malId: Int, fallbackTitle: String, fallbackImage: String? = null) {
        val existing = knownAnimeMap["mal_$malId"] ?: knownAnimeMap.values.firstOrNull { it.malId == malId }
        if (existing != null) {
            openAnime(existing)
            return
        }
        val placeholder = Anime(
            id = "mal_$malId",
            title = fallbackTitle,
            japaneseTitle = "",
            synopsis = "Loading MyAnimeList details...",
            score = 0.0,
            episodes = 0,
            duration = "24m",
            status = "Completed",
            season = "TV",
            year = 0,
            genres = emptyList(),
            studio = "Loading...",
            coverUrl = fallbackImage ?: "https://images.unsplash.com/photo-1578632767115-351597cf2477?w=600&auto=format&fit=crop&q=60",
            bannerUrl = fallbackImage ?: "https://images.unsplash.com/photo-1578632767115-351597cf2477?w=600&auto=format&fit=crop&q=60",
            malId = malId
        )
        openAnime(placeholder)
    }

    fun refreshSelectedAnime() {
        val current = _uiState.value.selectedAnime ?: return
        val reset = current.copy(
            isDetailsLoaded = false,
            nextAiringEpisode = null,
            nextAiringAtSec = null
        )
        knownAnimeMap[reset.id] = reset
        openAnime(reset)
    }

    fun refreshNextAiringForSelected() {
        val current = _uiState.value.selectedAnime ?: return
        viewModelScope.launch {
            val fresh = try {
                AnimeRepository.refreshNextAiring(current, forceRefresh = true)
            } catch (_: Exception) {
                null
            }
            _uiState.update { state ->
                val active = state.selectedAnime
                if (active?.id != current.id) {
                    state
                } else {
                    val updated = active.copy(
                        nextAiringEpisode = fresh?.first,
                        nextAiringAtSec = fresh?.second
                    )
                    knownAnimeMap[updated.id] = updated
                    state.copy(selectedAnime = updated)
                }
            }
        }
    }

    fun loadCharactersForSelected() {
        val anime = _uiState.value.selectedAnime ?: return
        val malId = anime.malId ?: return
        if (_uiState.value.selectedAnimeExtras.charactersLoaded) return

        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingExtras = true) }
            try {
                val chars = AnimeRepository.getCharacters(malId)
                _uiState.update { current ->
                    if (current.selectedAnime?.id == anime.id) {
                        current.copy(
                            isLoadingExtras = false,
                            selectedAnimeExtras = current.selectedAnimeExtras.copy(
                                characters = chars,
                                charactersLoaded = true
                            )
                        )
                    } else current
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingExtras = false) }
            }
        }
    }

    fun loadMediaForSelected() {
        val anime = _uiState.value.selectedAnime ?: return
        val malId = anime.malId ?: return
        if (_uiState.value.selectedAnimeExtras.mediaLoaded) return

        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingExtras = true) }
            try {
                val (themes, videos, pictures) = AnimeRepository.loadMediaExtras(malId)
                _uiState.update { current ->
                    if (current.selectedAnime?.id == anime.id) {
                        current.copy(
                            isLoadingExtras = false,
                            selectedAnimeExtras = current.selectedAnimeExtras.copy(
                                themes = themes,
                                videos = videos,
                                pictures = pictures,
                                mediaLoaded = true
                            )
                        )
                    } else current
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingExtras = false) }
            }
        }
    }

    /** Loads the prequel/sequel chain and related movies for the Details tab. Safe to call repeatedly; runs once per opened anime. */
    fun loadSeasonsForSelected() {
        val anime = _uiState.value.selectedAnime ?: return
        val malId = anime.malId ?: return
        if (_uiState.value.selectedAnimeExtras.seasonsLoaded) return

        seasonsJob?.cancel()
        seasonsJob = viewModelScope.launch {
            val franchise = try {
                AnimeRepository.loadFranchiseSections(malId)
            } catch (_: Exception) {
                AnimeFranchiseSections()
            }
            _uiState.update { current ->
                if (current.selectedAnime?.id == anime.id) {
                    current.copy(
                        selectedAnimeExtras = current.selectedAnimeExtras.copy(
                            seasons = franchise.seasons,
                            movies = franchise.movies,
                            seasonsLoaded = true
                        )
                    )
                } else current
            }
        }
    }

    fun loadMoreForSelected() {
        val anime = _uiState.value.selectedAnime ?: return
        val malId = anime.malId ?: return
        if (_uiState.value.selectedAnimeExtras.moreLoaded) return

        extrasJob?.cancel()
        extrasJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingExtras = true) }
            try {
                val (recs, external, streaming) = AnimeRepository.loadMoreExtras(malId)
                _uiState.update { current ->
                    if (current.selectedAnime?.id == anime.id) {
                        current.copy(
                            isLoadingExtras = false,
                            selectedAnimeExtras = current.selectedAnimeExtras.copy(
                                recommendations = recs,
                                externalLinks = external,
                                streamingPlatforms = streaming.ifEmpty { current.selectedAnimeExtras.streamingPlatforms },
                                moreLoaded = true
                            )
                        )
                    } else current
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingExtras = false) }
            }
        }
    }

    fun openCharacter(characterId: Int) {
        characterJob?.cancel()
        _uiState.update {
            it.copy(
                showCharacterSheet = true,
                isLoadingCharacter = true,
                selectedCharacter = null,
                selectedCharacterPictures = emptyList()
            )
        }
        characterJob = viewModelScope.launch {
            try {
                val (details, pics) = AnimeRepository.getCharacterDetails(characterId)
                _uiState.update {
                    it.copy(
                        selectedCharacter = details,
                        selectedCharacterPictures = pics,
                        isLoadingCharacter = false
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingCharacter = false) }
            }
        }
    }

    fun closeCharacter() {
        characterJob?.cancel()
        _uiState.update { it.copy(showCharacterSheet = false) }
    }

    fun closeAnime() {
        leaveWatchTogetherIfActive()
        detailJob?.cancel()
        extrasJob?.cancel()
        characterJob?.cancel()
        seasonsJob?.cancel()
        _uiState.update {
            it.copy(
                selectedAnime = null,
                isOfflineDownloadsOnly = false,
                showCharacterSheet = false,
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false
            )
        }
    }

    fun playEpisode(anime: Anime, episode: Episode, startPositionMs: Long? = null) {
        if (!_uiState.value.isOfflineDownloadsOnly || anime.id !in knownAnimeMap) {
            knownAnimeMap[anime.id] = anime
        }
        val resumeMs = (startPositionMs ?: WatchHistoryStore.getResumePositionMs(anime.id, episode.episodeNumber))
            .coerceAtLeast(0L)
        SmartDownloadCleanup.onActivePlaybackChanged(
            SmartDownloadCleanup.playbackKey(anime.id, episode.episodeNumber)
        )
        WatchHistoryStore.recordProgress(
            anime = anime,
            episode = episode,
            positionMs = resumeMs,
            durationMs = 0L,
            isPlaybackStart = true,
        )
        _uiState.update { current ->
            val preserveFullscreen = current.playingEpisode?.first?.id == anime.id && current.isPlayerFullscreen
            current.copy(
                playingEpisode = anime to episode,
                playingInitialPositionMs = resumeMs,
                isPlayerFullscreen = preserveFullscreen
            )
        }
    }

    fun setPlayerFullscreen(fullscreen: Boolean) {
        _uiState.update { current ->
            current.copy(isPlayerFullscreen = fullscreen && current.playingEpisode != null)
        }
    }

    fun updatePlayingAnimeEpisodes(animeWithEpisodes: Anime) {
        if (!_uiState.value.isOfflineDownloadsOnly) {
            knownAnimeMap[animeWithEpisodes.id] = animeWithEpisodes
        }
        _uiState.update { current ->
            val active = current.playingEpisode ?: return@update current
            if (active.first.id != animeWithEpisodes.id || animeWithEpisodes.episodeList.isEmpty()) {
                return@update current
            }
            val updatedEp = animeWithEpisodes.episodeList.firstOrNull { it.episodeNumber == active.second.episodeNumber }
                ?: active.second
            current.copy(playingEpisode = animeWithEpisodes to updatedEp)
        }
    }

    fun resumeFromHistory(entry: WatchHistoryEntry) {
        val baseAnime = knownAnimeMap[entry.anime.id] ?: entry.anime
        val matchedEpisode = baseAnime.episodeList.firstOrNull { it.episodeNumber == entry.episodeNumber }
            ?: entry.toEpisode()
        val resumeMs = if (entry.isNearlyFinished) 0L else entry.positionMs.coerceAtLeast(0L)
        openAnime(baseAnime)
        playEpisode(baseAnime, matchedEpisode, startPositionMs = resumeMs)
    }

    fun buildDownloadAnimeFallback(animeId: String, animeTitle: String, thumbnail: String): Anime =
        knownAnimeMap[animeId] ?: Anime(
            id = animeId,
            title = animeTitle.ifBlank { animeId },
            japaneseTitle = "",
            synopsis = "",
            score = 0.0,
            episodes = 0,
            duration = "",
            status = "",
            season = "",
            year = 0,
            genres = emptyList(),
            studio = "",
            coverUrl = thumbnail,
            bannerUrl = thumbnail,
            malId = animeId.removePrefix("mal_").toIntOrNull(),
        )

    fun playDownloadedEpisode(
        animeId: String,
        animeTitle: String,
        thumbnail: String,
        episodeNumber: Int,
        episodeTitle: String,
        episodeId: String?,
    ) {
        val baseAnime = buildDownloadAnimeFallback(animeId, animeTitle, thumbnail)
        val fallbackThumb = thumbnail.ifBlank { baseAnime.bannerUrl.ifBlank { baseAnime.coverUrl } }
        val completedEps = DownloadEngine.completedEpisodesForAnime(
            downloadsMap = DownloadEngine.downloads.value,
            animeId = animeId,
            metadataEpisodes = baseAnime.episodeList,
            fallbackThumbnail = fallbackThumb,
        )
        val matchedEpisode = completedEps.firstOrNull { it.episodeNumber == episodeNumber }
            ?: baseAnime.episodeList.firstOrNull { it.episodeNumber == episodeNumber }
            ?: Episode(
                id = episodeId.orEmpty(),
                episodeNumber = episodeNumber,
                title = episodeTitle.ifBlank { "Episode $episodeNumber" },
                duration = baseAnime.duration,
                thumbnail = fallbackThumb,
            )
        val offlineAnime = baseAnime.copy(
            episodeList = completedEps.ifEmpty { listOf(matchedEpisode) },
        )

        detailJob?.cancel()
        extrasJob?.cancel()
        characterJob?.cancel()
        seasonsJob?.cancel()

        val resumeMs = WatchHistoryStore.getResumePositionMs(animeId, episodeNumber).coerceAtLeast(0L)
        SmartDownloadCleanup.onActivePlaybackChanged(
            SmartDownloadCleanup.playbackKey(animeId, episodeNumber)
        )
        WatchHistoryStore.recordProgress(
            anime = offlineAnime,
            episode = matchedEpisode,
            positionMs = resumeMs,
            durationMs = 0L,
            isPlaybackStart = true,
        )
        _uiState.update { current ->
            val preserveFullscreen = current.playingEpisode?.first?.id == animeId && current.isPlayerFullscreen
            current.copy(
                selectedAnime = offlineAnime,
                continuationChapter = null,
                isOfflineDownloadsOnly = true,
                isLoadingDetails = false,
                isLoadingCatalogEpisodes = false,
                selectedAnimeExtras = AnimeExtras(
                    streamingPlatforms = offlineAnime.streamingPlatforms,
                    externalLinks = offlineAnime.externalLinks,
                ),
                isLoadingExtras = false,
                selectedCharacter = null,
                selectedCharacterPictures = emptyList(),
                showCharacterSheet = false,
                playingEpisode = offlineAnime to matchedEpisode,
                playingInitialPositionMs = resumeMs,
                isPlayerFullscreen = preserveFullscreen,
            )
        }
    }

    fun openAnimeFromDownload(animeId: String, animeTitle: String, thumbnail: String) {
        val baseAnime = buildDownloadAnimeFallback(animeId, animeTitle, thumbnail)
        val fallbackThumb = thumbnail.ifBlank { baseAnime.bannerUrl.ifBlank { baseAnime.coverUrl } }
        val completedEps = DownloadEngine.completedEpisodesForAnime(
            downloadsMap = DownloadEngine.downloads.value,
            animeId = animeId,
            metadataEpisodes = baseAnime.episodeList,
            fallbackThumbnail = fallbackThumb,
        )
        val offlineAnime = baseAnime.copy(episodeList = completedEps)

        detailJob?.cancel()
        extrasJob?.cancel()
        characterJob?.cancel()
        seasonsJob?.cancel()

        _uiState.update { current ->
            val keepPlayback = current.playingEpisode?.first?.id == animeId
            current.copy(
                selectedAnime = offlineAnime,
                continuationChapter = null,
                isOfflineDownloadsOnly = true,
                isLoadingDetails = false,
                isLoadingCatalogEpisodes = false,
                selectedAnimeExtras = AnimeExtras(
                    streamingPlatforms = offlineAnime.streamingPlatforms,
                    externalLinks = offlineAnime.externalLinks,
                ),
                isLoadingExtras = false,
                selectedCharacter = null,
                selectedCharacterPictures = emptyList(),
                showCharacterSheet = false,
                playingEpisode = if (keepPlayback) current.playingEpisode else null,
                playingInitialPositionMs = if (keepPlayback) current.playingInitialPositionMs else 0L,
                isPlayerFullscreen = if (keepPlayback) current.isPlayerFullscreen else false,
            )
        }
    }

    fun exitOfflineDownloadsMode() {
        val selected = _uiState.value.selectedAnime ?: return
        val fullAnime = knownAnimeMap[selected.id] ?: selected
        openAnimeAtChapter(fullAnime, _uiState.value.continuationChapter)
    }

    fun saveWatchProgress(anime: Anime, episode: Episode, positionMs: Long, durationMs: Long) {
        if (positionMs <= 0L && durationMs <= 0L) return
        val playing = _uiState.value.playingEpisode
        val newlyWatched = WatchHistoryStore.recordProgress(
            anime = anime,
            episode = episode,
            positionMs = positionMs,
            durationMs = durationMs,
            updateRecentHistory = playing == null ||
                (playing.first.id == anime.id && playing.second.episodeNumber == episode.episodeNumber),
        )
        if (newlyWatched) {
            SmartDownloadCleanup.onPlaybackEpisodeWatched(anime.id, episode.episodeNumber)
        }
    }

    fun removeHistoryItem(animeId: String) {
        WatchHistoryStore.removeHistoryItem(animeId)
    }

    fun removeHistoryItemWithUndo(animeId: String): RemovedHistorySnapshot? =
        WatchHistoryStore.removeHistoryItemWithSnapshot(animeId)

    fun clearWatchHistory() {
        WatchHistoryStore.clearHistory()
    }

    fun clearWatchHistoryWithUndo(): RemovedHistorySnapshot? =
        WatchHistoryStore.clearHistoryWithSnapshot()

    fun restoreWatchHistory(snapshot: RemovedHistorySnapshot) {
        snapshot.entries.forEach { rememberAnime(it.anime) }
        WatchHistoryStore.restoreHistory(snapshot)
    }

    fun applyWatchTogetherEpisodeSwitch(
        animeId: String,
        episodeNumber: Int,
        startPositionMs: Long = 0L,
    ) {
        val current = _uiState.value
        val existingAnime = current.playingEpisode?.first?.takeIf { it.id == animeId }
            ?: current.selectedAnime?.takeIf { it.id == animeId }
            ?: knownAnimeMap[animeId]
        val malId = animeId.removePrefix("mal_").toIntOrNull()
        val targetAnime = existingAnime ?: Anime(
            id = animeId,
            title = if (malId != null) "Watch Party" else animeId,
            japaneseTitle = "",
            synopsis = "",
            score = 0.0,
            episodes = episodeNumber,
            duration = "24m",
            status = "Airing",
            season = "",
            year = 0,
            genres = emptyList(),
            studio = "",
            coverUrl = "",
            bannerUrl = "",
            malId = malId,
        )
        val targetEp = targetAnime.episodeList.firstOrNull { it.episodeNumber == episodeNumber }
            ?: Episode(
                id = "${targetAnime.id}_ep_$episodeNumber",
                episodeNumber = episodeNumber,
                title = "Episode $episodeNumber",
                duration = targetAnime.duration.ifBlank { "24m" },
                thumbnail = targetAnime.bannerUrl.ifBlank { targetAnime.coverUrl },
            )
        if (current.selectedAnime?.id != targetAnime.id) {
            openAnime(targetAnime)
        }
        playEpisode(targetAnime, targetEp, startPositionMs = startPositionMs.coerceAtLeast(0L))
    }

    private fun leaveWatchTogetherIfActive() {
        val wt = watchTogether.state.value
        if (wt.isSessionActive || wt.phase is WatchTogetherPhase.Joining) {
            watchTogether.leaveRoom()
        }
    }

    fun closePlayer() {
        leaveWatchTogetherIfActive()
        _uiState.update {
            it.copy(
                playingEpisode = null,
                playingInitialPositionMs = 0L,
                isPlayerFullscreen = false
            )
        }
        SmartDownloadCleanup.onActivePlaybackChanged(null)
    }

    override fun onCleared() {
        watchTogether.dispose()
        super.onCleared()
    }

    fun toggleWatchlist(animeId: String) {
        toggleWatchlistWithUndo(animeId)
    }

    fun toggleWatchlistWithUndo(animeId: String): WatchlistToggleResult? {
        val anime = knownAnimeMap[animeId]
            ?: _uiState.value.selectedAnime?.takeIf { it.id == animeId }
            ?: _uiState.value.savedWatchlist.firstOrNull { it.id == animeId }
        return if (anime != null) {
            WatchHistoryStore.toggleWatchlistWithResult(anime)
        } else {
            WatchHistoryStore.removeFromWatchlist(animeId)
            null
        }
    }

    fun restoreWatchlistItem(anime: Anime, index: Int = 0) {
        rememberAnime(anime)
        WatchHistoryStore.restoreWatchlistItem(anime, index)
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(isSearching = false, searchResults = emptyList()) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(320) // Debounce typing
            runSearch(trimmed)
        }
    }

    fun submitSearch(query: String) {
        val trimmed = query.trim()
        _uiState.update { it.copy(searchQuery = trimmed) }
        searchJob?.cancel()

        if (trimmed.isBlank()) {
            _uiState.update { it.copy(isSearching = false, searchResults = emptyList()) }
            return
        }

        CatalogConfig.addRecentSearch(trimmed)
        searchJob = viewModelScope.launch {
            runSearch(trimmed)
        }
    }

    fun removeRecentSearch(query: String) {
        CatalogConfig.removeRecentSearch(query)
    }

    fun clearRecentSearches() {
        CatalogConfig.clearRecentSearches()
    }

    private suspend fun runSearch(trimmedQuery: String) {
        _uiState.update { it.copy(isSearching = true) }
        try {
            val res = AnimeRepository.searchOnlineWithSource(trimmedQuery)
            rememberAnimeAll(res.results)
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchResults = res.results,
                    searchSource = res.source
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _uiState.update { it.copy(isSearching = false) }
        }
    }

    fun selectGenre(genre: String) {
        _uiState.update { it.copy(selectedGenre = genre) }
        refreshExploreCatalog()
    }

    fun selectStatus(status: String) {
        _uiState.update { it.copy(selectedStatus = status) }
        refreshExploreCatalog()
    }

    fun selectExploreSort(sort: ExploreSort) {
        _uiState.update { it.copy(selectedExploreSort = sort) }
        refreshExploreCatalog()
    }

    fun resetExploreFilters() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                isSearching = false,
                searchResults = emptyList(),
                selectedGenre = "All",
                selectedStatus = "All",
                selectedExploreSort = ExploreSort.POPULAR
            )
        }
        refreshExploreCatalog()
    }

    private fun refreshExploreCatalog() {
        val snapshot = _uiState.value
        val genre = snapshot.selectedGenre
        val status = snapshot.selectedStatus
        val sort = snapshot.selectedExploreSort
        browseJob?.cancel()
        loadMoreBrowseJob?.cancel()
        explorePage = 1
        browseJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBrowsingCatalog = true,
                    isLoadingMoreExplore = false,
                    canLoadMoreExplore = true
                )
            }
            try {
                val items = AnimeRepository.browseCatalog(genre = genre, status = status, sort = sort, page = 1)
                rememberAnimeAll(items)
                _uiState.update {
                    it.copy(
                        exploreCatalog = items,
                        isBrowsingCatalog = false,
                        canLoadMoreExplore = items.size >= 20
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isBrowsingCatalog = false) }
            }
        }
    }

    fun loadMoreExplore() {
        val snapshot = _uiState.value
        if (snapshot.searchQuery.isNotBlank()) return
        if (snapshot.isBrowsingCatalog || snapshot.isLoadingMoreExplore || !snapshot.canLoadMoreExplore) return
        val genre = snapshot.selectedGenre
        val status = snapshot.selectedStatus
        val sort = snapshot.selectedExploreSort
        val nextPage = explorePage + 1
        loadMoreBrowseJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreExplore = true) }
            try {
                val pageItems = AnimeRepository.browseCatalog(genre = genre, status = status, sort = sort, page = nextPage)
                rememberAnimeAll(pageItems)
                explorePage = nextPage
                _uiState.update { current ->
                    val merged = (current.exploreCatalog + pageItems).distinctBy { it.id }
                    val addedNew = merged.size > current.exploreCatalog.size
                    current.copy(
                        exploreCatalog = merged,
                        isLoadingMoreExplore = false,
                        canLoadMoreExplore = addedNew && pageItems.size >= 20
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMoreExplore = false) }
            }
        }
    }

    fun saveTmdbApiKey(apiKey: String) {
        CatalogConfig.setTmdbApiKey(apiKey)
    }

    fun setAutoPlayNext(enabled: Boolean) {
        CatalogConfig.setAutoPlayNext(enabled)
    }

    fun setAnimeUpscaleEnabled(enabled: Boolean) {
        CatalogConfig.setAnimeUpscaleEnabled(enabled)
    }

    fun setAnimeLineSharpening(enabled: Boolean) {
        CatalogConfig.setAnimeLineSharpening(enabled)
    }

    fun setAnimeUpscaleQuality(quality: AnimeUpscaleQuality) {
        CatalogConfig.setAnimeUpscaleQuality(quality)
    }

    fun setAnimeSharpenStrength(strength: AnimeSharpenStrength) {
        CatalogConfig.setAnimeSharpenStrength(strength)
    }

    fun setAnimeDebandEnabled(enabled: Boolean) {
        CatalogConfig.setAnimeDebandEnabled(enabled)
    }

    fun setAnimeTarget4kEnabled(enabled: Boolean) {
        CatalogConfig.setAnimeTarget4kEnabled(enabled)
    }

    fun clearCatalogCache() {
        CatalogCache.clear()
        CatalogDiskCache.clear()
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }
}
