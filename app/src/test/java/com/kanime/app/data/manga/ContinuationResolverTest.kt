package com.kanime.app.data.manga

import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ContinuationResolverTest {
    private val anime = Anime("season","A","","",0.0,2,"","Completed","",2026,
        emptyList(),"","","",anilistId = 1,malId = 2)
    private val record = Continuation(1,2,2,3,4,"12.5",1)
    private val episodes = (1..2).map { Episode("$it", it,"","","") }
    private val keys = setOf("season:1","season:2")
    private val asset get() = listOf("src/main/assets","app/src/main/assets")
        .map { File(it,"manga_continuations.v1.json") }.first { it.exists() }.readText()

    @Test fun pilotAndInvalidEvidence() {
        val records = ContinuationResolver.parse(asset)
        assertTrue(records.size >= 10)
        assertEquals("138",records.single { it.mal == 51009 }.chapter)
        assertEquals("38", records.single { it.mal == 44511 }.earlier)
        val rows = JSONArray(asset)
        rows.put(rows.getJSONObject(0))
        assertThrows(IllegalArgumentException::class.java) { ContinuationResolver.parse(rows.toString()) }
        val invalid = JSONArray(asset)
        invalid.getJSONObject(0).put("evidence",JSONArray())
        assertThrows(IllegalArgumentException::class.java) { ContinuationResolver.parse(invalid.toString()) }
    }

    @Test fun requiresUnambiguousRegularListAndWatchedKeys() {
        assertTrue(ContinuationResolver.eligible(anime,episodes,keys))
        assertFalse(ContinuationResolver.eligible(anime,episodes.take(1),keys))
        assertFalse(ContinuationResolver.eligible(anime,episodes,keys - "season:2"))
        assertFalse(ContinuationResolver.eligible(anime.copy(status="Airing"),episodes,keys))
        assertFalse(ContinuationResolver.eligible(anime,episodes + episodes[0].copy(isSpecial=true),keys))
        assertFalse(ContinuationResolver.eligible(anime,episodes.map { it.copy(episodeNumber = it.episodeNumber+12) },keys))
    }

    @Test fun sequelSplitCourAndDivergentEnding() {
        val second = record.copy(anime=5,mal=6,chapter="40")
        val rows = listOf(record,second)
        assertEquals(second,ContinuationResolver.resolve(anime.copy(anilistId=5,malId=6),rows))
        assertNull(ContinuationResolver.resolve(anime.copy(anilistId=5),rows))
        assertNull(ContinuationResolver.resolve(anime.copy(episodes=4),rows))
        assertNull(ContinuationResolver.resolve(anime,listOf(record.copy(type="none",chapter=""))))
        assertFalse(record.exact(Manga("a","Title")))
        assertFalse(record.exact(Manga("a","Title",aniList=3,mal=7)))
        assertNull(ContinuationResolver.resolve(anime.copy(status="Airing"), rows))
        assertTrue(ContinuationResolver.eligible(anime, episodes + episodes.first().copy(
            episodeNumber = 0, isSpecial = true), keys))
    }

    @Test fun progressUsesRenderedChapterAndVolumeInsteadOfNextAvailableRelease() {
        val earlier = Chapter("first","12","1","","")
        val later = earlier.copy(id = "third", number = "14")
        val series = ReadingSeries("season","source",Manga("a","Title",aniList=3),true)
        val finished = ReadingEntry(series,earlier,3,4,later)
        assertFalse(record.isAhead(finished.chapter))
        assertTrue(record.isAhead(later))
        val reset = record.copy(volume="2")
        assertFalse(reset.isAhead(later))
        assertTrue(reset.isAhead(earlier.copy(volume="3")))
        assertFalse(reset.isAhead(later.copy(volume="")))
    }

    @Test fun decimalChapterGapsAndVolumeResets() {
        val item = Chapter("one","12.50","1","","")
        val other = item.copy(id="two",volume="2")
        assertEquals(item,record.slot(chapterCatalog(listOf(item)))!!.readable.single())
        assertNull(record.slot(chapterCatalog(listOf(item.copy(number="13")))))
        val reset = chapterCatalog(listOf(item,other))
        assertNull(record.slot(reset))
        assertNull(record.slot(chapterCatalog(listOf(item,other.copy(language="es")))))
        assertEquals(other,record.copy(volume="2").slot(reset)!!.readable.single())
    }
}
