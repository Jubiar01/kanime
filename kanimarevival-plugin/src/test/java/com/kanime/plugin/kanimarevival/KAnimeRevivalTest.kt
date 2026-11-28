package com.kanime.plugin.kanimarevival

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KAnimeRevivalTest {

    @Test
    fun testConnection() {
        val (ok, msg) = KAnimeRevival.testConnection()
        println("testConnection result: ok=$ok msg=$msg")
        assertTrue(ok)
    }

    @Test
    fun testSearch() {
        val results = KAnimeRevival.search("naruto")
        println("Search 'naruto' results count: ${results.size}")
        assertTrue(results.isNotEmpty())
        val first = results.first()
        println("First search result: title=${first.title}, slug=${first.slug}, type=${first.type}")
        assertTrue(first.title.isNotBlank())
        assertTrue(first.slug.isNotBlank())
    }

    @Test
    fun testBorutoArchiveOrgServerAndStream() {
        // Boruto uses HTML5 <video><source src="...archive.org...mp4">
        val episodes = KAnimeRevival.getEpisodes("tvshows::boruto-naruto-next-generations-tagalog")
        println("Episodes for boruto: ${episodes.size}")
        assertTrue("Boruto should have episodes", episodes.isNotEmpty())
        val ep1 = episodes.first()
        assertEquals(1.0, ep1.num, 0.001)

        val servers = KAnimeRevival.getServers(ep1.id)
        println("Servers for Boruto ep1: ${servers.size}")
        assertTrue("Boruto ep1 should have servers", servers.isNotEmpty())
        for (srv in servers) {
            println("  Server: name=${srv.name}, sourceId=${srv.sourceId}, type=${srv.type}")
        }

        val firstServer = servers.first()
        val stream = KAnimeRevival.getStream(firstServer.sourceId)
        assertNotNull("Stream should resolve for Boruto", stream)
        println("Boruto stream resolved: streamUrl=${stream!!.streamUrl}, referer=${stream.referer}")
        assertTrue(stream.streamUrl.startsWith("https://") || stream.streamUrl.startsWith("http://"))
        assertTrue("Should be direct mp4", stream.streamUrl.contains(".mp4"))
    }

    @Test
    fun testJujutsuKaisenTv() {
        val episodes = KAnimeRevival.getEpisodes("tvshows::jujutsu-kaisen-tagalog")
        println("Episodes for jjk: ${episodes.size}")
        assertTrue(episodes.isNotEmpty())
        val ep1 = episodes.first()

        val servers = KAnimeRevival.getServers(ep1.id)
        println("Servers for JJK ep1: ${servers.size}")
        assertTrue(servers.isNotEmpty())

        val stream = KAnimeRevival.getStream(servers.first().sourceId)
        assertNotNull(stream)
        println("JJK stream resolved: ${stream!!.streamUrl}")
    }

    @Test
    fun testMovieEpisodesAndStream() {
        val episodes = KAnimeRevival.getEpisodes("movies::jujutsu-kaisen-0-tagalog")
        println("Episodes for movie jujutsu-kaisen-0-tagalog: ${episodes.size}")
        assertEquals(1, episodes.size)

        val servers = KAnimeRevival.getServers(episodes[0].id)
        println("Servers for movie: ${servers.size}")
        assertTrue(servers.isNotEmpty())

        val abyssServer = servers.firstOrNull { it.sourceId.startsWith("abyss::") }
        assertNotNull(abyssServer)
        println("Found abyss server: ${abyssServer!!.name} (sourceId=${abyssServer.sourceId})")

        val stream = KAnimeRevival.getStream(abyssServer.sourceId)
        println("Stream resolved: $stream")
        assertNotNull(stream)
        println("Stream resolved: m3u8=${stream!!.streamUrl}, type=${stream.type}, serverName=${stream.serverName}, referer=${stream.referer}")
        assertTrue(stream.streamUrl.startsWith("http://127.0.0.1") || stream.streamUrl.startsWith("https://"))
        // Pre-resolved redirect will point to trycloudflare.com or direct stream
        assertTrue(stream.streamUrl.startsWith("http://127.0.0.1") || stream.streamUrl.contains("/sora/") || stream.streamUrl.contains(".mp4"))
    }

    @Test
    fun testNarutoShippudenBlogger() {
        val episodes = KAnimeRevival.getEpisodes("tvshows::naruto-shippuden")
        assertTrue(episodes.isNotEmpty())
        val ep1 = episodes.first()

        val servers = KAnimeRevival.getServers(ep1.id)
        assertTrue(servers.isNotEmpty())
        val bloggerServer = servers.firstOrNull { it.sourceId.startsWith("blogger::") }
        assertNotNull(bloggerServer)

        val stream = KAnimeRevival.getStream(bloggerServer!!.sourceId)
        assertNotNull(stream)
        println("Naruto Shippuden stream: ${stream!!.streamUrl}")
    }

    @Test
    fun testFairyTailBloggerEp1AndEp2() {
        // Episode 1 (AD6v5dxr7IAg...) has both itag 13 (3GPP) and itag 18 (MP4)
        // Must select itag 18 (video/mp4)
        val ep1Stream = KAnimeRevival.getStream("blogger::AD6v5dxr7IAgX0xL8OJUcQbZtl_a8NBMMeL2pHrFH7CLxg3-IWrd3Pi5lsx5CR_hW-DTBBBLPN6rBbFsV_paozk-vXel44kPaZHOD95aoStOWgqeVR4MqR3nyk2OQM7lpC1Fn3rHHSVq")
        assertNotNull("Ep 1 stream should not be null", ep1Stream)
        println("Fairy Tail Ep 1 stream: ${ep1Stream!!.streamUrl}")
        assertTrue("Must be proxied or googlevideo mp4", ep1Stream.streamUrl.startsWith("http://127.0.0.1") || ep1Stream.streamUrl.contains("googlevideo.com"))
        assertTrue("Must NOT select itag 13 3gpp", !ep1Stream.streamUrl.contains("itag=13") && !ep1Stream.streamUrl.contains("video/3gpp"))
        assertEquals("mp4", ep1Stream.type)
        assertEquals("https://www.blogger.com/", ep1Stream.referer)

        // Episode 2 (AD6v5dxhlfj2...) has itag 18 with 302 cross-node redirect
        val ep2Stream = KAnimeRevival.getStream("blogger::AD6v5dxhlfj2qRzuQee2VXqL7kYHiFddIWmV22olhtq16hyRPCz_47rUMt-gJc2_-NAQGpZGYV59HY0K6CtZ1ZzXGvg_02N_tRXRMmO-uPwhbmpfmqlzwmPQqv-HtY9BkSQH3icaOEk")
        assertNotNull("Ep 2 stream should not be null", ep2Stream)
        println("Fairy Tail Ep 2 stream: ${ep2Stream!!.streamUrl}")
        assertTrue("Must be proxied or googlevideo mp4", ep2Stream.streamUrl.startsWith("http://127.0.0.1") || ep2Stream.streamUrl.contains("googlevideo.com"))
        assertEquals("mp4", ep2Stream.type)
        assertEquals("https://www.blogger.com/", ep2Stream.referer)
    }
}
