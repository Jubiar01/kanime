package com.kanime.app.ui.player.anime

import android.content.Context
import android.opengl.GLES20
import android.util.Log
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor
import kotlin.math.roundToInt

internal data class InterpolatedFrameSpec(
    val alpha: Float,
    val ptsUs: Long,
    val isOriginal: Boolean,
)

internal data class FrameScheduleResult(
    val frames: List<InterpolatedFrameSpec>,
    val nextGridPtsUs: Long,
)

/**
 * Deterministic 60fps phase-locked timestamp resampler.
 *
 * Converts 23.976 / 24 / 25 / 30fps stream cadences onto an evenly spaced ~60Hz presentation grid
 * aligned with Android 60Hz/120Hz display vsync, while automatically passing through native >=45fps
 * sources, fast playback (>1.75x), seeks/pauses, and bypassed states 1:1.
 */
internal object MotionFrameScheduler {
    const val TARGET_OUTPUT_FPS: Int = 60
    const val TARGET_REAL_INTERVAL_US: Long = 16_666L
    const val HIGH_FPS_THRESHOLD_US: Long = 22_000L
    const val MAX_INTERP_GAP_US: Long = 250_000L
    const val SNAP_TO_ORIGINAL_US: Long = 2_000L
    const val GRID_TOLERANCE_US: Long = 1_000L
    const val MAX_FRAMES_PER_PAIR: Int = 4
    const val MAX_INTERP_SPEED: Float = 1.75f

    fun shouldForward(dtMediaUs: Long, speed: Float): Boolean =
        speed > MAX_INTERP_SPEED ||
            (dtMediaUs > 0 && dtMediaUs <= HIGH_FPS_THRESHOLD_US * speed.toDouble())

    fun planFrames(
        hasPrevious: Boolean,
        prevPtsUs: Long,
        currPtsUs: Long,
        nextGridPtsUs: Long,
        lastEmittedPtsUs: Long,
        playbackSpeed: Float,
        bypassed: Boolean,
    ): FrameScheduleResult {
        val speed = playbackSpeed.coerceIn(0.25f, 3.0f)
        val stepMediaUs = (TARGET_REAL_INTERVAL_US * speed.toDouble())
            .roundToInt()
            .toLong()
            .coerceAtLeast(4_000L)

        if (!hasPrevious || bypassed || speed > MAX_INTERP_SPEED) {
            val pts = if (lastEmittedPtsUs != Long.MIN_VALUE && currPtsUs <= lastEmittedPtsUs) {
                lastEmittedPtsUs + 1L
            } else {
                currPtsUs
            }
            return FrameScheduleResult(
                frames = listOf(InterpolatedFrameSpec(alpha = 1.0f, ptsUs = pts, isOriginal = true)),
                nextGridPtsUs = pts + stepMediaUs,
            )
        }

        val dtMediaUs = currPtsUs - prevPtsUs
        if (dtMediaUs <= 0L || dtMediaUs > MAX_INTERP_GAP_US) {
            val pts = if (lastEmittedPtsUs != Long.MIN_VALUE && currPtsUs <= lastEmittedPtsUs) {
                lastEmittedPtsUs + 1L
            } else {
                currPtsUs
            }
            return FrameScheduleResult(
                frames = listOf(InterpolatedFrameSpec(alpha = 1.0f, ptsUs = pts, isOriginal = true)),
                nextGridPtsUs = pts + stepMediaUs,
            )
        }

        if (shouldForward(dtMediaUs, speed)) {
            val pts = if (lastEmittedPtsUs != Long.MIN_VALUE && currPtsUs <= lastEmittedPtsUs) {
                lastEmittedPtsUs + 1L
            } else {
                currPtsUs
            }
            return FrameScheduleResult(
                frames = listOf(InterpolatedFrameSpec(alpha = 1.0f, ptsUs = pts, isOriginal = true)),
                nextGridPtsUs = pts + stepMediaUs,
            )
        }

        var grid = if (nextGridPtsUs <= prevPtsUs || nextGridPtsUs - prevPtsUs > MAX_INTERP_GAP_US) {
            prevPtsUs + stepMediaUs
        } else {
            nextGridPtsUs
        }

        val out = ArrayList<InterpolatedFrameSpec>(MAX_FRAMES_PER_PAIR)
        var snappedToCurr = false
        while (grid <= currPtsUs + GRID_TOLERANCE_US && out.size < MAX_FRAMES_PER_PAIR) {
            val targetPts = minOf(grid, currPtsUs)
            if (lastEmittedPtsUs == Long.MIN_VALUE || targetPts > lastEmittedPtsUs) {
                val nearOriginal = (currPtsUs - targetPts) <= SNAP_TO_ORIGINAL_US
                val rawAlpha = ((targetPts - prevPtsUs).toDouble() / dtMediaUs.toDouble())
                    .toFloat()
                    .coerceIn(0f, 1f)
                val snapOrig = nearOriginal || rawAlpha >= 0.96f
                if (snapOrig) snappedToCurr = true
                out.add(
                    InterpolatedFrameSpec(
                        alpha = if (snapOrig) 1.0f else rawAlpha,
                        ptsUs = if (snapOrig) currPtsUs else targetPts,
                        isOriginal = snapOrig,
                    )
                )
            }
            if (snappedToCurr) {
                grid = currPtsUs + stepMediaUs
                break
            }
            grid += stepMediaUs
        }

        if (out.isEmpty()) {
            val pts = if (lastEmittedPtsUs != Long.MIN_VALUE && currPtsUs <= lastEmittedPtsUs) {
                lastEmittedPtsUs + 1L
            } else {
                currPtsUs
            }
            return FrameScheduleResult(
                frames = listOf(InterpolatedFrameSpec(alpha = 1.0f, ptsUs = pts, isOriginal = true)),
                nextGridPtsUs = pts + stepMediaUs,
            )
        }

        // Advance past currPtsUs if multiplier cap stopped early so the next pair tracks smoothly.
        val nextAnchor = if (grid <= currPtsUs) currPtsUs + stepMediaUs else grid
        return FrameScheduleResult(frames = out, nextGridPtsUs = nextAnchor)
    }
}

