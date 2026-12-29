package com.kanime.app.data.backup

import com.kanime.app.data.api.AnimePlaybackPrefs
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.download.AutoDownloadSubscription
import com.kanime.app.data.manga.PageBookmark
import com.kanime.app.data.manga.ReaderBackground
import com.kanime.app.data.manga.ReaderOptions
import com.kanime.app.data.manga.ReadingEntry
import com.kanime.app.data.model.Anime
import org.json.JSONArray
import org.json.JSONObject

/** Schema v1. Only the fields named here are ever written or read back. */
internal object BackupCodec {
    const val MAX_HISTORY = 60
    const val MAX_POSITIONS = 250
    const val MAX_PLAYBACK_PREFS = 200
    const val MAX_RECENT_SEARCHES = 8

    val MANGA_GLOBAL_STRINGS = listOf("source", "language", "englishBackup", "colorModel", "readingMode")
    const val MANGA_GLOBAL_COLORIZE = "colorize"

    private val THEME_STRINGS = listOf("mode", "style")
    private val THEME_BOOLEANS = listOf("dynamicColor")

    val CATALOG_BOOLEANS = listOf(
        "autoPlayNext", "spoilerFree", "animeUpscale", "lineSharpening", "deband", "target4k",
        "smoothMotion", "matchFrameRate", "audioPassthrough", "downloadWifiOnly", "autoDeleteWatched",
        "keepLastWatched", "skipFiller", "skipRecap", "nightMode", "autoSkip", "rememberAnimePrefs",
        "captionBold", "captionPreserveStyles",
    )
    val CATALOG_INTS = listOf("soundBoostDb", "maxStorageMb", "autoLimitPerSeries")
    val CATALOG_STRINGS = listOf(
        "upscaleQuality", "sharpenStrength", "colorProfile", "captionFont", "captionSize",
        "captionColor", "captionEdge", "captionBackground", "captionPosition",
    )
    const val RECENT_SEARCHES = "recentSearches"

    private val isoDay = Regex("\\d{4}-\\d{2}-\\d{2}")
    fun isValidIsoDay(day: String) = isoDay.matches(day) &&
        day.substring(5, 7).toInt() in 1..12 && day.substring(8).toInt() in 1..31

    // region encode

    fun encode(snapshot: BackupSnapshot): String {
        val sections = JSONObject()
        snapshot.animeLibrary?.let { sections.put("animeLibrary", encodeAnimeLibrary(it)) }
        snapshot.mangaReading?.let { sections.put("mangaReading", encodeManga(it)) }
        snapshot.settings?.let { sections.put("settings", encodeSettings(it)) }
        snapshot.wrappedStats?.let { sections.put("wrappedStats", encodeStats(it)) }
        return JSONObject()
            .put("app", BACKUP_APP_NAME)
            .put("schemaVersion", BACKUP_SCHEMA_VERSION)
            .put("appVersionName", snapshot.appVersionName)
            .put("createdAtMs", snapshot.createdAtMs)
            .put("sections", sections)
            .toString()
    }

    private fun encodeAnimeLibrary(p: AnimeLibraryPayload) = JSONObject()
        .put("watchlist", JSONArray(WatchHistoryStore.encodeWatchlist(p.watchlist)))
        .put("history", JSONArray(WatchHistoryStore.encodeHistory(p.history)))
        .put("episodePositions", JSONObject(WatchHistoryStore.encodeEpisodePositions(p.episodePositions)))
        .put("watchedKeys", strings(p.watchedKeys.sorted()))
        .put("playbackPrefs", JSONArray(AnimePlaybackPrefsStore.encodeEntries(p.playbackPrefs)))

