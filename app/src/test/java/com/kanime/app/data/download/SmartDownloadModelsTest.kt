package com.kanime.app.data.download

import androidx.media3.exoplayer.offline.Download
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.model.Episode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure unit tests for Smart Downloads: Next-N selection, filler/recap filtering,
 * watched-download cleanup (including active-playback safety and keep-last-watched),
 * storage cap budgeting, and subscription / pending retry JSON persistence.
 */
class SmartDownloadModelsTest {

    private fun ep(
        num: Int,
        isFiller: Boolean = false,
        isRecap: Boolean = false,
    ): Episode = Episode(
        id = "ep_$num",
        episodeNumber = num,
        title = "Episode $num",
        duration = "24m",
        thumbnail = "",
        isFiller = isFiller,
        isRecap = isRecap,
    )

    private fun watchedProgress(): EpisodeProgress = EpisodeProgress(
        positionMs = 1_380_000L,
        durationMs = 1_440_000L,
    )

    private fun inProgress(): EpisodeProgress = EpisodeProgress(
        positionMs = 300_000L,
        durationMs = 1_440_000L,
    )

    private fun entry(
        animeId: String,
        epNum: Int,
        bytes: Long,
        state: Int = Download.STATE_COMPLETED,
    ): DownloadLibraryEntry = DownloadLibraryEntry(
        id = DownloadIds.forEpisode("kanikoto", animeId, epNum),
        pluginId = "kanikoto",
        animeId = animeId,
        animeTitle = "Show $animeId",
        episodeNumber = epNum,
        episodeTitle = "Ep $epNum",
        thumbnail = "",
        episodeId = "ep_$epNum",
        state = state,
        isPreparing = false,
        bytesDownloaded = bytes,
        contentLength = bytes,
        percentDownloaded = if (state == Download.STATE_COMPLETED) 100f else 50f,
        updateTimeMs = 0L,
        subtitleCount = 0,
    )

    @Test
    fun nextNSkipsWatchedDownloadedPendingAndRespectsCountAfterFiltering() {
        val episodes = listOf(
            ep(5),
            ep(1),
            ep(4, isFiller = true),
            ep(2),
            ep(6, isRecap = true),
            ep(3),
            ep(7),
            ep(8),
        )
        val progress = mapOf(
            1 to watchedProgress(),
            2 to inProgress(),
        )
        val existingStates = mapOf(
            3 to Download.STATE_COMPLETED,
        )
        val pending = setOf(5)

        val result = selectNextEpisodesToDownload(
            episodes = episodes,
            episodeProgress = progress,
            existingDownloadStates = existingStates,
            pendingEpisodeNumbers = pending,
            request = SmartDownloadRequest(
                count = 3,
                skipWatched = true,
                skipFiller = true,
                skipRecap = true,
            ),
        )

        assertEquals(listOf(2, 7, 8), result.episodes.map { it.episodeNumber })
        assertEquals(1, result.skippedWatched)
        assertEquals(1, result.skippedFiller)
        assertEquals(1, result.skippedRecap)
        assertEquals(2, result.skippedAlreadyDownloaded)
    }

    @Test
    fun nextNStartsAfterResumeEpisodeWhenProvided() {
        val episodes = (1..8).map { ep(it) }
        val result = selectNextEpisodesToDownload(
            episodes = episodes,
            episodeProgress = emptyMap(),
            existingDownloadStates = emptyMap(),
            request = SmartDownloadRequest(count = 3, skipWatched = true),
            startAfterEpisode = 4,
        )
        assertEquals(listOf(5, 6, 7), result.episodes.map { it.episodeNumber })
    }

    @Test
    fun allEpisodesIncludesWatchedAndFillerWhenFiltersOff() {
        val episodes = listOf(ep(1), ep(2, isFiller = true), ep(3, isRecap = true))
        val progress = mapOf(1 to watchedProgress())
        val existing = mapOf(2 to Download.STATE_DOWNLOADING)

        val result = selectNextEpisodesToDownload(
            episodes = episodes,
            episodeProgress = progress,
            existingDownloadStates = existing,
            request = SmartDownloadRequest(
                count = null,
                skipWatched = false,
                skipFiller = false,
                skipRecap = false,
            ),
        )
        assertEquals(listOf(1, 3), result.episodes.map { it.episodeNumber })
        assertEquals(1, result.skippedAlreadyDownloaded)
        assertEquals(0, result.skippedWatched)
    }

    @Test
    fun cleanupProtectsActivePlaybackAndKeepsLastWatchedPerSeries() {
        val refs = listOf(
            CompletedDownloadRef("a1", "showA", 1, 100L),
            CompletedDownloadRef("a2", "showA", 2, 100L),
            CompletedDownloadRef("a3", "showA", 3, 100L),
            CompletedDownloadRef("b1", "showB", 1, 100L),
            CompletedDownloadRef("b2", "showB", 2, 100L),
            CompletedDownloadRef("b3", "showB", 3, 100L),
        )
        val watched = setOf("showA:1", "showA:2", "showA:3", "showB:1", "showB:2")

        val toDelete = selectWatchedDownloadsForCleanup(
            completedDownloads = refs,
            watchedKeys = watched,
            activePlaybackKey = "showA:2",
            keepLastWatched = true,
        )

        // showA:1 deleted; showA:2 protected (active playback); showA:3 kept (last watched).
        // showB:1 deleted; showB:2 kept (last watched); showB:3 untouched (unwatched).
        assertEquals(listOf("a1", "b1"), toDelete.map { it.id })
    }

