package com.kanime.app.ui.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Sample-accurate PCM delay / advance processor attached to ExoPlayer's AudioSink.
 * Positive [offsetMs] holds audio in a circular PCM buffer (delaying audio relative to video).
 * Negative [offsetMs] skips incoming PCM frames after flushes or live reductions (advancing audio).
 */
@UnstableApi
internal class AudioDelayProcessor : BaseAudioProcessor() {

    private var offsetMs: Int = 0
    private var bytesPerFrame: Int = 0
    private var sampleRateHz: Int = 0
    private var maxBufferBytes: Int = 0

    // Circular FIFO of delayed PCM bytes
    private var ring: ByteArray = ByteArray(0)
    private var head: Int = 0
    private var tail: Int = 0
    private var bufferedBytes: Int = 0

    // Remaining PCM bytes to drop for negative offset adjustments
    private var skipBytesRemaining: Int = 0

    @Synchronized
    fun setOffsetMs(newOffsetMs: Int) {
        val clamped = newOffsetMs.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
        if (clamped == offsetMs) return
        val prevOffset = offsetMs
        offsetMs = clamped
        if (bytesPerFrame <= 0 || sampleRateHz <= 0) return

        val deltaMs = clamped - prevOffset
        if (deltaMs > 0) {
            val addedBytes = msToAlignedBytes(deltaMs, sampleRateHz, bytesPerFrame)
            // Cancel any pending skip first, then pad ring with silence for positive delta
            val absorbed = min(skipBytesRemaining, addedBytes)
            skipBytesRemaining -= absorbed
            val padBytes = addedBytes - absorbed
            if (padBytes > 0) {
                enqueueSilence(padBytes)
            }
        } else {
            val dropBytes = msToAlignedBytes(-deltaMs, sampleRateHz, bytesPerFrame)
            // Drain buffered delayed audio first, then schedule PCM skip for remaining negative shift
            val drained = drainRing(dropBytes)
            val remaining = dropBytes - drained
            if (remaining > 0) {
                skipBytesRemaining += remaining
            }
        }
    }

    @Synchronized
    fun getOffsetMs(): Int = offsetMs

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding == C.ENCODING_INVALID) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val frameSize = inputAudioFormat.bytesPerFrame
        if (frameSize <= 0 || inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    // Keep processor active whenever a valid PCM format is configured so live 0ms -> +-Nms
    // slider adjustments take effect immediately without rebuilding DefaultAudioSink.
    override fun isActive(): Boolean = super.isActive()

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    @Synchronized
    override fun onFlush() {
        bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(1)
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(1)
        // Allocate enough capacity for max positive delay + live buffer headroom
        maxBufferBytes = msToAlignedBytes(MAX_OFFSET_MS + 100, sampleRateHz, bytesPerFrame)
        if (ring.size < maxBufferBytes) {
            ring = ByteArray(maxBufferBytes)
        }
        head = 0
        tail = 0
        bufferedBytes = 0
        skipBytesRemaining = 0

        if (offsetMs > 0) {
            enqueueSilence(msToAlignedBytes(offsetMs, sampleRateHz, bytesPerFrame))
        } else if (offsetMs < 0) {
            skipBytesRemaining = msToAlignedBytes(abs(offsetMs), sampleRateHz, bytesPerFrame)
        }
    }

    @Synchronized
    override fun queueInput(inputBuffer: ByteBuffer) {
        var remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        // Discard initial frames when audio needs to play earlier (negative offset)
        if (skipBytesRemaining > 0) {
            val toSkip = min(remaining, skipBytesRemaining)
            inputBuffer.position(inputBuffer.position() + toSkip)
            skipBytesRemaining -= toSkip
            remaining -= toSkip
            if (remaining <= 0) return
        }

        // Fast pass-through when zero delay and ring buffer has drained
        if (offsetMs == 0 && bufferedBytes == 0) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        // Delayed path: read N oldest bytes out while pushing incoming N bytes into ring
        if (maxBufferBytes <= 0 || ring.isEmpty()) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining)
        val temp = ByteArray(remaining)
        inputBuffer.get(temp)
        pushRingBytes(temp, out, remaining)
        out.flip()
    }

    private fun pushRingBytes(incoming: ByteArray, out: ByteBuffer, len: Int) {
        for (i in 0 until len) {
            if (bufferedBytes > 0) {
                out.put(ring[head])
                head = (head + 1) % maxBufferBytes
                bufferedBytes--
            } else {
                // Only reached if ring became empty (e.g. target delay reduced to 0 mid-stream)
                out.put(incoming[i])
                continue
            }
            if (bufferedBytes < maxBufferBytes) {
                ring[tail] = incoming[i]
                tail = (tail + 1) % maxBufferBytes
                bufferedBytes++
            }
        }
    }

    private fun enqueueSilence(byteCount: Int) {
        if (maxBufferBytes <= 0 || byteCount <= 0) return
        val allowed = min(byteCount, maxBufferBytes - bufferedBytes)
        for (i in 0 until allowed) {
            ring[tail] = 0
            tail = (tail + 1) % maxBufferBytes
            bufferedBytes++
        }
    }

    private fun drainRing(byteCount: Int): Int {
        if (bufferedBytes <= 0 || byteCount <= 0) return 0
        val drained = min(byteCount, bufferedBytes)
        head = (head + drained) % maxBufferBytes
        bufferedBytes -= drained
        return drained
    }

    @Synchronized
    override fun onQueueEndOfStream() {
        if (bufferedBytes <= 0) return
        val out = replaceOutputBuffer(bufferedBytes)
        while (bufferedBytes > 0) {
            out.put(ring[head])
            head = (head + 1) % maxBufferBytes
            bufferedBytes--
        }
        out.flip()
    }

    @Synchronized
    override fun onReset() {
        ring = ByteArray(0)
        head = 0
        tail = 0
        bufferedBytes = 0
        skipBytesRemaining = 0
        bytesPerFrame = 0
        sampleRateHz = 0
        maxBufferBytes = 0
    }

    companion object {
        const val MIN_OFFSET_MS = -500
        const val MAX_OFFSET_MS = 500
        const val STEP_MS = 50

        internal fun msToAlignedBytes(ms: Int, sampleRateHz: Int, bytesPerFrame: Int): Int {
            if (ms <= 0 || sampleRateHz <= 0 || bytesPerFrame <= 0) return 0
            val frames = ((ms.toLong() * sampleRateHz.toLong()) / 1000.0).roundToInt().coerceAtLeast(0)
            return frames * bytesPerFrame
        }
    }
}
