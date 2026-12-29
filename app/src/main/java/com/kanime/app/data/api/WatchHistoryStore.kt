package com.kanime.app.data.api

import com.kanime.app.data.anilist.target

import android.content.Context
import android.content.SharedPreferences
import com.kanime.app.data.backup.AnimeLibraryPayload
import com.kanime.app.data.backup.BackupCodec
import com.kanime.app.data.backup.BackupCodec.capPositions
import com.kanime.app.data.backup.RestoreMode
import androidx.compose.runtime.Immutable
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class WatchHistoryEntry(
    val anime: Anime,
    val episodeNumber: Int,
    val episodeTitle: String,
    val episodeThumbnail: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAtMs: Long,
    val manuallyCompleted: Boolean = false,
) {
    val progressFraction: Float
        get() = when {
            manuallyCompleted -> 1f
            durationMs > 0L -> (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val isNearlyFinished: Boolean
        get() = manuallyCompleted ||
            (durationMs > 60_000L && (progressFraction >= 0.95f || (durationMs - positionMs) <= 15_000L))

    fun toEpisode(): Episode = Episode(
        id = "${anime.id}_ep_$episodeNumber",
        episodeNumber = episodeNumber,
        title = episodeTitle.ifBlank { "Episode $episodeNumber" },
        duration = anime.duration.ifBlank { "24m" },
        thumbnail = episodeThumbnail.ifBlank { anime.bannerUrl.ifBlank { anime.coverUrl } },
    )
}

/** How far into one episode the viewer got. Used for progress bars, watched marks and "Continue Ep N". */
data class EpisodeProgress(
    val positionMs: Long,
    val durationMs: Long,
    val completedWithoutPosition: Boolean = false,
) {
    val fraction: Float
        get() = when {
            completedWithoutPosition -> 1f
            durationMs > 0L -> (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    /** Credits or the final 10%. Short episodes must not count as watched when first opened. */
    val isWatched: Boolean
        get() = completedWithoutPosition ||
            (durationMs > 0L && (fraction >= 0.90f || (positionMs >= 90_000L && remainingMs <= 90_000L)))

    /** Started, but not finished. */
    val isInProgress: Boolean
        get() = !isWatched && positionMs >= 3_000L && durationMs > 0L

    val remainingMs: Long
        get() = (durationMs - positionMs).coerceAtLeast(0L)
}

/** Snapshot of removed watch-history data for Snackbar Undo restoration. */
@Immutable
data class RemovedHistorySnapshot(
    val entries: List<WatchHistoryEntry>,
    val positions: Map<String, Pair<Long, Long>>,
    val watchedKeys: Set<String>,
)

/** Result of toggling an anime in the saved watchlist, carrying index metadata for Undo. */
data class WatchlistToggleResult(
    val anime: Anime,
    val isNowSaved: Boolean,
    val previousIndex: Int = -1,
    val updatedIds: Set<String>,
)

/**
 * Persists user-saved Watchlist items (no default auto-favorites) and Watch History with exact
 * playback resume timestamps across app restarts.
 */
object WatchHistoryStore {
    private const val PREFS_NAME = "kanime_user_library_prefs"
    private const val KEY_WATCHLIST = "saved_watchlist_v1"
    private const val KEY_HISTORY = "watch_history_v1"
    private const val KEY_EPISODE_POSITIONS = "episode_positions_v1"
    private const val KEY_WATCHED_EPISODES = "watched_episodes_v1"
    private const val MAX_HISTORY_ITEMS = 60
    private const val MAX_EPISODE_POSITIONS = 250

    private var prefs: SharedPreferences? = null

    private val _watchlist = MutableStateFlow<List<Anime>>(emptyList())
    val watchlistFlow: StateFlow<List<Anime>> = _watchlist.asStateFlow()

    private val _watchlistIds = MutableStateFlow<Set<String>>(emptySet())
    val watchlistIdsFlow: StateFlow<Set<String>> = _watchlistIds.asStateFlow()

    private val _history = MutableStateFlow<List<WatchHistoryEntry>>(emptyList())
    val historyFlow: StateFlow<List<WatchHistoryEntry>> = _history.asStateFlow()

    // Key: "<animeId>:<episodeNumber>" -> Pair(positionMs, durationMs)
    private val episodePositions = LinkedHashMap<String, Pair<Long, Long>>()

    private val _episodeProgress = MutableStateFlow<Map<String, EpisodeProgress>>(emptyMap())

    /** Per-episode progress for every tracked episode, keyed "<animeId>:<episodeNumber>". */
    val episodeProgressFlow: StateFlow<Map<String, EpisodeProgress>> = _episodeProgress.asStateFlow()

    // Keep completed episodes visible even after a rewatch or eviction from the resume cache.
    private val _watchedEpisodeKeys = MutableStateFlow<Set<String>>(emptySet())
    internal val watchedEpisodeKeysFlow = _watchedEpisodeKeys.asStateFlow()

    // Ignore periodic and final saves from playback that predates a manual edit.
    private val manuallyEditedKeys = mutableSetOf<String>()

    /** Progress of every tracked episode of one anime, keyed by episode number. */
    fun progressByEpisode(all: Map<String, EpisodeProgress>, animeId: String): Map<Int, EpisodeProgress> {
        val prefix = "$animeId:"
        val result = HashMap<Int, EpisodeProgress>()
        for ((key, value) in all) {
            if (!key.startsWith(prefix)) continue
            val number = key.substring(prefix.length).toIntOrNull() ?: continue
            result[number] = value
        }
        return result
    }

    private val persistExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "KAnime-WatchHistoryIO").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    private fun publishProgress() {
        val snapshot = synchronized(episodePositions) {
            episodePositions.mapValuesTo(HashMap()) { (_, v) -> EpisodeProgress(v.first, v.second) }
        }
        val completed = EpisodeProgress(0L, 0L, completedWithoutPosition = true)
        _watchedEpisodeKeys.value.forEach { key ->
            // A zero-duration playback start is not yet a new resume point.
            if ((snapshot[key]?.durationMs ?: 0L) == 0L) snapshot[key] = completed
        }
        _episodeProgress.value = snapshot
    }

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val savedWatchlist = decodeWatchlist(sp.getString(KEY_WATCHLIST, null))
        val savedHistory = decodeHistory(sp.getString(KEY_HISTORY, null))
        val savedPositions = decodeEpisodePositions(sp.getString(KEY_EPISODE_POSITIONS, null))
        val storedWatched = sp.getStringSet(KEY_WATCHED_EPISODES, null)

        // Merge with any in-memory updates made while IO init was in flight.
        val currentWatchlist = _watchlist.value
        val mergedWatchlist = if (currentWatchlist.isEmpty()) {
            savedWatchlist
        } else {
            (currentWatchlist + savedWatchlist).distinctBy { it.id }
        }
        _watchlist.value = mergedWatchlist
        _watchlistIds.value = mergedWatchlist.map { it.id }.toSet()

        val currentHistory = _history.value
        val mergedHistory = if (currentHistory.isEmpty()) {
            savedHistory
        } else {
            (currentHistory + savedHistory).distinctBy { it.anime.id }.take(MAX_HISTORY_ITEMS)
        }
        _history.value = mergedHistory

        synchronized(episodePositions) {
            savedPositions.forEach { (k, v) -> episodePositions.putIfAbsent(k, v) }
            // Seed from history if not already present
            mergedHistory.forEach { entry ->
                if (entry.manuallyCompleted) return@forEach
                val key = positionKey(entry.anime.id, entry.episodeNumber)
                episodePositions.putIfAbsent(key, entry.positionMs to entry.durationMs)
            }
        }
        val watched = (storedWatched ?: episodePositions.filterValues { (pos, dur) ->
            EpisodeProgress(pos, dur).isWatched
        }.keys) + _watchedEpisodeKeys.value
        _watchedEpisodeKeys.value = watched
        publishProgress()
        prefs = sp
        if (storedWatched == null) {
            persistExecutor.execute {
                sp.edit().putStringSet(KEY_WATCHED_EPISODES, watched).apply()
            }
        }
    }

    @Synchronized
    fun toggleWatchlist(anime: Anime): Set<String> = toggleWatchlistWithResult(anime).updatedIds

    @Synchronized
    fun toggleWatchlistWithResult(anime: Anime): WatchlistToggleResult {
        val current = _watchlist.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == anime.id }
        val isNowSaved: Boolean
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            isNowSaved = false
        } else {
            current.add(0, anime)
            isNowSaved = true
        }
        val snapshot = current.toList()
        _watchlist.value = snapshot
        val ids = snapshot.map { it.id }.toSet()
        _watchlistIds.value = ids
        val targetPrefs = prefs
        if (targetPrefs != null) {
            persistExecutor.execute {
                targetPrefs.edit().putString(KEY_WATCHLIST, encodeWatchlist(snapshot)).apply()
            }
        }
        return WatchlistToggleResult(
            anime = anime,
            isNowSaved = isNowSaved,
            previousIndex = existingIdx,
            updatedIds = ids
        )
    }

    /** Restores a previously removed anime at [index] (or prepends if out of range) if not already saved. */
    @Synchronized
    fun restoreWatchlistItem(anime: Anime, index: Int = 0): Set<String> {
        val current = _watchlist.value.toMutableList()
        if (current.none { it.id == anime.id }) {
            val targetIdx = if (index in 0..current.size) index else 0
            current.add(targetIdx, anime)
            val snapshot = current.toList()
            _watchlist.value = snapshot
            val ids = snapshot.map { it.id }.toSet()
            _watchlistIds.value = ids
            val targetPrefs = prefs
            if (targetPrefs != null) {
                persistExecutor.execute {
                    targetPrefs.edit().putString(KEY_WATCHLIST, encodeWatchlist(snapshot)).apply()
                }
            }
            return ids
        }
        return _watchlistIds.value
    }

    @Synchronized
    fun removeFromWatchlist(animeId: String): Set<String> {
        val updated = _watchlist.value.filterNot { it.id == animeId }
        _watchlist.value = updated
        val ids = updated.map { it.id }.toSet()
        _watchlistIds.value = ids
        val targetPrefs = prefs
        if (targetPrefs != null) {
            persistExecutor.execute {
                targetPrefs.edit().putString(KEY_WATCHLIST, encodeWatchlist(updated)).apply()
            }
        }
        return ids
    }

    private fun recentHistoryWith(entry: WatchHistoryEntry): List<WatchHistoryEntry> = buildList {
        add(entry)
        _history.value.forEach { existing ->
            if (existing.anime.id != entry.anime.id && size < MAX_HISTORY_ITEMS) add(existing)
        }
    }

    private fun completedEntry(anime: Anime, number: Int, episode: Episode?, nowMs: Long) =
        WatchHistoryEntry(
            anime = anime,
            episodeNumber = number,
            episodeTitle = episode?.title.orEmpty().ifBlank { "Episode $number" },
            episodeThumbnail = episode?.thumbnail.orEmpty().ifBlank { anime.bannerUrl.ifBlank { anime.coverUrl } },
            positionMs = 0L,
            durationMs = 0L,
            watchedAtMs = nowMs,
            manuallyCompleted = true
        )

    /** Older manual marks saved only a watched key. Recover the title when its details load. */
    @Synchronized
    fun recoverMissingHistory(anime: Anime, episodes: List<Episode>) {
        if (_history.value.any { it.anime.id == anime.id }) return
        val episode = episodes.asSequence().filter {
            _episodeProgress.value[positionKey(anime.id, it.episodeNumber)]?.completedWithoutPosition == true
        }.maxByOrNull { it.episodeNumber } ?: return
        val history = recentHistoryWith(completedEntry(anime, episode.episodeNumber, episode, System.currentTimeMillis()))
        _history.value = history
        val targetPrefs = prefs ?: return
        persistExecutor.execute {
            targetPrefs.edit().putString(KEY_HISTORY, encodeHistory(history)).apply()
        }
    }

    /** Library has one card per series. Keep a different episode's active resume point on it. */
    @Synchronized
    fun setEpisodeCompleted(anime: Anime, episode: Episode, completed: Boolean) {
        val animeId = anime.id
        val episodeNumber = episode.episodeNumber
        val key = positionKey(animeId, episodeNumber)
        manuallyEditedKeys.add(key)
        if (completed && key !in _watchedEpisodeKeys.value && !episode.isSpecial) {
            com.kanime.app.data.anilist.AniListAccount.completed(anime.target(), episodeNumber)
        }
        val positions = synchronized(episodePositions) {
            episodePositions.remove(key)
            LinkedHashMap(episodePositions)
        }
        val watched = if (completed) _watchedEpisodeKeys.value + key else _watchedEpisodeKeys.value - key
        val previous = _history.value.firstOrNull { it.anime.id == animeId }
        val history = when {
            completed -> {
                val now = System.currentTimeMillis()
                val entry = if (previous != null && previous.episodeNumber != episodeNumber &&
                    previous.positionMs >= 3_000L && !previous.isNearlyFinished
                ) {
                    previous.copy(watchedAtMs = now)
                } else {
                    completedEntry(anime, episodeNumber, episode, now)
                }
                recentHistoryWith(entry)
            }
            previous?.episodeNumber != episodeNumber -> _history.value
            else -> {
                val remaining = watched.asSequence()
                    .filter { it.substringBeforeLast(':') == animeId }
                    .mapNotNull { it.substringAfterLast(':').toIntOrNull() }
                    .maxOrNull()
                val replacement = remaining?.let { number ->
                    val other = anime.episodeList.firstOrNull { it.episodeNumber == number }
                    completedEntry(anime, number, other, previous.watchedAtMs)
                }
                _history.value.mapNotNull { if (it.anime.id == animeId) replacement else it }
            }
        }
        _watchedEpisodeKeys.value = watched
        _history.value = history
        publishProgress()
        persistHistory(history, watched, positions)
    }

    private fun persistHistory(
        history: List<WatchHistoryEntry>,
        watched: Set<String>,
        positions: Map<String, Pair<Long, Long>>
    ) {
        val targetPrefs = prefs ?: return
        persistExecutor.execute {
            targetPrefs.edit()
                .putStringSet(KEY_WATCHED_EPISODES, watched)
                .putString(KEY_HISTORY, encodeHistory(history))
                .putString(KEY_EPISODE_POSITIONS, encodeEpisodePositions(positions))
                .apply()
        }
    }

    /**
     * Records playback progress for [(anime, episode)].
     * Returns `true` when this call newly marks the episode as watched from active playback
     * (never on initial playback start or manual completion edits).
     */
    @Synchronized
    fun recordProgress(
        anime: Anime,
        episode: Episode,
        positionMs: Long,
        durationMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        updateRecentHistory: Boolean = true,
        isPlaybackStart: Boolean = false,
    ): Boolean {
        val safePos = positionMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(0L)
        val key = positionKey(anime.id, episode.episodeNumber)
        if (isPlaybackStart) manuallyEditedKeys.remove(key)
        if (key in manuallyEditedKeys) return false

        val positionsSnapshot: LinkedHashMap<String, Pair<Long, Long>> = synchronized(episodePositions) {
            val existing = episodePositions.remove(key)
            // Starting playback "touches" the entry with an unknown duration. Keep what we already know so
            // opening an episode never wipes its watched mark / progress bar.
            episodePositions[key] = if (safeDur == 0L && existing != null && existing.second > 0L) {
                existing
            } else {
                safePos to safeDur
            }
            while (episodePositions.size > MAX_EPISODE_POSITIONS) {
                val oldestKey = episodePositions.keys.firstOrNull() ?: break
                episodePositions.remove(oldestKey)
            }
            LinkedHashMap(episodePositions)
        }

        val updatedHistory: List<WatchHistoryEntry>? = if (updateRecentHistory) {
            val entry = WatchHistoryEntry(
                anime = anime,
                episodeNumber = episode.episodeNumber,
                episodeTitle = episode.title.ifBlank { "Episode ${episode.episodeNumber}" },
                episodeThumbnail = episode.thumbnail.ifBlank { anime.bannerUrl.ifBlank { anime.coverUrl } },
                positionMs = safePos,
                durationMs = safeDur,
                watchedAtMs = nowMs,
            )
            recentHistoryWith(entry).also { _history.value = it }
        } else {
            null
        }
        val newWatchedSet: Set<String>? = if (key !in _watchedEpisodeKeys.value && EpisodeProgress(safePos, safeDur).isWatched) {
            (_watchedEpisodeKeys.value + key).also { _watchedEpisodeKeys.value = it }
        } else {
            null
        }
        publishProgress()

        val targetPrefs = prefs
        if (targetPrefs != null) {
            persistExecutor.execute {
                val editor = targetPrefs.edit()
                if (updatedHistory != null) {
                    editor.putString(KEY_HISTORY, encodeHistory(updatedHistory))
                }
                if (newWatchedSet != null) {
                    editor.putStringSet(KEY_WATCHED_EPISODES, newWatchedSet)
                }
                editor.putString(KEY_EPISODE_POSITIONS, encodeEpisodePositions(positionsSnapshot)).apply()
            }
        }
        return !isPlaybackStart && newWatchedSet != null
    }

    /**
     * Returns the saved resume timestamp in milliseconds for (animeId, episodeNumber),
     * or 0L if unwatched or already near the end of credits.
     */
    fun getResumePositionMs(animeId: String, episodeNumber: Int): Long {
        val pair = synchronized(episodePositions) {
            episodePositions[positionKey(animeId, episodeNumber)]
        } ?: _history.value
            .firstOrNull { it.anime.id == animeId && it.episodeNumber == episodeNumber }
            ?.let { it.positionMs to it.durationMs }
            ?: return 0L

        val (pos, dur) = pair
        if (pos < 3_000L) return 0L
        if (dur > 60_000L && (pos.toFloat() / dur.toFloat() >= 0.95f || (dur - pos) <= 15_000L)) {
            return 0L
        }
        return pos
    }

    @Synchronized
    fun removeHistoryItem(animeId: String) {
        removeHistoryItemWithSnapshot(animeId)
    }

    /** Removes one anime's watch history and returns a snapshot so the UI can offer Undo. */
    @Synchronized
    fun removeHistoryItemWithSnapshot(animeId: String): RemovedHistorySnapshot? {
        manuallyEditedKeys.removeAll { it.substringBeforeLast(':') == animeId }
        val removedEntries = _history.value.filter { it.anime.id == animeId }
        val prefix = "$animeId:"
        val removedPositions = LinkedHashMap<String, Pair<Long, Long>>()
        val positionsSnapshot = synchronized(episodePositions) {
            val matchingKeys = episodePositions.keys.filter { it.startsWith(prefix) }
            matchingKeys.forEach { key ->
                episodePositions.remove(key)?.let { removedPositions[key] = it }
            }
            LinkedHashMap(episodePositions)
        }
        val removedWatched = _watchedEpisodeKeys.value.filter { it.substringBeforeLast(':') == animeId }.toSet()
        if (removedEntries.isEmpty() && removedPositions.isEmpty() && removedWatched.isEmpty()) {
            return null
        }

        val updated = _history.value.filterNot { it.anime.id == animeId }
        _history.value = updated
        val watched = _watchedEpisodeKeys.value - removedWatched
        _watchedEpisodeKeys.value = watched
        publishProgress()
        persistHistory(updated, watched, positionsSnapshot)
        return RemovedHistorySnapshot(
            entries = removedEntries,
            positions = removedPositions,
            watchedKeys = removedWatched,
        )
    }

    @Synchronized
    fun clearHistory() {
        clearHistoryWithSnapshot()
    }

    /** Clears all watch history and returns a snapshot so the UI can offer Undo. */
    @Synchronized
    fun clearHistoryWithSnapshot(): RemovedHistorySnapshot? {
        manuallyEditedKeys.clear()
        val currentEntries = _history.value
        val currentWatched = _watchedEpisodeKeys.value
        val currentPositions = synchronized(episodePositions) {
            LinkedHashMap(episodePositions).also { episodePositions.clear() }
        }
        if (currentEntries.isEmpty() && currentWatched.isEmpty() && currentPositions.isEmpty()) {
            return null
        }
        _watchedEpisodeKeys.value = emptySet()
        _history.value = emptyList()
        publishProgress()
        val targetPrefs = prefs
        if (targetPrefs != null) {
            persistExecutor.execute {
                targetPrefs.edit()
                    .remove(KEY_WATCHED_EPISODES)
                    .remove(KEY_HISTORY)
                    .remove(KEY_EPISODE_POSITIONS)
                    .apply()
            }
        }
        return RemovedHistorySnapshot(
            entries = currentEntries,
            positions = currentPositions,
            watchedKeys = currentWatched,
        )
    }

    /** Restores a previously removed or cleared watch-history snapshot. */
    @Synchronized
    fun restoreHistory(snapshot: RemovedHistorySnapshot) {
        if (snapshot.entries.isEmpty() && snapshot.positions.isEmpty() && snapshot.watchedKeys.isEmpty()) {
            return
        }
        val mergedHistory = (snapshot.entries + _history.value)
            .distinctBy { it.anime.id }
            .sortedByDescending { it.watchedAtMs }
            .take(MAX_HISTORY_ITEMS)
        _history.value = mergedHistory

        val positionsSnapshot = synchronized(episodePositions) {
            snapshot.positions.forEach { (k, v) -> episodePositions.putIfAbsent(k, v) }
            while (episodePositions.size > MAX_EPISODE_POSITIONS) {
                val oldestKey = episodePositions.keys.firstOrNull() ?: break
                episodePositions.remove(oldestKey)
            }
            LinkedHashMap(episodePositions)
        }
        val watched = _watchedEpisodeKeys.value + snapshot.watchedKeys
        _watchedEpisodeKeys.value = watched
        publishProgress()

        persistHistory(mergedHistory, watched, positionsSnapshot)
    }

    @Synchronized
    internal fun exportSnapshot() = AnimeLibraryPayload(
        watchlist = _watchlist.value,
        history = _history.value,
        episodePositions = synchronized(episodePositions) { LinkedHashMap(episodePositions) },
        watchedKeys = _watchedEpisodeKeys.value,
    )

    /** Merges or replaces the whole library in one step, then refreshes every flow. */
    @Synchronized
    internal fun applySnapshot(
        watchlist: List<Anime>,
        history: List<WatchHistoryEntry>,
        positions: Map<String, Pair<Long, Long>>,
        watchedKeys: Set<String>,
        mode: RestoreMode,
    ) {
        val replace = mode == RestoreMode.REPLACE
        val newWatchlist = if (replace) watchlist else BackupCodec.mergeWatchlist(_watchlist.value, watchlist)
        val newHistory = BackupCodec.mergeHistory(if (replace) emptyList() else _history.value, history)
        val newWatched = if (replace) watchedKeys else _watchedEpisodeKeys.value + watchedKeys
        val newPositions = synchronized(episodePositions) {
            val result = if (replace) positions.capPositions()
            else BackupCodec.mergeEpisodePositions(episodePositions, positions)
            val copy = LinkedHashMap(result)
            episodePositions.clear()
            episodePositions.putAll(copy)
            copy
        }
        if (replace) manuallyEditedKeys.clear()
        _watchlist.value = newWatchlist
        _watchlistIds.value = newWatchlist.map { it.id }.toSet()
        _history.value = newHistory
        _watchedEpisodeKeys.value = newWatched
        publishProgress()
        val targetPrefs = prefs ?: return
        persistExecutor.execute {
            targetPrefs.edit().putString(KEY_WATCHLIST, encodeWatchlist(newWatchlist)).apply()
        }
        persistHistory(newHistory, newWatched, newPositions)
    }

    internal fun positionKey(animeId: String, episodeNumber: Int): String = "$animeId:$episodeNumber"

    internal fun encodeAnime(anime: Anime): JSONObject = JSONObject().apply {
        put("id", anime.id)
        put("title", anime.title)
        put("japaneseTitle", anime.japaneseTitle)
        put("synopsis", anime.synopsis)
        put("score", anime.score)
        put("episodes", anime.episodes)
        put("duration", anime.duration)
        put("status", anime.status)
        put("season", anime.season)
        put("year", anime.year)
        put("genres", JSONArray(anime.genres))
        put("studio", anime.studio)
        put("coverUrl", anime.coverUrl)
        put("bannerUrl", anime.bannerUrl)
        if (anime.malId != null) put("malId", anime.malId)
        if (anime.anilistId != null) put("anilistId", anime.anilistId)
        if (anime.kitsuId != null) put("kitsuId", anime.kitsuId)
        if (!anime.englishTitle.isNullOrBlank()) put("englishTitle", anime.englishTitle)
        if (!anime.romajiTitle.isNullOrBlank()) put("romajiTitle", anime.romajiTitle)
        if (!anime.logoUrl.isNullOrBlank()) put("logoUrl", anime.logoUrl)
        if (!anime.type.isNullOrBlank()) put("type", anime.type)
    }

    internal fun decodeAnime(jo: JSONObject): Anime {
        val genresArr = jo.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    val g = genresArr.optString(i)
                    if (g.isNotBlank()) add(g)
                }
            }
        }
        return Anime(
            id = jo.optString("id"),
            title = jo.optString("title"),
            japaneseTitle = jo.optString("japaneseTitle"),
            synopsis = jo.optString("synopsis"),
            score = jo.optDouble("score", 0.0),
            episodes = jo.optInt("episodes", 0),
            duration = jo.optString("duration", "24m"),
            status = jo.optString("status", "Unknown"),
            season = jo.optString("season", ""),
            year = jo.optInt("year", 0),
            genres = genres,
            studio = jo.optString("studio", ""),
            coverUrl = jo.optString("coverUrl"),
            bannerUrl = jo.optString("bannerUrl"),
            malId = if (jo.has("malId")) jo.optInt("malId").takeIf { it > 0 } else null,
            anilistId = if (jo.has("anilistId")) jo.optInt("anilistId").takeIf { it > 0 } else null,
            kitsuId = if (jo.has("kitsuId")) jo.optInt("kitsuId").takeIf { it > 0 } else null,
            englishTitle = jo.optString("englishTitle").takeIf { it.isNotBlank() },
            romajiTitle = jo.optString("romajiTitle").takeIf { it.isNotBlank() },
            logoUrl = jo.optString("logoUrl").takeIf { it.isNotBlank() },
            type = jo.optString("type").takeIf { it.isNotBlank() },
        )
    }

    internal fun encodeWatchlist(list: List<Anime>): String {
        val ja = JSONArray()
        list.forEach { ja.put(encodeAnime(it)) }
        return ja.toString()
    }

    internal fun decodeWatchlist(raw: String?): List<Anime> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val ja = JSONArray(raw)
            buildList {
                for (i in 0 until ja.length()) {
                    val jo = ja.optJSONObject(i) ?: continue
                    val anime = decodeAnime(jo)
                    if (anime.id.isNotBlank()) add(anime)
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun encodeHistory(list: List<WatchHistoryEntry>): String {
        val ja = JSONArray()
        list.forEach { entry ->
            ja.put(
                JSONObject().apply {
                    put("anime", encodeAnime(entry.anime))
                    put("episodeNumber", entry.episodeNumber)
                    put("episodeTitle", entry.episodeTitle)
                    put("episodeThumbnail", entry.episodeThumbnail)
                    put("positionMs", entry.positionMs)
                    put("durationMs", entry.durationMs)
                    put("watchedAtMs", entry.watchedAtMs)
                    put("manuallyCompleted", entry.manuallyCompleted)
                },
            )
        }
        return ja.toString()
    }

    internal fun decodeHistory(raw: String?): List<WatchHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val ja = JSONArray(raw)
            buildList {
                for (i in 0 until ja.length()) {
                    val jo = ja.optJSONObject(i) ?: continue
                    val animeObj = jo.optJSONObject("anime") ?: continue
                    val anime = decodeAnime(animeObj)
                    if (anime.id.isBlank()) continue
                    add(
                        WatchHistoryEntry(
                            anime = anime,
                            episodeNumber = jo.optInt("episodeNumber", 1),
                            episodeTitle = jo.optString("episodeTitle", "Episode 1"),
                            episodeThumbnail = jo.optString("episodeThumbnail", ""),
                            positionMs = jo.optLong("positionMs", 0L),
                            durationMs = jo.optLong("durationMs", 0L),
                            watchedAtMs = jo.optLong("watchedAtMs", 0L),
                            manuallyCompleted = jo.optBoolean("manuallyCompleted", false),
                        ),
                    )
                }
            }.sortedByDescending { it.watchedAtMs }
        }.getOrDefault(emptyList())
    }

    internal fun encodeEpisodePositions(map: Map<String, Pair<Long, Long>>): String {
        val jo = JSONObject()
        map.forEach { (k, v) ->
            jo.put(k, JSONArray().put(v.first).put(v.second))
        }
        return jo.toString()
    }

    internal fun decodeEpisodePositions(raw: String?): Map<String, Pair<Long, Long>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val jo = JSONObject(raw)
            val result = LinkedHashMap<String, Pair<Long, Long>>()
            val keys = jo.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = jo.optJSONArray(k) ?: continue
                if (arr.length() >= 2) {
                    result[k] = arr.optLong(0, 0L) to arr.optLong(1, 0L)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }
}
