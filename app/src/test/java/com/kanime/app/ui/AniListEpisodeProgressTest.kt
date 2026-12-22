package com.kanime.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kanime.app.data.anilist.Entry
import com.kanime.app.data.anilist.Media
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.model.Episode
import com.kanime.app.ui.screens.AniListProgressCard
import com.kanime.app.ui.screens.ResumeTarget
import com.kanime.app.ui.screens.episodeProgress
import com.kanime.app.ui.theme.KAnimeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class AniListEpisodeProgressTest {
    @get:Rule val compose = createComposeRule()
    private val show = Media(9, false, 102, "Example", "", "TV", 2025, "WINTER",
        12, "FINISHED", 0, 0, "", "")
    private val seven = Episode("seven", 7, "Episode 7", "24m", "")
    private val eight = Episode("eight", 8, "Episode 8", "24m", "")
    private fun entry(status: String = "CURRENT", watched: Int = 6) =
        Entry(show, 51, 100, mapOf("status" to status, "progress" to watched.toString(), "score" to "8.0"))

    @Test fun cardShowsProgressAndPlaysTheExactProviderEpisode() {
        var played: Episode? = null
        var edited = false
        val tracking = entry().episodeProgress(listOf(eight, seven.copy(isSpecial = true), seven))
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                AniListProgressCard(
                    tracking, checking = false, offline = false, playing = null,
                    onPlay = { played = it }, onEdit = { edited = true },
                    onExtras = {}, onRematch = {}, onChangeSource = {}
                )
            }
        }
        compose.onNodeWithText("AniList · Watching").assertIsDisplayed()
        compose.onNodeWithText("6 of 12 episodes watched", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Continue with episode 7").performClick()
        compose.onNodeWithContentDescription("Edit AniList entry").performClick()
        compose.runOnIdle {
            assertSame(seven, played)
            assertTrue(edited)
        }
    }

    @Test fun missingDownloadOffersAllEpisodesWithoutSkippingAhead() {
        var allEpisodes = false
        val tracking = entry().copy(media = show.copy(count = 0)).episodeProgress(listOf(eight))
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                AniListProgressCard(
                    tracking, checking = false, offline = true, playing = null,
                    onPlay = { error("Episode 7 is missing") }, onEdit = {},
                    onExtras = {}, onRematch = {}, onChangeSource = { allEpisodes = true }
                )
            }
        }
        compose.onNodeWithText("Episodes watched · 6", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Continue with episode 7").assertDoesNotExist()
        compose.onNodeWithText("View all episodes").performClick()
        compose.runOnIdle { assertTrue(allEpisodes) }
    }

    @Test fun noNextEpisodeForFinishedDroppedOrAmbiguousEntries() {
        val episodes = listOf(seven, eight)
        assertNull(entry("COMPLETED").episodeProgress(episodes).nextNumber)
        assertNull(entry("DROPPED").episodeProgress(episodes).nextNumber)
        assertNull(entry(watched = 12).episodeProgress(episodes).nextNumber)
        assertNull(entry().episodeProgress(listOf(seven.copy(isSpecial = true), eight)).episode)
        assertNull(entry().episodeProgress(episodes + seven.copy(id = "duplicate")).episode)
        assertSame(seven, entry("PAUSED").copy(media = show.copy(count = 0)).episodeProgress(episodes).episode)
        val first = seven.copy(episodeNumber = 1)
        assertEquals(ResumeTarget(first, false),
            entry("PLANNING", 0).episodeProgress(listOf(first)).playTarget(null, emptyMap()))
    }

    @Test fun mainButtonAdvancesStaleHistoryAndPreservesLaterPlaybackExceptOnRewatch() {
        val episodes = listOf(seven, eight)
        val tracking = entry().episodeProgress(episodes)
        val earlier = ResumeTarget(seven.copy(episodeNumber = 3), true)
        val later = ResumeTarget(eight, true)
        val next = ResumeTarget(seven, true)
        val watched = mapOf(7 to EpisodeProgress(0L, 0L, completedWithoutPosition = true))
        assertEquals(next, tracking.playTarget(null, emptyMap()))
        assertEquals(next, tracking.playTarget(null, watched))
        assertEquals(next, tracking.playTarget(earlier, watched))
        assertEquals(next, tracking.playTarget(ResumeTarget(eight.copy(isSpecial = true), true), watched))
        assertEquals(next, tracking.playTarget(earlier, emptyMap()))
        assertEquals(later, tracking.playTarget(later, emptyMap()))
        assertEquals(later, tracking.playTarget(later, watched))
        assertEquals(next, entry("REPEATING").episodeProgress(episodes).playTarget(later, watched))
        assertEquals(earlier, entry().episodeProgress(emptyList()).playTarget(earlier, emptyMap()))
    }
}