    private fun encodeManga(p: MangaReadingPayload): JSONObject {
        val prefs = JSONObject()
            .put("globals", allowed(p.prefs.globals, listOf(MANGA_GLOBAL_COLORIZE), emptyList(), MANGA_GLOBAL_STRINGS))
            .put("pinnedSources", JSONObject(p.prefs.pinnedSources))
            .put("bookmarks", JSONObject().apply {
                p.prefs.bookmarks.forEach { (k, v) -> put(k, JSONArray(PageBookmark.encode(v))) }
            })
            .put("matches", JSONObject(p.prefs.matches))
            .put("matchTitles", JSONObject(p.prefs.matchTitles))
            .put("translations", JSONObject(p.prefs.translations))
            .put("readChapters", JSONObject().apply {
                p.prefs.readChapters.forEach { (k, v) -> put(k, strings(v.sorted())) }
            })
        val result = JSONObject()
            .put("readingHistory", JSONArray().apply { p.readingHistory.forEach { put(JSONObject(it.encode())) } })
            .put("mangaPrefs", prefs)
            .put("continuations", JSONObject()
                .put("saved", JSONObject(p.continuations.saved))
                .put("hidden", strings(p.continuations.hidden.sorted())))
        p.readerOptions?.let {
            result.put("readerOptions", JSONObject()
                .put("keepScreenOn", it.keepScreenOn).put("tapToTurn", it.tapToTurn)
                .put("volumeKeys", it.volumeKeys).put("preload", it.preload)
                .put("brightness", it.brightness.toDouble()).put("background", it.background.name)
                .put("scrollSpeed", it.scrollSpeed.toDouble()))
        }
        return result
    }

    private fun encodeSettings(p: SettingsPayload): JSONObject {
        val catalog = allowed(p.catalog, CATALOG_BOOLEANS, CATALOG_INTS, CATALOG_STRINGS)
        (p.catalog[RECENT_SEARCHES] as? List<*>)?.let {
            catalog.put(RECENT_SEARCHES, strings(it.filterIsInstance<String>()))
        }
        val smart = JSONObject().put("subscriptions", JSONArray().apply { p.subscriptions.forEach { put(it.encode()) } })
        p.defaultNextCount?.let { smart.put("defaultNextCount", it) }
        val alerts = JSONObject()
        p.episodeAlertsEnabled?.let { alerts.put("enabled", it) }
        return JSONObject()
            .put("theme", allowed(p.theme, THEME_BOOLEANS, emptyList(), THEME_STRINGS))
            .put("catalog", catalog)
            .put("smartDownloads", smart)
            .put("episodeAlerts", alerts)
    }

    private fun encodeStats(p: WrappedStatsPayload): JSONObject {
        val result = JSONObject()
            .put("enabled", p.enabled)
            .put("daily", JSONArray().apply {
                p.daily.forEach { put(JSONObject().put("day", it.day).put("series", it.series).put("ms", it.ms)) }
            })
            .put("tags", JSONArray().apply {
                p.tags.forEach {
                    put(JSONObject().put("series", it.series).put("genres", strings(it.genres)).put("studios", strings(it.studios)))
                }
            })
            .put("aliases", JSONArray().apply {
                p.aliases.forEach { put(JSONObject().put("id", it.id).put("series", it.series)) }
            })
            .put("completed", JSONArray().apply {
                p.completed.forEach {
                    put(JSONObject().put("kind", it.kind).put("series", it.series).put("slot", it.slot).put("day", it.day))
                }
            })
        p.trackingStartDay?.let { result.put("trackingStartDay", it) }
        return result
    }

    // endregion
    // region decode

    fun decode(rawJson: String): BackupParseResult {
        if (rawJson.length > BACKUP_MAX_BYTES || rawJson.toByteArray().size > BACKUP_MAX_BYTES) {
            return BackupParseResult.TooLarge
        }
        return try {
            val root = JSONObject(rawJson.removePrefix("\uFEFF"))
            val version = root.opt("schemaVersion")
            if (root.opt("app") != BACKUP_APP_NAME || (version !is Int && version !is Long)) {
                return BackupParseResult.InvalidFormat
            }
            val number = (version as Number).toLong()
            if (number > BACKUP_SCHEMA_VERSION) return BackupParseResult.UnsupportedVersion
            if (number < 1) return BackupParseResult.InvalidFormat
            val sections = root.getJSONObject("sections")
            // A present but malformed section fails the whole file, so Replace can never wipe
            // data on the strength of a truncated or hand-edited backup.
            fun section(name: String) = if (sections.has(name)) sections.getJSONObject(name) else null
            val snapshot = BackupSnapshot(
                appVersionName = root.optString("appVersionName"),
                createdAtMs = root.optLong("createdAtMs"),
                animeLibrary = section("animeLibrary")?.let(::decodeAnimeLibrary),
                mangaReading = section("mangaReading")?.let(::decodeManga),
                settings = section("settings")?.let(::decodeSettings),
                wrappedStats = section("wrappedStats")?.let(::decodeStats),
            )
            if (snapshot.sections.isEmpty()) BackupParseResult.InvalidFormat else BackupParseResult.Success(snapshot)
        } catch (e: Exception) {
            BackupParseResult.InvalidFormat
        } catch (e: StackOverflowError) {
            BackupParseResult.InvalidFormat
        }
    }

