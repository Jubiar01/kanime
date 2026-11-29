package com.kanime.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.kanime.app.data.api.AnimePlaybackPrefs
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.ui.player.AudioDelayProcessor
import com.kanime.app.ui.player.CaptionPosition
import com.kanime.app.ui.player.CaptionStyleSettings
import com.kanime.app.ui.player.SecondarySubtitleHelper
import com.kanime.app.ui.player.anime.AnimeColorProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AnimeQualityEnhancementsTest {

    @Test
    fun animeColorProfilesRoundTripAndDefaultToNatural() {
        assertEquals(AnimeColorProfile.NATURAL, AnimeColorProfile.fromId(null))
        assertEquals(AnimeColorProfile.NATURAL, AnimeColorProfile.fromId("unknown"))
        AnimeColorProfile.entries.forEach { profile ->
            assertEquals(profile, AnimeColorProfile.fromId(profile.id))
        }
        assertTrue(AnimeColorProfile.VIVID.saturation > 1.0f)
        assertTrue(AnimeColorProfile.DARK_LIFT.shadowLift > 0.1f)
        assertTrue(AnimeColorProfile.NIGHT_WARM.warmth > 0.1f)
    }

    @Test
    fun playbackPrefsStoreEncodesAndDecodesEntriesCleanly() {
        val sample = listOf(
            AnimePlaybackPrefs(
                animeId = "mal_6702",
                audioType = "dub",
                subtitleTrack = "English [CC]",
                pictureModeName = "COVER",
                playbackSpeed = 1.25f,
                updatedAtMs = 1_700_000_000_000L
            )
        )
        val json = AnimePlaybackPrefsStore.encodeEntries(sample)
        val decoded = AnimePlaybackPrefsStore.decodeEntries(json)
        assertEquals(sample, decoded)
    }

    @Test
    fun audioDelayProcessorDelaysAndSkipsSamplesPredictably() {
        val processor = AudioDelayProcessor()
        val format = AudioProcessor.AudioFormat(1000, 1, C.ENCODING_PCM_16BIT) // 2 bytes per ms
        processor.configure(format)
        processor.setOffsetMs(50) // 100 bytes delay
        processor.flush()

        val input = ByteBuffer.allocateDirect(100).order(ByteOrder.LITTLE_ENDIAN)
        repeat(50) { idx -> input.putShort((idx + 1).toShort()) }
        input.flip()

        processor.queueInput(input)
        val firstOut = processor.output
        assertEquals(100, firstOut.remaining())
        // First 100 bytes emitted during positive delay should be silence (zeros)
        while (firstOut.hasRemaining()) {
            assertEquals(0.toByte(), firstOut.get())
        }

        // Next buffer pushes out the first buffered samples
        val secondIn = ByteBuffer.allocateDirect(100).order(ByteOrder.LITTLE_ENDIAN)
        repeat(50) { secondIn.putShort(999.toShort()) }
        secondIn.flip()
        processor.queueInput(secondIn)
        val secondOut = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(100, secondOut.remaining())
        assertEquals(1.toShort(), secondOut.getShort())

        // Negative delay skips leading bytes
        processor.setOffsetMs(-50)
        processor.flush()
        val negIn = ByteBuffer.allocateDirect(120).order(ByteOrder.LITTLE_ENDIAN)
        repeat(60) { idx -> negIn.putShort((idx + 10).toShort()) }
        negIn.flip()
        processor.queueInput(negIn)
        val negOut = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(20, negOut.remaining())
        assertEquals(60.toShort(), negOut.getShort())
    }

    @Test
    fun secondarySubtitleHelperParsesAssAndSrtAndFindsActiveCue() {
        val ass = """
            [Script Info]
            Title: Test
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:03.50,Default,,0,0,0,,{\i1}Line one\NLine two{\i0}
            Dialogue: 0,0:00:05.00,0:00:07.00,Sign,,0,0,0,,{\p1}m 0 0 l 10 10{\p0}
            Dialogue: 0,0:00:08.00,0:00:10.00,Default,,0,0,0,,Second line
        """.trimIndent()
        val cues = SecondarySubtitleHelper.parseSubtitleCues(ass)
        assertEquals(2, cues.size)
        assertEquals("Line one\nLine two", cues[0].text)
        assertEquals("Line one\nLine two", SecondarySubtitleHelper.findActiveCueText(cues, 2000L))
        assertNull(SecondarySubtitleHelper.findActiveCueText(cues, 4000L))
        assertEquals("Second line", SecondarySubtitleHelper.findActiveCueText(cues, 9000L))
    }

    @Test
    fun captionStyleSettingsDefaultsPreserveEmbeddedStylesOff() {
        val settings = CaptionStyleSettings(position = CaptionPosition.NORMAL)
        assertEquals(false, settings.preserveEmbeddedStyles)
    }
}
