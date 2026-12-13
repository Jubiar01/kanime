package com.kanime.app.ui.player.anime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic tests for the wall-clock Anime4K quality governor that prevents the
 * "frozen video while audio keeps playing" failure mode on GPUs that cannot sustain
 * the active shader tier.
 */
class AnimeShaderQualityGovernorTest {

    private class FakeClock {
        var nowNanos: Long = 0L
        fun advance(nanos: Long) {
            nowNanos += nanos
        }
    }

    private fun governorAt60fps(clock: FakeClock) =
        AnimeShaderQualityGovernor(targetFrameRateProvider = { 60f }, clockNanos = { clock.nowNanos })

    // Kept at class level so consecutive feedFrames calls continue the same media timeline,
    // exactly like a real player keeps presenting after a decision window.
    private var presentationUs = 0L

    /**
     * Feeds frames with a fixed wall-clock draw gap and presentation gap, returning the first
     * non-KEEP decision (or null when every frame kept the tier).
     */
    private fun feedFrames(
        governor: AnimeShaderQualityGovernor,
        clock: FakeClock,
        frames: Int,
        wallGapNanos: Long = 16_666_000L,
        presentationGapUs: Long = 16_666L,
        gpuMissed: Boolean = false,
        canStepDown: Boolean = true,
    ): ShaderQualityDecision? {
        repeat(frames) {
            // Advance on every frame: a repeated timestamp at a call boundary would look like a
            // zero presentation gap (anomaly) and reset the governor's measurement window.
            clock.advance(wallGapNanos)
            presentationUs += presentationGapUs
            val decision = governor.onFrame(
                presentationTimeUs = presentationUs,
                gpuMissedDeadline = gpuMissed,
                canStepDown = canStepDown,
            )
            if (decision != ShaderQualityDecision.KEEP) return decision
        }
        return null
    }

    @Test
    fun healthyPipelineKeepsItsTier() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        // ~3.5s of perfectly paced 60fps frames: warmup + 2 evaluation windows.
        val decision = feedFrames(governor, clock, frames = 220)