/**
 * Wall-clock safety governor for GPU motion interpolation.
 *
 * Ensures audio never keeps playing over a frozen video stream if a low-end GPU cannot sustain
 * 60fps motion synthesis: after a warmup and two consecutive slow 1.8s windows, it cleanly drops
 * interpolation and passes native frames through 1:1.
 */
internal class MotionSafetyGovernor(
    private val clockNanos: () -> Long = System::nanoTime,
    private val slowWindowsRequired: Int = 2,
) {
    private var windowStartNanos = -1L
    private var firstEmittedPtsUs = 0L
    private var lastEmittedPtsUs = 0L
    private var lastWallNanos = 0L
    private var outputFramesInWindow = 0
    private var consecutiveSlowWindows = 0

    var bypassed: Boolean = false
        private set

    var lastObservedFps: Double = 0.0
        private set

    fun reset() {
        windowStartNanos = -1L
        firstEmittedPtsUs = 0L
        lastEmittedPtsUs = 0L
        lastWallNanos = 0L
        outputFramesInWindow = 0
        consecutiveSlowWindows = 0
        bypassed = false
        lastObservedFps = 0.0
    }

    fun onOutputEmitted(presentationTimeUs: Long, playbackSpeed: Float = 1f): Boolean {
        if (bypassed) return true
        val now = clockNanos()
        if (windowStartNanos < 0L) {
            windowStartNanos = now + WARMUP_NANOS
            firstEmittedPtsUs = presentationTimeUs
            lastEmittedPtsUs = presentationTimeUs
            lastWallNanos = now
            outputFramesInWindow = 0
            return false
        }

        val wallGap = now - lastWallNanos
        val mediaGap = presentationTimeUs - lastEmittedPtsUs
        lastWallNanos = now
        if (mediaGap <= 0L || wallGap > STALL_RESET_NANOS || mediaGap > MAX_MEDIA_GAP_US) {
            consecutiveSlowWindows = 0
            windowStartNanos = now + WARMUP_NANOS
            firstEmittedPtsUs = presentationTimeUs
            lastEmittedPtsUs = presentationTimeUs
            outputFramesInWindow = 0
            return false
        }
        lastEmittedPtsUs = presentationTimeUs

        if (now < windowStartNanos) {
            firstEmittedPtsUs = presentationTimeUs
            return false
        }

        outputFramesInWindow++
        val elapsedNanos = now - windowStartNanos
        if (elapsedNanos < EVAL_WINDOW_NANOS || outputFramesInWindow < 20) return false

        val wallSec = elapsedNanos / 1_000_000_000.0
        val observedFps = outputFramesInWindow.toDouble() / wallSec
        lastObservedFps = observedFps

        val mediaSec = (presentationTimeUs - firstEmittedPtsUs) / 1_000_000.0
        // Healthy 60fps playback produces frames near real-time (>= 68% of expected stream output rate).
        val expectedOutputFps = if (mediaSec > 0.25) {
            (outputFramesInWindow.toDouble() * playbackSpeed / mediaSec).coerceIn(1.0, 60.0)
        } else {
            MotionFrameScheduler.TARGET_OUTPUT_FPS.toDouble()
        }

        if (observedFps < expectedOutputFps * 0.68) {
            consecutiveSlowWindows++
            if (consecutiveSlowWindows >= slowWindowsRequired) {
                bypassed = true
            }
        } else {
            consecutiveSlowWindows = 0
        }

        windowStartNanos = now
        firstEmittedPtsUs = presentationTimeUs
        outputFramesInWindow = 0
        return bypassed
    }

    companion object {
        const val WARMUP_NANOS: Long = 1_000_000_000L
        const val EVAL_WINDOW_NANOS: Long = 1_800_000_000L
        const val STALL_RESET_NANOS: Long = 500_000_000L
        const val MAX_MEDIA_GAP_US: Long = 500_000L
    }
}

