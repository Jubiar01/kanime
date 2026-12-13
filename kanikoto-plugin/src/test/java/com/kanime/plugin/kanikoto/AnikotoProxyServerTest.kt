package com.kanime.plugin.kanikoto

import com.kanime.plugin.kanikoto.proxy.AnikotoProxyServer
import com.kanime.plugin.kanikoto.proxy.AnikotoProxyFetcher
import com.kanime.plugin.kanikoto.proxy.AnikotoStreamCrypto
import com.kanime.plugin.kanikoto.proxy.AnikotoUpstreamResponse
import com.kanime.plugin.kanikoto.proxy.AnikotoEmbedHelper
import com.kanime.plugin.kanikoto.proxy.VidstreamMirror
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class AnikotoProxyServerTest {

    @Before
    fun setUp() {
        AnikotoProxyServer.clearRegistryForTest()
        AnikotoProxyServer.fetcher = null
        AnikotoProxyServer.retryBackoffMs = 0L
    }

    private fun fakeTsPayload(packets: Int = 6): ByteArray {
        val out = ByteArray(packets * 188)
        for (p in 0 until packets) {
            val base = p * 188
            out[base] = 0x47
            out[base + 1] = 0x40
            out[base + 2] = 0x00
            out[base + 3] = (0x10 + (p and 0x0F)).toByte()
        }
        return out
    }

    private fun encryptAesCbcB64(plain: String, keyStr: String, ivStr: String): String {
        val keyBytes = ByteArray(32).apply {
            val src = keyStr.toByteArray(Charsets.UTF_8)
            System.arraycopy(src, 0, this, 0, minOf(src.size, 32))
        }
        val ivBytes = ByteArray(16).apply {
            val src = ivStr.toByteArray(Charsets.UTF_8)
            System.arraycopy(src, 0, this, 0, minOf(src.size, 16))
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        return AnikotoStreamCrypto.encodeBase64UrlNoPad(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun strips252BytePngHeaderAndNormalizesDisguisedTsSegments() {
        val realTs = fakeTsPayload(6)
        val fakePngPrefix = ByteArray(252) { i ->
            when (i) {
                0 -> 0x89.toByte()
                1 -> 'P'.code.toByte()
                2 -> 'N'.code.toByte()
                3 -> 'G'.code.toByte()
                else -> (i and 0x7F).toByte()
            }
        }
        val disguisedBytes = fakePngPrefix + realTs
        val seenHeaders = ConcurrentHashMap<String, Map<String, String>>()

        AnikotoProxyServer.fetcher = { url, headers ->
            seenHeaders[url] = headers
            when (url) {
                "https://megap.shiora.top/1/master.m3u8" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                    body = ByteArrayInputStream(
                        "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080\nindex-f1.m3u8\n"
                            .toByteArray(Charsets.UTF_8)
                    )
                )
                "https://megap.shiora.top/1/index-f1.m3u8" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                    body = ByteArrayInputStream(
                        """
                        #EXTM3U
                        #EXT-X-VERSION:3
                        #EXTINF:4.0,
                        https://p16-ad-site-sign-sg.tiktokcdn.com/seg-000.image?x-signature=ab%2Bcd%3D
                        #EXTINF:4.0,
                        https://9fa76.hypernest.fit/seg-001.html
                        #EXT-X-ENDLIST
                        """.trimIndent().toByteArray(Charsets.UTF_8)
                    )
                )
                "https://p16-ad-site-sign-sg.tiktokcdn.com/seg-000.image?x-signature=ab%2Bcd%3D" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf(
                        "content-type" to "image/png",
                        "content-length" to disguisedBytes.size.toString()
                    ),
                    body = ByteArrayInputStream(disguisedBytes)
                )
                "https://9fa76.hypernest.fit/seg-001.html" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf(
                        "content-type" to "text/html",
                        "content-length" to realTs.size.toString()
                    ),
                    body = ByteArrayInputStream(realTs)
                )
                else -> AnikotoUpstreamResponse(404, emptyMap(), null)
            }
        }

        val masterProxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = "https://megap.shiora.top/1/master.m3u8",
            referer = "https://megaplay.buzz/"
        )
        val masterBody = URL(masterProxyUrl).openStream().bufferedReader().use { it.readText() }
        val childUrl = masterBody.lines().first { it.startsWith("http://127.0.0.1") }

        val childBody = URL(childUrl).openStream().bufferedReader().use { it.readText() }
        val segUrls = childBody.lines().filter { it.startsWith("http://127.0.0.1") }
        assertEquals(2, segUrls.size)
        assertTrue(segUrls.all { it.endsWith(".ts") })

        // First segment (252-byte PNG prefix) must arrive cleanly stripped and typed video/mp2t
        val conn0 = URL(segUrls[0]).openConnection() as HttpURLConnection
        assertEquals(200, conn0.responseCode)
        assertEquals("video/mp2t", conn0.contentType)
        val seg0Bytes = conn0.inputStream.use { it.readBytes() }
        assertArrayEquals(realTs, seg0Bytes)
        assertEquals("https://megaplay.buzz/", seenHeaders["https://p16-ad-site-sign-sg.tiktokcdn.com/seg-000.image?x-signature=ab%2Bcd%3D"]?.get("Referer"))
        assertEquals("https://megaplay.buzz", seenHeaders["https://p16-ad-site-sign-sg.tiktokcdn.com/seg-000.image?x-signature=ab%2Bcd%3D"]?.get("Origin"))

        // Second segment (.html disguise) must also arrive as video/mp2t
        val conn1 = URL(segUrls[1]).openConnection() as HttpURLConnection
        assertEquals(200, conn1.responseCode)
        assertEquals("video/mp2t", conn1.contentType)
        assertArrayEquals(realTs, conn1.inputStream.use { it.readBytes() })
    }

    @Test
    fun decryptsEncryptedSegmentTokensAndRejectsHtmlErrorPages() {
        val key = "TestEncKey123456"
        val iv = "TestEncIv1234567"
        val realSegUrl = "https://cdn.example.org/real/seg-1.jpg"
        val token = encryptAesCbcB64(realSegUrl, key, iv)
        val realTs = fakeTsPayload(4)

        AnikotoProxyServer.fetcher = { url, _ ->
            when (url) {
                "https://cdn.example.org/videojs/index.m3u8" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf("content-type" to "application/vnd.apple.mpegurl"),
                    body = ByteArrayInputStream(
                        "#EXTM3U\n#EXT-X-VERSION:3\n#EXTINF:4.0,\nhttps://megaplay.buzz/segment/$token\n#EXTINF:4.0,\nhttps://cdn.example.org/html-err.png\n"
                            .toByteArray(Charsets.UTF_8)
                    )
                )
                realSegUrl -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf("content-type" to "image/jpeg"),
                    body = ByteArrayInputStream(realTs)
                )
                "https://cdn.example.org/html-err.png" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = mapOf("content-type" to "text/html"),
                    body = ByteArrayInputStream("<!DOCTYPE html><html>Blocked</html>".toByteArray(Charsets.UTF_8))
                )
                else -> AnikotoUpstreamResponse(404, emptyMap(), null)
            }
        }

        val proxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = "https://cdn.example.org/videojs/index.m3u8",
            referer = "https://megaplay.buzz/",
            encKey = key,
            encIv = iv
        )
        val playlist = URL(proxyUrl).openStream().bufferedReader().use { it.readText() }
        assertFalse(playlist.contains("/segment/"))
        val segUrls = playlist.lines().filter { it.startsWith("http://127.0.0.1") }
        assertEquals(2, segUrls.size)

        val seg0Conn = URL(segUrls[0]).openConnection() as HttpURLConnection
        assertEquals(200, seg0Conn.responseCode)
        assertArrayEquals(realTs, seg0Conn.inputStream.use { it.readBytes() })

        // Upstream HTML masquerading as HTTP 200 segment must return 502 instead of corrupting ExoPlayer container parser
        val errConn = URL(segUrls[1]).openConnection() as HttpURLConnection
        assertEquals(502, errConn.responseCode)
    }

    @Test
    fun retriesFallbackHostWithoutDoubleEncodingQueryParamsAndIsolatesQueues() {
        val realTs = fakeTsPayload(3)
        val signedPath = "/anime/hash/seg-0.png?x-signature=a%2Bb%3D%3D"
        val primarySeg = "https://broken-cdn.example$signedPath"
        val fallbackSeg = "https://xdw5v.qeltrix.top$signedPath"
        val requestedUrls = mutableListOf<String>()

        AnikotoProxyServer.fetcher = { url, _ ->
            requestedUrls.add(url)
            when (url) {
                "https://broken-cdn.example/master.m3u8" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = emptyMap(),
                    body = ByteArrayInputStream(
                        buildString {
                            append("#EXTM3U\n")
                            for (i in 1..600) {
                                append("#EXTINF:4.0,\n")
                                append(primarySeg)
                                if (i > 1) append("&i=$i")
                                append('\n')
                            }
                        }.toByteArray(Charsets.UTF_8)
                    )
                )
                primarySeg -> AnikotoUpstreamResponse(403, emptyMap(), null)
                fallbackSeg -> AnikotoUpstreamResponse(200, mapOf("content-type" to "image/png"), ByteArrayInputStream(realTs))
                else -> AnikotoUpstreamResponse(404, emptyMap(), null)
            }
        }

        val proxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = "https://broken-cdn.example/master.m3u8",
            referer = "https://megaplay.buzz/",
            fallbackHost = "xdw5v.qeltrix.top"
        )
        val playlist = URL(proxyUrl).openStream().bufferedReader().use { it.readText() }
        val firstSeg = playlist.lines().first { it.startsWith("http://127.0.0.1") }

        val segConn = URL(firstSeg).openConnection() as HttpURLConnection
        assertEquals(200, segConn.responseCode)
        assertArrayEquals(realTs, segConn.inputStream.use { it.readBytes() })
        assertTrue(requestedUrls.contains(fallbackSeg))
        assertFalse(requestedUrls.any { it.contains("%252B") })

        // Manifest entry itself must still return 200 after 600+ segments were registered
        val mConn = URL(proxyUrl).openConnection() as HttpURLConnection
        assertEquals(200, mConn.responseCode)
    }

    @Test
    fun retriesTransientPrimaryConnectionResetBeforeTouchingDeadFallbackHost() {
        val realTs = fakeTsPayload(4)
        val primarySeg = "https://g7uj2.mistyhorizon.world/anime/hash/seg-477.webp"
        val fallbackHost = "xdw5v.qeltrix.top"
        val attempts = AtomicInteger(0)
        val retryConnectionHeaders = mutableListOf<String?>()
        val fallbackCalls = AtomicInteger(0)

        AnikotoProxyServer.fetcher = { url, headers ->
            when {
                url == "https://g7uj2.mistyhorizon.world/anime/hash/master.m3u8" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = emptyMap(),
                    body = ByteArrayInputStream("#EXTM3U\n#EXTINF:4.0,\n$primarySeg\n".toByteArray(Charsets.UTF_8))
                )
                url == primarySeg -> {
                    val callIdx = attempts.incrementAndGet()
                    retryConnectionHeaders.add(headers["Connection"])
                    when (callIdx) {
                        1 -> throw SocketException("Connection reset")
                        2 -> AnikotoUpstreamResponse(
                            code = 200,
                            headers = mapOf("content-type" to "image/webp"),
                            // Simulate a mid-prefix Connection reset right after 200 headers
                            body = object : InputStream() {
                                override fun read(): Int = throw SocketException("Connection reset")
                            }
                        )
                        else -> AnikotoUpstreamResponse(
                            code = 200,
                            headers = mapOf("content-type" to "image/webp"),
                            body = ByteArrayInputStream(realTs)
                        )
                    }
                }
                url.contains(fallbackHost) -> {
                    fallbackCalls.incrementAndGet()
                    throw UnknownHostException("Unable to resolve host \"$fallbackHost\"")
                }
                else -> AnikotoUpstreamResponse(404, emptyMap(), null)
            }
        }

        val proxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = "https://g7uj2.mistyhorizon.world/anime/hash/master.m3u8",
            referer = "https://megaplay.buzz/",
            fallbackHost = fallbackHost
        )
        val playlist = URL(proxyUrl).openStream().bufferedReader().use { it.readText() }
        val segUrl = playlist.lines().first { it.startsWith("http://127.0.0.1") }

        val conn = URL(segUrl).openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        assertArrayEquals(realTs, conn.inputStream.use { it.readBytes() })
        assertEquals(3, attempts.get())
        assertEquals("close", retryConnectionHeaders[1])
        assertEquals(0, fallbackCalls.get())
    }

    @Test
    fun cachesDeadDnsFallbackHostSoUnresolvableHostIsNotRetriedRepeatedly() {
        val seg1 = "https://origin-a.example/seg-1.webp"
        val seg2 = "https://origin-a.example/seg-2.webp"
        val deadFallback = "xdw5v.qeltrix.top"
        val fallbackAttempts = AtomicInteger(0)

        AnikotoProxyServer.fetcher = { url, _ ->
            when {
                url == "https://origin-a.example/master.m3u8" -> AnikotoUpstreamResponse(
                    code = 200,
                    headers = emptyMap(),
                    body = ByteArrayInputStream("#EXTM3U\n#EXTINF:4.0,\n$seg1\n#EXTINF:4.0,\n$seg2\n".toByteArray(Charsets.UTF_8))
                )
                url.startsWith("https://$deadFallback/") -> {
                    fallbackAttempts.incrementAndGet()
                    throw UnknownHostException("Unable to resolve host \"$deadFallback\"")
                }
                url == seg1 || url == seg2 -> throw IOException("Connection reset")
                else -> AnikotoUpstreamResponse(404, emptyMap(), null)
            }
        }

        val proxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = "https://origin-a.example/master.m3u8",
            referer = "https://megaplay.buzz/",
            fallbackHost = deadFallback
        )
        val playlist = URL(proxyUrl).openStream().bufferedReader().use { it.readText() }
        val segUrls = playlist.lines().filter { it.startsWith("http://127.0.0.1") }
        assertEquals(2, segUrls.size)

        assertEquals(502, (URL(segUrls[0]).openConnection() as HttpURLConnection).responseCode)
        assertEquals(502, (URL(segUrls[1]).openConnection() as HttpURLConnection).responseCode)
        // First failure caches dead DNS; second segment must skip dialing dead fallback host
        assertEquals(1, fallbackAttempts.get())
    }

    @Test
    fun retriesDeniedSegmentWithoutOriginHeaderAndRemembersTheWinningVariant() {
        val realTs = fakeTsPayload(3)
        val seg = "https://cdn.example/a/seg-0.ts"
        val seen = mutableListOf<Map<String, String>>()

        AnikotoProxyServer.fetcher = { url, headers ->
            when (url) {
                "https://cdn.example/master.m3u8" -> AnikotoUpstreamResponse(
                    200, emptyMap(), ByteArrayInputStream("#EXTM3U\n#EXTINF:4.0,\n$seg\n".toByteArray())
                )
                seg -> {
                    seen.add(headers)
                    if (headers.containsKey("Origin")) {
                        AnikotoUpstreamResponse(403, emptyMap(), null)
                    } else {
                        AnikotoUpstreamResponse(200, mapOf("content-type" to "video/mp2t"), ByteArrayInputStream(realTs))
                    }
                }
                else -> AnikotoUpstreamResponse(404, emptyMap(), null)
            }
        }

        val proxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = "https://cdn.example/master.m3u8",
            referer = "https://vid.example/"
        )
        val playlist = URL(proxyUrl).openStream().bufferedReader().use { it.readText() }
        val firstSeg = playlist.lines().first { it.startsWith("http://127.0.0.1") }

        val conn = URL(firstSeg).openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        assertArrayEquals(realTs, conn.inputStream.use { it.readBytes() })
        assertTrue(seen.first().containsKey("Origin"))
        assertFalse(seen.last().containsKey("Origin"))

        seen.clear()
        val again = URL(firstSeg).openConnection() as HttpURLConnection
        assertEquals(200, again.responseCode)
        again.inputStream.use { it.readBytes() }
        assertEquals(1, seen.size)
        assertFalse(seen.first().containsKey("Origin"))
    }

    @Test
    fun vidstreamRecoversDeniedSegmentsFromMatchingAlternatePlaylist() {
        val primary = "https://video.example/anime/show/sub"
        val mirror = "https://backup.example/anime/show/sub"
        val media = "https://media.example/anime/show/sub"
        val api = "https://megaplay.buzz/stream/getSources?id=50512"
        val requested = mutableListOf<String>()
        val ts = fakeTsPayload()
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1234\nindex-f1-v1-a1.m3u8"
        fun response(text: String) = AnikotoUpstreamResponse(200, emptyMap(), text.byteInputStream())
        AnikotoProxyServer.fetcher = { url, _ ->
            requested.add(url)
            when (url) {
                "$primary/master.m3u8" -> response(master)
                "$primary/index-f1-v1-a1.m3u8" -> response(
                    "#EXTM3U\n#EXTINF:3,\n$primary/seg-6-f1-v1-a1.txt?mod=1\n#EXTINF:4,\n$primary/seg-33-f1-v1-a1.html?mod=1"
                )
                "$media/seg-6-f1-v1-a1.png?mod=2", "$media/seg-33-f1-v1-a1.png?mod=2" ->
                    AnikotoUpstreamResponse(200, emptyMap(), ByteArrayInputStream(ts))
                else -> AnikotoUpstreamResponse(403, emptyMap(), null)
            }
        }
        val stream = AnikotoEmbedHelper.resolveMegaplayStream(
            "https://megaplay.buzz/stream/s-2/81508/sub", "megaplay.buzz",
            "<title>File 50512 - MegaPlay</title>", "https://megaplay.buzz/", "Vidstream-1",
            httpGet = { url, _, _ ->
                requested.add(url)
                when (url) {
                    api -> """{"sources":{"file":"$primary/master.m3u8"}}"""
                    "$api&s=bcdn" -> """{"sources":{"file":"$mirror/master.m3u8"}}"""
                    "$mirror/master.m3u8" -> master
                    "$mirror/index-f1-v1-a1.m3u8" ->
                        "#EXTM3U\n$media/seg-33-f1-v1-a1.png?mod=2\n$media/seg-6-f1-v1-a1.png?mod=2"
                    else -> ""
                }
            },
            selectBestSourceFile = KAnikoto::selectBestSourceFile,
            extractSubtitlesFromTracks = KAnikoto::extractSubtitlesFromTracks
        )
        fun children(url: String) = URL(url).readText().lines().filter { it.startsWith("http://127.") }
        val segments = children(children(stream.m3u8!!).single())
        assertEquals(2, segments.size)
        assertFalse(requested.contains("$api&s=bcdn"))
        segments.forEach { assertArrayEquals(ts, URL(it).readBytes()) }
        assertEquals(1, requested.count { it == "$api&s=bcdn" })
        assertTrue(requested.contains("$primary/seg-6-f1-v1-a1.txt?mod=1"))
        assertFalse(requested.contains("$primary/seg-33-f1-v1-a1.html?mod=1"))
        assertTrue(requested.contains("$media/seg-33-f1-v1-a1.png?mod=2"))
    }

    @Test
    fun mirrorRejectsOtherAudioAndVideoTracks() {
        val master = "https://primary.example/anime/show/sub/master.m3u8"
        val segment = "https://media.example/anime/show/sub/seg-6-f1-v1-a1.txt"
        val wrongAudio = VidstreamMirror(master, { "https://backup.example/anime/show/dub/master.m3u8" }) {
            error("Should reject mismatched audio before loading the playlist")
        }
        assertEquals(null, wrongAudio.find(segment, cachedOnly = false))
        val wrongQuality = VidstreamMirror(master, { master }) { "#EXTM3U\nindex-f2-v1-a1.m3u8" }
        assertEquals(null, wrongQuality.find(segment, cachedOnly = false))
    }

    @Test
    fun signsSegmentRequestsWithFreshCdnTokenWhenSecretIsKnown() {
        val realTs = fakeTsPayload(3)
        val hex1 = "ce4df13cd96cf335886df9264806e472"
        val hex2 = "3e65bcfdbc96a6be7f1bfde2296eee87"
        val seg = "https://cdn.example/anime/$hex1/$hex2/seg-0.txt"
        val master = "https://cdn.example/anime/$hex1/$hex2/master.m3u8"
        val requested = mutableListOf<String>()

        AnikotoProxyServer.fetcher = AnikotoProxyFetcher { url, _ ->
            requested.add(url)
            val hasToken = url.contains("token=")
            when {
                url.startsWith(master) && hasToken -> AnikotoUpstreamResponse(
                    200, emptyMap(), ByteArrayInputStream("#EXTM3U\n#EXTINF:4.0,\n$seg\n".toByteArray())
                )
                url.startsWith(seg) && hasToken -> AnikotoUpstreamResponse(
                    200, mapOf("content-type" to "video/mp2t"), ByteArrayInputStream(realTs)
                )
                else -> AnikotoUpstreamResponse(403, emptyMap(), null)
            }
        }

        val proxyUrl = AnikotoProxyServer.registerMasterPlaylist(
            masterUrl = master,
            referer = "https://vid.example/",
            cdnTokenSecrets = listOf("secret-one")
        )
        val playlist = URL(proxyUrl).openStream().bufferedReader().use { it.readText() }
        val firstSeg = playlist.lines().first { it.startsWith("http://127.0.0.1") }
        val conn = URL(firstSeg).openConnection() as HttpURLConnection
        assertEquals(200, conn.responseCode)
        assertArrayEquals(realTs, conn.inputStream.use { it.readBytes() })
        assertTrue(requested.any { it.startsWith(seg) && it.contains("token=") })
    }
}
