package com.kanime.plugin.kopensubtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class KOpenSubtitleTest {

    @Test
    fun parseIsoDateToDayNumber_handlesIsoAndMalDates() {
        val iso = KOpenSubtitle.parseIsoDateToDayNumber("2024-01-07T15:00:00Z")
        val mal = KOpenSubtitle.parseIsoDateToDayNumber("Jan 7, 2024")
        assertNotNull(iso)
        assertEquals(iso, mal)

        val febIso = KOpenSubtitle.parseIsoDateToDayNumber("2024-02-14")
        val febMal = KOpenSubtitle.parseIsoDateToDayNumber("Feb 14, 2024")
        assertEquals(febIso, febMal)
    }

    @Test
    fun parseCueSpanFromText_handlesBomAndAssDialogues() {
        val assLines = buildString {
            append("\uFEFF[Script Info]\n[Events]\n")
            for (i in 1..12) {
                val sec = i * 5
                val min = sec / 60
                val rem = sec % 60
                val endRem = (sec + 2) % 60
                val endMin = (sec + 2) / 60
                append("Dialogue: 0,0:%02d:%02d.00,0:%02d:%02d.50,Default,,0,0,0,,Line %d\n".format(min, rem, endMin, endRem, i))
            }
        }
        val span = KOpenSubtitle.parseCueSpanFromText(assLines)
        assertNotNull(span)
        assertEquals(5_000L, span?.firstStartMs)
        assertEquals(62_500L, span?.lastEndMs)
        assertEquals(12, span?.count)
    }

    @Test
    fun subtitleSync_parsesAssTimestampCorrectly() {
        assertEquals(83_450L, SubtitleSync.parseAssTs("0:01:23.45"))
        assertEquals(3_661_050L, SubtitleSync.parseAssTs("1:01:01.05"))
    }
}