    private fun decodeAnimeLibrary(o: JSONObject) = AnimeLibraryPayload(
        watchlist = WatchHistoryStore.decodeWatchlist(o.getJSONArray("watchlist").toString()).distinctBy { it.id },
        history = WatchHistoryStore.decodeHistory(o.getJSONArray("history").toString())
            .filter { it.episodeNumber > 0 }.distinctBy { it.anime.id }.take(MAX_HISTORY),
        episodePositions = WatchHistoryStore.decodeEpisodePositions(o.getJSONObject("episodePositions").toString())
            .filter { (k, v) -> isEpisodeKey(k) && v.first >= 0 && v.second >= 0 },
        watchedKeys = stringList(o.getJSONArray("watchedKeys")).filter(::isEpisodeKey).toSet(),
        playbackPrefs = AnimePlaybackPrefsStore.decodeEntries(o.getJSONArray("playbackPrefs").toString())
            .map { p -> p.copy(playbackSpeed = p.playbackSpeed?.takeIf { it in 0.25f..4f }) }
            .distinctBy { it.animeId },
    )

    private fun isEpisodeKey(key: String) =
        key.substringBeforeLast(':', "").isNotBlank() && (key.substringAfterLast(':').toIntOrNull() ?: 0) > 0

    private fun decodeManga(o: JSONObject): MangaReadingPayload {
        val prefs = o.getJSONObject("mangaPrefs")
        val continuations = o.getJSONObject("continuations")
        val bookmarks = prefs.getJSONObject("bookmarks")
        val read = prefs.getJSONObject("readChapters")
        return MangaReadingPayload(
            readingHistory = objects(o.getJSONArray("readingHistory"))
                .mapNotNull { ReadingEntry.decode(it.toString()) }
                .filter { it.series.animeId.isNotBlank() && it.series.manga.id.isNotBlank() && it.chapter.id.isNotBlank() },
            prefs = MangaPrefsPayload(
                globals = values(prefs.getJSONObject("globals"), listOf(MANGA_GLOBAL_COLORIZE), emptyList(), MANGA_GLOBAL_STRINGS),
                pinnedSources = stringMap(prefs.getJSONObject("pinnedSources")),
                bookmarks = keys(bookmarks).associateWith { PageBookmark.decode(bookmarks.optJSONArray(it)?.toString()) }
                    .filterValues { it.isNotEmpty() },
                matches = stringMap(prefs.getJSONObject("matches")),
                matchTitles = stringMap(prefs.getJSONObject("matchTitles")),
                translations = stringMap(prefs.getJSONObject("translations")),
                readChapters = keys(read).associateWith { key ->
                    read.optJSONArray(key)?.let(::stringList).orEmpty().toSet()
                }.filterValues { it.isNotEmpty() },
            ),
            readerOptions = o.optJSONObject("readerOptions")?.let(::decodeReaderOptions),
            continuations = ContinuationPayload(
                saved = stringMap(continuations.getJSONObject("saved"))
                    .filterValues { runCatching { JSONObject(it) }.isSuccess },
                hidden = stringList(continuations.getJSONArray("hidden")).toSet(),
            ),
        )
    }

    private fun decodeReaderOptions(o: JSONObject): ReaderOptions {
        val defaults = ReaderOptions()
        fun number(key: String, default: Float, range: ClosedFloatingPointRange<Float>) =
            o.optDouble(key, default.toDouble()).toFloat().let { if (it.isNaN()) default else it.coerceIn(range) }
        return ReaderOptions(
            keepScreenOn = o.optBoolean("keepScreenOn", defaults.keepScreenOn),
            tapToTurn = o.optBoolean("tapToTurn", defaults.tapToTurn),
            volumeKeys = o.optBoolean("volumeKeys", defaults.volumeKeys),
            preload = o.optBoolean("preload", defaults.preload),
            brightness = number("brightness", defaults.brightness, 0.3f..1f),
            background = ReaderBackground.entries.firstOrNull { it.name == o.optString("background") }
                ?: defaults.background,
            scrollSpeed = number("scrollSpeed", defaults.scrollSpeed, 20f..200f),
        )
    }

