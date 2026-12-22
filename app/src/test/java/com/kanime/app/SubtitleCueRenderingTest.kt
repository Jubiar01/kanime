package com.kanime.app

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.media3.common.text.Cue
import com.kanime.app.ui.player.SecondarySubtitleCue
import com.kanime.app.ui.player.SecondarySubtitleHelper
import com.kanime.app.ui.player.SubtitleCueSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubtitleCueRenderingTest {
    private val fragments = listOf("wtsJ", "WvU9", "owiA", "OwbP", "4nTQ", "0i,;", "WzwX", "a7C?", "ctdh", "asoO")

    private fun cue(text: String) = Cue.Builder().setText(text).build()

    @Test
    fun removesAttachedTranslatorNotesFromPlayerCues() {
        val greeting = cue("Let's have a good game.{glhf}")
        val sign = cue("TAIYAKI WITH WINGS!{羽根つき this isn't quite accurate, but is easier to understand}\nbut I didn't expect that.")
        val result = requireNotNull(SubtitleCueSanitizer.filterCues(listOf(greeting, sign)))
        assertEquals("Let's have a good game.", result[0].text.toString())
        assertEquals("TAIYAKI WITH WINGS!\nbut I didn't expect that.", result[1].text.toString())
        assertNull(SubtitleCueSanitizer.filterCues(result))
    }

    @Test
    fun removesCommentOnlyCuesAndLinesWithoutLosingDialogueStyling() {
        val text = SpannableString("Hi {glhf}\n{translator note}\nBye")
        text.setSpan(StyleSpan(Typeface.BOLD), text.length - 3, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val dialogue = Cue.Builder().setText(text).build()
        val result = requireNotNull(SubtitleCueSanitizer.filterCues(listOf(cue("{laughs}"), dialogue)))
        val styled = result.single().text as Spanned
        assertEquals("Hi\nBye", styled.toString())
        assertEquals(Typeface.BOLD, styled.getSpans(3, 6, StyleSpan::class.java).single().style)
    }

    @Test
    fun removesFestivalSignPaddingAndKeepsDialogueAndStyledText() {
        val dialogue = cue("Let's go wait inside.")
        val text = SpannableString("FIREWORKS FESTIVAL\n{\\an8}" + "\\h".repeat(8) + "OPERATIONS")
        text.setSpan(StyleSpan(Typeface.BOLD), text.length - 10, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val sign = Cue.Builder().setText(text).setPosition(0.4f).build()
        val result = requireNotNull(SubtitleCueSanitizer.filterCues(listOf(dialogue, sign)))
        assertEquals(dialogue, result.first())
        val styled = result[1].text as Spanned
        assertEquals("FIREWORKS FESTIVAL\nOPERATIONS", styled.toString())
        assertEquals(0.4f, result[1].position, 0f)
        assertEquals(Typeface.BOLD, styled.getSpans(styled.length - 10, styled.length, StyleSpan::class.java).single().style)
    }

    @Test
    fun handlesDecodedPaddingAndPreservesInlineHardSpaces() {
        val sign = cue("\u00A0\u00A0FIREWORKS\\h\\hFESTIVAL\u00A0\u00A0")
        val result = requireNotNull(SubtitleCueSanitizer.filterCues(listOf(sign, cue("\\h\\h"))))
        assertEquals("FIREWORKS\u00A0FESTIVAL", result.single().text.toString())
        assertNull(SubtitleCueSanitizer.filterCues(result))
    }

    @Test
    fun removesSimultaneousFragmentsButKeepsSignsAndDialogue() {
        val signs = listOf(cue("Reception"), cue("Lost property"))
        val dialogue = cue("Wait")
        val effects = fragments.map(::cue)
        assertEquals(signs + dialogue, SubtitleCueSanitizer.filterCues(signs + effects + dialogue))
        assertEquals(emptyList<Cue>(), SubtitleCueSanitizer.filterCues(effects))
    }

    @Test
    fun mergedCueRetainsFormattingPositionAndLineBreaks() {
        val sign = "Reception\nLost property"
        val text = SpannableString((listOf(sign) + fragments + "Over here!").joinToString("\n"))
        text.setSpan(StyleSpan(Typeface.BOLD), 0, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val input = Cue.Builder().setText(text).setPosition(0.25f).build()
        val result = requireNotNull(SubtitleCueSanitizer.filterCues(listOf(input))).single()
        assertEquals("$sign\nOver here!", result.text.toString())
        assertEquals(0.25f, result.position, 0f)
        val styled = result.text as Spanned
        assertEquals(Typeface.BOLD, styled.getSpans(0, 9, StyleSpan::class.java).single().style)
    }

    @Test
    fun signAtTheStartOfAMergedCueHasNoTrailingBlankLines() {
        val sign = "Reception\nLost property"
        val input = cue((listOf(sign) + fragments).joinToString("\n"))
        val result = requireNotNull(SubtitleCueSanitizer.filterCues(listOf(input))).single()
        assertEquals(sign, result.text.toString())
    }

    @Test
    fun leavesShortDialogueNamesAndIsolatedCodesAlone() {
        val lines = listOf("Wait", "Stop", "John", "Help", "2026", "A101", "日本語", "WvU9")
        assertNull(SubtitleCueSanitizer.filterCues(lines.map(::cue)))
        assertNull(SubtitleCueSanitizer.filterCues(listOf(cue("WvU9"))))
        assertNull(SubtitleCueSanitizer.filterCues((101..105).map { cue("a$it") }))
    }

    @Test
    fun secondaryTrackOnlyGroupsLinesVisibleAtTheSameTime() {
        val signs = SecondarySubtitleCue(0, 3000, "Reception\nLost property")
        val effects = fragments.map { SecondarySubtitleCue(1000, 3000, it) }
        val code = SecondarySubtitleCue(3000, 4000, "WvU9")
        val cues = listOf(signs) + effects + code
        assertEquals(signs.text, SecondarySubtitleHelper.findActiveCueText(cues, 2000))
        assertNull(SecondarySubtitleHelper.findActiveCueText(effects, 2000))
        assertEquals(code.text, SecondarySubtitleHelper.findActiveCueText(cues, 3000))
    }
}
