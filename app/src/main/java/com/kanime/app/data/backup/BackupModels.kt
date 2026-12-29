package com.kanime.app.data.backup

import com.kanime.app.data.api.AnimePlaybackPrefs
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.download.AutoDownloadSubscription
import com.kanime.app.data.manga.PageBookmark
import com.kanime.app.data.manga.ReaderOptions
import com.kanime.app.data.manga.ReadingEntry
import com.kanime.app.data.model.Anime

internal const val BACKUP_APP_NAME = "KAnime"
internal const val BACKUP_SCHEMA_VERSION = 1
internal const val BACKUP_MAX_BYTES = 10L * 1024L * 1024L

internal enum class BackupSection { ANIME_LIBRARY, MANGA_READING, SETTINGS, WRAPPED_STATS }

internal enum class RestoreMode { MERGE, REPLACE }

internal data class AnimeLibraryPayload(
    val watchlist: List<Anime> = emptyList(),
    val history: List<WatchHistoryEntry> = emptyList(),
    /** "<animeId>:<episode>" to (positionMs, durationMs), oldest first. */
    val episodePositions: Map<String, Pair<Long, Long>> = emptyMap(),
    val watchedKeys: Set<String> = emptySet(),
    val playbackPrefs: List<AnimePlaybackPrefs> = emptyList(),
)

internal data class MangaPrefsPayload(
    val globals: Map<String, Any> = emptyMap(),
    val pinnedSources: Map<String, String> = emptyMap(),
    val bookmarks: Map<String, List<PageBookmark>> = emptyMap(),
    val matches: Map<String, String> = emptyMap(),
    val matchTitles: Map<String, String> = emptyMap(),
    val translations: Map<String, String> = emptyMap(),
    val readChapters: Map<String, Set<String>> = emptyMap(),
)

internal data class ContinuationPayload(
    /** Anime ID to the stored JSON row. */
    val saved: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
)

internal data class MangaReadingPayload(
    val readingHistory: List<ReadingEntry> = emptyList(),
    val prefs: MangaPrefsPayload = MangaPrefsPayload(),
    val readerOptions: ReaderOptions? = null,
    val continuations: ContinuationPayload = ContinuationPayload(),
)

internal data class SettingsPayload(
    val theme: Map<String, Any> = emptyMap(),
    val catalog: Map<String, Any> = emptyMap(),
    val defaultNextCount: Int? = null,
    val subscriptions: List<AutoDownloadSubscription> = emptyList(),
    val episodeAlertsEnabled: Boolean? = null,
)

internal data class DailyRow(val day: String, val series: String, val ms: Long)
internal data class TagRow(val series: String, val genres: List<String>, val studios: List<String>)
internal data class AliasRow(val id: String, val series: String)
internal data class CompletedRow(val kind: String, val series: String, val slot: String, val day: String)

internal data class WrappedStatsPayload(
    val enabled: Boolean = true,
    val trackingStartDay: String? = null,
    val daily: List<DailyRow> = emptyList(),
    val tags: List<TagRow> = emptyList(),
    val aliases: List<AliasRow> = emptyList(),
    val completed: List<CompletedRow> = emptyList(),
)

internal data class BackupSnapshot(
    val appVersionName: String,
    val createdAtMs: Long,
    val animeLibrary: AnimeLibraryPayload? = null,
    val mangaReading: MangaReadingPayload? = null,
    val settings: SettingsPayload? = null,
    val wrappedStats: WrappedStatsPayload? = null,
) {
    val sections: Set<BackupSection>
        get() = buildSet {
            if (animeLibrary != null) add(BackupSection.ANIME_LIBRARY)
            if (mangaReading != null) add(BackupSection.MANGA_READING)
            if (settings != null) add(BackupSection.SETTINGS)
            if (wrappedStats != null) add(BackupSection.WRAPPED_STATS)
        }
}

/** Item counts for the sections actually written or restored. */
internal data class BackupSummary(
    val watchlist: Int = 0,
    val history: Int = 0,
    val mangaEntries: Int = 0,
    val subscriptions: Int = 0,
    val statDays: Int = 0,
    val sections: Set<BackupSection> = emptySet(),
    val warnings: List<BackupWarning> = emptyList(),
)

internal sealed interface BackupWarning {
    data object AlertsNoPermission : BackupWarning
    data object StatsUnavailable : BackupWarning
    data class SectionFailed(val section: BackupSection) : BackupWarning
}

internal typealias BackupRestoreReport = BackupSummary

internal sealed interface BackupParseResult {
    data class Success(val snapshot: BackupSnapshot) : BackupParseResult
    data object InvalidFormat : BackupParseResult
    data object UnsupportedVersion : BackupParseResult
    data object TooLarge : BackupParseResult
}
