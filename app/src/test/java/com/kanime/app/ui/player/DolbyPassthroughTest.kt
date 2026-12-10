package com.kanime.app.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the Dolby bitstream detection used by the passthrough audio output provider: the
 * player routes only genuine Dolby formats (AC-3, E-AC-3, E-AC-3 JOC / Atmos, AC-4) through the
 * bitstream path and leaves every other codec on the regular PCM path.
 */
class DolbyPassthroughTest {

    @Test
    fun detectsDolbyBitstreamFormats() {
        assertTrue(isDolbyAudioMimeType("audio/ac3"))
        assertTrue(isDolbyAudioMimeType("audio/eac3"))
        assertTrue(isDolbyAudioMimeType("audio/eac3-joc"))
        assertTrue(isDolbyAudioMimeType("audio/ac4"))
        assertTrue(isDolbyAudioMimeType("audio/ac4.ims"))
    }

    @Test
    fun detectionIsCaseInsensitiveAndToleratesParameters() {
        assertTrue(isDolbyAudioMimeType("AUDIO/EAC3-JOC"))
        assertTrue(isDolbyAudioMimeType("audio/eac3-joc;profile=2"))
        assertTrue(isDolbyAudioMimeType("  audio/ac3  "))
    }

    @Test
    fun leavesNonDolbyCodecsOnThePcmPath() {
        assertFalse(isDolbyAudioMimeType("audio/mp4a.40.2"))
        assertFalse(isDolbyAudioMimeType("audio/mp4a.40.5"))
        assertFalse(isDolbyAudioMimeType("audio/opus"))
        assertFalse(isDolbyAudioMimeType("audio/flac"))
        assertFalse(isDolbyAudioMimeType("audio/vorbis"))
        assertFalse(isDolbyAudioMimeType("video/mp4"))
    }

    @Test
    fun handlesBlankAndNullMimeTypes() {
        assertFalse(isDolbyAudioMimeType(null))
        assertFalse(isDolbyAudioMimeType(""))
        assertFalse(isDolbyAudioMimeType("   "))
    }
}
