package com.kanime.plugin.kpahenime

import com.kanime.plugin.kpahenime.proxy.PahenimeProxyServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.Executors

class KPahenimeTest {

    private var mockServer: ServerSocket? = null
    private val originalBaseUrl = KPahenime.baseUrl

    @Before
    fun setUp() {
        PahenimeProxyServer.clearForTests()
        KPahenime.baseUrl = originalBaseUrl
    }

    @After
    fun tearDown() {
        KPahenime.baseUrl = originalBaseUrl
        runCatching { mockServer?.close() }
        mockServer = null
    }

    @Test
    fun parseSearchResults_extractsTitlesIdsCoverAnilistAndPagination() {
        val raw = """
            {
              "data": [
                {
                  "id": "uuid-frieren",
                  "name": "Sousou no Frieren",
                  "english_title": "Frieren: Beyond Journey's End",
                  "native_title": "葬送のフリーレン",
                  "anilist_id": 154587,
                  "mal_id": 52991,
                  "episode_count": 28,
                  "year": 2023
                },
                {
                  "id": "uuid-cover-aid",
                  "name": "Bocchi the Rock!",
                  "cover_image": "https://cdn.example/bx130003-cover.jpg",
                  "episodes_count": 12
                }
              ],
              "pagination": { "total_pages": 3 }
            }
        """.trimIndent()

        val (items, pages) = KPahenime.parseSearchResults(raw)
        assertEquals(3, pages)
        assertEquals(2, items.size)
        assertEquals("uuid-frieren", items[0].id)
        assertEquals(154587, items[0].anilistId)
        assertEquals(28, items[0].episodeCount)
        assertEquals(130003, items[1].anilistId)
    }

    @Test
    fun normalizeEpisodeRows_parsesNumbersDeduplicatesPreferringDualAudioAndSorts() {
        val arr = JSONArray().apply {
            put(JSONObject().put("id", "ep-12-sub").put("episode_number", "12").put("is_dual_audio", false))
            put(JSONObject().put("id", "ep-12-dual").put("episode_number", "12 Part 2").put("title", "Ep 12 Dual").put("is_dual_audio", true))
            put(JSONObject().put("id", "ep-1").put("number", 1).put("is_dual_audio", true))
            put(JSONObject().put("id", "ep-recap").put("episode_number", "12.5").put("is_dual_audio", false))
        }

        val rows = KPahenime.normalizeEpisodeRows(arr)
        assertEquals(3, rows.size)
        assertEquals(1.0, rows[0].number, 0.001)
        assertEquals(12.0, rows[1].number, 0.001)
        assertEquals("ep-12-dual", rows[1].id)
        assertTrue(rows[1].isDualAudio)
        assertEquals(12.5, rows[2].number, 0.001)
    }

    @Test
    fun parseStreamMetadataAndBuildServers_ranks1080pFirstAndSupports1440pAnd2160p() {
        val metadataJson = """
            {
              "audioTracks": [
                { "index": 0, "lang": "jpn" },
                { "index": 1, "lang": "eng" }
              ],
              "resolutions": [
                { "quality": "360p" },
                { "quality": "2160p" },
                { "quality": "720p" },
                { "quality": "1440p" },
                { "quality": "1080p" }
              ],
              "servers": [
                { "name": "Pahenime HD", "url": "https://stream.pahenime.com/srv1" }
              ]
            }
        """.trimIndent()

        val meta = KPahenime.parseStreamMetadata(metadataJson)
        assertNotNull(meta)
        assertEquals(listOf("1080p", "2160p", "1440p", "720p", "360p"), meta!!.resolutions)

        val servers = KPahenime.buildServerList("ep-abc", isDualAudio = true, metadata = meta)
        val subServers = servers.filter { it.type == "sub" }
        val dubServers = servers.filter { it.type == "dub" }
        assertEquals(5, subServers.size)
        assertEquals(5, dubServers.size)
        assertEquals("Pahenime HD (1080p)", subServers[0].name)
        assertTrue(subServers.any { it.name == "Pahenime HD (2160p)" })
        assertTrue(subServers.any { it.name == "Pahenime HD (1440p)" })
    }

