package com.kanime.plugin.kanimarevival.extractor

import android.util.Log
import com.kanime.plugin.kanimarevival.KAnimeRevival
import java.net.URLDecoder

/**
 * Parses a Blogger video page (video.g?token=...) into candidate googlevideo MP4 URLs, best first.
 *
 * The page is fetched with the plugin's OkHttp client – the same client the local stream proxy uses to
 * download the media – so the IP the link is signed for is the IP that downloads it.
 * Choosing the working one (probe) and serving it is done by KAnimeRevival + StreamProxy.
 */
object BloggerExtractor {

    private const val TAG = "BloggerExtractor"
    const val BLOGGER_REFERER = "https://www.blogger.com/"

    private fun unescape(html: String): String = html
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("\\u003d", "=")
        .replace("\\u0026", "&")
        .replace("\\u002F", "/")
        .replace("\\u002f", "/")
        .replace("\\/", "/")

    private data class Candidate(val url: String, val score: Int)

    fun extractCandidates(tokenOrUrl: String, referer: String = "https://animerevival.xyz/"): List<String> {
        val pageUrl = if (tokenOrUrl.startsWith("http")) tokenOrUrl
        else "https://www.blogger.com/video.g?token=$tokenOrUrl"

        val html = KAnimeRevival.httpGet(pageUrl, referer = referer)
        if (html.isBlank()) {
            Log.w(TAG, "Blogger page empty / failed")
            return emptyList()
        }
        if (!html.contains("googlevideo.com")) {
            Log.w(TAG, "No googlevideo.com in Blogger page (video removed/private?)")
            return emptyList()
        }

        val regex = Regex("""https://[^\s"'<>\\]+\.googlevideo\.com/videoplayback[^\s"'<>\\]+""")
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Candidate>()
        for (m in regex.findAll(unescape(html))) {
            val clean = m.value.trim().trimEnd(',', ';', ']', ')')
            if (clean.isBlank() || !seen.add(clean)) continue

            val score = scoreUrl(clean)
            out.add(Candidate(clean, score))
        }
        return out.sortedByDescending { it.score }.map { it.url }
    }

    internal fun scoreUrl(clean: String): Int {
        val itag = Regex("""[?&]itag=(\d+)""").find(clean)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mime = Regex("""[?&]mime=([^&]+)""").find(clean)?.groupValues?.get(1)?.let {
            try { URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
        } ?: ""

        return when {
            itag == 38 -> 112                                   // 3072p / 4K muxed MP4
            itag == 266 || itag == 313 || itag == 315 -> 110    // 2160p
            itag == 264 || itag == 271 || itag == 308 -> 108    // 1440p
            itag == 37 -> 106                                   // 1080p muxed MP4
            itag == 137 || itag == 299 -> 104                   // 1080p video
            itag == 22 -> 101                                   // 720p muxed MP4
            itag == 298 -> 99                                   // 720p60
            itag == 18 -> 95                                    // 360p muxed MP4
            mime.contains("video/mp4") -> 60
            itag == 13 || itag == 17 || mime.contains("3gpp") -> 10
            else -> 20
        }
    }
}
