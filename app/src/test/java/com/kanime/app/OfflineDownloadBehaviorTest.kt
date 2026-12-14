package com.kanime.app

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.DownloadIds
import com.kanime.app.data.model.Episode
import com.kanime.app.data.model.ExploreSort
import com.kanime.app.data.model.HomeSection
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.viewmodel.AnimeViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class OfflineDownloadBehaviorTest {

    private lateinit var viewModel: AnimeViewModel

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CatalogConfig.init(context)
        WatchHistoryStore.init(context)
        WatchHistoryStore.clearHistory()
        viewModel = AnimeViewModel()
    }

    @Test
    fun detailDownloadIndexPreservesSourcePriorityAndExcludesOtherSeries() {
        fun download(source: String, anime: String, episode: Int, state: Int): Download {
            val id = DownloadIds.forEpisode(source, anime, episode)
            val request = DownloadRequest.Builder(id, Uri.parse("https://example.org/video.mp4")).build()
            return Download(request, state, 0L, 0L, 100L, 0, Download.FAILURE_REASON_NONE)
        }
        val all = listOf(
            download("a", "title", 1, Download.STATE_DOWNLOADING),
            download("b", "title", 1, Download.STATE_COMPLETED),
            download("a", "title", 2, Download.STATE_QUEUED),
            download("b", "title", 2, Download.STATE_DOWNLOADING),
            download("a", "other", 3, Download.STATE_COMPLETED)
        ).associateBy { it.request.id }
        val indexed = DownloadEngine.downloadsByEpisode(all, "title")
        assertEquals(setOf(1, 2), indexed.keys)
        assertEquals(Download.STATE_COMPLETED, indexed[1]?.state)
        assertEquals(Download.STATE_DOWNLOADING, indexed[2]?.state)
        indexed.forEach { (number, download) ->
            assertEquals(DownloadEngine.pickFromDownloads(all, "title", number), download)
        }
    }

    @Test
    fun mergeCompletedEpisodesExcludesUndownloadedAndPreservesMetadata() {
        val metadata = listOf(
            Episode(id = "ep-1", episodeNumber = 1, title = "First Dawn", duration = "24m", thumbnail = "thumb1"),
            Episode(id = "ep-2", episodeNumber = 2, title = "Shadow Gate", duration = "24m", thumbnail = "thumb2"),
            Episode(id = "ep-3", episodeNumber = 3, title = "Not Downloaded", duration = "24m", thumbnail = "thumb3"),
            Episode(id = "ep-4", episodeNumber = 4, title = "Also Missing", duration = "24m", thumbnail = "thumb4"),
            Episode(id = "ep-5", episodeNumber = 5, title = "", duration = "24m", thumbnail = ""),
        )
        val completed = listOf(
            // Deliberately out of order + duplicate across plugins for ep 2
            DownloadEngine.CompletedEpisodeRecord(episodeNumber = 5, episodeId = "dl-5", title = "Skyline", thumbnail = "dlThumb5"),
            DownloadEngine.CompletedEpisodeRecord(episodeNumber = 2, episodeId = null, title = "Fallback 2", thumbnail = ""),
            DownloadEngine.CompletedEpisodeRecord(episodeNumber = 2, episodeId = "dl-2", title = "Fallback 2", thumbnail = ""),
            DownloadEngine.CompletedEpisodeRecord(episodeNumber = 9, episodeId = "dl-9", title = "", thumbnail = ""),
        )

        val merged = DownloadEngine.mergeCompletedEpisodes(
            completed = completed,
            metadataEpisodes = metadata,
            fallbackThumbnail = "seriesCover",
        )

        assertEquals(listOf(2, 5, 9), merged.map { it.episodeNumber })
        assertEquals("Shadow Gate", merged[0].title)
        assertEquals("thumb2", merged[0].thumbnail)
        assertEquals("ep-2", merged[0].id)

        // Blank metadata fields fall back cleanly to downloaded record + series cover
        assertEquals("Skyline", merged[1].title)
        assertEquals("dlThumb5", merged[1].thumbnail)
        assertEquals("Episode 9", merged[2].title)
        assertEquals("seriesCover", merged[2].thumbnail)
    }

    @Test
    fun playDownloadedEpisodeOpensDetailInlinePlayerAndRestrictsToDownloadedEpisode() {
        val sampleWithFullList = AnimeRepository.sampleAnimes.first { it.episodeList.size >= 3 }

        viewModel.playDownloadedEpisode(
            animeId = sampleWithFullList.id,
            animeTitle = sampleWithFullList.title,
            thumbnail = sampleWithFullList.coverUrl,
            episodeNumber = 2,
            episodeTitle = "Downloaded Ep 2",
            episodeId = "offline-ep-2",
        )

        val state = viewModel.uiState.value
        assertTrue(state.isOfflineDownloadsOnly)
        // selectedAnime must match playingEpisode so MainActivity enables canRenderInlineInDetail
        assertEquals(sampleWithFullList.id, state.selectedAnime?.id)
        assertNotNull(state.playingEpisode)
        assertEquals(2, state.playingEpisode?.second?.episodeNumber)
        // Must not leak all episodes from sampleWithFullList into offline playback/detail
        assertEquals(listOf(2), state.selectedAnime?.episodeList?.map { it.episodeNumber })
        assertEquals(listOf(2), state.playingEpisode?.first?.episodeList?.map { it.episodeNumber })
        assertFalse(state.isLoadingDetails)
        assertFalse(state.isLoadingCatalogEpisodes)
    }

    @Test
    fun openAnimeFromDownloadAndExitOfflineModeRestoresFullCatalogMetadata() {
        val sampleWithFullList = AnimeRepository.sampleAnimes.first { it.episodeList.size >= 3 }

        viewModel.openAnimeFromDownload(
            animeId = sampleWithFullList.id,
            animeTitle = sampleWithFullList.title,
            thumbnail = sampleWithFullList.coverUrl,
        )

        val offlineState = viewModel.uiState.value
        assertTrue(offlineState.isOfflineDownloadsOnly)
        assertEquals(sampleWithFullList.id, offlineState.selectedAnime?.id)
        assertTrue(offlineState.selectedAnime?.episodeList.orEmpty().isEmpty())

        viewModel.exitOfflineDownloadsMode()
        val onlineState = viewModel.uiState.value
        assertFalse(onlineState.isOfflineDownloadsOnly)
        assertEquals(sampleWithFullList.episodeList.size, onlineState.selectedAnime?.episodeList?.size)
    }

    @Test
    fun openExploreSectionSetsContextAwareStatusAndSort() {
        viewModel.openExploreSection(HomeSection.TOP_AIRING)
        var state = viewModel.uiState.value
        assertEquals("Airing", state.selectedStatus)
        assertEquals(ExploreSort.POPULAR, state.selectedExploreSort)

        viewModel.openExploreSection(HomeSection.SEASONAL)
        state = viewModel.uiState.value
        assertEquals("All", state.selectedStatus)
        assertEquals(ExploreSort.SEASONAL, state.selectedExploreSort)

        viewModel.openExploreSection(HomeSection.TRENDING)
        state = viewModel.uiState.value
        assertEquals("All", state.selectedStatus)
        assertEquals(ExploreSort.TRENDING, state.selectedExploreSort)
    }

    @Test
    fun shouldResumeSameRequestOnRetryBlocksManifestOnlyAndHttpAuthErrors() {
        val manifestOnlyBytes = 26_248L
        val realMediaBytes = 512L * 1024L

        // Manifest-only progress (< 512 KB) must fail over immediately instead of looping.
        org.junit.Assert.assertFalse(
            DownloadEngine.shouldResumeSameRequestOnRetry(
                attemptNumber = 1,
                bytesDownloaded = manifestOnlyBytes,
                httpCode = null,
                hasValidStreamKeys = true,
            )
        )

        // Permanent/rate-limit HTTP errors must never resume the same failing server URL.
        for (code in listOf(401, 403, 404, 410, 429)) {
            org.junit.Assert.assertFalse(
                "HTTP $code should force server failover",
                DownloadEngine.shouldResumeSameRequestOnRetry(
                    attemptNumber = 1,
                    bytesDownloaded = 2L * 1024L * 1024L,
                    httpCode = code,
                    hasValidStreamKeys = true,
                )
            )
        }

        // Real partial media download with a transient failure can resume once on the first retry.
        org.junit.Assert.assertTrue(
            DownloadEngine.shouldResumeSameRequestOnRetry(
                attemptNumber = 1,
                bytesDownloaded = realMediaBytes,
                httpCode = null,
                hasValidStreamKeys = true,
            )
        )
        org.junit.Assert.assertTrue(
            DownloadEngine.shouldResumeSameRequestOnRetry(
                attemptNumber = 1,
                bytesDownloaded = realMediaBytes,
                httpCode = 502,
                hasValidStreamKeys = true,
            )
        )

        // Missing stream keys or second retry must fall through to mirror failover.
        org.junit.Assert.assertFalse(
            DownloadEngine.shouldResumeSameRequestOnRetry(
                attemptNumber = 1,
                bytesDownloaded = realMediaBytes,
                httpCode = 502,
                hasValidStreamKeys = false,
            )
        )
        org.junit.Assert.assertFalse(
            DownloadEngine.shouldResumeSameRequestOnRetry(
                attemptNumber = 2,
                bytesDownloaded = realMediaBytes,
                httpCode = null,
                hasValidStreamKeys = true,
            )
        )
    }

    @Test
    fun extractHttpResponseCodeUnwrapsNestedHttpFailures() {
        val spec = DataSpec(Uri.parse("http://127.0.0.1:43349/s/seg.ts"))
        val forbidden = HttpDataSource.InvalidResponseCodeException(
            403,
            "Forbidden",
            null,
            emptyMap(),
            spec,
            ByteArray(0),
        )
        val tooManyRequests = HttpDataSource.InvalidResponseCodeException(
            429,
            "Too Many Requests",
            null,
            emptyMap(),
            spec,
            ByteArray(0),
        )

        assertEquals(403, DownloadEngine.extractHttpResponseCode(forbidden))
        assertEquals(429, DownloadEngine.extractHttpResponseCode(java.io.IOException("segment failed", tooManyRequests)))
        org.junit.Assert.assertNull(DownloadEngine.extractHttpResponseCode(java.io.IOException("socket reset")))
        org.junit.Assert.assertNull(DownloadEngine.extractHttpResponseCode(null))
    }
}
