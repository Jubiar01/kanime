package com.kanime.app.ui.player.anime

import kotlin.math.max

/**
 * What the Anime4K pipeline should do with its current quality tier after a measurement window.
 */
internal enum class ShaderQualityDecision {
    /** The pipeline is keeping up with the stream, keep rendering. */
    KEEP,

    /** The pipeline is behind: drop to the next (cheaper) tier. */
    STEP_DOWN,

    /** Even the cheapest tier cannot keep up: stop expensive shading and pass frames through. */
    GIVE_UP,
}

/**
 * Wall-clock quality governor for the Anime4K OpenGL pipeline.
 *
 * The shader program renders video on Media3's GL render thread. When a tier is too expensive
 * for the device (heavy CNN upscalers on mid-range GPUs, driver overhead, thermal throttling)
 * frames are produced slower than the stream frame rate. ExoPlayer keeps playing audio, so the
 * picture looks frozen while the episode continues — exactly the "video is frozen" symptom.
 *
 * The previous implementation only sampled a GPU fence, which detects a GPU that is behind but
 * misses CPU-bound pipelines (draw-call/driver overhead) and dropped input frames. This governor
 * measures how many frames the program actually draws per second and compares that with the
 * stream frame rate, folding in GPU fence misses as a secondary signal.
 *
 * Time is injected so the behaviour is deterministic in unit tests.
 */