    @Test
    fun endToEndFlowAgainstLocalMockServer_resolvesSlugEpisodesServersAndWrappedHlsStream() {
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        mockServer = ss
        val port = ss.localPort
        val mockBase = "http://127.0.0.1:$port"

        val fakePng = ByteArray(64) { i -> if (i == 0) 0x89.toByte() else i.toByte() }
        val initBox = byteArrayOf(0, 0, 0, 16, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 1, 2, 3, 4, 5, 6, 7, 8)
        val wrappedInit = fakePng + initBox
        val wrappedManifest = fakePng + "#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-MAP:URI=\"$mockBase/cdn/init.png\"\n#EXTINF:4.0,\n$mockBase/cdn/seg1.png\n#EXT-X-ENDLIST\n".toByteArray()

        val exec = Executors.newCachedThreadPool()
        val acceptThread = Thread {
            while (!ss.isClosed) {
                val sock = try { ss.accept() } catch (_: Exception) { break }
                exec.execute {
                    sock.use { s ->
                        val input = BufferedInputStream(s.getInputStream())
                        val reqLine = buildString {
                            while (true) {
                                val c = input.read()
                                if (c == -1 || c == '\n'.code) break
                                if (c != '\r'.code) append(c.toChar())
                            }
                        }
                        var contentLen = 0
                        while (true) {
                            val line = buildString {
                                while (true) {
                                    val c = input.read()
                                    if (c == -1 || c == '\n'.code) break
                                    if (c != '\r'.code) append(c.toChar())
                                }
                            }
                            if (line.isEmpty()) break
                            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLen = line.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        val bodyBuf = ByteArray(contentLen)
                        var readSoFar = 0
                        while (readSoFar < contentLen) {
                            val n = input.read(bodyBuf, readSoFar, contentLen - readSoFar)
                            if (n <= 0) break
                            readSoFar += n
                        }
                        val postBody = String(bodyBuf, Charsets.UTF_8)
                        val path = reqLine.split(" ").getOrElse(1) { "/" }

                        val (code, ct, respBytes) = when {
                            path.startsWith("/api/search") -> Triple(
                                200,
                                "application/json",
                                """{"data":[{"id":"uuid-solo-leveling","name":"Solo Leveling","anilist_id":151807,"episode_count":12}],"pagination":{"total_pages":1}}""".toByteArray()
                            )
                            path == "/api/anime/uuid-solo-leveling" -> Triple(
                                200,
                                "application/json",
                                """{"series":{"uuid":"uuid-solo-leveling","anilist_id":151807,"name":"Solo Leveling"},"episodes":[{"id":"ep|uuid-1","episode_number":1,"title":"I'm Used to It","is_dual_audio":true}]}""".toByteArray()
                            )
                            path.startsWith("/stream/metadata/") -> Triple(
                                200,
                                "application/json",
                                """{"audioTracks":[{"index":0,"lang":"ja"},{"index":1,"lang":"en"}],"resolutions":[{"quality":"1080p"},{"quality":"720p"}],"servers":[{"name":"Pahenime Main","url":"https://srv.pahenime.com/1"}]}""".toByteArray()
                            )
                            path.startsWith("/stream/start/") -> {
                                val reqJson = JSONObject(postBody)
                                val chosenQ = reqJson.getString("quality")
                                val chosenAudio = reqJson.getInt("audioIndex")
                                val suffix = if (chosenQ == "1080p" && chosenAudio == 1) "master-dub-1080.png" else "master.png"
                                Triple(200, "application/json", """{"streamUrl":"$mockBase/cdn/$suffix"}""".toByteArray())
                            }
                            path == "/cdn/master-dub-1080.png" -> Triple(200, "image/png", wrappedManifest)
                            path == "/cdn/init.png" || path == "/cdn/seg1.png" -> Triple(200, "image/png", wrappedInit)
                            else -> Triple(404, "text/plain", "Not Found".toByteArray())
                        }

                        val out = ByteArrayOutputStream()
                        out.write("HTTP/1.1 $code OK\r\nContent-Type: $ct\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(respBytes)
                        s.getOutputStream().write(out.toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }
        acceptThread.isDaemon = true
        acceptThread.start()

        KPahenime.baseUrl = mockBase
        val (ok, _) = KPahenime.testConnection()
        // testConnection checks query=frieren; mock still returns data
        assertTrue(ok)

        val slug = KPahenime.findSlug("Solo Leveling")
        assertEquals("uuid-solo-leveling", slug)

        val episodes = KPahenime.getEpisodes(slug!!)
        assertEquals(1, episodes.size)
        assertEquals("I'm Used to It", episodes[0].title)

        val servers = KPahenime.getServers(episodes[0].id)
        val dub1080 = servers.firstOrNull { it.type == "dub" && it.name.contains("1080p") }
        assertNotNull(dub1080)

        val stream = KPahenime.getStream(dub1080!!.sourceId)
        assertNotNull(stream)
        assertTrue(stream!!.streamUrl.startsWith("http://127.0.0.1:"))

        val proxiedM3u8 = URL(stream.streamUrl).readText()
        assertTrue(proxiedM3u8.startsWith("#EXTM3U"))
        val initUrl = Regex("""URI="([^"]+)"""").find(proxiedM3u8)?.groupValues?.get(1)!!
        val unwrappedBytes = URL(initUrl).openStream().use { it.readBytes() }
        assertEquals(initBox.toList(), unwrappedBytes.toList())
    }
}
