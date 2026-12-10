package com.kanime.app.data.watchtogether

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchTogetherClockTest {

    @Test
    fun tableDrivenDriftThresholdsForPlayingState() {
        data class Case(
            val label: String,
            val hostPosMs: Long,
            val elapsedDeltaMs: Long,
            val actualPosMs: Long,
            val speed: Float,
            val expectedAction: DriftAction,
        )

        val cases = listOf(
            Case("exact sync (0ms)", 10_000L, 1_000L, 11_000L, 1.0f, DriftAction.None),
            Case("within deadband behind (+99ms)", 10_000L, 1_000L, 10_901L, 1.0f, DriftAction.None),
            Case("within deadband ahead (-99ms)", 10_000L, 1_000L, 11_099L, 1.0f, DriftAction.None),
            Case("behind nudge lower bound (+100ms)", 10_000L, 1_000L, 10_900L, 1.0f, DriftAction.NudgeSpeed(1.03f)),
            Case("behind nudge upper bound (+400ms)", 10_000L, 1_000L, 10_600L, 1.0f, DriftAction.NudgeSpeed(1.03f)),
            Case("ahead nudge lower bound (-100ms)", 10_000L, 1_000L, 11_100L, 1.0f, DriftAction.NudgeSpeed(0.97f)),
            Case("ahead nudge upper bound (-400ms)", 10_000L, 1_000L, 11_400L, 1.0f, DriftAction.NudgeSpeed(0.97f)),
            Case("behind hard seek (>400ms)", 10_000L, 1_000L, 10_599L, 1.0f, DriftAction.SeekTo(11_000L)),
            Case("ahead hard seek (<-400ms)", 10_000L, 1_000L, 11_401L, 1.0f, DriftAction.SeekTo(11_000L)),
            Case("speed 1.5x extrapolation behind (+200ms)", 10_000L, 2_000L, 12_800L, 1.5f, DriftAction.NudgeSpeed(1.5f * 1.03f)),
            Case("speed 1.5x extrapolation ahead (-200ms)", 10_000L, 2_000L, 13_200L, 1.5f, DriftAction.NudgeSpeed(1.5f * 0.97f)),
            Case("speed 1.5x extrapolation seek (+600ms)", 10_000L, 2_000L, 12_400L, 1.5f, DriftAction.SeekTo(13_000L)),
        )

        cases.forEach { tc ->
            var now = 1_000L
            val clock = WatchTogetherClock(elapsedRealtimeMs = { now })
            clock.onHostStateReceived(positionMs = tc.hostPosMs, playing = true, speed = tc.speed, nowElapsedMs = now)
            now += tc.elapsedDeltaMs
            val action = clock.evaluateDrift(
                actualPositionMs = tc.actualPosMs,
                isBuffering = false,
                isUserScrubbing = false,
                currentAppliedSpeed = tc.speed,
                nowElapsedMs = now,
            )
            assertEquals("Failed case: ${tc.label}", tc.expectedAction, action)
        }
    }

    @Test
    fun nudgeHysteresisRestoresExactSpeedOnlyBelow50Ms() {
        var now = 5_000L
        val clock = WatchTogetherClock(elapsedRealtimeMs = { now })
        clock.onHostStateReceived(positionMs = 20_000L, playing = true, speed = 1.25f, nowElapsedMs = now)

        // +180ms behind -> enter 1.03x nudge
        now += 1_000L // expected 21_250
        val nudge = clock.evaluateDrift(
            actualPositionMs = 21_070L,
            isBuffering = false,
            isUserScrubbing = false,
            currentAppliedSpeed = 1.25f,
            nowElapsedMs = now,
        )
        assertEquals(DriftAction.NudgeSpeed(1.25f * 1.03f), nudge)

        // Narrowed to +70ms (between 50ms and 100ms): keep nudging (do not restore yet)
        now += 500L // expected 21_875
        val hold = clock.evaluateDrift(
            actualPositionMs = 21_805L,
            isBuffering = false,
            isUserScrubbing = false,
            currentAppliedSpeed = 1.25f * 1.03f,
            nowElapsedMs = now,
        )
        assertEquals(DriftAction.None, hold)

        // Narrowed to +40ms (< 50ms): restore exact host speed 1.25f
        now += 500L // expected 22_500
        val restore = clock.evaluateDrift(
            actualPositionMs = 22_460L,
            isBuffering = false,
            isUserScrubbing = false,
            currentAppliedSpeed = 1.25f * 1.03f,
            nowElapsedMs = now,
        )
        assertEquals(DriftAction.RestoreSpeed(1.25f), restore)
    }

    @Test
    fun pausedStateDoesNotExtrapolateOrNudgeSpeed() {
        var now = 1_000L
        val clock = WatchTogetherClock(elapsedRealtimeMs = { now })
        clock.onHostStateReceived(positionMs = 30_000L, playing = false, speed = 1.0f, nowElapsedMs = now)

        now += 5_000L
        assertEquals(30_000L, clock.expectedPositionMs(now))

        // 200ms drift while paused does NOT speed-nudge
        val smallPausedDrift = clock.evaluateDrift(
            actualPositionMs = 29_800L,
            isBuffering = false,
            isUserScrubbing = false,
            currentAppliedSpeed = 1.0f,
            nowElapsedMs = now,
        )
        assertEquals(DriftAction.None, smallPausedDrift)

        // >400ms drift while paused snaps via SeekTo
        val largePausedDrift = clock.evaluateDrift(
            actualPositionMs = 29_000L,
            isBuffering = false,
            isUserScrubbing = false,
            currentAppliedSpeed = 1.0f,
            nowElapsedMs = now,
        )
        assertEquals(DriftAction.SeekTo(30_000L), largePausedDrift)
    }

    @Test
    fun bufferingAndScrubbingSuppressAllCorrections() {
        var now = 2_000L
        val clock = WatchTogetherClock(elapsedRealtimeMs = { now })
        clock.onHostStateReceived(positionMs = 50_000L, playing = true, speed = 1.0f, nowElapsedMs = now)

        now += 1_000L // expected 51_000, actual 40_000 (11s behind!)
        assertEquals(
            DriftAction.None,
            clock.evaluateDrift(40_000L, isBuffering = true, isUserScrubbing = false, nowElapsedMs = now),
        )
        assertEquals(
            DriftAction.None,
            clock.evaluateDrift(40_000L, isBuffering = false, isUserScrubbing = true, nowElapsedMs = now),
        )
        assertEquals(
            DriftAction.SeekTo(51_000L),
            clock.evaluateDrift(40_000L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = now),
        )
    }

    @Test
    fun correctiveSeekIsDebouncedToMaxOnePerTwoSeconds() {
        var now = 0L
        val clock = WatchTogetherClock(elapsedRealtimeMs = { now })
        clock.onHostStateReceived(positionMs = 10_000L, playing = true, speed = 1.0f, nowElapsedMs = now)

        // First seek allowed even at now == 0L
        val first = clock.evaluateDrift(5_000L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = now)
        assertEquals(DriftAction.SeekTo(10_000L), first)

        // 1.5s later: still >400ms off -> suppressed by 2s debounce
        now = 1_500L
        val debounced = clock.evaluateDrift(5_000L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = now)
        assertEquals(DriftAction.None, debounced)

        // 2.0s after first seek: allowed again
        now = 2_000L
        val second = clock.evaluateDrift(5_000L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = now)
        assertEquals(DriftAction.SeekTo(12_000L), second)
    }

    @Test
    fun catchUpWindowSuspendsDriftUpTo10sOrUntilFollowerStartsPlaying() {
        var now = 10_000L
        val clock = WatchTogetherClock(elapsedRealtimeMs = { now })
        clock.onEpisodeSwitched(nowElapsedMs = now)
        clock.onHostStateReceived(positionMs = 5_000L, playing = true, speed = 1.0f, nowElapsedMs = now)

        assertTrue(clock.isInCatchUpWindow(now + 2_000L))
        assertEquals(
            DriftAction.None,
            clock.evaluateDrift(0L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = now + 2_000L),
        )

        // Follower starts playing at +3s -> catch-up window ends immediately
        clock.onFollowerPlaybackState(isPlaying = true, nowElapsedMs = now + 3_000L)
        assertFalse(clock.isInCatchUpWindow(now + 3_000L))
        val afterPlay = clock.evaluateDrift(0L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = now + 3_000L)
        assertEquals(DriftAction.SeekTo(8_000L), afterPlay)

        // Second switch where follower never becomes playing: expires at +10s
        now = 30_000L
        clock.onEpisodeSwitched(nowElapsedMs = now)
        clock.onHostStateReceived(positionMs = 1_000L, playing = true, speed = 1.0f, nowElapsedMs = now)
        assertTrue(clock.isInCatchUpWindow(39_999L))
        assertEquals(
            DriftAction.None,
            clock.evaluateDrift(0L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = 39_999L),
        )
        assertFalse(clock.isInCatchUpWindow(40_000L))
        assertEquals(
            DriftAction.SeekTo(11_000L),
            clock.evaluateDrift(0L, isBuffering = false, isUserScrubbing = false, nowElapsedMs = 40_000L),
        )
    }
}
