package com.kanime.plugin.kmangafire

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MangaFireApiTest {
    private val title = "/title/ab12-one-piece"
    private val chapter = "$title/chapter/42"
    private val image = "https://i.mfcdn.nl/pages/1.webp?x=1&y=2"

    @Test
    fun encodesKeywordsAndOnlyKeepsDistinctTitleLinks() {
        val api = MangaFireApi { request ->
            assertEquals("/browse?keyword=A%26B+%23%2B&sort=relevance%3Adesc", request.path)
            val row = JSONObject().put("id", title).put("title", "One Piece").put("cover", image)
            JSONObject().put("items", JSONArray().put(row).put(row)
                .put(JSONObject().put("id", chapter).put("title", "Chapter 1")))
        }
        val items = api.search(" A&B #+ ").getJSONArray("items")
        assertEquals(1, items.length())
        assertEquals(title, items.getJSONObject(0).getString("id"))
        assertEquals(image, items.getJSONObject(0).getString("cover"))
    }

    @Test
    fun preservesLinkedIdsAndAliasesForSavedSeries() {
        val api = MangaFireApi {
            assertEquals(Request(title, "details"), it)
            JSONObject().put("title", "One Piece").put("malId", "13").put("anilistId", 30013)
                .put("aliases", JSONArray().put("ワンピース")).put("cover", "file:///cover.png")
        }
        val details = api.details(title)
        assertEquals(30013, details.getInt("anilistId"))
        assertEquals(13, details.getInt("malId"))
        assertEquals("ワンピース", details.getJSONArray("aliases").getString(0))
        assertEquals("", details.getString("cover"))
    }

    @Test
    fun forwardsPagingAndPreservesFractionalChapters() {
        val api = MangaFireApi {
            assertEquals(Request(title, "chapters", 20, descending = true), it)
            val row = JSONObject().put("id", chapter).put("language", "en").put("number", "2.5")
                .put("title", "Extra").put("volume", "1")
            JSONObject().put("items", JSONArray().put(row)).put("limit", 20).put("total", 21)
        }
        val result = api.chapters(title, null, 20, descending = true, refresh = false)
        assertEquals(21, result.getInt("total"))
        val item = result.getJSONArray("items").getJSONObject(0)
        assertEquals("2.5", item.getString("number"))
        assertEquals("Extra", item.getString("title"))
        assertEquals("en", item.getString("language"))
        assertTrue(item.getBoolean("available"))
    }

    @Test
    fun rejectsForeignPathsAndSkipsUnsupportedLanguagesBeforeLoading() {
        val api = MangaFireApi { error("No site call expected") }
        assertThrows(IllegalArgumentException::class.java) { api.details("//other.example/title/x") }
        assertThrows(IllegalArgumentException::class.java) { api.pages("$title/chapter/../1") }
        assertEquals(0, api.chapters(title, "fr", 0, false, false).getInt("total"))
    }

    @Test
    fun rejectsChaptersFromAnotherTitleOrAnIncompleteWindow() {
        val row = JSONObject().put("id", "/title/other/chapter/42").put("language", "en").put("number", "2")
        val window = JSONObject().put("items", JSONArray().put(row)).put("limit", 20).put("total", 1)
        val api = MangaFireApi { window }
        assertThrows(MangaFireFailure::class.java) { api.chapters(title, "en", 0, false, false) }
        row.put("id", chapter)
        window.put("total", 2)
        assertThrows(MangaFireFailure::class.java) { api.chapters(title, "en", 0, false, false) }
    }

    @Test
    fun keepsPageOrderAndRejectsTheWholeChapterIfAPageIsInvalid() {
        val pages = JSONArray().put(image).put("https://i.mfcdn.nl/pages/2.webp")
        val api = MangaFireApi {
            assertEquals(Request(chapter, "pages"), it)
            JSONObject().put("pages", pages)
        }
        val result = api.pages(chapter)
        assertEquals("https://mangafire.to/", result.getString("referer"))
        assertEquals(image, result.getJSONArray("pages").getString(0))
        assertEquals(2, result.getJSONArray("pages").length())
        for (bad in listOf("", "file:///bad", "https://127.0.0.1/image", "https://a@other.example/x")) {
            pages.put(1, bad)
            assertThrows(MangaFireFailure::class.java) { api.pages(chapter) }
        }
    }
}
