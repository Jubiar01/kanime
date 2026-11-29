package com.kanime.app

import com.kanime.app.data.model.Episode
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class EpisodeCountdownTest {

    @Test
    fun computeParts_returnsNullWhenElapsedOrInvalid() {
        assertNull(EpisodeCountdownFormatter.computeParts(airingAtSec = 0L, nowMs = 1_000_000L))
        assertNull(EpisodeCountdownFormatter.computeParts(airingAtSec = -10L, nowMs = 1_000_000L))
        assertNull(EpisodeCountdownFormatter.computeParts(airingAtSec = 100L, nowMs = 100_000L))
        assertNull(EpisodeCountdownFormatter.computeParts(airingAtSec = 100L, nowMs = 100_001L))
    }

    @Test
    fun computeParts_breaksDownDaysHoursMinutesSecondsWithCeilingRounding() {
        val nowMs = 1_700_000_000_000L
        val remainingSec = (2 * 86_400L) + (5 * 3_600L) + (9 * 60L) + 4L
        val parts = EpisodeCountdownFormatter.computeParts(
            airingAtSec = (nowMs / 1000L) + remainingSec,
            nowMs = nowMs
        )
        assertNotNull(parts)
        assertEquals(2, parts!!.days)
        assertEquals(5, parts.hours)
        assertEquals(9, parts.minutes)
        assertEquals(4, parts.seconds)
        assertEquals(remainingSec, parts.totalSeconds)

        // Sub-second remainder rounds up so "1s" shows instead of jumping early to "0s"
        val subSecParts = EpisodeCountdownFormatter.computeParts(
            airingAtSec = 101L,
            nowMs = 100_500L
        )
        assertNotNull(subSecParts)
        assertEquals(1L, subSecParts!!.totalSeconds)
        assertEquals(1, subSecParts.seconds)
    }

    @Test
    fun formatFullCountdown_formatsEachMagnitudeTier() {
        val nowMs = 1_700_000_000_000L
        val baseSec = nowMs / 1000L

        // >= 1 day
        val daysSec = baseSec + (3 * 86_400L) + (4 * 3_600L) + (5 * 60L) + 6L
        assertEquals("3d 4h 05m 06s", EpisodeCountdownFormatter.formatFullCountdown(daysSec, nowMs))

        // < 1 day, >= 1 hour
        val hoursSec = baseSec + (12 * 3_600L) + (7 * 60L) + 9L
        assertEquals("12h 07m 09s", EpisodeCountdownFormatter.formatFullCountdown(hoursSec, nowMs))

        // < 1 hour
        val minsSec = baseSec + (8 * 60L) + 2L
        assertEquals("8m 02s", EpisodeCountdownFormatter.formatFullCountdown(minsSec, nowMs))

        // < 1 minute
        val secsOnly = baseSec + 45L
        assertEquals("0m 45s", EpisodeCountdownFormatter.formatFullCountdown(secsOnly, nowMs))

        // Elapsed
        assertNull(EpisodeCountdownFormatter.formatFullCountdown(baseSec, nowMs))
    }

    @Test
    fun formatCompactCountdown_formatsEachMagnitudeTier() {
        val nowMs = 1_700_000_000_000L
        val baseSec = nowMs / 1000L

        assertEquals(
            "2d 14h",
            EpisodeCountdownFormatter.formatCompactCountdown(baseSec + (2 * 86_400L) + (14 * 3_600L) + 120L, nowMs)
        )
        assertEquals(
            "6h 25m",
            EpisodeCountdownFormatter.formatCompactCountdown(baseSec + (6 * 3_600L) + (25 * 60L) + 30L, nowMs)
        )
        assertEquals(
            "18m",
            EpisodeCountdownFormatter.formatCompactCountdown(baseSec + (18 * 60L) + 5L, nowMs)
        )
        assertEquals(
            "42s",
            EpisodeCountdownFormatter.formatCompactCountdown(baseSec + 42L, nowMs)
        )
        assertNull(EpisodeCountdownFormatter.formatCompactCountdown(baseSec, nowMs))
    }

    @Test
    fun formatReleaseDateTime_usesProvidedLocaleAndTimeZone() {
        val utc = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 29, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val airingAtSec = cal.timeInMillis / 1000L

        val formatted = EpisodeCountdownFormatter.formatReleaseDateTime(
            airingAtSec = airingAtSec,
            locale = Locale.US,
            timeZone = utc
        )
        val formattedWithZone = EpisodeCountdownFormatter.formatReleaseDateAndZone(
            airingAtSec = airingAtSec,
            locale = Locale.US,
            timeZone = utc
        )
        val scheduleFormatted = EpisodeCountdownFormatter.formatScheduleDateTime(
            airingAtSec = airingAtSec,
            locale = Locale.US,
            timeZone = utc
        )

        assertTrue("Expected full weekday, month, day, year in: $formatted", formatted.startsWith("Sunday, November 29, 2026 · "))
        assertTrue("Expected short time in: $formatted", formatted.contains("2:30") && formatted.contains("PM"))
        assertTrue("Expected timezone suffix in: $formattedWithZone", formattedWithZone.endsWith("(UTC)"))
        assertTrue("Expected schedule date in: $scheduleFormatted", scheduleFormatted.startsWith("Sun, Nov 29, 2026 · "))
        assertTrue("Expected schedule time in: $scheduleFormatted", scheduleFormatted.contains("2:30") && scheduleFormatted.contains("PM"))
    }

    @Test
    fun extractMeaningfulEpisodeTitle_filtersGenericPlaceholders() {
        assertEquals(
            "A Powerful Mage",
            EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("A Powerful Mage", 10, "Frieren")
        )
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle(null, 10, "Frieren"))
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("  ", 10, "Frieren"))
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("TBA", 10, "Frieren"))
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("To Be Announced", 10, "Frieren"))
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("Episode 10", 10, "Frieren"))
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("Ep. 10", 10, "Frieren"))
        assertNull(EpisodeCountdownFormatter.extractMeaningfulEpisodeTitle("Frieren - Episode 10", 10, "Frieren"))
    }

    @Test
    fun shouldShowCountdown_gatesByStatusTimestampAndExistingEpisodes() {
        val nowMs = 1_700_000_000_000L
        val futureSec = (nowMs / 1000L) + 3_600L
        val template = AnimeRepository.sampleAnimes.first()

        val airingAnime = template.copy(
            status = "Airing",
            nextAiringEpisode = 5,
            nextAiringAtSec = futureSec
        )
        val releasedEarlier = listOf(
            Episode(id = "ep_4", episodeNumber = 4, title = "Ep 4", duration = "24m", thumbnail = "")
        )
        assertTrue(EpisodeCountdownFormatter.shouldShowCountdown(airingAnime, releasedEarlier, nowMs))

        // Upcoming anime with scheduled episode 1 should also show countdown
        val upcomingAnime = template.copy(
            status = "Upcoming",
            nextAiringEpisode = 1,
            nextAiringAtSec = futureSec
        )
        assertTrue(EpisodeCountdownFormatter.shouldShowCountdown(upcomingAnime, emptyList(), nowMs))

        // Completed anime never shows countdown
        val completedAnime = airingAnime.copy(status = "Completed")
        assertFalse(EpisodeCountdownFormatter.shouldShowCountdown(completedAnime, releasedEarlier, nowMs))

        // Already-released episode suppresses countdown
        val releasedTarget = releasedEarlier + Episode(
            id = "ep_5",
            episodeNumber = 5,
            title = "Ep 5",
            duration = "24m",
            thumbnail = ""
        )
        assertFalse(EpisodeCountdownFormatter.shouldShowCountdown(airingAnime, releasedTarget, nowMs))

        // Elapsed timestamp suppresses countdown
        val elapsedAnime = airingAnime.copy(nextAiringAtSec = (nowMs / 1000L) - 5L)
        assertFalse(EpisodeCountdownFormatter.shouldShowCountdown(elapsedAnime, releasedEarlier, nowMs))

        // Missing or non-positive episode number suppresses countdown
        assertFalse(
            EpisodeCountdownFormatter.shouldShowCountdown(
                airingAnime.copy(nextAiringEpisode = null),
                releasedEarlier,
                nowMs
            )
        )
        assertFalse(
            EpisodeCountdownFormatter.shouldShowCountdown(
                airingAnime.copy(nextAiringEpisode = 0),
                releasedEarlier,
                nowMs
            )
        )
    }

    @Test
    fun shouldShowPlayerCountdown_gatesByPlayingEpisodeAndStreamableStatus() {
        val nowMs = 1_700_000_000_000L
        val futureSec = (nowMs / 1000L) + 7_200L
        val template = AnimeRepository.sampleAnimes.first()
        val airingAnime = template.copy(
            status = "Airing",
            episodeList = listOf(
                Episode(
                    id = "ep_10_catalog",
                    episodeNumber = 10,
                    title = "Preview Stub",
                    duration = "24m",
                    thumbnail = "",
                    description = ""
                )
            )
        )

        // Watching Ep 9 while Ep 10 is only a catalog stub (not yet streamed via plugin) -> shows countdown
        assertTrue(
            EpisodeCountdownFormatter.shouldShowPlayerCountdown(
                anime = airingAnime,
                playingEpisodeNumber = 9,
                nextEpisodeNumber = 10,
                airingAtSec = futureSec,
                nowMs = nowMs
            )
        )

        // Already watching Ep 10 -> suppresses countdown
        assertFalse(
            EpisodeCountdownFormatter.shouldShowPlayerCountdown(
                anime = airingAnime,
                playingEpisodeNumber = 10,
                nextEpisodeNumber = 10,
                airingAtSec = futureSec,
                nowMs = nowMs
            )
        )

        // Plugin already delivers Ep 10 as playable -> suppresses countdown
        val playableNext = airingAnime.copy(
            episodeList = listOf(
                Episode(
                    id = "ep_10_plugin",
                    episodeNumber = 10,
                    title = "Episode 10",
                    duration = "24m",
                    thumbnail = "",
                    description = "Streamed via KAnikoto"
                )
            )
        )
        assertFalse(
            EpisodeCountdownFormatter.shouldShowPlayerCountdown(
                anime = playableNext,
                playingEpisodeNumber = 9,
                nextEpisodeNumber = 10,
                airingAtSec = futureSec,
                nowMs = nowMs
            )
        )

        // Completed show or elapsed timestamp -> suppresses countdown
        assertFalse(
            EpisodeCountdownFormatter.shouldShowPlayerCountdown(
                anime = airingAnime.copy(status = "Completed"),
                playingEpisodeNumber = 9,
                nextEpisodeNumber = 10,
                airingAtSec = futureSec,
                nowMs = nowMs
            )
        )
        assertFalse(
            EpisodeCountdownFormatter.shouldShowPlayerCountdown(
                anime = airingAnime,
                playingEpisodeNumber = 9,
                nextEpisodeNumber = 10,
                airingAtSec = (nowMs / 1000L) - 10L,
                nowMs = nowMs
            )
        )
    }
}
