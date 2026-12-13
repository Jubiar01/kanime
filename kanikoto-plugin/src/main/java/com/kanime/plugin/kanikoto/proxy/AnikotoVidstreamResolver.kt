package com.kanime.plugin.kanikoto.proxy

import android.util.Log
import com.kanime.plugin.kanikoto.models.AnikotoStream
import com.kanime.plugin.kanikoto.models.AnikotoSubtitle
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

internal object AnikotoVidstreamResolver {

    private const val TAG = "AnikotoVidstream"
    private const val MAX_IFRAME_DEPTH = 3

    private val EP_ID_REGEXES = listOf(
        Regex("""data-ep-id\s*=\s*["']?(\d+)""", RegexOption.IGNORE_CASE),
        Regex("""["']?\bep[_-]?id["']?\s*[:=]\s*["']?(\d+)""", RegexOption.IGNORE_CASE),
        Regex("""data-id\s*=\s*["']?(\d+)""", RegexOption.IGNORE_CASE)
    )
    private val TYPE_KNOWN_REGEX =
        Regex("""(?<![\w-])type["']?\s*[:=]\s*["'](sub|dub|raw)["']""", RegexOption.IGNORE_CASE)
    private val TYPE_ATTR_REGEX = Regex("""data-type\s*=\s*["'](\w+)["']""", RegexOption.IGNORE_CASE)
    private val TYPE_ANY_REGEX = Regex("""(?<![\w-])type["']?\s*:\s*["'](\w+)["']""", RegexOption.IGNORE_CASE)
    private val DOMAIN2_REGEX = Regex("""domain2_url["']?\s*[:=]\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val IFRAME_REGEX = Regex("""<iframe[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val MEDIA_URL_REGEX = Regex(
        """https?://[^\s"'<>\\()]+?\.(?:m3u8|mp4)(?:\?[^\s"'<>\\()]*)?""",
        RegexOption.IGNORE_CASE
    )

    fun isVidstreamLike(serverName: String, url: String): Boolean {
        val n = serverName.lowercase()
        val u = url.lowercase()
        return n.contains("vidstream") || n.contains("vidplay") || n.contains("vid-") ||
            u.contains("vidstream") || u.contains("vidplay") || u.contains("vid-")
    }

    fun normalizeEmbedUrl(raw: String?, baseUrl: String): String? {
        var url = raw?.trim().orEmpty()
        if (url.isBlank()) return null
        if (url.contains('#')) {
            val decoded = AnikotoStreamCrypto.decodeBase64Flexible(url.substringAfter('#').trim())
                ?.let { String(it, Charsets.UTF_8).trim() }
            if (!decoded.isNullOrBlank() && decoded.startsWith("http", ignoreCase = true)) {
                url = decoded
            }
        }
        return absolutize(baseUrl, url)
    }

    private fun absolutize(base: String, value: String): String? {
        val v = value.trim()
        if (v.isBlank()) return null
        return when {
            v.startsWith("http://", ignoreCase = true) || v.startsWith("https://", ignoreCase = true) -> v
            v.startsWith("//") -> "https:$v"
            else -> runCatching { URI(base).resolve(v).toString() }.getOrNull()
                ?.takeIf { it.startsWith("http", ignoreCase = true) }
        }
    }

    private fun findEpType(html: String, embedUrl: String): String? {
        TYPE_KNOWN_REGEX.find(html)?.groupValues?.get(1)?.let { return it.lowercase() }
        TYPE_ATTR_REGEX.find(html)?.groupValues?.get(1)?.let { return it.lowercase() }
        TYPE_ANY_REGEX.find(html)?.groupValues?.get(1)?.let { return it.lowercase() }
        val lowerUrl = embedUrl.lowercase()
        return when {
            Regex("""[?&]type=(sub|dub|raw)""").find(lowerUrl) != null ->
                Regex("""[?&]type=(sub|dub|raw)""").find(lowerUrl)?.groupValues?.get(1)
            lowerUrl.contains("/dub") -> "dub"
            lowerUrl.contains("/sub") -> "sub"
            else -> null
        }
    }

    private fun firstHttpString(arr: JSONArray): String? {
        for (i in 0 until arr.length()) {
            when (val item = arr.opt(i)) {
                is String -> if (item.trim().startsWith("http", ignoreCase = true)) return item.trim()
                is JSONObject -> {
                    for (key in listOf("file", "url", "src")) {
                        val v = item.optString(key).trim()
                        if (v.isNotBlank()) return v
                    }
                }
            }
        }
        return null
    }

    private fun extractFile(
        sources: Any?,
        selectBestSourceFile: (JSONArray?) -> String?
    ): String? {
        return when (sources) {
            is JSONArray -> selectBestSourceFile(sources) ?: firstHttpString(sources)
            is JSONObject -> listOf("file", "url", "src")
                .map { sources.optString(it).trim() }
                .firstOrNull { it.isNotBlank() }
            is String -> sources.trim().takeIf { it.isNotBlank() && it != "null" }
            else -> null
        }
    }

    private fun parseSourcePayload(
        jsonStr: String,
        base: String,
        selectBestSourceFile: (JSONArray?) -> String?,
        extractSubtitlesFromTracks: (JSONArray?) -> List<AnikotoSubtitle>
    ): Pair<String, List<AnikotoSubtitle>>? {
        if (jsonStr.isBlank()) return null
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
        val data = root.optJSONObject("data") ?: root
        val rawFile = extractFile(data.opt("sources"), selectBestSourceFile)
            ?: extractFile(root.opt("sources"), selectBestSourceFile)
            ?: data.optString("file").trim().takeIf { it.isNotBlank() }
            ?: data.optString("url").trim().takeIf { it.isNotBlank() }
            ?: return null
        val file = absolutize(base, rawFile) ?: return null
        val tracks = data.optJSONArray("tracks") ?: root.optJSONArray("tracks")
        return file to extractSubtitlesFromTracks(tracks)
    }

    private fun manifestWorks(
        streamUrl: String,
        referer: String,
        httpGet: (String, String, Boolean) -> String
    ): Boolean {
        val body = runCatching { httpGet(streamUrl, referer, false) }.getOrDefault("")
        if (!body.trimStart().startsWith("#EXTM3U")) return false
        val child = body.lines().map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("#") && it.substringBefore('?').lowercase().endsWith(".m3u8") }
            ?: return true
        val childUrl = absolutize(streamUrl, child) ?: return true
        val childBody = runCatching { httpGet(childUrl, referer, false) }.getOrDefault("")
        return childBody.trimStart().startsWith("#EXTM3U")
    }

    private fun finish(
        embedUrl: String,
        streamUrl: String,
        refererCandidates: List<String>,
        subtitles: List<AnikotoSubtitle>,
        serverName: String,
        httpGet: (String, String, Boolean) -> String,
        secrets: () -> List<String> = { emptyList() }
    ): Pair<AnikotoStream, Boolean> {
        val candidates = refererCandidates.filter { it.isNotBlank() }.distinct()
        val isHls = AnikotoStreamCrypto.inferStreamType(streamUrl) == "hls"
        val working = if (isHls) candidates.firstOrNull { manifestWorks(streamUrl, it, httpGet) } else candidates.firstOrNull()
        val chosen = working ?: candidates.first()
        val stream = AnikotoEmbedHelper.buildPlayableStream(
            embedUrl = embedUrl,
            streamUrl = streamUrl,
            referer = chosen,
            subtitles = subtitles,
            serverName = serverName,
            altReferers = candidates.filter { it != chosen },
            cdnTokenSecrets = secrets()
        )
        Log.w(TAG, "stream=${streamUrl.substringBefore('?')} referer=$chosen verified=${working != null}")
        return stream to (working != null)
    }

    private fun trySaveData(
        embedUrl: String,
        html: String,
        referer: String,
        origin: String,
        serverName: String,
        httpGet: (String, String, Boolean) -> String,
        selectBestSourceFile: (JSONArray?) -> String?,
        extractSubtitlesFromTracks: (JSONArray?) -> List<AnikotoSubtitle>,
        secrets: () -> List<String>
    ): Pair<AnikotoStream, Boolean>? {
        val epId = EP_ID_REGEXES.firstNotNullOfOrNull { it.find(html)?.groupValues?.get(1) } ?: return null
        val epType = findEpType(html, embedUrl) ?: return null
        val domain2 = DOMAIN2_REGEX.find(html)?.groupValues?.get(1)
            ?.let { absolutize(embedUrl, it) }
            ?.trimEnd('/')
        val bases = listOfNotNull(domain2, origin).distinct()
        val attempts = listOf(referer to false, embedUrl to true, embedUrl to false)

        for (base in bases) {
            val saveUrl = "$base/save_data.php?id=$epId-$epType"
            for ((ref, ajax) in attempts) {
                val body = runCatching { httpGet(saveUrl, ref, ajax) }.getOrDefault("")
                val parsed = parseSourcePayload(body, base, selectBestSourceFile, extractSubtitlesFromTracks)
                    ?: continue
                return finish(
                    embedUrl, parsed.first,
                    listOf("$base/", "$origin/", embedUrl, referer),
                    parsed.second, serverName, httpGet, secrets
                )
            }
        }
        Log.d(TAG, "save_data lookup produced no stream for $embedUrl")
        return null
    }

    private fun scrapeDirect(
        embedUrl: String,
        html: String,
        origin: String,
        referer: String,
        serverName: String,
        httpGet: (String, String, Boolean) -> String,
        secrets: () -> List<String>
    ): Pair<AnikotoStream, Boolean>? {
        val cleaned = html.replace("\\/", "/").replace("&amp;", "&")
        val candidates = MEDIA_URL_REGEX.findAll(cleaned)
            .map { it.value }
            .filterNot {
                val l = it.lowercase()
                l.contains("thumbnail") || l.contains("sprite") || l.contains("preview")
            }
            .distinct()
            .toList()
        if (candidates.isEmpty()) return null
        val best = candidates.firstOrNull { it.contains(".m3u8", ignoreCase = true) && it.contains("master", ignoreCase = true) }
            ?: candidates.firstOrNull { it.contains(".m3u8", ignoreCase = true) }
            ?: candidates.first()
        return finish(embedUrl, best, listOf("$origin/", embedUrl, referer), emptyList(), serverName, httpGet, secrets)
    }

    fun resolve(
        embedUrl: String,
        referer: String,
        serverName: String,
        localKeys: MegaPlayScriptKeys?,
        httpGet: (url: String, ref: String, ajax: Boolean) -> String,
        selectBestSourceFile: (JSONArray?) -> String?,
        extractSubtitlesFromTracks: (JSONArray?) -> List<AnikotoSubtitle>,
        depth: Int = 0
    ): AnikotoStream? {
        if (depth > MAX_IFRAME_DEPTH) return null
        val uri = runCatching { URI(embedUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) return null
        val origin = "${uri.scheme ?: "https"}://${uri.rawAuthority ?: host}"

        var html = runCatching { httpGet(embedUrl, referer, false) }.getOrDefault("")
        if (html.isBlank() && referer != "$origin/") {
            html = runCatching { httpGet(embedUrl, "$origin/", false) }.getOrDefault("")
        }
        if (html.isBlank()) return null

        var unverified: AnikotoStream? = null
        val secrets by lazy {
            listOfNotNull(
                runCatching { AnikotoEmbedHelper.resolveKeysForEmbed(embedUrl, html, referer, httpGet) }.getOrNull()?.cdnTokenSecret,
                localKeys?.cdnTokenSecret
            ).filter { it.isNotBlank() }.distinct()
        }

        trySaveData(
            embedUrl, html, referer, origin, serverName,
            httpGet, selectBestSourceFile, extractSubtitlesFromTracks, { secrets }
        )?.let { (stream, ok) -> if (ok) return stream else unverified = unverified ?: stream }

        runCatching {
            AnikotoEmbedHelper.resolveMegaplayStream(
                embedUrl = embedUrl,
                host = uri.rawAuthority ?: host,
                html = html,
                referer = "$origin/",
                serverName = serverName,
                localDefaultKeys = localKeys,
                httpGet = httpGet,
                selectBestSourceFile = selectBestSourceFile,
                extractSubtitlesFromTracks = extractSubtitlesFromTracks
            )
        }.getOrNull()?.takeIf { !it.m3u8.isNullOrBlank() }?.let { return it }

        scrapeDirect(embedUrl, html, origin, referer, serverName, httpGet) { secrets }
            ?.let { (stream, ok) -> if (ok) return stream else unverified = unverified ?: stream }

        for (match in IFRAME_REGEX.findAll(html)) {
            val next = absolutize(embedUrl, match.groupValues[1]) ?: continue
            if (next.equals(embedUrl, ignoreCase = true)) continue
            resolve(
                embedUrl = next,
                referer = embedUrl,
                serverName = serverName,
                localKeys = localKeys,
                httpGet = httpGet,
                selectBestSourceFile = selectBestSourceFile,
                extractSubtitlesFromTracks = extractSubtitlesFromTracks,
                depth = depth + 1
            )?.let { return it }
        }
        return unverified
    }
}
