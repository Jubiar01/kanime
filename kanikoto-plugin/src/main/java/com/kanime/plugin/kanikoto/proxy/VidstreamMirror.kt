package com.kanime.plugin.kanikoto.proxy

import java.net.URI

/** Per-playback lookup for MegaPlay VOD segments whose extensions differ between CDNs. */
internal class VidstreamMirror(
    primary: String,
    private val loadMaster: () -> String?,
    private val get: (String) -> String
) {
    private val directory = URI(primary).rawPath.substringBeforeLast('/') + "/"
    private val segment = Regex("""seg-\d+-(f\d+-v\d+-a\d+)\.[a-zA-Z0-9]+""")
    private var segments = emptyMap<String, String>()
    private var retryAfter = 0L

    private fun playlist(url: String): List<URI> {
        val body = get(url).removePrefix("\uFEFF").trimStart()
        if (!body.startsWith("#EXTM3U") || body.contains("#EXT-X-KEY:") ||
            body.contains("#EXT-X-BYTERANGE:") || body.contains("#EXT-X-MAP:")
        ) return emptyList()
        val base = URI(url)
        return body.lineSequence().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith('#') }
            .map { base.resolve(it) }
            .filter { it.scheme == "https" && it.host != null && it.rawPath.startsWith(directory) }
            .toList()
    }

    @Synchronized
    fun find(url: String, cachedOnly: Boolean): String? {
        val path = URI(url).rawPath
        if (!path.startsWith(directory)) return null
        val track = segment.matchEntire(path.removePrefix(directory))?.groupValues?.get(1) ?: return null
        val key = path.substringBeforeLast('.')
        segments[key]?.let { return it }
        if (cachedOnly || System.currentTimeMillis() < retryAfter) return null
        retryAfter = System.currentTimeMillis() + 15_000L
        val master = loadMaster() ?: return null
        val uri = URI(master)
        if (uri.scheme != "https" || uri.host == null || uri.rawPath != directory + "master.m3u8") return null
        val variant = playlist(master).firstOrNull { it.rawPath == directory + "index-$track.m3u8" }
            ?: return null
        segments = playlist(variant.toString())
            .filter { segment.matches(it.rawPath.removePrefix(directory)) }
            .associate { it.rawPath.substringBeforeLast('.') to it.toString() }
        return segments[key]
    }
}