        assertEquals(null, decision)
        assertFalse(governor.gaveUp)
        assertTrue(governor.lastObservedFps in 55.0..65.0)
    }

    @Test
    fun playbackSpeedChangesTheRealFrameBudget() {
        val clock = FakeClock()
        var speed = 0.5f
        val governor = AnimeShaderQualityGovernor(
            targetFrameRateProvider = { 30f },
            clockNanos = { clock.nowNanos },
            playbackSpeedProvider = { speed },
        )
        assertEquals(null, feedFrames(governor, clock, 75, 66_667_000L, 33_333L))
        assertEquals(15.0, governor.lastTargetFps, 0.01)
        speed = 2f
        governor.reset()
        assertEquals(ShaderQualityDecision.STEP_DOWN, feedFrames(governor, clock, 100, 33_333_000L, 33_333L))
        assertEquals(60.0, governor.lastTargetFps, 0.01)
    }

    @Test
    fun slowPipelineStepsDownToCheaperTier() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        // Draws every ~33ms (≈30fps) while the stream presents at 60fps.
        val decision = feedFrames(governor, clock, frames = 140, wallGapNanos = 33_334_000L)

        assertEquals(ShaderQualityDecision.STEP_DOWN, decision)
    }

    @Test
    fun gpuFenceMissesStepDownEvenAtFullFrameRate() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        // Frames arrive on time but the GPU never finishes within its frame budget.
        val decision = feedFrames(governor, clock, frames = 140, gpuMissed = true)

        assertEquals(ShaderQualityDecision.STEP_DOWN, decision)
    }

    @Test
    fun cheapestTierThatCannotKeepUpGivesUpAfterTwoSlowWindows() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        // First slow window (~2.3s at 30fps draw pace): warns but keeps rendering.
        val first = feedFrames(governor, clock, frames = 70, wallGapNanos = 33_334_000L, canStepDown = false)
        assertEquals(null, first)

        // Second consecutive slow window crosses the give-up threshold.
        val second = feedFrames(governor, clock, frames = 70, wallGapNanos = 33_334_000L, canStepDown = false)
        assertEquals(ShaderQualityDecision.GIVE_UP, second)
        assertTrue(governor.gaveUp)

        // After giving up the governor stays silent; the program passes frames through.
        val after = feedFrames(governor, clock, frames = 200, wallGapNanos = 33_334_000L, canStepDown = false)
        assertEquals(null, after)
    }

    @Test
    fun pauseOrStallDoesNotTriggerStepDown() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        // A few slow frames, then a 2s pause-sized wall gap (video paused / window hidden).
        feedFrames(governor, clock, frames = 20, wallGapNanos = 40_000_000L)
        clock.advance(2_000_000_000L)
        val afterStall = feedFrames(governor, clock, frames = 40, wallGapNanos = 16_666_000L)

        assertEquals(null, afterStall)
    }

    @Test
    fun seekPresentationJumpDoesNotTriggerStepDown() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        feedFrames(governor, clock, frames = 30, wallGapNanos = 40_000_000L)
        // Seek: presentation jumps 30s ahead in a single step.
        clock.advance(16_666_000L)
        val seekDecision = governor.onFrame(
            presentationTimeUs = 30_000_000L,
            gpuMissedDeadline = false,
            canStepDown = true,
        )
        assertEquals(ShaderQualityDecision.KEEP, seekDecision)
        presentationUs = 30_000_000L // keep the tracked timeline aligned with the seek

        // Continued normal frames must still evaluate cleanly (no decision from pre-seek samples).
        val afterSeek = feedFrames(governor, clock, frames = 60, wallGapNanos = 16_666_000L)
        assertEquals(null, afterSeek)
    }

    @Test
    fun infersTargetFrameRateFromPresentationGapsWhenUnknown() {
        val clock = FakeClock()
        val governor = AnimeShaderQualityGovernor(
            targetFrameRateProvider = { 0f }, // stream fps not reported yet
            clockNanos = { clock.nowNanos },
        )

        // Draws at half the presented rate: observed 30fps vs inferred 60fps target.
        val decision = feedFrames(governor, clock, frames = 140, wallGapNanos = 33_334_000L)

        assertEquals(ShaderQualityDecision.STEP_DOWN, decision)
        assertTrue(governor.lastTargetFps in 55.0..65.0)
    }

    @Test
    fun explicitModelGetsAFairChanceBeforeSteppingDown() {
        val clock = FakeClock()
        val governor = AnimeShaderQualityGovernor(
            targetFrameRateProvider = { 60f },
            clockNanos = { clock.nowNanos },
            stepDownWindowsRequired = 2,
        )

        // First slow window: the explicitly selected model gets another chance to settle.
        val first = feedFrames(governor, clock, frames = 70, wallGapNanos = 33_334_000L)
        assertEquals(null, first)

        // A second consecutive slow window finally steps down.
        val second = feedFrames(governor, clock, frames = 70, wallGapNanos = 33_334_000L)
        assertEquals(ShaderQualityDecision.STEP_DOWN, second)
    }

    @Test
    fun transientSlowWindowDoesNotDowngradeExplicitModel() {
        val clock = FakeClock()
        val governor = AnimeShaderQualityGovernor(
            targetFrameRateProvider = { 60f },
            clockNanos = { clock.nowNanos },
            stepDownWindowsRequired = 2,
        )

        // One slow window...
        feedFrames(governor, clock, frames = 70, wallGapNanos = 33_334_000L)
        // ...then the pipeline recovers (healthy windows reset the consecutive counter).
        val healthy = feedFrames(governor, clock, frames = 220, wallGapNanos = 16_666_000L)
        assertEquals(null, healthy)
        // A later single slow window alone still must not throw away the selected model.
        val after = feedFrames(governor, clock, frames = 70, wallGapNanos = 33_334_000L)
        assertEquals(null, after)
    }

    @Test
    fun tierChangeResetsMeasurements() {
        val clock = FakeClock()
        val governor = governorAt60fps(clock)

        feedFrames(governor, clock, frames = 30, wallGapNanos = 40_000_000L)
        governor.reset()

        // Fresh start: warmup must apply again before any decision.
        val afterReset = feedFrames(governor, clock, frames = 30, wallGapNanos = 16_666_000L)
        assertEquals(null, afterReset)
        assertFalse(governor.gaveUp)
    }
}
