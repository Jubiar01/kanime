package com.kanime.plugin.kmangapill

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class MangaPillApiTest {
    @Test
    fun separatesOnePieceFromItsColorEdition() {
        val results = parseSearch(Jsoup.parse("""
            <a href="/manga/2/one-piece"><figure><img data-src="https://example.org/cover.jpg"></figure></a>
            <a href="/manga/2/one-piece"><div>One Piece</div></a>
            <a href="/manga/3258/one-piece-digital-colored-comics"><div>One Piece - Digital Colored Comics</div></a>
        """))
        assertEquals(2, results.size)
        assertEquals(30013, results.first().getInt("anilistId"))
        assertEquals(13, results.first().getInt("malId"))
        assertTrue(results.last().getBoolean("derivative"))
    }

    @Test
    fun parsesLongSeriesAndSpecialsInOrderWithoutRelatedTitles() {
        val html = buildString {
            append("<h1>One Piece</h1>")
            for (n in 1201 downTo 1) {
                append("<a href='/chapters/2-$n/one-piece-chapter-$n'>Chapter $n</a>")
            }
            append("<a href='/chapters/2-12345/one-piece-chapter-2.5'>Chapter 2.5</a>")
            append("<a href='/chapters/9-12345/other-chapter-1'>Chapter 1</a>")
        }
        val chapters = parseListing("/manga/2/one-piece", Jsoup.parse(html)).chapters
        assertEquals(1202, chapters.size)
        assertEquals("2.5", chapters[2].getString("number"))
        assertEquals("1201", chapters.last().getString("number"))
        assertEquals("en", chapters.last().getString("language"))
    }

    @Test
    fun returnsOnlyNativePagesInDocumentOrder() {
        val path = "/chapters/2-11000000/one-piece-chapter-1000"
        val host = "https://cdn.readdetectiveconan.com"
        val result = parsePages(path, Jsoup.parse("""
            <img src="https://example.org/banner">
            <img class="js-page" data-src="$host/1.jpeg?t=42">
            <img class="js-page" src="$host/2.jpeg">
        """))
        assertEquals("https://mangapill.com$path", result.getString("referer"))
        val pages = result.getJSONArray("pages")
        assertEquals(2, pages.length())
        assertEquals("$host/1.jpeg?t=42", pages.getString(0))
        assertEquals("$host/2.jpeg", pages.getString(1))
    }

    @Test(expected = MangaPillFailure::class)
    fun rejectsIncompleteReaderData() {
        parsePages("/chapters/2-10001000/one-piece-chapter-1",
            Jsoup.parse("<img class='js-page' data-src='file:///invalid'>"))
    }
}