@UnstableApi
internal class AnimeMotionInterpolationEffect(
    private val liveRenderState: AnimeLiveRenderState? = null,
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        AnimeMotionInterpolationProgram(
            useHdr = useHdr,
            liveRenderState = liveRenderState,
        )

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

@UnstableApi
internal class AnimeMotionInterpolationProgram(
    private val useHdr: Boolean,
    private val liveRenderState: AnimeLiveRenderState?,
) : GlShaderProgram {

    private data class GlRenderTarget(val texId: Int, val fboId: Int, val width: Int, val height: Int)

    private class CopyPass(val program: Int, val posLoc: Int, val texLoc: Int)
    private class FeaturePass(val program: Int, val posLoc: Int, val texLoc: Int, val texelLoc: Int)
    private class SceneDiffPass(val program: Int, val posLoc: Int, val prevFeatLoc: Int, val currFeatLoc: Int)
    private class FlowEstimatePass(
        val program: Int,
        val posLoc: Int,
        val prevFeatLoc: Int,
        val currFeatLoc: Int,
        val sceneDiffLoc: Int,
        val featTexelLoc: Int,
    )
    private class FlowSmoothPass(
        val program: Int,
        val posLoc: Int,
        val flowRawLoc: Int,
        val currFeatLoc: Int,
        val sceneDiffLoc: Int,
        val flowTexelLoc: Int,
    )
    private class SynthesizePass(
        val program: Int,
        val posLoc: Int,
        val prevTexLoc: Int,
        val currTexLoc: Int,
        val flowTexLoc: Int,
        val alphaLoc: Int,
        val halfTexelLoc: Int,
    )

    private val quad: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD)
            position(0)
        }

    private var inputListener: GlShaderProgram.InputListener = object : GlShaderProgram.InputListener {}
    private var outputListener: GlShaderProgram.OutputListener = object : GlShaderProgram.OutputListener {}
    private var errorListener: GlShaderProgram.ErrorListener = GlShaderProgram.ErrorListener {}
    private var errorExecutor: Executor = Executor { it.run() }

    private val freeOutputs = ArrayDeque<GlTextureInfo>(OUTPUT_POOL_CAPACITY)
    private val allOutputs = ArrayList<GlTextureInfo>(OUTPUT_POOL_CAPACITY)
    private var configuredW = -1
    private var configuredH = -1

    // Original outputs double as the two synthesis inputs. A texture is reusable only
    // after both the interpolator and the downstream consumer have released it.
    private var prevFrameTarget: GlTextureInfo? = null
    private var currFrameTarget: GlTextureInfo? = null
    private val inFlight = mutableSetOf<GlTextureInfo>()
    private val forwardedInputs = mutableSetOf<GlTextureInfo>()
    private var deliveringOutput = false
    private var prevFeaturesValid = false
    private var currFeaturesValid = false
    private var prevFeatTarget: GlRenderTarget? = null
    private var currFeatTarget: GlRenderTarget? = null
    private var sceneDiffTarget: GlRenderTarget? = null
    private var flowRawTarget: GlRenderTarget? = null
    private var flowSmoothTarget: GlRenderTarget? = null

    private var copyPass: CopyPass? = null
    private var featurePass: FeaturePass? = null
    private var sceneDiffPass: SceneDiffPass? = null
    private var flowEstimatePass: FlowEstimatePass? = null
    private var flowSmoothPass: FlowSmoothPass? = null
    private var synthesizePass: SynthesizePass? = null

    private var glSupported = false
    private var glChecked = false

    private var hasPrevFrame = false
    private var prevPtsUs = Long.MIN_VALUE
    private var nextGridPtsUs = Long.MIN_VALUE
    private var lastEmittedPtsUs = Long.MIN_VALUE
    private var awaitingInput = false
    private var endOfStreamPending = false

    private val pendingJobs = ArrayDeque<InterpolatedFrameSpec>(8)
    private val governor = MotionSafetyGovernor()

    private var statsWindowStartNs: Long = 0L
    private var statsInputFrames: Int = 0
    private var statsOutputFrames: Int = 0
    private var statsInterpolatedFrames: Int = 0

    override fun setInputListener(inputListener: GlShaderProgram.InputListener) {
        this.inputListener = inputListener
        if (!awaitingInput) {
            awaitingInput = true
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun setOutputListener(outputListener: GlShaderProgram.OutputListener) {
        this.outputListener = outputListener
    }

    override fun setErrorListener(executor: Executor, errorListener: GlShaderProgram.ErrorListener) {
        this.errorExecutor = executor
        this.errorListener = errorListener
    }

    override fun queueInputFrame(
        glObjectsProvider: GlObjectsProvider,
        inputTexture: GlTextureInfo,
        presentationTimeUs: Long,
    ) {
        awaitingInput = false
        try {
            if (!glChecked) {
                glChecked = true
                glSupported = !useHdr && isGl3WithHalfFloatSupported()
            }
            if (statsWindowStartNs == 0L) {
                statsWindowStartNs = System.nanoTime()
            }
            statsInputFrames++

            val speed = liveRenderState?.playbackSpeed ?: 1f
            val gap = if (prevPtsUs == Long.MIN_VALUE) 0L else presentationTimeUs - prevPtsUs
            val nativeRate = prevPtsUs == Long.MIN_VALUE && (liveRenderState?.targetFrameRate ?: 0f) * speed >= 46f
            if (!glSupported || governor.bypassed || nativeRate || MotionFrameScheduler.shouldForward(gap, speed)) {
                // Borrow the original until downstream returns it. Do not synthesize across
                // this interval if playback subsequently slows down or the cadence changes.
                prevFrameTarget?.let { if (it !in inFlight) freeOutputs.addLast(it) }
                prevFrameTarget = null
                hasPrevFrame = false
                prevFeaturesValid = false
                prevPtsUs = presentationTimeUs
                lastEmittedPtsUs = maxOf(presentationTimeUs, lastEmittedPtsUs + 1L)
                recordOutputTelemetry(interpolated = false)
                forwardedInputs.add(inputTexture)
                deliverOutput(inputTexture, lastEmittedPtsUs)
                maybeSignalReadyForInput()
                return
            }

            ensureConfigured(glObjectsProvider, inputTexture.width, inputTexture.height)
            compilePassesIfNeeded()
            val currTarget = freeOutputs.removeFirst()
            currFrameTarget = currTarget
            copyTextureToFbo(inputTexture.texId, currTarget.fboId, currTarget.width, currTarget.height)
            inputListener.onInputFrameProcessed(inputTexture)

            val schedule = MotionFrameScheduler.planFrames(
                hasPrevious = hasPrevFrame,
                prevPtsUs = prevPtsUs,
                currPtsUs = presentationTimeUs,
                nextGridPtsUs = nextGridPtsUs,
                lastEmittedPtsUs = lastEmittedPtsUs,
                playbackSpeed = speed,
                bypassed = governor.bypassed,
            )
            nextGridPtsUs = schedule.nextGridPtsUs

            val needsFlow = hasPrevFrame && schedule.frames.any { !it.isOriginal }
            currFeaturesValid = needsFlow
            if (needsFlow) {
                val prevFeat = checkNotNull(prevFeatTarget)
                val currFeat = checkNotNull(currFeatTarget)
                if (!prevFeaturesValid) runFeaturePass(checkNotNull(prevFrameTarget), prevFeat)
                runFeaturePass(currTarget, currFeat)
                val sceneDiff = checkNotNull(sceneDiffTarget)
                val flowRaw = checkNotNull(flowRawTarget)
                val flowSmooth = checkNotNull(flowSmoothTarget)
                runSceneDiffPass(prevFeat, currFeat, sceneDiff)
                runFlowEstimatePass(prevFeat, currFeat, sceneDiff, flowRaw)
                runFlowSmoothPass(flowRaw, currFeat, sceneDiff, flowSmooth)
            }

            for (spec in schedule.frames) {
                pendingJobs.addLast(spec)
            }
            drainPendingJobs()

            // Swap current -> previous texture/feature references only after jobs drain (or wait if pool tight).
            if (pendingJobs.isEmpty()) {
                rotateCurrentToPrevious(presentationTimeUs)
            } else {
                // Keep prev/curr intact until pending interpolated jobs finish draining in releaseOutputFrame().
                pendingCurrPtsAfterDrain = presentationTimeUs
                hasPendingSwapAfterDrain = true
            }

            GlUtil.checkGlError()
            maybeSignalReadyForInput()
        } catch (error: Exception) {
            Log.w(TAG, "Smooth 60fps shader error, passing through", error)
            notifyError(VideoFrameProcessingException.from(error, presentationTimeUs))
        }
    }

    private var pendingCurrPtsAfterDrain: Long = Long.MIN_VALUE
    private var hasPendingSwapAfterDrain: Boolean = false

    private fun rotateCurrentToPrevious(currPtsUs: Long) {
        val oldPrev = prevFrameTarget
        prevFrameTarget = currFrameTarget
        currFrameTarget = null
        if (oldPrev != null && oldPrev !in inFlight) freeOutputs.addLast(oldPrev)
        prevFeaturesValid = currFeaturesValid

        val oldPrevFeat = prevFeatTarget
        prevFeatTarget = currFeatTarget
        currFeatTarget = oldPrevFeat

        hasPrevFrame = true
        prevPtsUs = currPtsUs
        hasPendingSwapAfterDrain = false
    }

    private fun drainPendingJobs() {
        while (pendingJobs.isNotEmpty()) {
            // A snapped original is always the last job and already has its own texture.
            if (!pendingJobs.first().isOriginal && freeOutputs.isEmpty()) break
            val job = pendingJobs.removeFirst()
            val outTex = if (job.isOriginal) checkNotNull(currFrameTarget) else freeOutputs.removeFirst()
            val interpolated = !job.isOriginal && hasPrevFrame && !governor.bypassed
            if (!job.isOriginal && !interpolated) {
                val src = checkNotNull(currFrameTarget)
                copyTextureToFbo(src.texId, outTex.fboId, outTex.width, outTex.height)
            } else if (interpolated) {
                runSynthesizePass(
                    prevTex = checkNotNull(prevFrameTarget),
                    currTex = checkNotNull(currFrameTarget),
                    flowTex = checkNotNull(flowSmoothTarget),
                    alpha = job.alpha,
                    outTex = outTex,
                )
            }
            lastEmittedPtsUs = job.ptsUs
            if (!governor.bypassed && governor.onOutputEmitted(job.ptsUs, liveRenderState?.playbackSpeed ?: 1f)) {
                liveRenderState?.smoothMotionDegraded = true
                Log.w(
                    TAG,
                    "GPU fell behind 60fps target (observed ${governor.lastObservedFps.roundToInt()} fps) — bypassing interpolation cleanly",
                )
            }
            recordOutputTelemetry(interpolated = interpolated)
            deliverOutput(outTex, job.ptsUs)
        }
        if (pendingJobs.isEmpty() && hasPendingSwapAfterDrain) {
            rotateCurrentToPrevious(pendingCurrPtsAfterDrain)
        }
    }

    private fun deliverOutput(texture: GlTextureInfo, ptsUs: Long) {
        inFlight.add(texture)
        deliveringOutput = true
        try {
            outputListener.onOutputFrameAvailable(texture, ptsUs)
        } finally {
            deliveringOutput = false
        }
    }

    private fun resetTelemetry() {
        statsWindowStartNs = 0L
        statsInputFrames = 0
        statsOutputFrames = 0
        statsInterpolatedFrames = 0
    }

    private fun recordOutputTelemetry(interpolated: Boolean) {
        val now = System.nanoTime()
        if (statsWindowStartNs == 0L) {
            statsWindowStartNs = now
        }
        statsOutputFrames++
        if (interpolated) statsInterpolatedFrames++
        val elapsedNs = now - statsWindowStartNs
        if (elapsedNs >= TELEMETRY_INTERVAL_NS) {
            val sec = elapsedNs / 1_000_000_000.0
            val inFps = (statsInputFrames / sec).roundToInt()
            val outFps = (statsOutputFrames / sec).roundToInt()
            Log.i(
                TAG,
                "Smooth 60fps cadence: ${configuredW}x${configuredH} in=${inFps}fps out=${outFps}fps ($statsInterpolatedFrames/$statsOutputFrames interpolated, glSupported=$glSupported, bypassed=${governor.bypassed})",
            )
            statsWindowStartNs = now
            statsInputFrames = 0
            statsOutputFrames = 0
            statsInterpolatedFrames = 0
        }
    }

    private fun maybeSignalReadyForInput() {
        if (!awaitingInput && !endOfStreamPending && pendingJobs.isEmpty() &&
            (allOutputs.isEmpty() || freeOutputs.isNotEmpty()) && forwardedInputs.size < OUTPUT_POOL_CAPACITY
        ) {
            awaitingInput = true
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun releaseOutputFrame(outputTexture: GlTextureInfo) {
        if (!inFlight.remove(outputTexture)) return
        if (forwardedInputs.remove(outputTexture)) {
            inputListener.onInputFrameProcessed(outputTexture)
        } else if (outputTexture !in allOutputs) {
            // Resolution changed while the next stage was still sampling this texture.
            outputTexture.release()
        } else if (outputTexture !== currFrameTarget && outputTexture !== prevFrameTarget) {
            freeOutputs.addLast(outputTexture)
        }
        // A synchronous consumer can return a texture inside onOutputFrameAvailable.
        // The outer drain must rotate the pair before it advertises more input.
        if (deliveringOutput) return
        try {
            drainPendingJobs()
            if (endOfStreamPending && pendingJobs.isEmpty()) {
                endOfStreamPending = false
                outputListener.onCurrentOutputStreamEnded()
                return
            }
            maybeSignalReadyForInput()
        } catch (error: Exception) {
            notifyError(VideoFrameProcessingException.from(error))
        }
    }

    override fun signalEndOfCurrentInputStream() {
        if (pendingJobs.isEmpty()) {
            endOfStreamPending = false
            outputListener.onCurrentOutputStreamEnded()
        } else {
            endOfStreamPending = true
        }
    }

    private fun clearInFlight() {
        inFlight.forEach {
            if (it !in forwardedInputs && it !in allOutputs) it.release()
        }
        forwardedInputs.clear()
        inFlight.clear()
    }

    override fun flush() {
        pendingJobs.clear()
        clearInFlight()
        prevFrameTarget = null
        currFrameTarget = null
        prevFeaturesValid = false
        hasPrevFrame = false
        hasPendingSwapAfterDrain = false
        prevPtsUs = Long.MIN_VALUE
        nextGridPtsUs = Long.MIN_VALUE
        lastEmittedPtsUs = Long.MIN_VALUE
        endOfStreamPending = false
        governor.reset()
        resetTelemetry()
        liveRenderState?.smoothMotionDegraded = false

        freeOutputs.clear()
        freeOutputs.addAll(allOutputs)

        inputListener.onFlush()
        awaitingInput = true
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun release() {
        pendingJobs.clear()
        clearInFlight()
        freeOutputs.clear()
        allOutputs.forEach { runCatching { it.release() } }
        allOutputs.clear()

        releaseIntermediateTargets()

        listOfNotNull(
            copyPass?.program,
            featurePass?.program,
            sceneDiffPass?.program,
            flowEstimatePass?.program,
            flowSmoothPass?.program,
            synthesizePass?.program,
        ).forEach { prog ->
            runCatching { GLES20.glDeleteProgram(prog) }
        }
        copyPass = null
        featurePass = null
        sceneDiffPass = null
        flowEstimatePass = null
        flowSmoothPass = null
        synthesizePass = null
        configuredW = -1
        configuredH = -1
    }

    private fun ensureConfigured(glObjectsProvider: GlObjectsProvider, width: Int, height: Int) {
        if (width == configuredW && height == configuredH && allOutputs.isNotEmpty()) return
        releaseIntermediateTargets()
        freeOutputs.clear()
        allOutputs.forEach { if (it !in inFlight) it.release() }
        allOutputs.clear()

        configuredW = width
        configuredH = height
        hasPrevFrame = false
        hasPendingSwapAfterDrain = false
        prevPtsUs = Long.MIN_VALUE
        nextGridPtsUs = Long.MIN_VALUE

        repeat(OUTPUT_POOL_CAPACITY) {
            val texId = allocateLinearTexture(width, height, useHdr)
            val info = glObjectsProvider.createBuffersForTexture(texId, width, height)
            allOutputs.add(info)
            freeOutputs.addLast(info)
        }

        if (glSupported) {
            prevFeatTarget = createRenderTarget(FEAT_W, FEAT_H, highPrecision = true)
            currFeatTarget = createRenderTarget(FEAT_W, FEAT_H, highPrecision = true)
            sceneDiffTarget = createRenderTarget(1, 1, highPrecision = true)
            flowRawTarget = createRenderTarget(FLOW_W, FLOW_H, highPrecision = true)
            flowSmoothTarget = createRenderTarget(FLOW_W, FLOW_H, highPrecision = true)
        }
        resetTelemetry()
        Log.i(TAG, "Smooth 60fps configured: ${width}x${height} glSupported=$glSupported useHdr=$useHdr")
    }

    private fun releaseIntermediateTargets() {
        prevFeaturesValid = false
        listOfNotNull(
            prevFeatTarget,
            currFeatTarget,
            sceneDiffTarget,
            flowRawTarget,
            flowSmoothTarget,
        ).forEach { t ->
            runCatching { GlUtil.deleteFbo(t.fboId) }
            runCatching { GlUtil.deleteTexture(t.texId) }
        }
        prevFrameTarget = null
        currFrameTarget = null
        prevFeatTarget = null
        currFeatTarget = null
        sceneDiffTarget = null
        flowRawTarget = null
        flowSmoothTarget = null
    }

    private fun allocateLinearTexture(width: Int, height: Int, highPrecision: Boolean): Int {
        val texId = GlUtil.createTexture(width, height, highPrecision)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return texId
    }

    private fun createRenderTarget(width: Int, height: Int, highPrecision: Boolean): GlRenderTarget {
        val texId = allocateLinearTexture(width, height, highPrecision)
        val fboId = GlUtil.createFboForTexture(texId)
        return GlRenderTarget(texId, fboId, width, height)
    }

    private fun compilePassesIfNeeded() {
        if (copyPass == null) {
            val p = linkProgram(COPY_VERTEX_SHADER, COPY_FRAGMENT_SHADER)
            copyPass = CopyPass(
                program = p,
                posLoc = GLES20.glGetAttribLocation(p, "aPosition"),
                texLoc = GLES20.glGetUniformLocation(p, "uTex"),
            )
        }
        if (!glSupported) return
        if (featurePass == null) {
            val p = linkProgram(VERTEX_SHADER, FEATURE_FRAGMENT_SHADER)
            featurePass = FeaturePass(
                program = p,
                posLoc = GLES20.glGetAttribLocation(p, "aPosition"),
                texLoc = GLES20.glGetUniformLocation(p, "uTex"),
                texelLoc = GLES20.glGetUniformLocation(p, "uTexel"),
            )
        }
        if (sceneDiffPass == null) {
            val p = linkProgram(VERTEX_SHADER, SCENE_DIFF_FRAGMENT_SHADER)
            sceneDiffPass = SceneDiffPass(
                program = p,
                posLoc = GLES20.glGetAttribLocation(p, "aPosition"),
                prevFeatLoc = GLES20.glGetUniformLocation(p, "uPrevFeat"),
                currFeatLoc = GLES20.glGetUniformLocation(p, "uCurrFeat"),
            )
        }
        if (flowEstimatePass == null) {
            val p = linkProgram(VERTEX_SHADER, FLOW_ESTIMATE_FRAGMENT_SHADER)
            flowEstimatePass = FlowEstimatePass(
                program = p,
                posLoc = GLES20.glGetAttribLocation(p, "aPosition"),
                prevFeatLoc = GLES20.glGetUniformLocation(p, "uPrevFeat"),
                currFeatLoc = GLES20.glGetUniformLocation(p, "uCurrFeat"),
                sceneDiffLoc = GLES20.glGetUniformLocation(p, "uSceneDiff"),
                featTexelLoc = GLES20.glGetUniformLocation(p, "uFeatTexel"),
            )
        }
        if (flowSmoothPass == null) {
            val p = linkProgram(VERTEX_SHADER, FLOW_SMOOTH_FRAGMENT_SHADER)
            flowSmoothPass = FlowSmoothPass(
                program = p,
                posLoc = GLES20.glGetAttribLocation(p, "aPosition"),
                flowRawLoc = GLES20.glGetUniformLocation(p, "uFlowRaw"),
                currFeatLoc = GLES20.glGetUniformLocation(p, "uCurrFeat"),
                sceneDiffLoc = GLES20.glGetUniformLocation(p, "uSceneDiff"),
                flowTexelLoc = GLES20.glGetUniformLocation(p, "uFlowTexel"),
            )
        }
        if (synthesizePass == null) {
            val p = linkProgram(VERTEX_SHADER, SYNTHESIZE_FRAGMENT_SHADER)
            synthesizePass = SynthesizePass(
                program = p,
                posLoc = GLES20.glGetAttribLocation(p, "aPosition"),
                prevTexLoc = GLES20.glGetUniformLocation(p, "uPrevTex"),
                currTexLoc = GLES20.glGetUniformLocation(p, "uCurrTex"),
                flowTexLoc = GLES20.glGetUniformLocation(p, "uFlowTex"),
                alphaLoc = GLES20.glGetUniformLocation(p, "uAlpha"),
                halfTexelLoc = GLES20.glGetUniformLocation(p, "uHalfTexel"),
            )
        }
    }

    private fun copyTextureToFbo(srcTexId: Int, dstFboId: Int, width: Int, height: Int) {
        val pass = checkNotNull(copyPass)
        GlUtil.focusFramebufferUsingCurrentContext(dstFboId, width, height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pass.program)
        bindTexUnit(0, srcTexId, pass.texLoc)
        drawQuad(pass.posLoc)
    }

    private fun runFeaturePass(src: GlTextureInfo, dst: GlRenderTarget) {
        val pass = checkNotNull(featurePass)
        GlUtil.focusFramebufferUsingCurrentContext(dst.fboId, dst.width, dst.height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pass.program)
        bindTexUnit(0, src.texId, pass.texLoc)
        GLES20.glUniform2f(pass.texelLoc, 1.0f / dst.width.toFloat(), 1.0f / dst.height.toFloat())
        drawQuad(pass.posLoc)
    }

    private fun runSceneDiffPass(prevFeat: GlRenderTarget, currFeat: GlRenderTarget, dst: GlRenderTarget) {
        val pass = checkNotNull(sceneDiffPass)
        GlUtil.focusFramebufferUsingCurrentContext(dst.fboId, dst.width, dst.height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pass.program)
        bindTexUnit(0, prevFeat.texId, pass.prevFeatLoc)
        bindTexUnit(1, currFeat.texId, pass.currFeatLoc)
        drawQuad(pass.posLoc)
    }

    private fun runFlowEstimatePass(
        prevFeat: GlRenderTarget,
        currFeat: GlRenderTarget,
        sceneDiff: GlRenderTarget,
        dst: GlRenderTarget,
    ) {
        val pass = checkNotNull(flowEstimatePass)
        GlUtil.focusFramebufferUsingCurrentContext(dst.fboId, dst.width, dst.height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pass.program)
        bindTexUnit(0, prevFeat.texId, pass.prevFeatLoc)
        bindTexUnit(1, currFeat.texId, pass.currFeatLoc)
        bindTexUnit(2, sceneDiff.texId, pass.sceneDiffLoc)
        GLES20.glUniform2f(pass.featTexelLoc, 1.0f / FEAT_W.toFloat(), 1.0f / FEAT_H.toFloat())
        drawQuad(pass.posLoc)
    }

    private fun runFlowSmoothPass(
        flowRaw: GlRenderTarget,
        currFeat: GlRenderTarget,
        sceneDiff: GlRenderTarget,
        dst: GlRenderTarget,
    ) {
        val pass = checkNotNull(flowSmoothPass)
        GlUtil.focusFramebufferUsingCurrentContext(dst.fboId, dst.width, dst.height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pass.program)
        bindTexUnit(0, flowRaw.texId, pass.flowRawLoc)
        bindTexUnit(1, currFeat.texId, pass.currFeatLoc)
        bindTexUnit(2, sceneDiff.texId, pass.sceneDiffLoc)
        GLES20.glUniform2f(pass.flowTexelLoc, 1.0f / FLOW_W.toFloat(), 1.0f / FLOW_H.toFloat())
        drawQuad(pass.posLoc)
    }

    private fun runSynthesizePass(
        prevTex: GlTextureInfo,
        currTex: GlTextureInfo,
        flowTex: GlRenderTarget,
        alpha: Float,
        outTex: GlTextureInfo,
    ) {
        val pass = checkNotNull(synthesizePass)
        GlUtil.focusFramebufferUsingCurrentContext(outTex.fboId, outTex.width, outTex.height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(pass.program)
        bindTexUnit(0, prevTex.texId, pass.prevTexLoc)
        bindTexUnit(1, currTex.texId, pass.currTexLoc)
        bindTexUnit(2, flowTex.texId, pass.flowTexLoc)
        GLES20.glUniform1f(pass.alphaLoc, alpha.coerceIn(0f, 1f))
        GLES20.glUniform2f(
            pass.halfTexelLoc,
            0.5f / outTex.width.coerceAtLeast(1).toFloat(),
            0.5f / outTex.height.coerceAtLeast(1).toFloat(),
        )
        drawQuad(pass.posLoc)
    }

    private fun bindTexUnit(unit: Int, texId: Int, uniformLoc: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(uniformLoc, unit)
    }

    private fun drawQuad(posLoc: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        quad.position(0)
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = try {
            compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        } catch (e: Exception) {
            GLES20.glDeleteShader(vertex)
            throw e
        }
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw IllegalStateException("Motion shader link failed: $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Motion shader compile failed: $log")
        }
        return shader
    }

    private fun notifyError(error: VideoFrameProcessingException) {
        errorExecutor.execute { errorListener.onError(error) }
    }

    private fun isGl3WithHalfFloatSupported(): Boolean {
        val version = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
        val match = Regex("OpenGL ES (\\d+)\\.(\\d+)").find(version) ?: return false
        val major = match.groupValues[1].toInt()
        val minor = match.groupValues[2].toInt()
        if (major < 3) return false
        if (major > 3 || minor >= 2) return true
        val ext = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()
        return "GL_EXT_color_buffer_half_float" in ext || "GL_EXT_color_buffer_float" in ext
    }

    companion object {
        private const val TAG = "AnimeMotionInterp"
        private const val OUTPUT_POOL_CAPACITY = 5
        private const val TELEMETRY_INTERVAL_NS = 3_000_000_000L
        private const val FEAT_W = 192
        private const val FEAT_H = 108
        private const val FLOW_W = 96
        private const val FLOW_H = 54

        private val QUAD = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )

        private const val VERTEX_SHADER = """#version 300 es
in vec2 aPosition;
out vec2 vTexCoord;
void main() {
    vTexCoord = aPosition * 0.5 + 0.5;
    gl_Position = vec4(aPosition, 0.0, 1.0);
}
"""

        private const val COPY_VERTEX_SHADER = """
attribute vec2 aPosition;
varying vec2 vTexCoord;
void main() {
    vTexCoord = aPosition * 0.5 + 0.5;
    gl_Position = vec4(aPosition, 0.0, 1.0);
}
"""

        private const val COPY_FRAGMENT_SHADER = """
precision mediump float;
varying vec2 vTexCoord;
uniform sampler2D uTex;
void main() {
    gl_FragColor = texture2D(uTex, vTexCoord);
}
"""

        private const val FEATURE_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vTexCoord;
uniform sampler2D uTex;
uniform vec2 uTexel;
out vec4 fragColor;

float lumaAt(vec2 uv) {
    vec3 c = texture(uTex, clamp(uv, vec2(0.002), vec2(0.998))).rgb;
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    float yc = lumaAt(vTexCoord);
    float yl = lumaAt(vTexCoord - vec2(uTexel.x, 0.0));
    float yr = lumaAt(vTexCoord + vec2(uTexel.x, 0.0));
    float yu = lumaAt(vTexCoord - vec2(0.0, uTexel.y));
    float yd = lumaAt(vTexCoord + vec2(0.0, uTexel.y));
    float ys = (4.0 * yc + yl + yr + yu + yd) * 0.125;
    float gx = (yr - yl) * 0.5;
    float gy = (yd - yu) * 0.5;
    float edge = clamp(length(vec2(gx, gy)) * 3.5, 0.0, 1.0);
    fragColor = vec4(ys, gx, gy, edge);
}
"""

        private const val SCENE_DIFF_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vTexCoord;
uniform sampler2D uPrevFeat;
uniform sampler2D uCurrFeat;
out vec4 fragColor;

void main() {
    float sumDiff = 0.0;
    float changed = 0.0;
    float count = 0.0;
    for (int iy = 0; iy < 6; iy++) {
        float y = 0.12 + 0.76 * (float(iy) / 5.0);
        for (int ix = 0; ix < 8; ix++) {
            float x = 0.10 + 0.80 * (float(ix) / 7.0);
            float p = texture(uPrevFeat, vec2(x, y)).r;
            float c = texture(uCurrFeat, vec2(x, y)).r;
            float d = abs(p - c);
            sumDiff += d;
            if (d > 0.06) changed += 1.0;
            count += 1.0;
        }
    }
    fragColor = vec4(sumDiff / count, changed / count, 0.0, 1.0);
}
"""

        private const val FLOW_ESTIMATE_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vTexCoord;
uniform sampler2D uPrevFeat;
uniform sampler2D uCurrFeat;
uniform sampler2D uSceneDiff;
uniform vec2 uFeatTexel;
out vec4 fragColor;

float evalDisp(vec2 uv, vec2 dTexels) {
    vec2 shift = 0.5 * dTexels * uFeatTexel;
    vec2 stepU = vec2(1.5 * uFeatTexel.x, 0.0);
    vec2 stepV = vec2(0.0, 1.5 * uFeatTexel.y);
    vec2 uvP = clamp(uv - shift, vec2(0.01), vec2(0.99));
    vec2 uvC = clamp(uv + shift, vec2(0.01), vec2(0.99));

    vec3 fP0 = texture(uPrevFeat, uvP).rgb;
    vec3 fC0 = texture(uCurrFeat, uvC).rgb;
    vec3 fP1 = texture(uPrevFeat, clamp(uvP + stepU, vec2(0.01), vec2(0.99))).rgb;
    vec3 fC1 = texture(uCurrFeat, clamp(uvC + stepU, vec2(0.01), vec2(0.99))).rgb;
    vec3 fP2 = texture(uPrevFeat, clamp(uvP - stepU, vec2(0.01), vec2(0.99))).rgb;
    vec3 fC2 = texture(uCurrFeat, clamp(uvC - stepU, vec2(0.01), vec2(0.99))).rgb;
    vec3 fP3 = texture(uPrevFeat, clamp(uvP + stepV, vec2(0.01), vec2(0.99))).rgb;
    vec3 fC3 = texture(uCurrFeat, clamp(uvC + stepV, vec2(0.01), vec2(0.99))).rgb;
    vec3 fP4 = texture(uPrevFeat, clamp(uvP - stepV, vec2(0.01), vec2(0.99))).rgb;
    vec3 fC4 = texture(uCurrFeat, clamp(uvC - stepV, vec2(0.01), vec2(0.99))).rgb;

    float sad = (abs(fP0.r - fC0.r) * 2.0 + abs(fP1.r - fC1.r) + abs(fP2.r - fC2.r) + abs(fP3.r - fC3.r) + abs(fP4.r - fC4.r)) / 6.0;
    float grad = (length(fP0.gb - fC0.gb) + 0.5 * length(fP1.gb - fC1.gb) + 0.5 * length(fP2.gb - fC2.gb)) * 0.35;
    return sad + grad;
}

void main() {
    float sceneDiff = texture(uSceneDiff, vec2(0.5)).r;
    if (sceneDiff > 0.24) {
        fragColor = vec4(0.0, 0.0, 1.0, 0.0);
        return;
    }
    if (sceneDiff < 0.002) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 bestD = vec2(0.0);
    float bestScore = evalDisp(vTexCoord, vec2(0.0)) - 0.006;
    // Every subsequent cost is non-negative. Static blocks already have an
    // unbeatable match, so skip the displacement search and sub-pixel refinement.
    if (bestScore <= 0.0) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    // Three shrinking 3x3 searches cover +/-7 feature texels with 24 candidate
    // evaluations instead of 32. Keep each level centered on its initial match.
    for (int radius = 4; radius >= 1; radius /= 2) {
        vec2 center = bestD;
        for (int iy = -1; iy <= 1; iy++) {
            for (int ix = -1; ix <= 1; ix++) {
                if (ix == 0 && iy == 0) continue;
                vec2 d = center + vec2(float(ix), float(iy)) * float(radius);
                float sc = evalDisp(vTexCoord, d);
                if (sc < bestScore) {
                    bestScore = sc;
                    bestD = d;
                }
            }
        }
    }

    // Two sub-pixel Lucas-Kanade gradient refinement iterations for smooth sub-texel camera pans.
    for (int iter = 0; iter < 2; iter++) {
        vec2 shift = 0.5 * bestD * uFeatTexel;
        vec3 pF = texture(uPrevFeat, clamp(vTexCoord - shift, vec2(0.01), vec2(0.99))).rgb;
        vec3 cF = texture(uCurrFeat, clamp(vTexCoord + shift, vec2(0.01), vec2(0.99))).rgb;
        vec2 g = (pF.gb + cF.gb) * 0.5;
        float dt = cF.r - pF.r;
        float g2 = dot(g, g) + 0.005;
        vec2 delta = clamp((-dt * g) / g2, vec2(-0.75), vec2(0.75));
        vec2 cand = clamp(bestD + delta, vec2(-8.0), vec2(8.0));
        float candScore = evalDisp(vTexCoord, cand);
        if (candScore < bestScore) {
            bestScore = candScore;
            bestD = cand;
        }
    }

    vec2 flowUv = bestD * uFeatTexel;
    float conf = clamp(1.0 - max(0.0, bestScore) * 4.5, 0.0, 1.0);
    fragColor = vec4(flowUv.x, flowUv.y, max(0.0, bestScore), conf);
}
"""

        private const val FLOW_SMOOTH_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vTexCoord;
uniform sampler2D uFlowRaw;
uniform sampler2D uCurrFeat;
uniform sampler2D uSceneDiff;
uniform vec2 uFlowTexel;
out vec4 fragColor;

void main() {
    float sceneDiff = texture(uSceneDiff, vec2(0.5)).r;
    if (sceneDiff > 0.24) {
        fragColor = vec4(0.0, 0.0, 1.0, 0.0);
        return;
    }

    // Carry the frame-wide scene decision in the unused blue channel so that
    // every full-resolution synthesized pixel needs just one flow lookup.
    if (sceneDiff < 0.002) {
        fragColor = vec4(0.0, 0.0, -1.0, 1.0);
        return;
    }
    float centerY = texture(uCurrFeat, vTexCoord).r;
    vec2 sumFlow = vec2(0.0);
    float sumConf = 0.0;
    float wSum = 0.0001;

    for (int iy = -1; iy <= 1; iy++) {
        for (int ix = -1; ix <= 1; ix++) {
            vec2 off = vec2(float(ix), float(iy)) * uFlowTexel;
            vec2 nuv = clamp(vTexCoord + off, vec2(0.01), vec2(0.99));
            vec4 nb = texture(uFlowRaw, nuv);
            float nbY = texture(uCurrFeat, nuv).r;
            float spatialW = (ix == 0 && iy == 0) ? 2.0 : ((ix == 0 || iy == 0) ? 1.0 : 0.7);
            float lumaW = exp(-abs(centerY - nbY) * 18.0);
            float w = spatialW * lumaW * (0.2 + nb.w);
            sumFlow += nb.xy * w;
            sumConf += nb.w * w;
            wSum += w;
        }
    }

    fragColor = vec4(sumFlow / wSum, 0.0, clamp(sumConf / wSum, 0.0, 1.0));
}
"""

        private const val SYNTHESIZE_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vTexCoord;
uniform sampler2D uPrevTex;
uniform sampler2D uCurrTex;
uniform sampler2D uFlowTex;
uniform float uAlpha;
uniform vec2 uHalfTexel;
out vec4 fragColor;

void main() {
    vec2 uvBoundsMax = vec2(1.0) - uHalfTexel;
    vec2 uvClamped = clamp(vTexCoord, uHalfTexel, uvBoundsMax);
    vec4 flow = texture(uFlowTex, uvClamped);
    if (flow.z < -0.5 || uAlpha >= 0.995) {
        fragColor = texture(uCurrTex, uvClamped);
        return;
    }
    if (flow.z > 0.5) {
        fragColor = (uAlpha < 0.5) ? texture(uPrevTex, uvClamped) : texture(uCurrTex, uvClamped);
        return;
    }
    vec2 v = flow.xy;
    float conf = flow.w;

    vec2 uv0 = clamp(uvClamped - v * uAlpha, uHalfTexel, uvBoundsMax);
    vec2 uv1 = clamp(uvClamped + v * (1.0 - uAlpha), uHalfTexel, uvBoundsMax);
    vec3 c0 = texture(uPrevTex, uv0).rgb;
    vec3 c1 = texture(uCurrTex, uv1).rgb;
    vec3 warped = mix(c0, c1, uAlpha);

    float mismatch = length(c0 - c1);
    float goodWarp = (1.0 - smoothstep(0.10, 0.34, mismatch)) * smoothstep(0.15, 0.55, conf);
    vec3 nearestOrig = (uAlpha < 0.5) ? texture(uPrevTex, uvClamped).rgb : texture(uCurrTex, uvClamped).rgb;
    fragColor = vec4(mix(nearestOrig, warped, goodWarp), 1.0);
}
"""
    }
}
