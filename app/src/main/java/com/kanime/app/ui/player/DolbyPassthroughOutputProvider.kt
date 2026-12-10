@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.kanime.app.ui.player

import android.content.Context
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.media3.common.C
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import kotlin.math.max

/**
 * True when [mimeType] is a Dolby bitstream the player can send as-is (Dolby Digital, Digital
 * Plus, Digital Plus with JOC / Atmos, or AC-4). Pure string logic so it is unit-testable.
 */
internal fun isDolbyAudioMimeType(mimeType: String?): Boolean {
    if (mimeType.isNullOrBlank()) return false
    val clean = mimeType.substringBefore(';').trim().lowercase()
    return clean.startsWith("audio/ac3") ||
        clean.startsWith("audio/eac3") ||
        clean.startsWith("audio/ac4")
}

/**
 * App-level switch for Dolby bitstream (passthrough) output on Media3's new AudioSink API.
 *
 * Media3 1.11 decides passthrough purely from the connected output device's capabilities, and
 * offers no `setEnablePassthrough` switch anymore. This provider restores an explicit choice:
 *
 *  - **forceBitstream = false (default):** Dolby formats are reported unsupported by the sink, so
 *    the renderer falls back to the platform Dolby decoder and hands the sink regular PCM. All
 *    session audio effects (Sound Booster, Night Mode, audio sync delay) keep working — the safe
 *    default for phone speakers, Bluetooth and wired headsets.
 *  - **forceBitstream = true:** Dolby formats are reported as directly supported so the untouched
 *    AC-3 / E-AC-3 / E-AC-3 JOC (Atmos) / AC-4 bitstream is sent to TV boxes, soundbars & AVRs.
 *    The output config is still computed by the stock provider on capable outputs; when the
 *    device advertises nothing, a best-effort config is derived from whatever encodings it does
 *    report. An output that cannot carry the bitstream fails at AudioTrack init, and the player
 *    disarms the toggle and rebuilds with on-device decoding (see PlayerDialog's error handler).
 *
 * Everything that is not a Dolby format is delegated unchanged.
 */
internal class DolbyPassthroughOutputProvider(
    context: Context,
    private val forceBitstream: Boolean,
) : ForwardingAudioOutputProvider(
    AudioTrackAudioOutputProvider.Builder(context).build()
) {
    private val deviceCapabilities: AudioCapabilities = runCatching {
        AudioCapabilities.getCapabilities(context)
    }.getOrDefault(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)

    override fun getFormatSupport(config: AudioOutputProvider.FormatConfig): AudioOutputProvider.FormatSupport {
        val mime = config.format.sampleMimeType
        if (mime != null && isDolbyAudioMimeType(mime)) {
            val level = if (forceBitstream) {
                AudioOutputProvider.FORMAT_SUPPORTED_DIRECTLY
            } else {
                // Unsupported here only means "the sink will not take the bitstream": the
                // renderer then decodes to PCM through the platform Dolby decoder.
                AudioOutputProvider.FORMAT_UNSUPPORTED
            }
            return AudioOutputProvider.FormatSupport.Builder()
                .setFormatSupportLevel(level)
                .build()
        }
        return super.getFormatSupport(config)
    }

    override fun getOutputConfig(config: AudioOutputProvider.FormatConfig): AudioOutputProvider.OutputConfig {
        val mime = config.format.sampleMimeType
        if (forceBitstream && mime != null && isDolbyAudioMimeType(mime)) {
            // Capable outputs (HDMI/USB/TV boxes): the stock computation produces the right
            // encoding, channel mask and buffer sizing — reuse it.
            runCatching { return super.getOutputConfig(config) }
                .onFailure { Log.d(TAG, "Stock passthrough config unavailable for $mime; widening") }

            // Widened best effort for outputs that report no bitstream caps. If even this fails
            // at AudioTrack init, PlayerDialog disarms the toggle and rebuilds with decoding.
            val encoding = when {
                deviceCapabilities.supportsEncoding(C.ENCODING_E_AC3_JOC) -> C.ENCODING_E_AC3_JOC
                deviceCapabilities.supportsEncoding(C.ENCODING_E_AC3) -> C.ENCODING_E_AC3
                deviceCapabilities.supportsEncoding(C.ENCODING_AC3) -> C.ENCODING_AC3
                else -> C.ENCODING_E_AC3
            }
            val channelCount = config.format.channelCount
            val channelMask = when {
                channelCount >= 8 -> AudioFormat.CHANNEL_OUT_7POINT1_SURROUND
                channelCount >= 6 -> AudioFormat.CHANNEL_OUT_5POINT1
                channelCount == 1 -> AudioFormat.CHANNEL_OUT_MONO
                else -> AudioFormat.CHANNEL_OUT_STEREO
            }
            val sampleRate = if (config.format.sampleRate > 0) config.format.sampleRate else 48_000
            val bufferSize = runCatching {
                max(AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding) * 4, 16_384)
            }.getOrDefault(32_768)
            return AudioOutputProvider.OutputConfig.Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(channelMask)
                .setBufferSize(bufferSize)
                .setAudioAttributes(config.audioAttributes)
                .setAudioSessionId(config.audioSessionId)
                .setUsePlaybackParameters(false)
                .build()
        }
        return super.getOutputConfig(config)
    }

    private companion object {
        const val TAG = "DolbyPassthrough"
    }
}
