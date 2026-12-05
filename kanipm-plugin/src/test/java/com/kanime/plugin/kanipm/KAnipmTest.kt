package com.kanime.plugin.kanipm

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class KAnipmTest {

    @Test
    fun parseSearchResults_handlesAnilistAndSettlarSources() {
        val raw = """
            {
              "items": [
                {
                  "id": 6351,
                  "source": "settlar",
                  "slug": "frieren-c6fbj",
                  "title": "Frieren: Beyond Journey's End",
                  "native": "葬送のフリーレン",
                  "anilistId": "154587",
                  "malId": 52991,
                  "episodeCount": 28,
                  "subCount": 28,
                  "dubCount": 28,
                  "providerTitles": ["Sousou no Frieren"]
                },
                {
                  "id": "internal-99",
                  "source": "anilist",
                  "slug": "bocchi",
                  "title": "Bocchi the Rock!",
                  "anilistId": 130003,
                  "episodeCount": 12,
                  "subCount": 12
                }
              ]
            }
        """.trimIndent()

        val parsed = KAnipm.parseSearchResults(raw)
        assertEquals(2, parsed.size)
        assertEquals("settlar|6351|154587", parsed[0].compoundSlug)
        assertEquals(listOf("Sousou no Frieren"), parsed[0].providerTitles)
        assertEquals("anilist|130003|130003", parsed[1].compoundSlug)
    }

    @Test
    fun mapSubtitles_filtersThumbnailsChaptersAndM3u8() {
        val arr = JSONArray().apply {
            put(JSONObject().put("kind", "thumbnails").put("url", "https://media.settlar.io/thumb.vtt").put("label", "Thumbnails"))
            put(JSONObject().put("kind", "chapters").put("url", "https://media.settlar.io/chap.vtt").put("label", "Chapters"))
            put(JSONObject().put("url", "https://media.settlar.io/subs.m3u8").put("label", "English HLS"))
            put(JSONObject().put("url", "https://media.settlar.io/v1/object/v2.abc").put("label", "English").put("srclang", "en").put("default", true))
            put(JSONObject().put("assUrl", "https://media.settlar.io/v1/object/v2.ass").put("label", "English [keenoe]").put("srclang", "en"))
        }

        val subs = KAnipm.mapSubtitles(arr, "https://embed.settlar.io/")
        assertEquals(2, subs.size)
        assertEquals("English", subs[0].lang)
        assertEquals("en", subs[0].langCode)
        assertTrue(subs[0].isDefault)
        assertEquals("https://media.settlar.io/v1/object/v2.ass", subs[1].url)
    }

    @Test
    fun parseBetaRecords_handlesObjectMapAndEndpointTemplates() {
        val raw = """
            {
              "available": true,
              "origin": "https://beta.cno.to",
              "path": "/watch/frieren-beyond-journeys-end-154587",
              "episodes": [1, 2, 3],
              "sub": true,
              "dub": true,
              "servers": {
                "Beta-1": { "sub": true, "dub": false },
                "Beta-2": { "available": false, "sub": true }
              }
            }
        """.trimIndent()

        val records = KAnipm.parseBetaRecords(raw)
        assertEquals(1, records.size)
        assertEquals("Beta-1", records[0].serverName)
        assertTrue(records[0].subAvailable)

        val ep = KAnipm.buildBetaEndpoints(records[0], 154587, 1, "sub")
        assertNotNull(ep)
        assertEquals("https://beta.cno.to/hls/154587-frieren-beyond-journeys-end/E0001/master.m3u8", ep!!.first)
        assertEquals("https://beta.cno.to/watch/frieren-beyond-journeys-end-154587/1?lang=sub&embed=ani", ep.second)
    }

    @Test
    fun liveEndToEnd_frierenSubDubBetaAndProxyPlayback() {
        val (ok, msg) = KAnipm.testConnection()
        println("KAnipm testConnection: ok=$ok msg=$msg")
        assertTrue("Expected anipm.pk connection to succeed: $msg", ok)

        val slug = KAnipm.findSlug("Frieren: Beyond Journey's End")
        println("findSlug -> $slug")
        assertNotNull("Slug should resolve for Frieren", slug)

        val episodes = KAnipm.getEpisodes(slug!!)
        println("episodes count -> ${episodes.size}")
        assertTrue("Expected Frieren episodes", episodes.size >= 28)

        val ep1 = episodes.first()
        val servers = KAnipm.getServers(ep1.id)
        println("servers for ep1: ${servers.map { "${it.name} [${it.type}]" }}")
        assertTrue("Expected sub Settlar Softsub server", servers.any { it.type == "sub" && it.name.contains("Softsub") })
        assertTrue("Expected dub Settlar Softsub server", servers.any { it.type == "dub" && it.name.contains("Softsub") })

        // Verify Settlar Softsub resolves and plays cleanly via HttpURLConnection through AnipmProxyServer
        val subSoft = servers.first { it.type == "sub" && it.name.contains("Softsub") }
        val stream = KAnipm.getStream(subSoft.sourceId)
        assertNotNull("Expected Settlar sub stream", stream)
        println("Settlar streamUrl=${stream!!.streamUrl}, subs=${stream.subtitles.size}")
        assertTrue("Stream should be proxied on localhost", stream.streamUrl.startsWith("http://127.0.0.1:"))
        assertTrue("Expected selectable subtitles", stream.subtitles.isNotEmpty())

        // Simulate KAnime ExoPlayer DefaultHttpDataSource (HttpURLConnection) reading proxied master, child, and segment
        val masterText = URL(stream.streamUrl).readText()
        assertTrue("Proxied master must be valid #EXTM3U", masterText.trimStart().startsWith("#EXTM3U"))
        val variantUrl = masterText.lines().firstOrNull { it.startsWith("http://127.0.0.1:") }
        assertNotNull("Expected proxied child variant playlist", variantUrl)

        val childText = URL(variantUrl!!).readText()
        assertTrue("Proxied child must be valid #EXTM3U", childText.trimStart().startsWith("#EXTM3U"))
        val segUrl = childText.lines().firstOrNull { it.startsWith("http://127.0.0.1:") }
        assertNotNull("Expected proxied segment URL", segUrl)

        val segConn = URL(segUrl!!).openConnection() as HttpURLConnection
        assertEquals(200, segConn.responseCode)
        val firstBytes = segConn.inputStream.use { input ->
            val buf = ByteArray(16)
            val n = input.read(buf)
            assertTrue("Expected non-empty TS segment", n > 0)
            buf
        }
        segConn.disconnect()
        assertEquals(0x47.toByte(), firstBytes[0]) // MPEG-TS sync byte

        // Simulate SubtitleOffsetHelper (HttpURLConnection) downloading proxied subtitle
        val subUrl = stream.subtitles.first().url
        assertTrue("Subtitle URL should end with .vtt or .ass", subUrl.endsWith(".vtt") || subUrl.endsWith(".ass"))
        val subText = URL(subUrl).readText()
        assertTrue("Expected WEBVTT or ASS subtitle content", subText.contains("WEBVTT") || subText.contains("[Script Info]"))

        // Verify Beta server if present
        val betaSub = servers.firstOrNull { it.type == "sub" && it.name.contains("Beta") }
        if (betaSub != null) {
            val betaStream = KAnipm.getStream(betaSub.sourceId)
            assertNotNull("Expected Beta sub stream", betaStream)
            val betaMaster = URL(betaStream!!.streamUrl).readText()
            assertTrue("Beta master should mark Japanese audio DEFAULT=YES for sub", betaMaster.contains("""LANGUAGE="ja",DEFAULT=YES"""))
        }
    }

    @Test
    fun selectBestVariantPrefersAdaptiveMasterThen2160And1440Over1080() {
        val discrete = listOf(
            com.kanime.plugin.kanipm.models.SettlarVariant(
                url = "https://cdn.example/ep-720p.mp4",
                server = "Ani.pm",
                type = "mp4",
                referer = "https://embed.settlar.io/",
                embedUrl = "https://embed.settlar.io/e",
                audioLang = "ja",
                subtitles = emptyList(),
                qualityScore = KAnipm.scoreVariantQuality("https://cdn.example/ep-720p.mp4", "mp4", "720p")
            ),
            com.kanime.plugin.kanipm.models.SettlarVariant(
                url = "https://cdn.example/ep-1440p.mp4",
                server = "Ani.pm",
                type = "mp4",
                referer = "https://embed.settlar.io/",
                embedUrl = "https://embed.settlar.io/e",
                audioLang = "ja",
                subtitles = emptyList(),
                qualityScore = KAnipm.scoreVariantQuality("https://cdn.example/ep-1440p.mp4", "mp4", "1440p")
            ),
            com.kanime.plugin.kanipm.models.SettlarVariant(
                url = "https://cdn.example/ep-2160p.mp4",
                server = "Ani.pm",
                type = "mp4",
                referer = "https://embed.settlar.io/",
                embedUrl = "https://embed.settlar.io/e",
                audioLang = "ja",
                subtitles = emptyList(),
                qualityScore = KAnipm.scoreVariantQuality("https://cdn.example/ep-2160p.mp4", "mp4", "2160p")
            )
        )
        assertEquals("https://cdn.example/ep-2160p.mp4", KAnipm.selectBestVariant(discrete)?.url)

        val master = com.kanime.plugin.kanipm.models.SettlarVariant(
            url = "https://cdn.example/master.m3u8",
            server = "Ani.pm",
            type = "hls",
            referer = "https://embed.settlar.io/",
            embedUrl = "https://embed.settlar.io/e",
            audioLang = "ja",
            subtitles = emptyList(),
            qualityScore = KAnipm.scoreVariantQuality("https://cdn.example/master.m3u8", "hls", "Auto")
        )
        assertEquals("https://cdn.example/master.m3u8", KAnipm.selectBestVariant(discrete + master)?.url)
    }

    @Test
    fun liveEndToEnd_fairyTailFinalSeriesLoadsAll51Episodes() {
        for (title in listOf(
            "Fairy Tail: Final Series",
            "Fairy Tail Final Season",
            "FAIRY TAIL (2018)"
        )) {
            val slug = KAnipm.findSlug(title)
            assertNotNull("Expected slug for '$title'", slug)
            assertEquals("settlar|313|99749", slug)

            val episodes = KAnipm.getEpisodes(slug!!)
            assertEquals("Expected all 51 episodes for '$title'", 51, episodes.size)
            assertEquals(1.0, episodes.first().num, 0.001)
            assertEquals(51.0, episodes.last().num, 0.001)
        }
    }
}
