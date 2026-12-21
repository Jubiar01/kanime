package com.kanime.app.data.manga

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MangaStoreTest {
    @Test
    fun pinsAndBookmarksArePerAnimeAndReadingModePersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = MangaStore(context)
        val chapter = Chapter("chapter", "1000", "", "", "", sourceId = MANGA_PILL)
        val bookmark = PageBookmark.at(chapter, 7)
        assertEquals(ReadingMode.SCROLL, store.readingMode)
        store.source = MANGA_DEX
        store.readingMode = ReadingMode.RIGHT_TO_LEFT
        store.pinSource("a", MANGA_PILL)
        store.saveBookmarks("a", listOf(bookmark))

        val restored = MangaStore(context)
        assertEquals(ReadingMode.RIGHT_TO_LEFT, restored.readingMode)
        assertEquals(MANGA_DEX, restored.source)
        assertEquals(MANGA_PILL, restored.pinnedSource("a"))
        assertNull(restored.pinnedSource("b"))
        assertEquals(listOf(bookmark), restored.bookmarks("a"))
        assertTrue(restored.bookmarks("b").isEmpty())
        restored.pinSource("a", null)
        restored.saveBookmarks("a", restored.bookmarks("a").toggle(bookmark))
        assertNull(store.pinnedSource("a"))
        assertTrue(store.bookmarks("a").isEmpty())
    }

    @Test
    fun preferencesMatchesAndProgressAreRestoredBySourceAndLanguage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = MangaStore(context)
        assertEquals("en", store.language)
        store.language = "pt-br"
        store.source = "kmangadex"
        store.select("kmangadex", "anime", "series")
        val position = ReadingProgress("release", "Ch. 10", 8, 50, false)
        store.save("kmangadex", "series", "pt-br", position)

        val restored = MangaStore(context)
        assertEquals("pt-br", restored.language)
        assertEquals("kmangadex", restored.source)
        assertEquals("series", restored.match("kmangadex", "anime"))
        assertNull(restored.match("other", "anime"))
        restored.clearMatch("kmangadex", "anime")
        assertNull(store.match("kmangadex", "anime"))
        restored.setTranslation("kmangadex", "series", "en", "fr")
        assertEquals("fr", store.translation("kmangadex", "series", "en"))
        assertNull(store.translation("kmangadex", "other", "en"))
        assertNull(restored.progress("kmangadex", "series", "en"))
        assertEquals(position, restored.progress("kmangadex", "series", "pt-br"))
    }
}