    private fun decodeSettings(o: JSONObject): SettingsPayload {
        val catalogJson = o.getJSONObject("catalog")
        val catalog = values(catalogJson, CATALOG_BOOLEANS, CATALOG_INTS, CATALOG_STRINGS).toMutableMap()
        catalogJson.optJSONArray(RECENT_SEARCHES)?.let { array ->
            catalog[RECENT_SEARCHES] = mergeStringListCapped(emptyList(), stringList(array), MAX_RECENT_SEARCHES)
        }
        val smart = o.getJSONObject("smartDownloads")
        return SettingsPayload(
            theme = values(o.getJSONObject("theme"), THEME_BOOLEANS, emptyList(), THEME_STRINGS),
            catalog = catalog,
            defaultNextCount = (smart.opt("defaultNextCount") as? Int)?.takeIf { it > 0 },
            subscriptions = objects(smart.getJSONArray("subscriptions"))
                .mapNotNull(AutoDownloadSubscription::decode).distinctBy { it.animeId },
            episodeAlertsEnabled = o.getJSONObject("episodeAlerts").opt("enabled") as? Boolean,
        )
    }

    private fun decodeStats(o: JSONObject) = WrappedStatsPayload(
        enabled = o.optBoolean("enabled", true),
        trackingStartDay = o.optString("trackingStartDay").takeIf(::isValidIsoDay),
        daily = objects(o.getJSONArray("daily"))
            .map { DailyRow(it.optString("day"), it.optString("series"), it.optLong("ms")) }
            .filter { isValidIsoDay(it.day) && it.series.isNotBlank() && it.ms in 1..86_400_000L * 2 },
        tags = objects(o.getJSONArray("tags")).map {
            TagRow(
                it.optString("series"),
                it.optJSONArray("genres")?.let(::stringList).orEmpty(),
                it.optJSONArray("studios")?.let(::stringList).orEmpty(),
            )
        }.filter { it.series.isNotBlank() },
        aliases = objects(o.getJSONArray("aliases"))
            .map { AliasRow(it.optString("id"), it.optString("series")) }
            .filter { it.id.isNotBlank() && it.series.isNotBlank() },
        completed = objects(o.getJSONArray("completed"))
            .map { CompletedRow(it.optString("kind"), it.optString("series"), it.optString("slot"), it.optString("day")) }
            .filter { it.kind in setOf("episode", "chapter") && it.series.isNotBlank() && it.slot.isNotBlank() && isValidIsoDay(it.day) },
    )

    // endregion
    // region merge (existing data first; running any of these twice changes nothing)

    fun mergeWatchlist(existing: List<Anime>, imported: List<Anime>) = (existing + imported).distinctBy { it.id }

    fun mergeHistory(existing: List<WatchHistoryEntry>, imported: List<WatchHistoryEntry>) =
        (existing + imported).sortedByDescending { it.watchedAtMs }.distinctBy { it.anime.id }.take(MAX_HISTORY)

    fun mergeEpisodePositions(
        existing: Map<String, Pair<Long, Long>>,
        imported: Map<String, Pair<Long, Long>>,
    ): Map<String, Pair<Long, Long>> {
        val result = LinkedHashMap<String, Pair<Long, Long>>()
        // Backup-only keys go first, so they are evicted before this device's recent ones.
        imported.forEach { (k, v) -> if (k !in existing) result[k] = v }
        existing.forEach { (k, v) ->
            val other = imported[k]
            result[k] = if (other != null && other.second == v.second && other.first > v.first) other else v
        }
        return result.capPositions()
    }

    fun Map<String, Pair<Long, Long>>.capPositions(): Map<String, Pair<Long, Long>> =
        if (size <= MAX_POSITIONS) this
        else entries.drop(size - MAX_POSITIONS).associateTo(LinkedHashMap()) { it.key to it.value }

    fun mergePlaybackPrefs(existing: List<AnimePlaybackPrefs>, imported: List<AnimePlaybackPrefs>) =
        (existing + imported).sortedByDescending { it.updatedAtMs }.distinctBy { it.animeId }
            .take(MAX_PLAYBACK_PREFS).reversed()

    fun mergeStringListCapped(existing: List<String>, imported: List<String>, cap: Int) =
        (existing + imported).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(cap)

    /** Oldest first, which is the insert order the history table relies on. */
    fun mergeReadingHistory(existing: List<ReadingEntry>, imported: List<ReadingEntry>) =
        (existing + imported).sortedByDescending { it.updated }.distinctBy { it.id }.reversed()

