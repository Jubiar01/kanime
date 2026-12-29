package com.kanime.app.data.anilist

import org.junit.Assert.*
import org.junit.Test

class AniListTrackingTest {
    private val title = Media(9, false, 102, "Example", "", "TV", 2025, "WINTER",
        12, "FINISHED", 0, 0, "", "")
    private val entry = Entry(title, 51, 100, mapOf("status" to "CURRENT", "progress" to "6", "score" to "8.0"))

    @Test fun automaticOnlyAdvancesConsecutiveProgress() {
        assertNull(progressEdit(entry, 5, Tracking.Automatic))
        assertNull(progressEdit(entry, 6, Tracking.Automatic))
        assertNull(progressEdit(entry, 7, Tracking.Off))
        assertNull(progressEdit(entry, 13, Tracking.Automatic))
        assertNull(progressEdit(Entry(title), 1, Tracking.Automatic))
        val next = requireNotNull(progressEdit(entry, 7, Tracking.Automatic))
        assertEquals(mapOf("progress" to "7"), next.changes)
        assertTrue(next.issue.isEmpty())
        assertEquals(7, next.proposed.progress)
        assertNull(progressEdit(next.proposed, 7, Tracking.Automatic))
    }

    @Test fun riskyTransitionsRequireReview() {
        assertTrue(progressEdit(entry, 7, Tracking.Ask)!!.issue.isNotEmpty())
        assertTrue(progressEdit(entry, 9, Tracking.Automatic)!!.issue.isNotEmpty())
        for (status in listOf("PAUSED", "DROPPED", "REPEATING", "COMPLETED")) {
            val other = entry.copy(fields = entry.fields + ("status" to status))
            assertTrue(progressEdit(other, 7, Tracking.Automatic)!!.issue.isNotEmpty())
        }
        val last = progressEdit(entry.copy(fields = entry.fields + ("progress" to "11")), 12, Tracking.Automatic)!!
        assertEquals("COMPLETED", last.proposed.status)
        assertTrue(last.issue.isNotEmpty())
        assertEquals("CURRENT", progressEdit(entry.copy(media = title.copy(release = "RELEASING")),
            12, Tracking.Automatic)!!.proposed.status)
    }

    @Test fun mergeIndependentFieldsAndDetectReplacements() {
        val edit = progressEdit(entry, 7, Tracking.Automatic)!!
        assertFalse(edit.conflicts(entry.copy(fields = entry.fields + ("score" to "10.0"))))
        assertFalse(edit.conflicts(edit.proposed))
        assertTrue(edit.conflicts(entry.copy(fields = entry.fields + ("progress" to "10"))))
        assertTrue(edit.conflicts(entry.copy(fields = entry.fields + ("status" to "PAUSED"))))
        assertTrue(edit.conflicts(entry.copy(entryId = 222)))
        assertTrue(edit.conflicts(null))
        val removal = Pending(entry, emptyMap(), delete = true)
        assertTrue(removal.conflicts(entry.copy(updated = 101)))
        assertFalse(removal.conflicts(null))
        assertTrue(Pending(Entry(title), mapOf("status" to "CURRENT")).conflicts(entry))
    }

    @Test fun staleCatalogNamesNeverIdentifyATitle() {
        val a = Account(entries = mapOf(title.key to entry))
        assertEquals(title, a.match(title.anime().target()))
        assertEquals(title, a.match(title.anime().copy(anilistId = null).target()))
        assertNull(a.match(title.anime().copy(id = "kitsu_23").target()))
        assertNull(a.match(title.anime().copy(anilistId = 10).target()))
        assertNull(a.match(Target("test", true, null, title.mal, title.title)))
        assertEquals(Tracking.Automatic, a.mode(title))
        assertEquals(Tracking.Off, a.copy(modes = mapOf("anime" to Tracking.Automatic, title.key to Tracking.Off)).mode(title))
    }

    @Test fun pendingChangesRemainSeparateFromConfirmedEntries() {
        val p = progressEdit(entry, 7, Tracking.Ask)!!
        val a = Account(entries = mapOf(title.key to entry), queue = mapOf(title.key to p))
        assertEquals(6, a.visible(title.key)?.progress)
        val accepted = a.copy(queue = mapOf(title.key to p.copy(issue = "")))
        assertEquals(7, accepted.visible(title.key)?.progress)
        assertEquals(6, accepted.entries[title.key]?.progress)
    }
}
