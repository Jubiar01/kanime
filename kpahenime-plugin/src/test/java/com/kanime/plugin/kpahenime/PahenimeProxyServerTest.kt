package com.kanime.plugin.kpahenime

import com.kanime.plugin.kpahenime.proxy.PahenimeProxyServer
import com.kanime.plugin.kpahenime.proxy.ProxyUpstreamResponse
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class PahenimeProxyServerTest {

    @Before
    fun setUp() {
        PahenimeProxyServer.clearForTests()
        PahenimeProxyServer.fetcher = null
        PahenimeProxyServer.retryBackoffMs = 0L
    }

    private fun buildMp4Box(type: String, payloadSize: Int): ByteArray {
        val totalSize = 8 + payloadSize
        val out = ByteArray(totalSize)
        out[0] = ((totalSize ushr 24) and 0xFF).toByte()
        out[1] = ((totalSize ushr 16) and 0xFF).toByte()
        out[2] = ((totalSize ushr 8) and 0xFF).toByte()
        out[3] = (totalSize and 0xFF).toByte()
        val tag = type.toByteArray(Charsets.US_ASCII)
        System.arraycopy(tag, 0, out, 4, 4)
        for (i in 8 until totalSize) out[i] = (i and 0x7F).toByte()
        return out
    }

    private fun buildFakePngPrefix(len: Int): ByteArray = ByteArray(len) { i ->
        when (i) {
            0 -> 0x89.toByte()
            1 -> 'P'.code.toByte()
            2 -> 'N'.code.toByte()
            3 -> 'G'.code.toByte()
            else -> ((i * 7) and 0x7F).toByte()
        }
    }

    @Test
    fun unwrapsImageWrappedManifestAndFmp4InitAndMediaSegments() {
        val pngHeader = buildFakePngPrefix(128)
        val realInit = buildMp4Box("ftyp", 24) + buildMp4Box("moov", 32)
        val wrappedInit = pngHeader + realInit
        val realSeg = buildMp4Box("moof", 16) + buildMp4Box("mdat", 48)
        val wrappedSeg = pngHeader + realSeg
        val manifestBody = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-MAP:URI="init.png"
            #EXTINF:4.0,
            seg-001.png
            #EXT-X-ENDLIST
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val wrappedManifest = buildFakePngPrefix(64) + manifestBody

        val seenHeaders = ConcurrentHashMap<String, Map<String, String>>()
        PahenimeProxyServer.fetcher = { url, headers ->
            seenHeaders[url] = headers
            when (url) {
                "https://cdn.pahenime.com/v/master.png" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "image/png"),
                    body = ByteArrayInputStream(wrappedManifest),
                    closer = {}
                )
                "https://cdn.pahenime.com/v/init.png" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "image/png", "content-length" to wrappedInit.size.toString()),
                    body = ByteArrayInputStream(wrappedInit),
                    closer = {}
                )
                "https://cdn.pahenime.com/v/seg-001.png" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "image/png", "content-length" to wrappedSeg.size.toString()),
                    body = ByteArrayInputStream(wrappedSeg),
                    closer = {}
                )
                else -> ProxyUpstreamResponse(404, "Not Found", emptyMap(), null, {})
            }
        }

        val proxyMaster = PahenimeProxyServer.registerManifest(
            url = "https://cdn.pahenime.com/v/master.png",
            referer = "https://pahenime.com/player?id=ep-1"
        )
        val rewritten = URL(proxyMaster).openStream().bufferedReader().use { it.readText() }
        assertTrue(rewritten.startsWith("#EXTM3U"))

        val initProxy = Regex("""URI="([^"]+)"""").find(rewritten)?.groupValues?.get(1)!!
        assertTrue(initProxy.endsWith(".mp4"))
        val initConn = URL(initProxy).openConnection() as HttpURLConnection
        assertEquals(200, initConn.responseCode)
        assertEquals("video/mp4", initConn.contentType)
        assertArrayEquals(realInit, initConn.inputStream.use { it.readBytes() })

        val segProxy = rewritten.lines().first { it.startsWith("http://127.0.0.1") }
        assertTrue(segProxy.endsWith(".m4s"))
        val segConn = URL(segProxy).openConnection() as HttpURLConnection
        assertEquals(200, segConn.responseCode)
        assertEquals("video/mp4", segConn.contentType)
        assertArrayEquals(realSeg, segConn.inputStream.use { it.readBytes() })

        val headers = seenHeaders["https://cdn.pahenime.com/v/seg-001.png"]
        assertEquals("https://pahenime.com/player?id=ep-1", headers?.get("Referer"))
        assertEquals("https://pahenime.com", headers?.get("Origin"))
    }

    @Test
    fun retriesTransientConnectionResetOnWrappedSegmentsAndRejectsHtmlErrors() {
        val realSeg = buildMp4Box("styp", 16) + buildMp4Box("moof", 24)
        val wrappedSeg = buildFakePngPrefix(96) + realSeg
        val attempts = AtomicInteger(0)

        PahenimeProxyServer.fetcher = { url, _ ->
            when (url) {
                "https://cdn.pahenime.com/m.m3u8" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = emptyMap(),
                    body = ByteArrayInputStream("#EXTM3U\n#EXT-X-MAP:URI=\"seg.jpg\"\nseg.jpg\nerr.png\n".toByteArray()),
                    closer = {}
                )
                "https://cdn.pahenime.com/seg.jpg" -> {
                    when (attempts.incrementAndGet()) {
                        1 -> throw SocketException("Connection reset")
                        2 -> ProxyUpstreamResponse(
                            code = 200,
                            message = "OK",
                            headers = emptyMap(),
                            body = object : InputStream() {
                                override fun read(): Int = throw SocketException("Connection reset")
                            },
                            closer = {}
                        )
                        else -> ProxyUpstreamResponse(
                            code = 200,
                            message = "OK",
                            headers = mapOf("content-length" to wrappedSeg.size.toString()),
                            body = ByteArrayInputStream(wrappedSeg),
                            closer = {}
                        )
                    }
                }
                "https://cdn.pahenime.com/err.png" -> ProxyUpstreamResponse(
                    code = 200,
                    message = "OK",
                    headers = mapOf("content-type" to "text/html"),
                    body = ByteArrayInputStream("<!DOCTYPE html><html>Blocked</html>".toByteArray()),
                    closer = {}
                )
                else -> ProxyUpstreamResponse(404, "Not Found", emptyMap(), null, {})
            }
        }

        val proxyMaster = PahenimeProxyServer.registerManifest("https://cdn.pahenime.com/m.m3u8", "https://pahenime.com/player?id=1")
        val playlist = URL(proxyMaster).openStream().bufferedReader().use { it.readText() }
        val segUrls = playlist.lines().filter { it.startsWith("http://127.0.0.1") }
        assertEquals(2, segUrls.size)

        val okConn = URL(segUrls[0]).openConnection() as HttpURLConnection
        assertEquals(200, okConn.responseCode)
        assertArrayEquals(realSeg, okConn.inputStream.use { it.readBytes() })
        assertEquals(3, attempts.get())

        val htmlErrConn = URL(segUrls[1]).openConnection() as HttpURLConnection
        assertEquals(502, htmlErrConn.responseCode)
    }
}
