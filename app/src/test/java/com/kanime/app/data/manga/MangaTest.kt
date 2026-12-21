package com.kanime.app.data.manga

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MangaTest {
    @Test
    fun keiyoushiMatchesFireflyAcrossAliasesButRespectsConflictingIds() = runBlocking {
        val series = Manga("/manga/7143/hotaru-no-yomeiri", "Hotaru no Yomeiri",
            aliases = listOf("Firefly Wedding", "Firefly Marriage", "ホタルの嫁入り"), aniList = 159142)
        val titles = listOf("Firefly Wedding", "Hotaru no Yomeiri", "ホタルの嫁入り")
        val relation = MangaRelation(159142, null, titles)
        val rows = listOf(Manga("other", "Hotaru no Hikari"), series)
        val calls = mutableListOf<String>()
        val match = lookupManga(KEI_PILL, titles, listOf(relation)) { calls.add(it); rows }
        assertEquals(series, match.selected)
        assertEquals(listOf("Firefly Wedding"), calls)
        assertEquals(series, lookupManga(KEI_PILL, titles.take(1), emptyList()) { rows }.selected)
        assertNull(lookupManga(KEI_PILL, titles, listOf(relation.copy(aniList = 42))) { rows }.selected)
        assertNull(lookupManga(KEI_PILL, titles, emptyList()) { listOf(rows.first()) }.selected)
        assertEquals(series, fallbackMatch(Manga("dex", "Firefly Wedding"), rows))
    }

    @Test
    fun aFailedTranslationSearchDoesNotDiscardAnEarlierMatch() = runBlocking {
        val series = Manga("example", "Hotaru no Yomeiri")
        val titles = listOf(series.title, "Firefly Wedding")
        val match = lookupManga(KEI_PILL, titles, listOf(MangaRelation(159142, null, titles))) {
            if (it == series.title) listOf(series) else throw java.io.IOException("Temporary failure")
        }
        assertEquals(series, match.selected)
        assertEquals(listOf(series), match.candidates)
        val failure = runCatching {
            lookupManga(KEI_PILL, titles, emptyList()) { throw java.io.IOException("Unavailable") }
        }
        assertTrue(failure.exceptionOrNull() is java.io.IOException)
    }

    @Test
    fun bookmarksIdentifyExactPagesAndReleases() {
        val chapter = Chapter("1", "1", "", "Start", "", sourceId = MANGA_DEX)
        val mark = PageBookmark.at(chapter, 3)
        val second = PageBookmark.at(chapter, 4)
        val other = chapter.copy(sourceId = MANGA_PILL)
        val list = emptyList<PageBookmark>().toggle(mark).toggle(second)
        assertEquals(listOf(second, mark), PageBookmark.decode(PageBookmark.encode(list)))
        assertEquals(listOf(second), list.toggle(mark))
        assertEquals(chapter, mark.resolve(chapterCatalog(listOf(other, chapter))))
        assertNull(mark.resolve(chapterCatalog(listOf(other))))
        assertNull(mark.resolve(chapterCatalog(listOf(chapter.copy(language = "fr")))))
        assertNull(mark.resolve(chapterCatalog(listOf(chapter.copy(available = false)))))
        assertTrue(PageBookmark.decode("broken").isEmpty())
        assertEquals(ReadingMode.SCROLL, ReadingMode.from("unknown"))
    }

    @Test
    fun adaptationIdsWinOverSimilarTitlesAndAmbiguousResultsStayUnselected() {
        val manga = Manga("series", "Original", aliases = listOf("The Series"), aniList = 42)
        val other = Manga("side", "The Series")
        val titles = listOf("The-Series")
        val matches = listOf(other, manga)
        assertEquals(manga, exactMatch(matches, listOf(MangaRelation(42, null, emptyList())), titles))
        assertNull(exactMatch(matches, emptyList(), titles))
        assertNull(exactMatch(listOf(manga), emptyList(), titles))
        assertEquals(other, exactMatch(listOf(other), emptyList(), titles))
        val linked = listOf(MangaRelation(42, 10, titles))
        assertNull(exactMatch(listOf(other.copy(aniList = 90)), linked, titles))
        assertNull(exactMatch(listOf(other.copy(aniList = 42, mal = 99)), linked, titles))
        assertNull(exactMatch(listOf(other.copy(derivative = true)), emptyList(), titles))
        assertEquals(manga, rankManga(matches, linked, titles).first())
        assertNull(exactMatch(matches, emptyList(), listOf("Unrelated")))
    }

    @Test
    fun collectsAllBatchesAndFindsChaptersAfterOneThousand() = runBlocking {
        val offsets = mutableListOf<Int>()
        val catalog = loadChapterCatalog({ _, _ -> }) { offset ->
            offsets.add(offset)
            val batch = (offset + 1..minOf(1201, offset + 250)).map {
                Chapter("ch-$it", it.toString(), "", "", "Group")
            }
            ChapterBatch(batch, 1201, 250)
        }
        assertEquals(listOf(0, 250, 500, 750, 1000), offsets)
        assertEquals(1201, catalog.readableCount)
        assertEquals("1201", catalog.slots.last().number)
        val match = catalog.rows("", "1001", null).single() as ChapterRow.Entry
        assertEquals("ch-1001", match.slot.readable.single().id)
    }

    @Test
    fun collectsPagesAfterEmptyBatchesAndDeduplicatesReleases() = runBlocking {
        val chapter = Chapter("a", "1", "", "", "")
        val catalog = loadChapterCatalog({ _, _ -> }) { offset ->
            ChapterBatch(if (offset == 0) emptyList() else listOf(chapter, chapter), 51, 50)
        }
        assertEquals(listOf(chapter), catalog.slots.single().readable)
    }

    @Test
    fun groupsTranslationsAndPreservesChosenEditionInNumericOrder() {
        val first = Chapter("a", "1", "1", "", "A")
        val duplicate = first.copy(id = "b", number = "1.0", group = "B")
        val bonus = first.copy(id = "c", number = "1.5")
        val last = first.copy(id = "d", number = "10")
        val french = first.copy(id = "e", language = "fr")
        val catalog = chapterCatalog(listOf(last, bonus, first, duplicate, french))
        assertEquals(listOf(duplicate, bonus, last), catalog.readingOrder(duplicate))
        assertEquals(listOf(french), catalog.readingOrder(french))
        assertEquals(mapOf("en" to 3, "fr" to 1), catalog.counts)
        assertEquals("fr", catalog.chooseLanguage("en", "fr"))
        assertEquals("en", catalog.chooseLanguage("ja", null))
        assertEquals(1, catalog.rows("", "", "fr").size)
        assertEquals(ChapterRow.Gap(2, 9), catalog.rows("", "4", null).single())
    }

    @Test
    fun publisherRowsAreUnavailableAndNativeNavigationStaysInOneLanguage() {
        val row = JSONObject().put("id", "publisher").put("number", "2")
        val link = chapterFromJson(row.put("externalUrl", "https://example.org/chapter/2"))
        assertFalse(link.available)
        val unavailable = chapterFromJson(JSONObject().put("id", "removed").put("available", false))
        assertFalse(unavailable.available)
        val first = Chapter("a", "1", "1", "", "A")
        val last = first.copy(id = "c", number = "3")
        val catalog = chapterCatalog(listOf(first, link, last, unavailable))
        assertEquals(2, catalog.readableCount)
        assertEquals(listOf(first, last), catalog.readingOrder(first))
        assertEquals(ChapterRow.Gap(4, 8), catalog.rows("8", "6", null).single())
    }

    @Test
    fun readingPositionRoundTripsWithoutLosingChapterIdentity() {
        val saved = ReadingProgress("release-uuid", "Vol. 3 · Ch. 12.5", 9, 50, true)
        assertEquals(saved, ReadingProgress.decode(saved.encode()))
        assertNull(ReadingProgress.decode(saved.copy(page = -1).encode()))
        assertNull(ReadingProgress.decode("broken"))
        assertNull(ReadingProgress.decode(null))
    }
}
