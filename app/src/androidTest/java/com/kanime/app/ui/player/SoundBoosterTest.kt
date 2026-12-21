package com.kanime.app.ui.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.AudioEffect
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SoundBoosterTest {
    @Test
    fun neverBoostsTheGlobalMixOrAnUnsetSession() {
        assertNull(attachSoundBoost(0, SoundBoostLevel(20)))
        assertNull(attachSoundBoost(-1, SoundBoostLevel(20)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsGainAboveTwentyDecibels() {
        SoundBoostLevel(21)
    }

    @Test
    fun appliesEachSliderLevelToThePlaybackTrack() {
        assumeTrue(AudioEffect.queryEffects().orEmpty().any { it.type == AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER })
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(48_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(AudioTrack.getMinBufferSize(48_000, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT))
            .build()
        try {
            assertTrue(track.audioSessionId > 0)
            assertNull(attachSoundBoost(track.audioSessionId, SoundBoostLevel.OFF))
            for (db in 1..20) {
                val level = SoundBoostLevel(db)
                val effect = requireNotNull(attachSoundBoost(track.audioSessionId, level))
                try {
                    assertTrue(effect.enabled)
                    assertEquals(level.decibels * 100f, effect.targetGain, 0.1f)
                } finally {
                    effect.release()
                }
            }
        } finally {
            track.release()
        }
    }
}
