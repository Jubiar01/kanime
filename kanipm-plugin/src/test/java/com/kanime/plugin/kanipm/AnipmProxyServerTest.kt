package com.kanime.plugin.kanipm

import com.kanime.plugin.kanipm.proxy.AnipmProxyServer
import com.kanime.plugin.kanipm.proxy.ProxyFetcher
import com.kanime.plugin.kanipm.proxy.ProxyUpstreamResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

class AnipmProxyServerTest {

    @After
    fun tearDown() {
        AnipmProxyServer.clearForTests()
    }

    @Test
    fun proxiesMasterChildSegmentsSubtitlesAndBetaAudioDefaults() {
        val recordedHeaders = HashMap<String, Map<String, String>>()

        val masterM3u8 = """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",DEFAULT=YES,AUTOSELECT=YES,URI="audio-eng/index.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Japanese",LANGUAGE="ja",DEFAULT=NO,AUTOSELECT=YES,URI="audio-jpn/index.m3u8"
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",LANGUAGE="en",DEFAULT=YES,URI="sub-eng/index.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080,AUDIO="aud",SUBTITLES="subs"
            video-1080p/index.m3u8
        """.trimIndent()

        val childM3u8 = """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-MAP:URI="https://cdn.example/init.gif"
            #EXTINF:4.0,
            https://cdn.example/seg1.ts
        """.trimIndent()

        val subtitleVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello world\n"
        val segBytes = "SEGMENT_PAYLOAD_0123456789".toByteArray()

        AnipmProxyServer.fetcher = ProxyFetcher { url, headers ->
            recordedHeaders[url] = headers
            when (url) {
                "https://cdn.example/hls/master.m3u8" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                    body = ByteArrayInputStream(("\uFEFF$masterM3u8").toByteArray()),
                    closer = {}
                )
                "https://cdn.example/hls/video-1080p/index.m3u8" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                    body = ByteArrayInputStream(childM3u8.toByteArray()),
                    closer = {}
                )
                "https://cdn.example/sub/obj123" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "text/vtt"),
                    body = ByteArrayInputStream(subtitleVtt.toByteArray()),
                    closer = {}
                )
                "https://cdn.example/seg1.ts" -> {
                    val range = headers["Range"]
                    val slice = if (range == "bytes=0-6") segBytes.copyOfRange(0, 7) else segBytes
                    val code = if (range != null) 206 else 200
                    val respHeaders = mutableMapOf(
                        "content-type" to "video/mp2t",
                        "content-length" to slice.size.toString()
                    )
                    if (range == "bytes=0-6") {
                        respHeaders["content-range"] = "bytes 0-6/${segBytes.size}"
                    }
                    ProxyUpstreamResponse(
                        code = code,
                        message = if (code == 206) "Partial Content" else "OK",
                        headers = respHeaders,
                        body = ByteArrayInputStream(slice),
                        closer = {}
                    )
                }
                else -> ProxyUpstreamResponse(404, "Not Found", emptyMap(), null) {}
            }
        }

        val proxiedMasterUrl = AnipmProxyServer.registerManifest(
            url = "https://cdn.example/hls/master.m3u8",
            referer = "https://embed.settlar.io/",
            betaAudio = "sub"
        )
        val proxiedSubUrl = AnipmProxyServer.registerSubtitle(
            url = "https://cdn.example/sub/obj123",
            referer = "https://embed.settlar.io/",
            ext = "vtt"
        )

        assertTrue(proxiedMasterUrl.endsWith(".m3u8"))
        assertTrue(proxiedSubUrl.endsWith(".vtt"))

        val masterBody = URL(proxiedMasterUrl).readText()
        // Japanese audio becomes DEFAULT=YES when betaAudio="sub", English becomes DEFAULT=NO
        assertTrue(masterBody.contains("""LANGUAGE="ja",DEFAULT=YES,AUTOSELECT=YES"""))
        assertTrue(masterBody.contains("""LANGUAGE="en",DEFAULT=NO,AUTOSELECT=YES"""))

        val childProxyUrl = masterBody.lines().last { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(childProxyUrl.startsWith("http://127.0.0.1:"))
        assertTrue(childProxyUrl.endsWith(".m3u8"))

        val childBody = URL(childProxyUrl).readText()
        assertFalse(childBody.contains("https://cdn.example/seg1.ts"))
        val segProxyUrl = childBody.lines().last { it.isNotBlank() && !it.startsWith("#") }
        assertTrue(segProxyUrl.contains("/seg/"))

        val conn = (URL(segProxyUrl).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Range", "bytes=0-6")
        }
        assertEquals(206, conn.responseCode)
        assertEquals("SEGMENT", conn.inputStream.readBytes().decodeToString())
        conn.disconnect()

        assertEquals(subtitleVtt, URL(proxiedSubUrl).readText())
        assertEquals("https://embed.settlar.io/", recordedHeaders["https://cdn.example/sub/obj123"]?.get("Referer"))
        assertEquals("https://embed.settlar.io", recordedHeaders["https://cdn.example/sub/obj123"]?.get("Origin"))

        // Unknown ID must return 404 (prevents open proxy SSRF)
        val port = URL(proxiedMasterUrl).port
        val badConn = URL("http://127.0.0.1:$port/m/nonexistent.m3u8").openConnection() as HttpURLConnection
        assertEquals(404, badConn.responseCode)
        badConn.disconnect()
    }

    @Test
    fun proxyPreserves1440pAnd2160pVariantsAndExtXMap() {
        val uhdMaster = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=3500000,RESOLUTION=1920x1080
            1080p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=6500000,RESOLUTION=2560x1440
            1440p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=12000000,RESOLUTION=3840x2160
            2160p/index.m3u8
        """.trimIndent()
        val child2160 = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            seg_0001.m4s
        """.trimIndent()

        AnipmProxyServer.clearForTests()
        AnipmProxyServer.fetcher = ProxyFetcher { url, _ ->
            when (url) {
                "https://cdn.example/uhd/master.m3u8" -> ProxyUpstreamResponse(200, "OK", emptyMap(), uhdMaster.byteInputStream()) {}
                "https://cdn.example/uhd/2160p/index.m3u8" -> ProxyUpstreamResponse(200, "OK", emptyMap(), child2160.byteInputStream()) {}
                else -> ProxyUpstreamResponse(404, "Not Found", emptyMap(), null) {}
            }
        }

        val proxiedMasterUrl = AnipmProxyServer.registerManifest(
            url = "https://cdn.example/uhd/master.m3u8",
            referer = "https://embed.settlar.io/"
        )
        val body = URL(proxiedMasterUrl).readText()
        assertTrue(body.contains("RESOLUTION=1920x1080"))
        assertTrue(body.contains("RESOLUTION=2560x1440"))
        assertTrue(body.contains("RESOLUTION=3840x2160"))

        val childUrls = body.lines().filter { it.startsWith("http://127.0.0.1:") }
        assertEquals(3, childUrls.size)
        val proxied2160Body = URL(childUrls[2]).readText()
        assertTrue(proxied2160Body.contains("#EXT-X-MAP:URI=\"http://127.0.0.1:"))
        assertTrue(proxied2160Body.contains("/seg/"))
    }

    @Test
    fun loadingThousandsOf1080pAndAudioSegmentsNeverEvicts2160pManifest() {
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a1",NAME="Japanese",LANGUAGE="jpn",DEFAULT=YES,URI="https://cdn.example/movie/audio.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=46788151,RESOLUTION=3840x2160,AUDIO="a1"
            https://cdn.example/movie/2160p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=19085477,RESOLUTION=1920x1080,AUDIO="a1"
            https://cdn.example/movie/1080p.m3u8
        """.trimIndent()

        fun buildChildPlaylist(prefix: String, count: Int): String = buildString {
            appendLine("#EXTM3U")
            for (i in 0 until count) {
                appendLine("#EXTINF:4.0,")
                appendLine("https://cdn.example/movie/${prefix}_seg_$i.ts")
            }
            appendLine("#EXT-X-ENDLIST")
        }

        val audioChild = buildChildPlaylist("aud", 1600)
        val child1080 = buildChildPlaylist("1080", 1600)
        val child2160 = buildChildPlaylist("2160", 1600)

        AnipmProxyServer.clearForTests()
        AnipmProxyServer.fetcher = ProxyFetcher { url, _ ->
            when {
                url == "https://cdn.example/movie/master.m3u8" -> ProxyUpstreamResponse(200, "OK", emptyMap(), master.byteInputStream()) {}
                url == "https://cdn.example/movie/audio.m3u8" -> ProxyUpstreamResponse(200, "OK", emptyMap(), audioChild.byteInputStream()) {}
                url == "https://cdn.example/movie/1080p.m3u8" -> ProxyUpstreamResponse(200, "OK", emptyMap(), child1080.byteInputStream()) {}
                url == "https://cdn.example/movie/2160p.m3u8" -> ProxyUpstreamResponse(200, "OK", emptyMap(), child2160.byteInputStream()) {}
                url.contains("2160_seg_") -> ProxyUpstreamResponse(200, "OK", mapOf("content-type" to "video/mp2t"), "UHD_SEG".byteInputStream()) {}
                else -> ProxyUpstreamResponse(404, "Not Found", emptyMap(), null) {}
            }
        }

        val proxiedMaster = AnipmProxyServer.registerManifest("https://cdn.example/movie/master.m3u8", "https://embed.settlar.io/")
        val masterBody = URL(proxiedMaster).readText()
        val audioProxyUrl = Regex("""URI="(http://127\.0\.0\.1:[^"]+)"""").find(masterBody)!!.groupValues[1]
        val variantProxyUrls = masterBody.lines().filter { it.startsWith("http://127.0.0.1:") }
        assertEquals(2, variantProxyUrls.size)

        // Simulate startup: player loads 1,600 audio segments + 1,600 1080p segments (> 3,200 total entries)
        URL(audioProxyUrl).readText()
        URL(variantProxyUrls[1]).readText()

        // Switching to 2160p later MUST still fetch both the 2160p manifest and its segments with 200 OK
        val uhdBody = URL(variantProxyUrls[0]).readText()
        val uhdSegUrl = uhdBody.lines().first { it.startsWith("http://127.0.0.1:") && it.contains("/seg/") }
        assertEquals("UHD_SEG", URL(uhdSegUrl).readText())
    }
}
