package com.kanime.plugin.kreanime

import com.kanime.plugin.kreanime.crypto.FlixCrypto
import com.kanime.plugin.kreanime.proxy.FlixProxyServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class FlixCryptoTest {

    @Test
    fun deriveFields_producesExpectedPrefixesAndLengths() {
        val seed = "2149207f5ec567dd"
        val fields = FlixCrypto.deriveFields(seed)

        assertTrue(fields.keyField.startsWith("kf_"))
        assertEquals(11, fields.keyField.length) // "kf_" + 8 hex chars

        assertTrue(fields.ivField.startsWith("ivf_"))
        assertEquals(12, fields.ivField.length) // "ivf_" + 8 hex chars

        assertTrue(fields.containerName.startsWith("cd_"))
        assertEquals(11, fields.containerName.length) // "cd_" + 8 hex chars

        assertTrue(fields.arrayName.startsWith("ad_"))
        assertEquals(11, fields.arrayName.length) // "ad_" + 8 hex chars

        assertTrue(fields.objectName.startsWith("od_"))
        assertEquals(11, fields.objectName.length) // "od_" + 8 hex chars

        assertTrue(fields.tokenField.contains("_"))
        assertTrue(fields.keyFrag2Field.contains("_"))
    }

    @Test
    fun manifestXorDecryption_recoversPlaintextM3u8() {
        val expectedM3u8 = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-STREAM-INF:BANDWIDTH=5184,RESOLUTION=1920x1080
            video.m3u8
        """.trimIndent()

        val rawKey = "TestKey32BytesForXorDecryption!!".toByteArray(Charsets.UTF_8)
        val keyB64 = Base64.getEncoder().encodeToString(rawKey)

        val plaintextBytes = expectedM3u8.toByteArray(Charsets.UTF_8)
        val encryptedBytes = ByteArray(plaintextBytes.size)
        for (i in plaintextBytes.indices) {
            encryptedBytes[i] = (plaintextBytes[i].toInt() xor rawKey[i % rawKey.size].toInt()).toByte()
        }
        val encryptedB64 = Base64.getEncoder().encodeToString(encryptedBytes)

        val decrypted = FlixProxyServer.decryptFlixManifest(encryptedB64, keyB64)
        assertEquals(expectedM3u8, decrypted)
    }

    @Test
    fun manifestXorDecryption_passesThroughPlaintext() {
        val plain = "#EXTM3U\n#EXT-X-VERSION:3\nvideo.m3u8"
        val result = FlixProxyServer.decryptFlixManifest(plain, "someKey")
        assertEquals(plain, result)
    }

    @Test
    fun scoreTitle_matchesAccurately() {
        assertEquals(100, KReanime.scoreTitle("Frieren", "Frieren"))
        assertEquals(100, KReanime.scoreTitle("frieren: beyond journey's end", "Frieren: Beyond Journey’s End"))
        assertTrue(KReanime.scoreTitle("Frieren", "Frieren Beyond Journey's End") >= 80)
        assertTrue(KReanime.scoreTitle("Sousou no Frieren", "Sousou no Frieren Season 2") >= 70)
        assertEquals(0, KReanime.scoreTitle("Naruto", "One Piece"))
    }

    @Test
    fun proxyServer_startsAndProvidesProxiedUrl() {
        val port = FlixProxyServer.ensureStarted()
        assertTrue(port > 0)

        val masterUrl = "https://fetch8.flixcloud.cc/_v8/video/master.m3u8"
        val key = "dummyKey123="
        val proxied = FlixProxyServer.getProxiedUrl(masterUrl, key)

        assertTrue(proxied.startsWith("http://127.0.0.1:$port/master.m3u8?url="))
        assertTrue(proxied.contains("&key="))
    }

    @Test
    fun liveApiTest_searchAndEpisodeListing() {
        // Test live API connectivity and data flow if online
        val (ok, msg) = KReanime.testConnection()
        if (ok) {
            val results = KReanime.search("Frieren")
            assertTrue("Expected search results for Frieren", results.isNotEmpty())
            val first = results.first()
            assertNotNull(first.animeId)
            assertTrue(first.animeId.isNotBlank())

            val episodes = KReanime.getEpisodes(first.animeId)
            assertTrue("Expected episodes for Frieren", episodes.isNotEmpty())
            val ep1 = episodes.first()
            assertEquals(1.0, ep1.num, 0.1)

            val servers = KReanime.getServers(ep1.id)
            assertTrue("Expected servers for Ep 1", servers.isNotEmpty())
            val srv = servers.first()
            assertTrue(srv.sourceId.startsWith("http"))

            for (s in servers.take(3)) {
                println("Testing getStream for sourceId: ${s.sourceId} (${s.name})")
                val stream = KReanime.getStream(s.sourceId)
                println("Stream result for ${s.name}: $stream")
                assertNotNull("Expected stream to resolve for ${s.name}", stream)
                assertNotNull("Expected stream m3u8 for ${s.name}", stream?.streamUrl)
                assertTrue("Expected valid stream url for ${s.name}", stream?.streamUrl?.startsWith("http") == true)
            }
        }
    }

    @Test
    fun rewriteMasterAndChild_preservesUhdResolutionsAndExtXMap() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080
            1080/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=8000000,RESOLUTION=2560x1440
            1440/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=15000000,RESOLUTION=3840x2160
            2160/index.m3u8
        """.trimIndent()
        val rewrittenMaster = FlixProxyServer.rewriteMasterManifest(
            manifest = master,
            baseUrl = "https://cdn.example/stream/master.m3u8",
            keyB64 = "abc=",
            proxyPort = 18080
        )
        assertTrue(rewrittenMaster.contains("RESOLUTION=1920x1080"))
        assertTrue(rewrittenMaster.contains("RESOLUTION=2560x1440"))
        assertTrue(rewrittenMaster.contains("RESOLUTION=3840x2160"))
        assertTrue(rewrittenMaster.contains("http://127.0.0.1:18080/child.m3u8"))

        val child = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            seg_01.m4s
        """.trimIndent()
        val rewrittenChild = FlixProxyServer.rewriteChildManifest(
            manifest = child,
            baseUrl = "https://cdn.example/stream/2160/index.m3u8",
            proxyPort = 18080
        )
        assertTrue(rewrittenChild.contains("""#EXT-X-MAP:URI="https://cdn.example/stream/2160/init.mp4""""))
        assertTrue(rewrittenChild.contains("https://cdn.example/stream/2160/seg_01.m4s"))
    }

    @Test
    fun liveEmbedDecryption_test() {
        val embedUrl = "https://flixcloud.cc/e/wiuf0f1tt5lg?v=1"
        println("Testing KReanime.getStream with $embedUrl...")
        val stream = KReanime.getStream(embedUrl)
        println("Stream: $stream")
        assertNotNull("Expected non-null stream", stream)
        assertNotNull("Expected non-null m3u8", stream?.streamUrl)
        println("stream.streamUrl: " + stream?.streamUrl)
        println("stream.embedUrl: " + stream?.embedUrl)
        println("stream.referer: " + stream?.referer)
        println("stream.subtitles: " + stream?.subtitles?.size)
    }
}
