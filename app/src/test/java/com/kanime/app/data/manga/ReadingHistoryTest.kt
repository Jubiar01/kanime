package com.kanime.app.data.manga

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReadingHistoryTest {
    private val series = ReadingSeries("anime", MANGA_DEX, Manga("series", "A", aniList = 101), true)
    private val one = Chapter("one", "1", "1", "Start", "Team", sourceId = MANGA_DEX)
    private val two = one.copy(id = "two", number = "2", sourceId = MANGA_PILL)
    private val progress = ReadingEntry(series, one, 2, 5, two, 10L)

    @Test
    fun savedContinuationsResolveFromCurrentAssetAfterReopening() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ContinuationStore(context)
        val mapping = store.records.single { it.mal == 44511 }
        val anime = com.kanime.app.data.model.Anime("pilot","Chainsaw Man","","",0.0,12,"",
            "Completed","",2022,emptyList(),"","","",malId = mapping.mal)
        store.save(anime,mapping.copy(revision = mapping.revision + 1))
        store.hide(anime.id,true)
        val reopened = ContinuationStore(context)
        val saved = reopened.saved().single { it.anime.id == anime.id }
        assertTrue(saved.changed)
        assertEquals(mapping,saved.target)
        assertTrue(reopened.hidden(anime.id))
        reopened.hide(anime.id,false)
        reopened.remove(anime.id)
        assertTrue(!store.hidden(anime.id) && !store.contains(anime.id))
    }

    @Test
    fun resumeKeepsEditionAndPageUntilLastPageThenOffersNext() {
        assertEquals(progress, ReadingEntry.decode(progress.encode()))
        assertEquals(one, progress.continueWith)
        assertEquals(2, progress.continuePage)
        val done = progress.copy(page = 4)
        assertEquals(two, done.continueWith)
        assertEquals(0, done.continuePage)
        assertEquals(one, done.copy(next = null).continueWith)
        assertNull(ReadingEntry.decode(progress.copy(page = 5).encode()))
        assertNull(ReadingEntry.decode("invalid"))
    }

    @Test
    fun homeShowsLatestPerSeriesWhileHistoryKeepsDistinctReleases() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val other = progress.copy(series = series.copy(manga = Manga("other", "B")))
        val second = progress.copy(chapter = two, next = null)
        val revisit = progress.copy(page = 3)
        ReadingDatabase(context).use { db ->
            db.save(progress)
            db.save(second)
            db.save(other)
            db.save(revisit)
            assertEquals(listOf(revisit, other), db.entries(recent = true, limit = 10))
            assertEquals(listOf(revisit, other, second), db.entries(recent = false, limit = 10))
            assertEquals(listOf(revisit), db.entries(recent = false, limit = 1))
            assertEquals(1, db.remove(revisit.id))
            assertEquals(listOf(other, second), db.entries(recent = true, limit = 10))
        }
    }

    @Test
    fun readStatusIsSharedForVerifiedSeriesAndCanBeCleared() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val otherSource = series.copy(primary = MANGA_PILL, manga = series.manga.copy(id = "alternate"))
        val otherSeries = series.copy(manga = Manga("series", "A", aniList = 102))
        MangaStore(context).setRead(series, "1", true)
        assertEquals(setOf("1"), MangaStore(context).readChapters(otherSource))
        assertTrue(MangaStore(context).readChapters(otherSeries).isEmpty())
        MangaStore(context).setRead(otherSource, "1", false)
        assertTrue(MangaStore(context).readChapters(series).isEmpty())
    }

    @Test
    fun alternateEditionDoesNotReplaceDefaultInCachedOrder() {
        val alternate = one.copy(sourceId = MANGA_PILL)
        val translated = one.copy(id = "es", language = "es")
        val catalog = chapterCatalog(listOf(two, one, alternate, translated))
        assertEquals(listOf(one, two), catalog.readingOrder(one))
        assertEquals(listOf(alternate, two), catalog.readingOrder(alternate))
        assertEquals(listOf(one, two), catalog.readingOrder(two))
        assertEquals(listOf(translated), catalog.readingOrder(translated))
        assertEquals(catalog.slotOf(one), catalog.slotOf(alternate))
    }
}
