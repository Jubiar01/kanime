package com.kanime.app.ui.screens

import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.data.plugin.PluginStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Covers the session-scoped stream/server cache that keeps the player from re-probing every
 * plugin server on reopen or auto-fallback when the previous extraction was known-good.
 */
class ResolvedStreamCacheTest {

    @Before
    fun reset() {
        ResolvedStreamCache.clear()
    }

    private fun server(id: String) = PluginServer(name = "HD-1", sourceId = id, type = "sub")

    private fun stream(url: String) = PluginStream(
        embedUrl = "https://embed.example/watch",
        m3u8 = url,
        serverName = "HD-1",
    )

    @Test
    fun emptyExtensionRefreshDropsStaleServers() {
        val key = ResolvedStreamCache.episodeKey("ext:anikoto:1", "178083", 1)
        ResolvedStreamCache.putServers(key, listOf(server("old")))
        ResolvedStreamCache.putServers(key, emptyList())
        assertNull(ResolvedStreamCache.servers(key))
    }

    @Test
    fun cachesAndReplaysServersAndStreams() {
        val episodeKey = ResolvedStreamCache.episodeKey("plugin", "anime-1", 5)
        ResolvedStreamCache.putServers(episodeKey, listOf(server("s1"), server("s2")))
        ResolvedStreamCache.putStream(
            ResolvedStreamCache.streamKey(episodeKey, "s1"),
            server("s1"),
            stream("https://cdn/hd1.m3u8"),
        )

        assertEquals(listOf("s1", "s2"), ResolvedStreamCache.servers(episodeKey)!!.map { it.sourceId })
        val replay = ResolvedStreamCache.stream(ResolvedStreamCache.streamKey(episodeKey, "s1"))!!
        assertEquals("s1", replay.first.sourceId)
        assertEquals("https://cdn/hd1.m3u8", replay.second.m3u8)
    }

    @Test
    fun keysIsolatePluginAnimeEpisodeAndServer() {
        val episodeA = ResolvedStreamCache.episodeKey("plugin", "anime-1", 1)
        val episodeB = ResolvedStreamCache.episodeKey("plugin", "anime-1", 2)
        ResolvedStreamCache.putStream(
            ResolvedStreamCache.streamKey(episodeA, "s1"),
            server("s1"),
            stream("https://cdn/ep1.m3u8"),
        )

        assertNull(ResolvedStreamCache.stream(ResolvedStreamCache.streamKey(episodeB, "s1")))
        assertNull(ResolvedStreamCache.stream(ResolvedStreamCache.streamKey(episodeA, "s2")))
    }

    @Test
    fun purgedServerStreamIsNotReplayed() {
        val episodeKey = ResolvedStreamCache.episodeKey("plugin", "anime-2", 2)
        val streamKey = ResolvedStreamCache.streamKey(episodeKey, "dead")
        ResolvedStreamCache.putStream(streamKey, server("dead"), stream("https://cdn/dead.m3u8"))

        ResolvedStreamCache.purgeStream(streamKey)

        assertNull(ResolvedStreamCache.stream(streamKey))
    }

    @Test
    fun entriesExpireAfterTtl() {
        val episodeKey = ResolvedStreamCache.episodeKey("plugin", "anime-3", 1)
        val writtenAt = 1_000_000L
        ResolvedStreamCache.putServers(episodeKey, listOf(server("s1")), nowMs = writtenAt)
        ResolvedStreamCache.putStream(
            ResolvedStreamCache.streamKey(episodeKey, "s1"),
            server("s1"),
            stream("https://cdn/hd1.m3u8"),
            nowMs = writtenAt,
        )

        val afterTtl = writtenAt + 31L * 60L * 1000L
        assertNull(ResolvedStreamCache.servers(episodeKey, nowMs = afterTtl))
        assertNull(ResolvedStreamCache.stream(ResolvedStreamCache.streamKey(episodeKey, "s1"), nowMs = afterTtl))
    }

    @Test
    fun iframeStreamsWithoutManifestAreNeverCached() {
        val episodeKey = ResolvedStreamCache.episodeKey("plugin", "anime-4", 1)
        ResolvedStreamCache.putStream(
            ResolvedStreamCache.streamKey(episodeKey, "iframe"),
            server("iframe"),
            PluginStream(embedUrl = "https://embed.example", m3u8 = null, serverName = "iframe", type = "iframe"),
        )

        assertNull(ResolvedStreamCache.stream(ResolvedStreamCache.streamKey(episodeKey, "iframe")))
    }
}
