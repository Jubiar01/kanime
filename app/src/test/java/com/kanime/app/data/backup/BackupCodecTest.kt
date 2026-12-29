package com.kanime.app.data.backup

import com.kanime.app.data.api.AnimePlaybackPrefs
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.download.AutoDownloadSubscription
import com.kanime.app.data.manga.Chapter
import com.kanime.app.data.manga.Manga
import com.kanime.app.data.manga.PageBookmark
import com.kanime.app.data.manga.ReaderOptions
import com.kanime.app.data.manga.ReadingEntry
import com.kanime.app.data.manga.ReadingSeries
import com.kanime.app.data.model.Anime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private fun anime(id: String) = Anime(
        id, "葬送のフリーレン $id", "フリーレン", "", 9.0, 28, "24m", "Completed", "Fall", 2023,
        listOf("Fantasy"), "Madhouse", "", "",
    )

    private fun watched(id: String, at: Long) = WatchHistoryEntry(anime(id), 3, "Three", "", 10_000, 1_400_000, at)

    private fun reading(chapter: String, updated: Long) = ReadingEntry(
        ReadingSeries("1", "source", Manga("m1", "Manga", aniList = 5), false),
        Chapter(chapter, "10.5", "2", "Half", "", sourceId = "source"), 2, 20, null, updated,
    )

    private val library = AnimeLibraryPayload(
        watchlist = listOf(anime("1"), anime("2")),
        history = listOf(watched("1", 200), watched("2", 100)),
        episodePositions = mapOf("1:3" to (10_000L to 1_400_000L)),
        watchedKeys = setOf("1:1", "1:2"),
        playbackPrefs = listOf(AnimePlaybackPrefs("1", audioType = "dub", playbackSpeed = 1.25f, updatedAtMs = 5)),
    )

    private val manga = MangaReadingPayload(
        readingHistory = listOf(reading("a", 1), reading("b", 2)),
        prefs = MangaPrefsPayload(
            globals = mapOf("language" to "en", "colorize" to true),
            bookmarks = mapOf("1" to listOf(PageBookmark("source", "a", "en", 4, "Ch. 10.5"))),
            readChapters = mapOf("al:5" to setOf("10", "10.5")),
        ),
        readerOptions = ReaderOptions(brightness = 0.5f),
        continuations = ContinuationPayload(mapOf("1" to "{\"id\":\"1\"}"), setOf("2")),
    )

    private val settings = SettingsPayload(
        theme = mapOf("mode" to "dark", "dynamicColor" to false),
        catalog = mapOf("captionFont" to "x", "soundBoostDb" to 3, "recentSearches" to listOf("Frieren")),
        defaultNextCount = 5,
        subscriptions = listOf(AutoDownloadSubscription("1", 5, "Title", "plugin", "", 9)),
        episodeAlertsEnabled = true,
    )

    private val stats = WrappedStatsPayload(
        trackingStartDay = "2026-01-12",
        daily = listOf(DailyRow("2026-02-01", "al:5", 60_000)),
        tags = listOf(TagRow("al:5", listOf("Fantasy"), listOf("Madhouse"))),
        aliases = listOf(AliasRow("al:5", "al:5"), AliasRow("app:1", "al:5")),
        completed = listOf(CompletedRow("episode", "al:5", "1", "2026-02-01")),
    )

    private val snapshot = BackupSnapshot("1.0.0", 123, library, manga, settings, stats)

    private fun decoded(raw: String) = (BackupCodec.decode(raw) as BackupParseResult.Success).snapshot

    @Test
    fun roundTripsEverySection() {
        assertEquals(snapshot, decoded(BackupCodec.encode(snapshot)))
    }

    @Test
    fun rejectsBadFiles() {
        fun header(app: String, version: String) = "{\"app\":\"$app\",$version\"sections\":{}}"
        val invalid = listOf(
            "not json",
            header("Other", "\"schemaVersion\":1,"),
            header("KAnime", ""),
            header("KAnime", "\"schemaVersion\":\"1\","),
            // Truncated section: must never reach Replace and wipe the library.
            "{\"app\":\"KAnime\",\"schemaVersion\":1,\"sections\":{\"animeLibrary\":{}}}",
        )
        invalid.forEach { assertEquals(BackupParseResult.InvalidFormat, BackupCodec.decode(it)) }
        assertEquals(
            BackupParseResult.UnsupportedVersion,
            BackupCodec.decode(header("KAnime", "\"schemaVersion\":99,")),
        )
        assertEquals(BackupParseResult.TooLarge, BackupCodec.decode(" ".repeat(BACKUP_MAX_BYTES.toInt() + 1)))
    }

    @Test
    fun neverEmitsFieldsOutsideTheAllowlist() {
        val leaky = snapshot.copy(
            settings = settings.copy(catalog = settings.catalog + ("tmdb_api_key" to "SECRET")),
            mangaReading = manga.copy(prefs = manga.prefs.copy(globals = manga.prefs.globals + ("token" to "SECRET"))),
        )
        val raw = BackupCodec.encode(leaky)
        assertFalse(raw.contains("SECRET"))
        assertFalse(raw.contains("checkpoint"))
    }

    @Test
    fun mergingTwiceChangesNothing() {
        fun once(e: AnimeLibraryPayload) = AnimeLibraryPayload(
            BackupCodec.mergeWatchlist(e.watchlist, library.watchlist),
            BackupCodec.mergeHistory(e.history, library.history),
            BackupCodec.mergeEpisodePositions(e.episodePositions, library.episodePositions),
            e.watchedKeys + library.watchedKeys,
            BackupCodec.mergePlaybackPrefs(e.playbackPrefs, library.playbackPrefs),
        )
        val first = once(AnimeLibraryPayload(watchlist = listOf(anime("3")), history = listOf(watched("3", 150))))
        assertEquals(first, once(first))

        val history = BackupCodec.mergeReadingHistory(listOf(reading("b", 9)), manga.readingHistory)
        assertEquals(listOf(1L, 9L), history.map { it.updated })
        assertEquals(history, BackupCodec.mergeReadingHistory(history, manga.readingHistory))

        val prefs = BackupCodec.mergeMangaPrefs(MangaPrefsPayload(), manga.prefs)
        assertEquals(prefs, BackupCodec.mergeMangaPrefs(prefs, manga.prefs))

        val days = BackupCodec.mergeDailyRowsMax(stats.daily, stats.daily)
        assertEquals(stats.daily, days)
    }

    @Test
    fun capsAndPrefersNewer() {
        val many = (1..80).map { watched("$it", it.toLong()) }
        val merged = BackupCodec.mergeHistory(many, many)
        assertEquals(60, merged.size)
        assertEquals(80L, merged.first().watchedAtMs)

        val device = (1..250).associate { "d:$it" to (1L to 2L) }
        val backup = (1..10).associate { "b:$it" to (1L to 2L) }
        val positions = BackupCodec.mergeEpisodePositions(device, backup)
        assertEquals(device.keys, positions.keys)

        val older = AnimePlaybackPrefs("1", audioType = "sub", updatedAtMs = 1)
        val newer = older.copy(audioType = "dub", updatedAtMs = 2)
        assertEquals(listOf(newer), BackupCodec.mergePlaybackPrefs(listOf(older), listOf(newer)))
    }

    @Test
    fun statsFollowTheSeriesKeysOfThisDevice() {
        val remapped = BackupCodec.remapStats(stats, mapOf("app:1" to "mal:7"))
        assertEquals("mal:7", remapped.daily.single().series)
        assertEquals("mal:7", remapped.completed.single().series)
        assertTrue(remapped.aliases.all { it.series == "mal:7" })
        // A second import sees the aliases the first one added and lands on the same keys.
        val known = remapped.aliases.associate { it.id to it.series }
        assertEquals(remapped, BackupCodec.remapStats(stats, known))
    }

    @Test
    fun skipsOrDefaultsBadValues() {
        val root = JSONObject(BackupCodec.encode(snapshot))
        val sections = root.getJSONObject("sections")
        sections.getJSONObject("wrappedStats").getJSONArray("daily").getJSONObject(0).put("day", "yesterday")
        val mangaJson = sections.getJSONObject("mangaReading")
        mangaJson.getJSONArray("readingHistory").getJSONObject(0).put("page", 20)
        mangaJson.getJSONObject("readerOptions").put("background", "PINK").put("brightness", 9)
        sections.getJSONObject("animeLibrary").getJSONArray("history").getJSONObject(0).put("episodeNumber", 0)
        val result = decoded(root.toString())
        assertTrue(result.wrappedStats!!.daily.isEmpty())
        assertEquals(1, result.mangaReading!!.readingHistory.size)
        assertEquals(1f, result.mangaReading.readerOptions!!.brightness)
        assertEquals(ReaderOptions().background, result.mangaReading.readerOptions.background)
        assertEquals(1, result.animeLibrary!!.history.size)
    }
}