    fun mergeSubscriptions(existing: List<AutoDownloadSubscription>, imported: List<AutoDownloadSubscription>) =
        (existing + imported).distinctBy { it.animeId }

    fun mergeMangaPrefs(existing: MangaPrefsPayload, imported: MangaPrefsPayload) = MangaPrefsPayload(
        globals = imported.globals + existing.globals,
        pinnedSources = imported.pinnedSources + existing.pinnedSources,
        bookmarks = (existing.bookmarks.keys + imported.bookmarks.keys).associateWith { key ->
            (existing.bookmarks[key].orEmpty() + imported.bookmarks[key].orEmpty())
                .distinctBy { listOf(it.sourceId, it.chapterId, it.language, it.page) }
        },
        // A match is a manual pick, so the one in the backup wins, together with its title.
        matches = existing.matches + imported.matches,
        matchTitles = existing.matchTitles.filterKeys { it !in imported.matches } + imported.matchTitles,
        translations = imported.translations + existing.translations,
        readChapters = (existing.readChapters.keys + imported.readChapters.keys).associateWith {
            existing.readChapters[it].orEmpty() + imported.readChapters[it].orEmpty()
        },
    )

    fun mergeContinuations(existing: ContinuationPayload, imported: ContinuationPayload) = ContinuationPayload(
        saved = imported.saved + existing.saved,
        hidden = existing.hidden + imported.hidden,
    )

    fun mergeDailyRowsMax(existing: List<DailyRow>, imported: List<DailyRow>): List<DailyRow> =
        (existing + imported).groupBy { it.day to it.series }.map { (key, rows) ->
            DailyRow(key.first, key.second, rows.maxOf { it.ms })
        }

    /**
     * Rewrites the backup's series keys to the ones this device already uses, so the same show
     * never ends up under two keys (which would double its watch time). Anime and manga IDs are
     * separate namespaces.
     */
    fun remapStats(stats: WrappedStatsPayload, existingAliases: Map<String, String>): WrappedStatsPayload {
        fun mapping(reading: Boolean) = stats.aliases
            .filter { it.id.startsWith("reading:") == reading }
            .mapNotNull { alias -> existingAliases[alias.id]?.let { alias.series to it } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (series, targets) -> if (series in targets) series else targets.min() }
        val anime = mapping(false)
        val manga = mapping(true)
        fun anime(key: String) = anime[key] ?: key
        fun manga(key: String) = manga[key] ?: key
        return stats.copy(
            daily = stats.daily.map { it.copy(series = anime(it.series)) }
                .groupBy { it.day to it.series }
                .map { (key, rows) -> DailyRow(key.first, key.second, rows.sumOf { it.ms }) },
            tags = stats.tags.map { it.copy(series = anime(it.series)) },
            aliases = stats.aliases.map {
                it.copy(series = if (it.id.startsWith("reading:")) manga(it.series) else anime(it.series))
            },
            completed = stats.completed.map {
                it.copy(series = if (it.kind == "chapter") manga(it.series) else anime(it.series))
            },
        )
    }

    // endregion

    private fun strings(items: Iterable<String>) = JSONArray().apply { items.forEach { put(it) } }

    private fun keys(o: JSONObject): List<String> = buildList {
        val iterator = o.keys()
        while (iterator.hasNext()) add(iterator.next() as String)
    }

    private fun objects(a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }

    private fun stringList(a: JSONArray) =
        (0 until a.length()).mapNotNull { (a.opt(it) as? String)?.takeIf { value -> value.isNotBlank() } }

    private fun stringMap(o: JSONObject) = keys(o).mapNotNull { key ->
        (o.opt(key) as? String)?.takeIf { key.isNotBlank() }?.let { key to it }
    }.toMap()

    private fun values(o: JSONObject, booleans: List<String>, ints: List<String>, strings: List<String>) =
        buildMap<String, Any> {
            booleans.forEach { key -> (o.opt(key) as? Boolean)?.let { put(key, it) } }
            ints.forEach { key -> (o.opt(key) as? Int)?.let { put(key, it) } }
            strings.forEach { key -> (o.opt(key) as? String)?.let { put(key, it) } }
        }

    private fun allowed(map: Map<String, Any>, booleans: List<String>, ints: List<String>, strings: List<String>) =
        JSONObject().apply {
            (booleans + ints + strings).forEach { key -> map[key]?.let { put(key, it) } }
        }
}
