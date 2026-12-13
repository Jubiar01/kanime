package com.kanime.app.ui.player.anime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeMotionInterpolationTest {

    @Test
    fun twentyFourFpsInputResamplesToUniform60FpsGrid() {
        var hasPrev = false
        var prevPts = 0L
        var nextGrid = Long.MIN_VALUE
        var lastEmitted = Long.MIN_VALUE
        val emitted = ArrayList<InterpolatedFrameSpec>()

        // Simulate 1 second of 24fps frames (0 .. 24 * 41_667 us).
        for (i in 0..24) {
            val pts = i * 41_667L
            val plan = MotionFrameScheduler.planFrames(
                hasPrevious = hasPrev,
                prevPtsUs = prevPts,
                currPtsUs = pts,
                nextGridPtsUs = nextGrid,
                lastEmittedPtsUs = lastEmitted,
                playbackSpeed = 1.0f,
                bypassed = false,
            )
            emitted.addAll(plan.frames)
            nextGrid = plan.nextGridPtsUs
            lastEmitted = plan.frames.last().ptsUs
            prevPts = pts
            hasPrev = true
        }

        // First frame (0) + 60 resampled intervals across 1.000s (~60-61 frames total).
        assertTrue("Expected ~60-61 output frames, got ${emitted.size}", emitted.size in 59..62)
        for (idx in 1 until emitted.size) {
            val dt = emitted[idx].ptsUs - emitted[idx - 1].ptsUs
            assertTrue("Timestamps must be strictly increasing", dt > 0L)
            assertTrue("Output gap $dt us must match ~60fps (~16_667us)", dt in 14_000L..19_000L)
        }
        assertTrue(emitted.any { !it.isOriginal && it.alpha in 0.1f..0.95f })
        assertTrue(emitted.any { it.isOriginal && it.alpha == 1.0f })
    }

    @Test
    fun thirtyFpsInputDoublesCleanlyTo60Fps() {
        val first = MotionFrameScheduler.planFrames(
            hasPrevious = false,
            prevPtsUs = 0L,
            currPtsUs = 0L,
            nextGridPtsUs = Long.MIN_VALUE,
            lastEmittedPtsUs = Long.MIN_VALUE,
            playbackSpeed = 1.0f,
            bypassed = false,
        )
        assertEquals(1, first.frames.size)

        val second = MotionFrameScheduler.planFrames(
            hasPrevious = true,
            prevPtsUs = 0L,
            currPtsUs = 33_333L,
            nextGridPtsUs = first.nextGridPtsUs,
            lastEmittedPtsUs = first.frames.last().ptsUs,
            playbackSpeed = 1.0f,
            bypassed = false,
        )
        assertEquals(2, second.frames.size)
        assertFalse(second.frames[0].isOriginal)
        assertTrue(second.frames[0].alpha in 0.45f..0.55f)
        assertEquals(16_666L, second.frames[0].ptsUs)
        assertTrue(second.frames[1].isOriginal)
        assertEquals(33_333L, second.frames[1].ptsUs)
    }

    @Test
    fun nativeSixtyFpsInputAndFastPlaybackPassThroughWithoutDuplication() {
        val step = 16_667L
        val res60 = MotionFrameScheduler.planFrames(
            hasPrevious = true,
            prevPtsUs = 100_000L,
            currPtsUs = 100_000L + step,
            nextGridPtsUs = 100_000L + step,
            lastEmittedPtsUs = 100_000L,
            playbackSpeed = 1.0f,
            bypassed = false,
        )
        assertEquals(1, res60.frames.size)
        assertTrue(res60.frames[0].isOriginal)

        val resFast = MotionFrameScheduler.planFrames(
            hasPrevious = true,
            prevPtsUs = 100_000L,
            currPtsUs = 141_667L,
            nextGridPtsUs = 120_000L,
            lastEmittedPtsUs = 100_000L,
            playbackSpeed = 2.0f,
            bypassed = false,
        )
        assertEquals(1, resFast.frames.size)
        assertTrue(resFast.frames[0].isOriginal)

        val resSeek = MotionFrameScheduler.planFrames(
            hasPrevious = true,
            prevPtsUs = 100_000L,
            currPtsUs = 1_500_000L,
            nextGridPtsUs = 116_667L,
            lastEmittedPtsUs = 100_000L,
            playbackSpeed = 1.0f,
            bypassed = false,
        )
        assertEquals(1, resSeek.frames.size)
        assertEquals(1_500_000L, resSeek.frames[0].ptsUs)
    }

    @Test
    fun safetyGovernorDetectsMissedOutputBudgetAtAcceleratedPlayback() {
        var now = 0L
        val gov = MotionSafetyGovernor(clockNanos = { now })
        // 1.5x playback advances 25ms of media per 60Hz output interval.
        repeat(240) { i ->
            now += 30_000_000L
            gov.onOutputEmitted(i * 25_000L, playbackSpeed = 1.5f)
        }
        assertTrue(gov.bypassed)
        gov.reset()
        repeat(360) { i ->
            now += 16_666_667L
            gov.onOutputEmitted(i * 25_000L, playbackSpeed = 1.5f)
        }
        assertFalse(gov.bypassed)
    }

    @Test
    fun safetyGovernorBypassesAfterConsecutiveSlowWindows() {
        var nowNs = 0L
        val gov = MotionSafetyGovernor(clockNanos = { nowNs }, slowWindowsRequired = 2)
        var mediaUs = 0L

        // Warmup + slow 30fps wall pace for 60fps media (half real-time speed).
        repeat(200) {
            nowNs += 33_333_000L
            mediaUs += 16_667L
            gov.onOutputEmitted(mediaUs)
            if (gov.bypassed) return@repeat
        }
        assertTrue("Governor should bypass when GPU renders well below 60fps target", gov.bypassed)
    }
}
