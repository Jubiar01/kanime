package com.kanime.plugin.kmangadex

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MangaDexApiTest {
    @Test
    fun requestsLanguageAndServerSideOrdering() {
        val path = feedPath("series", "pt-br", 50, true)
        assertTrue(path.contains("translatedLanguage[]=pt-br"))
        assertTrue(path.contains("order[chapter]=desc"))
        assertTrue(path.contains("offset=50"))
        assertFalse(path.contains("includeExternalUrl=0"))
        assertFalse(path.contains("includeEmptyPages=0"))
        assertFalse(feedPath("series", null, 0, false).contains("translatedLanguage"))
        assertTrue(feedPath("series", "en", 0, false).contains("order[chapter]=asc"))
    }

    @Test
    fun multiLanguageBatchesKeepNumbersButNeverExposePublisherUrls() {
        val path = feedPath("series", null, 1000, false)
        assertTrue(path.contains("offset=1000"))
        assertTrue(path.contains("limit=250"))
        assertTrue(path.contains("includes[]=scanlation_group"))
        val response = JSONObject("""
            {"total":5,"limit":250,"data":[
              {"id":"a","attributes":{"chapter":"1","translatedLanguage":"en","pages":0,"externalUrl":"https://example.org/read"}},
              {"id":"b","attributes":{"chapter":"1","translatedLanguage":"fr","pages":12}},
              {"id":"c","attributes":{"chapter":"2","translatedLanguage":"en","pages":10,"isUnavailable":true}},
              {"id":"d","attributes":{"chapter":"3","translatedLanguage":"en","pages":0}},
              {"id":"e","attributes":{"chapter":"4","translatedLanguage":"pt-br","pages":20,"externalUrl":null}}
            ]}
        """)
        val items = parseFeed(response, null).getJSONArray("items")
        assertEquals(5, items.length())
        assertFalse(items.getJSONObject(0).has("externalUrl"))
        assertFalse(items.getJSONObject(0).getBoolean("available"))
        assertEquals("fr", items.getJSONObject(1).getString("language"))
        assertTrue(items.getJSONObject(1).getBoolean("available"))
        assertFalse(items.getJSONObject(2).getBoolean("available"))
        assertFalse(items.getJSONObject(3).getBoolean("available"))
        assertTrue(items.getJSONObject(4).getBoolean("available"))
        assertEquals(0, parseFeed(response, "en").getJSONArray("items").length())
    }

    @Test
    fun preservesFeedOrderAndGroupCreditsWhileExcludingEmptyAndWrongLanguageRows() {
        val data = JSONObject("""
            {"total": 5, "limit": 50, "data": [
              {"id":"a","attributes":{"chapter":"10","translatedLanguage":"en","pages":9},
               "relationships":[{"type":"scanlation_group","attributes":{"name":"Example Group"}}]},
              {"id":"b","attributes":{"chapter":"9.5","translatedLanguage":"en","pages":3},"relationships":[]},
              {"id":"c","attributes":{"translatedLanguage":"ja","pages":8}},
              {"id":"d","attributes":{"translatedLanguage":"en","pages":0}},
              {"id":"e","attributes":{"translatedLanguage":"en","pages":0,"externalUrl":null}}
            ]}
        """)
        val items = parseFeed(data, "en").getJSONArray("items")
        assertEquals(2, items.length())
        assertEquals("10", items.getJSONObject(0).getString("number"))
        assertEquals("Example Group", items.getJSONObject(0).getString("group"))
        assertEquals("9.5", items.getJSONObject(1).getString("number"))
    }
}
