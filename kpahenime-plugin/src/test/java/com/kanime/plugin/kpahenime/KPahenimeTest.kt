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
        KPahenime.clearCachesForTests()
        KPahenime.baseUrl = originalBaseUrl
    }

    @After
    fun tearDown() {
        KPahenime.baseUrl = originalBaseUrl
        KPahenime.clearCachesForTests()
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
                },
                {
                  "id": "uuid-live-schema",
                  "name": "Sousou no Frieren 2nd Season",
                  "english_title": "Frieren: Beyond Journey\u2019s End Season 2",
                  "cover_image": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx182255-butzrqd4I0aC.jpg",
                  "season_year": 2026,
                  "total_episodes": 10
                }
              ],
              "pagination": { "total_pages": 3 }
            }
        """.trimIndent()

        val (items, pages) = KPahenime.parseSearchResults(raw)
        assertEquals(3, pages)
        assertEquals(3, items.size)
        assertEquals("uuid-frieren", items[0].id)
        assertEquals(154587, items[0].anilistId)
        assertEquals(28, items[0].episodeCount)
        assertEquals(130003, items[1].anilistId)
        assertEquals(182255, items[2].anilistId)
        assertEquals(2026, items[2].year)
        assertEquals(10, items[2].episodeCount)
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
                        val reqHeaders = HashMap<String, String>()
                        while (true) {
                            val line = buildString {
                                while (true) {
                                    val c = input.read()
                                    if (c == -1 || c == '\n'.code) break
                                    if (c != '\r'.code) append(c.toChar())
                                }
                            }
                            if (line.isEmpty()) break
                            val colonIdx = line.indexOf(':')
                            if (colonIdx > 0) {
                                val hName = line.substring(0, colonIdx).trim().lowercase()
                                val hVal = line.substring(colonIdx + 1).trim()
                                reqHeaders[hName] = hVal
                                if (hName == "content-length") {
                                    contentLen = hVal.toIntOrNull() ?: 0
                                }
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
                        val parts = reqLine.split(" ")
                        val method = parts.getOrElse(0) { "GET" }
                        val path = parts.getOrElse(1) { "/" }

                        val (code, ct, respBytes) = when {
                            method == "POST" && path == "/api/catalog/find" -> {
                                val hasRequiredHeaders =
                                    reqHeaders["sec-fetch-site"] == "same-origin" &&
                                        reqHeaders["sec-fetch-mode"] == "cors" &&
                                        reqHeaders["sec-fetch-dest"] == "empty" &&
                                        reqHeaders["x-requested-with"] == "XMLHttpRequest"
                                if (!hasRequiredHeaders) {
                                    Triple(403, "application/json", """{"error":"Forbidden"}""".toByteArray())
                                } else {
                                    val q = runCatching { JSONObject(postBody).optString("q") }.getOrDefault("")
                                    val payload = if (q.contains("solo", ignoreCase = true) || q.contains("frieren", ignoreCase = true)) {
                                        """{"data":[{"id":"uuid-solo-leveling","name":"Solo Leveling","anilist_id":151807,"episode_count":12}],"pagination":{"total_pages":1}}"""
                                    } else {
                                        """{"data":[],"pagination":{"total_pages":0}}"""
                                    }
                                    Triple(200, "application/json", payload.toByteArray())
                                }
                            }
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

    @Test
    fun parseCatalogIndexHtml_extractsEntriesAndUnescapesEntities() {
        val html = """
            <div class="row">
              <a href="/anime?id=b2e4900d-1efb-40e8-b77f-a39c4fd0caf7" class="index-link" title="Black Clover Season 2">
                <span class="text-truncate" data-jp-name="Black Clover 2nd Season" data-en-name="Black Clover Season 2">Black Clover Season 2</span>
              </a>
              <a href="/anime?id=39b462f5-038e-44a6-af20-7bd0dc28d986" class="index-link" title="Frieren: Beyond Journey&#x27;s End">
                <span class="text-truncate" data-jp-name="Sousou no Frieren" data-en-name="Frieren: Beyond Journey&amp;#x27;s End">Frieren</span>
              </a>
              <a href="/anime?id=e4f214f2-04b0-4be5-a2a0-2023388a32ca" class="index-link" title="&quot;Eiyuu&quot; Kaitai">
                <span class="text-truncate" data-jp-name="&quot;Eiyuu&quot; Kaitai" data-en-name="&quot;Eiyuu&quot; Kaitai">&quot;Eiyuu&quot; Kaitai</span>
              </a>
            </div>
        """.trimIndent()

        val items = KPahenime.parseCatalogIndexHtml(html)
        assertEquals(3, items.size)
        assertEquals("b2e4900d-1efb-40e8-b77f-a39c4fd0caf7", items[0].id)
        assertEquals("Black Clover Season 2", items[0].englishTitle)
        assertEquals("Black Clover 2nd Season", items[0].romajiTitle)
        assertEquals("39b462f5-038e-44a6-af20-7bd0dc28d986", items[1].id)
        assertEquals("Sousou no Frieren", items[1].romajiTitle)
        assertEquals("\"Eiyuu\" Kaitai", items[2].englishTitle)

        // Ensure linear parser stays fast on full ~1.5 MB /list catalog HTML without regex backtracking
        val largeHtml = buildString(1_500_000) {
            repeat(3000) { idx ->
                append("""<div class="col-md-6"><a href="/anime?id=uuid-$idx" class="index-link" title="Sample Anime $idx"><span class="text-truncate" data-jp-name="Sample $idx" data-en-name="Sample Anime $idx">Sample Anime $idx</span></a></div>""")
            }
        }
        val t0 = System.currentTimeMillis()
        val largeItems = KPahenime.parseCatalogIndexHtml(largeHtml)
        val elapsedMs = System.currentTimeMillis() - t0
        assertEquals(3000, largeItems.size)
        assertTrue("Expected linear parse under 500ms, took ${elapsedMs}ms", elapsedMs < 500L)
    }

    @Test
    fun findSlug_fallsBackToListCatalogOnRateLimitAndTestConnectionHandles429Fallback() {
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        mockServer = ss
        val port = ss.localPort
        val mockBase = "http://127.0.0.1:$port"

        val findCalls = java.util.concurrent.atomic.AtomicInteger(0)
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
                        if (contentLen > 0) {
                            val buf = ByteArray(contentLen)
                            var r = 0
                            while (r < contentLen) {
                                val n = input.read(buf, r, contentLen - r)
                                if (n <= 0) break
                                r += n
                            }
                        }
                        val path = reqLine.split(" ").getOrElse(1) { "/" }
                        val (code, ct, body) = when {
                            path == "/api/catalog/find" -> {
                                findCalls.incrementAndGet()
                                Triple(429, "text/html", "<html>Access denied</html>".toByteArray())
                            }
                            path == "/api/anime?page=1" -> Triple(
                                200,
                                "application/json",
                                """{"data":[{"id":"uuid-bc2","name":"Black Clover 2nd Season"}],"pagination":{"total_pages":1}}""".toByteArray()
                            )
                            path == "/list" -> Triple(
                                200,
                                "text/html",
                                """<a href="/anime?id=uuid-bc2" title="Black Clover Season 2"><span data-jp-name="Black Clover 2nd Season" data-en-name="Black Clover Season 2">Black Clover Season 2</span></a>""".toByteArray()
                            )
                            path == "/api/anime/uuid-bc2" -> Triple(
                                200,
                                "application/json",
                                """{"series":{"uuid":"uuid-bc2","name":"Black Clover 2nd Season"},"episodes":[{"id":"ep-1","episode_number":"1"}]}""".toByteArray()
                            )
                            else -> Triple(404, "text/plain", "Not Found".toByteArray())
                        }
                        val out = ByteArrayOutputStream()
                        out.write("HTTP/1.1 $code Status\r\nContent-Type: $ct\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(body)
                        s.getOutputStream().write(out.toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }
        acceptThread.isDaemon = true
        acceptThread.start()

        KPahenime.baseUrl = mockBase
        val slug = KPahenime.findSlug("Black Clover Season 2")
        assertEquals("uuid-bc2", slug)
        assertEquals(1, findCalls.get())

        val (ok, _) = KPahenime.testConnection()
        assertTrue(ok)
        assertEquals(1, findCalls.get())
    }

    @Test
    fun buildServerList_defaultsSubToAudioIndexZeroWhenAudioTracksEmpty() {
        val metadataJson = """
            {
              "resolutions": [
                { "quality": "1080p", "size": "271397099" },
                { "quality": "720p", "size": "148706111" }
              ],
              "audioTracks": [],
              "servers": [
                { "name": "Server 1", "url": "https://black-box-1.iloveuwu.top" },
                { "name": "Server 2", "url": "https://black-box-2.enhancedmode.top" }
              ]
            }
        """.trimIndent()

        val meta = KPahenime.parseStreamMetadata(metadataJson)
        assertNotNull(meta)
        val servers = KPahenime.buildServerList("ep-sub-only", isDualAudio = false, metadata = meta!!)
        assertEquals(4, servers.size)
        assertTrue(servers.all { it.type == "sub" })
        assertTrue(servers[0].sourceId.startsWith("pahenime|ep-sub-only|sub|0|1080p|"))
        assertEquals("Server 1 (1080p)", servers[0].name)
    }
}
