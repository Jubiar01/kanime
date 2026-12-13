package com.kanime.plugin.kanikoto

import com.kanime.plugin.kanikoto.proxy.AnikotoProxyServer
import com.kanime.plugin.kanikoto.proxy.AnikotoVidstreamResolver
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AnikotoVidstreamResolverTest {

    private class FakeWeb(private val pages: Map<String, String>) {
        val requested = mutableListOf<String>()
        fun get(url: String, ref: String, ajax: Boolean): String {
            requested.add(url)
            return pages[url].orEmpty()
        }
    }

    @Before
    fun setUp() {
        AnikotoProxyServer.clearRegistryForTest()
    }

    @After
    fun tearDown() {
        AnikotoProxyServer.clearRegistryForTest()
    }

    private fun resolve(web: FakeWeb, embedUrl: String): com.kanime.plugin.kanikoto.models.AnikotoStream? =
        AnikotoVidstreamResolver.resolve(
            embedUrl = embedUrl,
            referer = "https://anikototv.bz/watch/x/ep-1",
            serverName = "Vidstream-1",
            localKeys = null,
            httpGet = web::get,
            selectBestSourceFile = KAnikoto::selectBestSourceFile,
            extractSubtitlesFromTracks = KAnikoto::extractSubtitlesFromTracks
        )

    @Test
    fun legacySingleQuotedLayoutStillWorks() {
        val embed = "https://vid.example/embed/abc"
        val web = FakeWeb(
            mapOf(
                embed to """<div data-ep-id="77"></div><script>cfg = { type: 'sub', domain2_url: 'https://api.example' }</script>""",
                "https://api.example/save_data.php?id=77-sub" to
                    """{"data":{"sources":[{"file":"https://cdn.example/master.m3u8","label":"Auto"}],"tracks":[]}}"""
            )
        )
        val stream = resolve(web, embed)
        assertNotNull(stream)
        assertEquals("Vidstream-1", stream!!.serverName)
        assertEquals("hls", stream.type)
        assertFalse(stream.m3u8.isNullOrBlank())
    }

    @Test
    fun doubleQuotedLayoutWithObjectSourcesWorks() {
        val embed = "https://vid.example/embed/abc"
        val web = FakeWeb(
            mapOf(
                embed to """<div data-ep-id='88'></div><script>window.cfg = {"type": "dub", "domain2_url": "https://api.example/"}</script>""",
                "https://api.example/save_data.php?id=88-dub" to
                    """{"sources":{"file":"https://cdn.example/stream/index.m3u8"}}"""
            )
        )
        val stream = resolve(web, embed)
        assertNotNull(stream)
        assertFalse(stream!!.m3u8.isNullOrBlank())
    }

    @Test
    fun fallsBackToEmbedOriginWhenDomain2IsMissing() {
        val embed = "https://vid.example/embed/abc"
        val web = FakeWeb(
            mapOf(
                embed to """<div data-ep-id="5"></div><script>var t = {type: 'sub'}</script>""",
                "https://vid.example/save_data.php?id=5-sub" to
                    """{"data":{"sources":[{"file":"https://cdn.example/a/master.m3u8"}]}}"""
            )
        )
        assertNotNull(resolve(web, embed))
    }

    @Test
    fun scrapesDirectManifestFromEmbedPage() {
        val embed = "https://vid.example/embed/abc"
        val web = FakeWeb(
            mapOf(
                embed to """<script>player.setup({"file":"https:\/\/cdn.example\/hls\/master.m3u8?t=1"})</script>"""
            )
        )
        val stream = resolve(web, embed)
        assertNotNull(stream)
        assertEquals("hls", stream!!.type)
    }

    @Test
    fun followsNestedIframe() {
        val outer = "https://vid.example/embed/abc"
        val inner = "https://player.example/e/1"
        val web = FakeWeb(
            mapOf(
                outer to """<iframe src="//player.example/e/1"></iframe>""",
                inner to """<script>var src = "https://cdn.example/x/master.m3u8";</script>"""
            )
        )
        val stream = resolve(web, outer)
        assertNotNull(stream)
        assertTrue(web.requested.contains(inner))
    }

    @Test
    fun returnsNullWhenNothingIsFound() {
        val embed = "https://vid.example/embed/abc"
        val web = FakeWeb(mapOf(embed to "<html><body>nothing here</body></html>"))
        assertNull(resolve(web, embed))
    }

    @Test
    fun normalizesProtocolRelativeAndBase64FragmentUrls() {
        assertEquals(
            "https://vid.example/e/1",
            AnikotoVidstreamResolver.normalizeEmbedUrl("//vid.example/e/1", "https://anikototv.bz")
        )
        val encoded = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("https://vid.example/e/2".toByteArray())
        assertEquals(
            "https://vid.example/e/2",
            AnikotoVidstreamResolver.normalizeEmbedUrl("https://wrapper.example/x#$encoded", "https://anikototv.bz")
        )
        assertEquals(
            "https://anikototv.bz/embed/9",
            AnikotoVidstreamResolver.normalizeEmbedUrl("/embed/9", "https://anikototv.bz")
        )
        assertNull(AnikotoVidstreamResolver.normalizeEmbedUrl("  ", "https://anikototv.bz"))
    }

    @Test
    fun detectsVidstreamServersByNameOrUrl() {
        assertTrue(AnikotoVidstreamResolver.isVidstreamLike("Vidstream-1", "https://x.example/e/1"))
        assertTrue(AnikotoVidstreamResolver.isVidstreamLike("Vidstream-2", "https://x.example/e/1"))
        assertTrue(AnikotoVidstreamResolver.isVidstreamLike("Server", "https://vidstream.example/e/1"))
        assertFalse(AnikotoVidstreamResolver.isVidstreamLike("HD-1", "https://megaplay.buzz/stream/s-2/1/sub"))
    }

    @Test
    fun picksRefererThatActuallyServesTheManifest() {
        val embed = "https://vid.example/embed/abc"
        val manifest = "https://cdn.example/hls/master.m3u8"
        val pages = mapOf(
            embed to """<div data-ep-id="9"></div><script>cfg = { type: 'sub', domain2_url: 'https://api.example' }</script>""",
            "https://api.example/save_data.php?id=9-sub" to """{"data":{"sources":[{"file":"$manifest"}]}}"""
        )
        val get = { url: String, ref: String, _: Boolean ->
            when {
                url == manifest && ref == "https://vid.example/" -> "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow.m3u8"
                url == "https://cdn.example/hls/low.m3u8" && ref == "https://vid.example/" -> "#EXTM3U\n#EXTINF:4,\nseg.ts"
                else -> pages[url].orEmpty()
            }
        }
        val stream = AnikotoVidstreamResolver.resolve(
            embedUrl = embed,
            referer = "https://anikototv.bz/watch/x/ep-1",
            serverName = "Vidstream-2",
            localKeys = null,
            httpGet = get,
            selectBestSourceFile = KAnikoto::selectBestSourceFile,
            extractSubtitlesFromTracks = KAnikoto::extractSubtitlesFromTracks
        )
        assertNotNull(stream)
        assertEquals("https://vid.example/", stream!!.referer)
    }

    @Test
    fun refreshesExpiredCdnTokenOnlyForTokenizedPaths() {
        val hex1 = "ce4df13cd96cf335886df9264806e472"
        val hex2 = "3e65bcfdbc96a6be7f1bfde2296eee87"
        val url = "https://cdn.example/anime/$hex1/$hex2/seg-1.txt?token=old.sig&x=1"
        val first = com.kanime.plugin.kanikoto.proxy.AnikotoStreamCrypto.refreshMegaPlayToken(url, "k", 1000L)
        val second = com.kanime.plugin.kanikoto.proxy.AnikotoStreamCrypto.refreshMegaPlayToken(url, "k", 2000L)
        assertTrue(first.contains("x=1"))
        assertFalse(first.contains("old.sig"))
        assertFalse(first == second)
        assertEquals(1, Regex("token=").findAll(first).count())
        val plain = "https://cdn.example/video/seg-1.ts"
        assertEquals(plain, com.kanime.plugin.kanikoto.proxy.AnikotoStreamCrypto.refreshMegaPlayToken(plain, "k", 1000L))
        assertEquals(url, com.kanime.plugin.kanikoto.proxy.AnikotoStreamCrypto.refreshMegaPlayToken(url, null, 1000L))
    }
}
