package com.kanime.app

import com.kanime.app.ui.player.SubtitleCueSanitizer
import com.kanime.app.ui.player.SecondarySubtitleHelper
import com.kanime.app.ui.player.SubtitleOffsetHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleCueSanitizerTest {

    private val screenshotText =
        "{=63}m -400.01 -193.33 b -398.66 -193.28 -397.34 -193.17 -396 -193 l -392 -192 " +
            "441 68 441.88 68.48 b 453.72 75.29 464.88 89.53 461 104"

    @Test
    fun isVectorDrawing_detectsDrawingCommandsWithoutPTag() {
        assertTrue(SubtitleCueSanitizer.isVectorDrawing(screenshotText))
        assertTrue(SubtitleCueSanitizer.isVectorDrawing("m 0 0 l 10 10"))
    }

    @Test
    fun isVectorDrawing_keepsRealDialogue() {
        assertFalse(SubtitleCueSanitizer.isVectorDrawing("Hello, world."))
        assertFalse(SubtitleCueSanitizer.isVectorDrawing("I have 5 apples"))
        assertFalse(SubtitleCueSanitizer.isVectorDrawing("{=63}"))
    }

    @Test
    fun stripStrayBlocks_removesSpacedAndStandaloneCaptions() {
        assertEquals("Hi there", SubtitleCueSanitizer.stripStrayBlocks("{=63}Hi {laughs} {\\an8}there"))
        assertEquals("", SubtitleCueSanitizer.stripStrayBlocks("{\\an8}{laughs}"))
        assertEquals("Good game.", SubtitleCueSanitizer.stripStrayBlocks("Good game. {glhf}"))
        assertEquals("Hi\nBye", SubtitleCueSanitizer.stripStrayBlocks("{intro}\nHi\n  {note}  \nBye\n{}"))
        assertEquals("Hi\r\nBye", SubtitleCueSanitizer.stripStrayBlocks("Hi\r\n{a {nested} note}\r\nBye"))
        assertEquals("Hi {unfinished", SubtitleCueSanitizer.stripStrayBlocks("Hi {unfinished"))
    }

    @Test
    fun stripStrayBlocks_removesAttachedNotesAndAdjacentOverrides() {
        assertEquals("Let's have a good game.", SubtitleCueSanitizer.stripStrayBlocks("Let's have a good game.{glhf}"))
        assertEquals("Ready? Go!", SubtitleCueSanitizer.stripStrayBlocks("Ready?{\\i0}{note} Go!"))
    }

    @Test
    fun cleanTimedText_removesWrappedNoteAndKeepsFollowingDialogue() {
        val header = "WEBVTT\n\n00:01.000 --> 00:03.000 line:20%\n"
        val vtt = header + "TAIYAKI WITH WINGS!{羽根つき this isn't quite accurate, but is\n" +
            "easier to understand}\nbut I didn't expect that.\n"
        assertEquals(
            header + "TAIYAKI WITH WINGS!\nbut I didn't expect that.\n",
            SubtitleCueSanitizer.cleanTimedText(vtt)
        )
    }

    @Test
    fun bothTracksDropCommentOnlyCuesAndLines() {
        val timing = "2\n00:00:03,000 --> 00:00:04,000\n"
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n{laughs}\n\n" +
            timing + "Hi {note}\n{another\nnote}\nBye\n"
        assertEquals(timing + "Hi\nBye\n", SubtitleCueSanitizer.cleanTimedText(srt))
        assertEquals("Hi\nBye", SecondarySubtitleHelper.parseSubtitleCues(srt).single().text)
    }

    @Test
    fun cleanTimedText_dropsDrawingCuesAndStrayBlocks() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\n$screenshotText\n\n" +
            "2\n00:00:03,000 --> 00:00:04,000\n{=63}Real line\n"
        val out = SubtitleCueSanitizer.cleanTimedText(srt)
        assertFalse(out.contains("-400.01"))
        assertFalse(out.contains("{=63}"))
        assertTrue(out.contains("Real line"))
    }

    @Test
    fun cleanTimedText_removesHardSpacePaddingWithoutSplittingTheSign() {
        val header = "WEBVTT\n\n00:01.000 --> 00:03.000 line:20%\n"
        val vtt = header + "FIREWORKS FESTIVAL\n\\h\\h\n\\h\\h\\hOPERATIONS\\h\n"
        assertEquals(header + "FIREWORKS FESTIVAL\nOPERATIONS\n", SubtitleCueSanitizer.cleanTimedText(vtt))
    }

    @Test
    fun secondaryAssSign_keepsLineBreakAndWordSpacing() {
        val ass = "[Script Info]\n[Events]\n" +
            "Dialogue: 0,0:00:01.00,0:00:03.00,Signs,,0,0,0,,FIREWORKS\\hFESTIVAL\\N\\h\\hOPERATIONS"
        val sign = SecondarySubtitleHelper.parseSubtitleCues(ass).single()
        assertEquals("FIREWORKS\u00A0FESTIVAL\nOPERATIONS", sign.text)
    }

    @Test
    fun cleanTimedText_returnsInputWhenAlreadyClean() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\nHello\n"
        assertEquals(srt, SubtitleCueSanitizer.cleanTimedText(srt))
    }

    @Test
    fun sanitizeAssText_dropsUntaggedDrawingAndCommentBlocks() {
        val ass = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:02.00,Signs,,0,0,0,,$screenshotText
            Dialogue: 0,0:00:03.00,0:00:04.00,Default,,0,0,0,,{=63}Real line
        """.trimIndent()
        val cleaned = SubtitleOffsetHelper.sanitizeAssText(ass)
        assertFalse(cleaned.contains("-400.01"))
        assertFalse(cleaned.contains("{=63}"))
        assertTrue(cleaned.contains("Real line"))
    }
}
