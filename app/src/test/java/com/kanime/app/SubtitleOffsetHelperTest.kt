package com.kanime.app

import androidx.media3.common.MimeTypes
import com.kanime.app.data.plugin.PluginSubtitle
import com.kanime.app.ui.player.SubtitleFormat
import com.kanime.app.ui.player.SubtitleOffsetHelper
import com.kanime.app.ui.screens.detectStreamMimeType
import com.kanime.app.ui.screens.detectSubtitleMimeType
import com.kanime.app.ui.screens.filterPlayableSourceSubtitles
import com.kanime.app.ui.screens.formatShortSubtitleLabel
import com.kanime.app.ui.screens.needsLocalSubtitlePreparation
import com.kanime.app.ui.screens.parseDurationMinutes
import com.kanime.app.ui.screens.subtitleLanguageCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SubtitleOffsetHelperTest {

    @Test
    fun shiftSubtitleText_shiftsSrtTimestampsForwardAndBackward() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            Hello world!

            2
            00:01:00,000 --> 00:01:02,250
            Second line
        """.trimIndent()

        val delayed = SubtitleOffsetHelper.shiftSubtitleText(srt, +1500L)
        assertEquals(
            """
                1
                00:00:03,000 --> 00:00:05,500
                Hello world!

                2
                00:01:01,500 --> 00:01:03,750
                Second line
            """.trimIndent(),
            delayed
        )

        val advanced = SubtitleOffsetHelper.shiftSubtitleText(srt, -2000L)
        assertEquals(
            """
                1
                00:00:00,000 --> 00:00:02,000
                Hello world!

                2
                00:00:58,000 --> 00:01:00,250
                Second line
            """.trimIndent(),
            advanced
        )
    }

    @Test
    fun shiftSubtitleText_shiftsWebVttShortAndLongTimestamps() {
        val vtt = """
            WEBVTT

            00:10.500 --> 00:12.000
            Short VTT cue

            00:01:00.000 --> 00:01:03.500
            Long VTT cue
        """.trimIndent()

        val shifted = SubtitleOffsetHelper.shiftSubtitleText(vtt, -500L)
        assertEquals(
            """
                WEBVTT

                00:10.000 --> 00:11.500
                Short VTT cue

                00:00:59.500 --> 00:01:03.000
                Long VTT cue
            """.trimIndent(),
            shifted
        )
    }

    @Test
    fun shiftSubtitleText_shiftsAssDialogueTimestamps() {
        val ass = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.00,0:00:04.50,Default,Frieren,0,0,0,,Hello, world.
        """.trimIndent()

        val delayed = SubtitleOffsetHelper.shiftSubtitleText(ass, +1250L)
        assertTrue(delayed.contains("Dialogue: 0,0:00:03.25,0:00:05.75,Default,Frieren,0,0,0,,Hello, world."))

        val clamped = SubtitleOffsetHelper.shiftSubtitleText(ass, -5000L)
        assertTrue(clamped.contains("Dialogue: 0,0:00:00.00,0:00:00.10,Default,Frieren,0,0,0,,Hello, world."))
    }

    @Test
    fun sanitizeAssText_stripsVectorDrawingsAndCoalescesFrameTrackedSigns() {
        val ass = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:18:51.87,0:18:56.96,Signs,,0,0,0,,{\an7\pos(0,0)\c&H000000&\p1}m -2 -2 l 1922 -2 1922 1082 -2 1082
            Dialogue: 2,0:01:29.99,0:01:30.03,Signs,,0,0,0,,{\pos(1500,139)}Northern edge
            Dialogue: 2,0:01:30.03,0:01:30.07,Signs,,0,0,0,,{\pos(1500.2,139.6)}Northern edge
            Dialogue: 2,0:01:30.07,0:01:30.12,Signs,,0,0,0,,{\pos(1500.4,139.2)}Northern edge
            Dialogue: 0,0:01:31.00,0:01:33.50,Default,Frieren,0,0,0,,Real dialogue line.
        """.trimIndent()

        val cleaned = SubtitleOffsetHelper.sanitizeAssText(ass)
        assertFalse(cleaned.contains("m -2 -2"))
        assertTrue(cleaned.contains("Dialogue: 2,0:01:29.99,0:01:30.12,Signs,,0,0,0,,{\\pos(1500,139)}Northern edge"))
        assertEquals(1, cleaned.lines().count { it.contains("Northern edge") })
        assertTrue(cleaned.contains("Dialogue: 0,0:01:31.00,0:01:33.50,Default,Frieren,0,0,0,,Real dialogue line."))
    }

    @Test
    fun decodeAndInferMimeType_handlesBomNonUtf8AndExtensionlessUrls() {
        val bomVttBytes = "\uFEFFWEBVTT\n\n00:01.000 --> 00:02.000\nHi".toByteArray(Charsets.UTF_8)
        val decodedVtt = SubtitleOffsetHelper.decodeSubtitleBytes(bomVttBytes, null)
        assertTrue(decodedVtt.startsWith("WEBVTT"))
        assertEquals(MimeTypes.TEXT_VTT, SubtitleOffsetHelper.inferMimeType(decodedVtt, "https://subs5.strem.io/file/123"))

        val win1252Bytes = "1\n00:00:01,000 --> 00:00:02,000\nCaf\u00e9".toByteArray(Charset.forName("windows-1252"))
        val decodedSrt = SubtitleOffsetHelper.decodeSubtitleBytes(win1252Bytes, null)
        assertTrue(decodedSrt.contains("Café"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleOffsetHelper.inferMimeType(decodedSrt, "https://example.com/sub"))

        val assContent = "[Script Info]\nDialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,Yo"
        assertEquals(MimeTypes.TEXT_SSA, SubtitleOffsetHelper.inferMimeType(assContent, "https://dl.opensubtitles.org/file/99"))
    }

    @Test
    fun playerSubtitleHelpers_preserveLabelsFilterM3u8AndParseDurations() {
        assertEquals(115, parseDurationMinutes("1 hr 55 min"))
        assertEquals(24, parseDurationMinutes("24 min per ep"))

        val filtered = filterPlayableSourceSubtitles(
            listOf(
                PluginSubtitle("English", "https://cdn.example.com/subs.m3u8", true),
                PluginSubtitle("Unknown", "https://cdn.example.com/thumbnails.vtt", false),
                PluginSubtitle("English (Full Subtitles [9volt])", "https://cdn.example.com/eng.ass", true)
            )
        )
        assertEquals(1, filtered.size)
        assertEquals("https://cdn.example.com/eng.ass", filtered.first().url)

        assertEquals("English · Full", formatShortSubtitleLabel("English (Full Subtitles [9volt])"))
        assertEquals("English · Signs & Songs", formatShortSubtitleLabel("English (Signs & Songs)"))
        assertEquals("English · Dubtitle", formatShortSubtitleLabel("English (Dubtitle(AI))"))
        assertEquals("English · CR WEB-DL", formatShortSubtitleLabel("English · CR WEB-DL (OpenSubtitles)"))

        assertEquals("ro", subtitleLanguageCode("Romanian · CR WEB-DL (OpenSubtitles)"))
        assertEquals("fi", subtitleLanguageCode("Finnish · Erai (OpenSubtitles)"))
        assertEquals("pt", subtitleLanguageCode("Portuguese (BR)", explicitLangCode = "pob"))

        assertEquals(MimeTypes.APPLICATION_M3U8, detectStreamMimeType("http://127.0.0.1:8080/proxy", "hls"))
        assertEquals(MimeTypes.VIDEO_MP4, detectStreamMimeType("http://127.0.0.1:8080/stream?id=1", "mp4"))
        assertEquals(MimeTypes.TEXT_SSA, detectSubtitleMimeType("https://cdn.example.com/ep1_eng_3.ass?token=1"))
        assertTrue(
            needsLocalSubtitlePreparation(
                PluginSubtitle("English", "https://subs5.strem.io/en/download/file/123"),
                isTargetTrack = true,
                offsetMs = 0L,
                scale = 1.0
            )
        )
        // Active SRT/VTT tracks are rewritten locally so overlapping cues don't stack on top of each other.
        assertTrue(
            needsLocalSubtitlePreparation(
                PluginSubtitle("English", "https://cdn.example.com/eng.vtt"),
                isTargetTrack = true,
                offsetMs = 0L,
                scale = 1.0
            )
        )
        assertFalse(
            needsLocalSubtitlePreparation(
                PluginSubtitle("English", "https://cdn.example.com/eng.vtt"),
                isTargetTrack = false,
                offsetMs = 0L,
                scale = 1.0
            )
        )
    }

    @Test
    fun normalizeOverlappingCues_splitsRealOverlapIntoStackedSpan() {
        val srt = """
            1
            00:00:01,000 --> 00:00:05,000
            I've got the elders
            to stay out of that room.

            2
            00:00:03,000 --> 00:00:06,000
            Mr. Shinpei!
        """.trimIndent()

        val out = SubtitleOffsetHelper.normalizeOverlappingCues(srt, SubtitleFormat.SRT)
        assertEquals(
            """
                1
                00:00:01,000 --> 00:00:03,000
                I've got the elders
                to stay out of that room.

                2
                00:00:03,000 --> 00:00:05,000
                I've got the elders
                to stay out of that room.
                Mr. Shinpei!

                3
                00:00:05,000 --> 00:00:06,000
                Mr. Shinpei!
            """.trimIndent() + "\n",
            out
        )
    }

    @Test
    fun normalizeOverlappingCues_trimsTinyOverlapInsteadOfStacking() {
        val srt = """
            1
            00:00:01,000 --> 00:00:03,100
            First

            2
            00:00:03,000 --> 00:00:05,000
            Second
        """.trimIndent()

        val out = SubtitleOffsetHelper.normalizeOverlappingCues(srt, SubtitleFormat.SRT)
        assertEquals(
            """
                1
                00:00:01,000 --> 00:00:03,000
                First

                2
                00:00:03,000 --> 00:00:05,000
                Second
            """.trimIndent() + "\n",
            out
        )
    }

    @Test
    fun normalizeOverlappingCues_leavesCleanAndPositionedTracksUntouched() {
        val clean = """
            1
            00:00:01,000 --> 00:00:02,000
            One

            2
            00:00:02,000 --> 00:00:03,000
            Two
        """.trimIndent()
        assertEquals(clean, SubtitleOffsetHelper.normalizeOverlappingCues(clean, SubtitleFormat.SRT))

        val positioned = """
            1
            00:00:01,000 --> 00:00:04,000
            Dialogue

            2
            00:00:02,000 --> 00:00:03,000
            {\an8}Sign text
        """.trimIndent()
        assertEquals(positioned, SubtitleOffsetHelper.normalizeOverlappingCues(positioned, SubtitleFormat.SRT))
    }

    @Test
    fun normalizeOverlappingCues_keepsWebVttHeaderAndFormat() {
        val vtt = """
            WEBVTT

            00:01.000 --> 00:05.000
            Long line

            00:03.000 --> 00:04.000
            Short
        """.trimIndent()
        val out = SubtitleOffsetHelper.normalizeOverlappingCues(vtt, SubtitleFormat.VTT)
        assertTrue(out.startsWith("WEBVTT\n\n"))
        assertTrue(out.contains("00:00:03.000 --> 00:00:04.000\nLong line\nShort"))
        assertFalse(out.contains(","))
    }
}