internal class AnimeShaderQualityGovernor(
    private val targetFrameRateProvider: () -> Float,
    private val clockNanos: () -> Long = System::nanoTime,
    /**
     * Consecutive slow windows required before the current tier is abandoned for a cheaper one.
     * `1` keeps the AUTO behaviour (react within ~1.5s); explicit model selections use `2` so a
     * single slow window (decoder warm-up jank, one transient stall) does not throw away the
     * model the user deliberately picked while it may still settle into a sustainable pace.
     */
    private val stepDownWindowsRequired: Int = 1,
    private val playbackSpeedProvider: () -> Float = { 1f },
) {

    private var lastFrameNanos = 0L
    private var lastPresentationUs = 0L
    private var windowStartNanos = -1L
    private var windowFrames = 0
    private var windowGpuMisses = 0
    private var minPresentationGapUs = Long.MAX_VALUE
    private var consecutiveSlowWindows = 0

    /** Frames per second drawn in the last evaluated window, for logging/diagnostics. */
    var lastObservedFps: Double = 0.0
        private set

    /** Frame rate the governor compared against in the last window (0 when unknown). */
    var lastTargetFps: Double = 0.0
        private set

    /** True once [ShaderQualityDecision.GIVE_UP] has been requested. */
    var gaveUp: Boolean = false
        private set

    fun reset() {
        lastFrameNanos = 0L
        lastPresentationUs = 0L
        windowStartNanos = -1L
        windowFrames = 0
        windowGpuMisses = 0
        minPresentationGapUs = Long.MAX_VALUE
        consecutiveSlowWindows = 0
        gaveUp = false
        lastObservedFps = 0.0
        lastTargetFps = 0.0
    }

    /**
     * Records one rendered frame and returns what the pipeline should do next.
     *
     * @param presentationTimeUs media timestamp of the frame currently being drawn.
     * @param gpuMissedDeadline true when the GPU fence of the previous frame did not complete.
     * @param canStepDown true when a cheaper tier is still available.
     */
    fun onFrame(
        presentationTimeUs: Long,
        gpuMissedDeadline: Boolean,
        canStepDown: Boolean,
    ): ShaderQualityDecision {
        if (gaveUp) return ShaderQualityDecision.KEEP
        val now = clockNanos()

        if (lastFrameNanos == 0L) {
            lastFrameNanos = now
            lastPresentationUs = presentationTimeUs
            windowStartNanos = now + WARMUP_NANOS
            return ShaderQualityDecision.KEEP
        }

        val wallGap = now - lastFrameNanos
        val presentationGapUs = presentationTimeUs - lastPresentationUs
        lastFrameNanos = now
        lastPresentationUs = presentationTimeUs

        // Pause/resume, seeking, or a hard stall. Never adapt from these samples.
        if (wallGap > STALL_RESET_NANOS ||
            presentationGapUs <= 0L ||
            presentationGapUs > FRAME_JUMP_RESET_US
        ) {
            restartWindow(now)
            return ShaderQualityDecision.KEEP
        }

        // Give the renderer time to settle after start-up or a tier change.
        if (now < windowStartNanos) return ShaderQualityDecision.KEEP

        windowFrames += 1
        if (gpuMissedDeadline) windowGpuMisses += 1
        if (presentationGapUs < minPresentationGapUs) minPresentationGapUs = presentationGapUs

        val elapsedNanos = now - windowStartNanos
        if (elapsedNanos < WINDOW_NANOS) return ShaderQualityDecision.KEEP

        val observedFps = windowFrames * NANOS_PER_SECOND / elapsedNanos.toDouble()
        val expectedFps = resolveExpectedFps() * playbackSpeedProvider().coerceIn(0.25f, 3f)
        val fpsTooLow = expectedFps > 1.0 && observedFps < expectedFps * MIN_FPS_RATIO
        val gpuTooSlow = windowGpuMisses >= max(2, (windowFrames * GPU_MISS_RATIO).toInt())
        val slow = fpsTooLow || gpuTooSlow

        lastObservedFps = observedFps
        lastTargetFps = expectedFps
        windowStartNanos = now
        windowFrames = 0
        windowGpuMisses = 0
        minPresentationGapUs = Long.MAX_VALUE

        if (!slow) {
            consecutiveSlowWindows = 0
            return ShaderQualityDecision.KEEP
        }

        consecutiveSlowWindows += 1
        if (canStepDown) {
            if (consecutiveSlowWindows >= stepDownWindowsRequired.coerceAtLeast(1)) {
                consecutiveSlowWindows = 0
                return ShaderQualityDecision.STEP_DOWN
            }
            return ShaderQualityDecision.KEEP
        }
        if (consecutiveSlowWindows >= GIVE_UP_WINDOWS) {
            gaveUp = true
            return ShaderQualityDecision.GIVE_UP
        }
        return ShaderQualityDecision.KEEP
    }

    private fun restartWindow(nowNanos: Long) {
        windowStartNanos = nowNanos + WARMUP_NANOS
        windowFrames = 0
        windowGpuMisses = 0
        minPresentationGapUs = Long.MAX_VALUE
        consecutiveSlowWindows = 0
    }

    /**
     * Stream frame rate reported by the app when available; otherwise inferred from the smallest
     * presentation gap seen in the window (dropped frames only ever make gaps larger).
     */
    private fun resolveExpectedFps(): Double {
        val reported = targetFrameRateProvider().toDouble()
        if (reported.isFinite() && reported > 1.0) return reported
        val gap = minPresentationGapUs
        if (gap in MIN_GAP_US..MAX_GAP_US) return MICROS_PER_SECOND / gap.toDouble()
        return 0.0
    }

    companion object {
        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val MICROS_PER_SECOND = 1_000_000.0

        /** Ignore the first few hundred ms after start/reset (shader compile, first frames, seeks). */
        internal const val WARMUP_NANOS = 750_000_000L

        /** Measurement window. Short enough to react within ~1.5s, long enough to be stable. */
        internal const val WINDOW_NANOS = 1_250_000_000L

        /** Below 80% of the stream frame rate the video visibly judders/drops frames. */
        internal const val MIN_FPS_RATIO = 0.80

        /** Fraction of frames whose GPU fence timed out before assuming a GPU-bound pipeline. */
        internal const val GPU_MISS_RATIO = 0.5

        /** Slow windows in a row required before giving up on the cheapest tier. */
        internal const val GIVE_UP_WINDOWS = 2

        /** A gap this large between draws is a pause/stall, not a slow frame. */
        internal const val STALL_RESET_NANOS = 800_000_000L

        /** Presentation jumps larger than this are seeks/stream restarts, not dropped frames. */
        internal const val FRAME_JUMP_RESET_US = 2_000_000L

        private const val MIN_GAP_US = 4_000L
        private const val MAX_GAP_US = 200_000L
    }
}
