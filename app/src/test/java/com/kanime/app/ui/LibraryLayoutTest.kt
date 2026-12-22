package com.kanime.app.ui

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadProgress
import androidx.media3.exoplayer.offline.DownloadRequest
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.DownloadIds
import com.kanime.app.data.download.computeDownloadBadgeState
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.screens.LibraryFilter
import com.kanime.app.ui.screens.LibrarySort
import com.kanime.app.ui.screens.WatchlistScreenContent
import com.kanime.app.ui.screens.latestResumableEpisode
import com.kanime.app.ui.screens.savedLibraryResults
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalClassicTheme
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class LibraryLayoutTest {
    @get:Rule val compose = createComposeRule()

    private val airing = AnimeRepository.sampleAnimes.first().copy(
        id = "a", title = "Summer Line", englishTitle = "Summer Railway", status = "Airing",
        episodes = 12, coverUrl = "", bannerUrl = "", score = 7.0
    )
    private val finished = airing.copy(id = "b", title = "Evergreen", status = "Finished Airing", score = 9.0)
    private val episode = WatchHistoryEntry(airing, 7, "", "", 900_000L, 1_440_000L, 20L)

    @Test
    fun resumeSkipsCompletedAndUnstartedEpisodes() {
        val skipped = listOf(
            episode.copy(positionMs = 0, watchedAtMs = 30),
            episode.copy(positionMs = 1_430_000, watchedAtMs = 40),
            episode.copy(manuallyCompleted = true, watchedAtMs = 50)
        )
        assertNull(latestResumableEpisode(skipped))
        assertSame(episode, latestResumableEpisode(skipped + episode + episode.copy(watchedAtMs = 10)))
    }

    @Test
    fun savedOrderAndAlternateTitleSearchRespectStatus() {
        val saved = listOf(airing, finished)
        assertSame(saved, LibrarySort.RECENT.order(saved))
        assertEquals(listOf(finished, airing), LibrarySort.RATING.order(saved))
        assertEquals(listOf(finished, airing), LibrarySort.TITLE.order(saved))
        assertEquals(listOf(airing), savedLibraryResults(saved, "RAILWAY", LibraryFilter.AIRING))
        assertEquals(listOf(finished), savedLibraryResults(saved, "", LibraryFilter.COMPLETED))
    }

    @Test
    fun liquidGlassBannerResumesAndYieldsToFilters() {
        var resumed: WatchHistoryEntry? = null
        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                CompositionLocalProvider(
                    LocalClassicTheme provides false, LocalGlassTheme provides true, LocalLiquidGlass provides true
                ) {
                    WatchlistScreenContent(
                        watchlistAnime = listOf(airing, finished),
                        historyItems = listOf(episode),
                        onOpenAnime = {}, onResumeHistory = { resumed = it },
                        onRemoveHistory = {}, onClearHistory = {}, onNavigateExplore = {}, onNavigateHome = {}
                    )
                }
            }
        }
        compose.onNodeWithText("9 min left", substring = true).assertIsDisplayed().performClick()
        compose.runOnIdle { assertSame(episode, resumed) }
        compose.onNodeWithText("Recently added").performClick()
        compose.onNodeWithText("Highest rated").performClick()
        compose.onNodeWithContentDescription("Filter library").performClick()
        compose.onNodeWithText("Airing").performClick()
        compose.onNodeWithText("9 min left", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Evergreen").assertDoesNotExist()
        compose.onNodeWithText("Summer Line").assertIsDisplayed()
        compose.onNodeWithText("Highest rated").assertIsDisplayed()
    }

    @Test
    @OptIn(UnstableApi::class)
    fun progressReusesUnchangedRowsAndStateChangesRebuild() {
        fun request(number: Int) = DownloadRequest.Builder(
            DownloadIds.forEpisode("plugin", "a", number), Uri.parse("https://example.org/$number.mp4")
        ).build()
        fun transfer(request: DownloadRequest, state: Int, bytes: Long) = Download(
            request, state, 1L, 2L, 100L, 0,
            if (state == Download.STATE_FAILED) Download.FAILURE_REASON_UNKNOWN else 0,
            DownloadProgress().apply { bytesDownloaded = bytes; percentDownloaded = bytes.toFloat() }
        )
        val first = request(1)
        val second = request(2)
        val snapshot = mapOf(
            first.id to transfer(first, Download.STATE_DOWNLOADING, 10),
            second.id to transfer(second, Download.STATE_FAILED, 0)
        )
        val rows = DownloadEngine.libraryEntries(snapshot, emptySet())
        assertEquals(computeDownloadBadgeState(rows), DownloadEngine.libraryBadgeState(snapshot, emptySet()))
        val updated = snapshot + (first.id to transfer(first, Download.STATE_DOWNLOADING, 25))
        val refreshed = checkNotNull(DownloadEngine.refreshLibraryProgress(rows, updated, emptySet()))
        assertEquals(25L, refreshed.first().bytesDownloaded)
        assertSame(rows.last(), refreshed.last())
        val complete = updated + (first.id to transfer(first, Download.STATE_COMPLETED, 100))
        assertNull(DownloadEngine.refreshLibraryProgress(refreshed, complete, emptySet()))
        assertNull(DownloadEngine.refreshLibraryProgress(refreshed, updated, setOf(second.id)))
    }
}
