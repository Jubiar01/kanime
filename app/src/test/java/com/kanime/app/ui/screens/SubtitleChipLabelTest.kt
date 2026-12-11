package com.kanime.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

/** The player's subtitle chip should name the active language instead of a generic "Subtitles". */
class SubtitleChipLabelTest {

    @Test
    fun disabledOrOffShowsOff() {
        assertEquals("Off", subtitleChipLabel(enabled = false, selectedTrack = "English"))
        assertEquals("Off", subtitleChipLabel(enabled = true, selectedTrack = "Off"))
        assertEquals("Off", subtitleChipLabel(enabled = true, selectedTrack = "off"))
        assertEquals("Off", subtitleChipLabel(enabled = true, selectedTrack = "  "))
    }

    @Test
    fun showsLanguageWithoutClosedCaptionTag() {
        assertEquals("English", subtitleChipLabel(enabled = true, selectedTrack = "English [CC]"))
        assertEquals("Spanish", subtitleChipLabel(enabled = true, selectedTrack = "Spanish"))
    }

    @Test
    fun dropsVariantTagsSoTheChipStaysCompact() {
        assertEquals("English", subtitleChipLabel(enabled = true, selectedTrack = "English (Signs & Songs)"))
        assertEquals("Portuguese", subtitleChipLabel(enabled = true, selectedTrack = "Portuguese (Brazil)"))
        assertEquals("English", subtitleChipLabel(enabled = true, selectedTrack = "English (OpenSubtitles)"))
    }
}