    @Test
    fun cleanupDeletesAllWatchedExceptActiveWhenKeepLastWatchedOff() {
        val refs = listOf(
            CompletedDownloadRef("a1", "showA", 1, 100L),
            CompletedDownloadRef("a2", "showA", 2, 100L),
        )
        val toDelete = selectWatchedDownloadsForCleanup(
            completedDownloads = refs,
            watchedKeys = setOf("showA:1", "showA:2"),
            activePlaybackKey = "showA:2",
            keepLastWatched = false,
        )
        assertEquals(listOf("a1"), toDelete.map { it.id })
    }

    @Test
    fun storageSummaryAndCapBudgetBehaveAccurately() {
        val entries = listOf(
            entry("a", 1, 400L * 1024L * 1024L, Download.STATE_COMPLETED),
            entry("a", 2, 600L * 1024L * 1024L, Download.STATE_COMPLETED),
            entry("a", 3, 200L * 1024L * 1024L, Download.STATE_DOWNLOADING),
        )
        val watchedKeys = setOf("a:1", "a:3")

        val summary = computeStorageSummary(entries, watchedKeys, maxStorageMb = 2048)
        assertEquals(1200L * 1024L * 1024L, summary.totalBytes)
        // Only completed watched episodes count toward watchedBytes/watchedCount.
        assertEquals(400L * 1024L * 1024L, summary.watchedBytes)
        assertEquals(1, summary.watchedCount)
        assertEquals(200L * 1024L * 1024L, summary.activeBytes)
        assertEquals(2048L * 1024L * 1024L, summary.maxBytes)
        assertFalse(summary.isOverLimit)

        assertTrue(canQueueWithinStorageCap(summary.totalBytes, maxStorageMb = 0, estimatedNextBytes = 999_999_999_999L))
        assertTrue(canQueueWithinStorageCap(summary.totalBytes, maxStorageMb = 2048, estimatedNextBytes = 500L * 1024L * 1024L))
        assertFalse(canQueueWithinStorageCap(summary.totalBytes, maxStorageMb = 2048, estimatedNextBytes = 900L * 1024L * 1024L))

        val unlimited = computeStorageSummary(entries, watchedKeys, maxStorageMb = 0)
        assertNull(unlimited.maxBytes)
        assertNull(unlimited.usageFraction)
    }

    @Test
    fun estimateEpisodeSizeClampsToSafeBounds() {
        assertEquals(SMART_DOWNLOAD_DEFAULT_ESTIMATE_BYTES, estimateEpisodeSizeBytes(emptyList()))
        assertEquals(SMART_DOWNLOAD_MIN_ESTIMATE_BYTES, estimateEpisodeSizeBytes(listOf(50L * 1024L * 1024L)))
        assertEquals(SMART_DOWNLOAD_MAX_ESTIMATE_BYTES, estimateEpisodeSizeBytes(listOf(2000L * 1024L * 1024L)))
        assertEquals(400L * 1024L * 1024L, estimateEpisodeSizeBytes(listOf(300L * 1024L * 1024L, 500L * 1024L * 1024L)))
    }

    @Test
    fun subscriptionAndPendingAutoRoundTripAndExpire() {
        val sub = AutoDownloadSubscription(
            animeId = "al_1",
            malId = 51009,
            title = "Jujutsu Kaisen",
            pluginId = "kanikoto",
            coverUrl = "https://img/cover.jpg",
            enabledAtMs = 1000L,
        )
        val decodedSubs = decodeSubscriptionsJson(encodeSubscriptionsJson(mapOf(sub.animeId to sub)))
        assertEquals(sub, decodedSubs["al_1"])

        val pending = PendingAutoDownload(
            animeId = "al_1",
            malId = 51009,
            episodeNumber = 12,
            title = "Jujutsu Kaisen",
            pluginId = "kanikoto",
            coverUrl = "https://img/cover.jpg",
            discoveredAtMs = 1000L,
            attempts = 2,
        )
        val decodedPending = decodePendingAutoJson(encodePendingAutoJson(listOf(pending)))
        assertEquals(listOf(pending), decodedPending)

        assertFalse(pending.isExpired(nowMs = 1000L + 10_000L))
        assertTrue(pending.isExpired(nowMs = 1000L + SMART_DOWNLOAD_AUTO_TTL_MS))
        assertTrue(pending.copy(attempts = SMART_DOWNLOAD_MAX_AUTO_ATTEMPTS).isExpired(nowMs = 1000L))
    }
}
