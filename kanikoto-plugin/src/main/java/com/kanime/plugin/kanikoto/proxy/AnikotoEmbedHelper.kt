package com.kanime.plugin.kanikoto.proxy

import android.util.Log
import com.kanime.plugin.kanikoto.models.AnikotoStream
import com.kanime.plugin.kanikoto.models.AnikotoSubtitle
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

internal data class CdnHealthInfo(
    val fallbackHost: String?,
    val failedHosts: Set<String>,
    val fetchedAtMs: Long
)

internal data class MappedServerCandidate(
    val sourceKey: String,
    val displayName: String,
    val audioType: String,
    val url: String?,
    val svId: String,
    val downloadUrls: Map<String, String>
)

/**
 * Shared MegaPlay / Vidstream / MegaCloud stream preparation, dynamic script-key lookup,
 * CDN health failover resolution, and proxy wrapping used across local and public builds.
 */
internal object AnikotoEmbedHelper {

    private const val TAG = "AnikotoEmbedHelper"
    private const val HEALTH_TTL_MS = 60_000L
    private const val KEYS_TTL_MS = 10 * 60_000L

    private data class CachedKeys(
        val keys: MegaPlayScriptKeys,
        val fetchedAtMs: Long
    )

    private val scriptKeysCache = ConcurrentHashMap<String, CachedKeys>()
    private val cdnHealthCache = ConcurrentHashMap<String, CdnHealthInfo>()

    private val SCRIPT_SRC_REGEX = Regex("""<script[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val FILE_TITLE_REGEX = Regex("""<title>\s*File\s*([0-9]+)""", RegexOption.IGNORE_CASE)
    private val JSON_ID_REGEX = Regex("""["']id["']\s*:\s*["']?(\d+)["']?""")
    private val S_PARAM_REGEX = Regex("""(?:^|[?&])s=([a-zA-Z0-9_-]+)""")

    fun resolveKeysForEmbed(
        embedUrl: String,
        html: String,
        referer: String,
        httpGet: (url: String, ref: String, ajax: Boolean) -> String,
        forceRefresh: Boolean = false
    ): MegaPlayScriptKeys? {
        val host = runCatching { URI(embedUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val now = System.currentTimeMillis()
        if (!forceRefresh && host.isNotBlank()) {
            scriptKeysCache[host]?.let { cached ->
                if (now - cached.fetchedAtMs < KEYS_TTL_MS) {
                    return cached.keys
                }
            }
        }

        // First check inline script text directly
        AnikotoStreamCrypto.extractKeysFromScriptText(html)?.let { inlineKeys ->
            if (host.isNotBlank()) scriptKeysCache[host] = CachedKeys(inlineKeys, now)
            return inlineKeys
        }

        // Collect candidate script URLs referenced on the embed page
        val scriptUrls = linkedSetOf<String>()
        val embedUri = runCatching { URI(embedUrl) }.getOrNull()
        for (m in SCRIPT_SRC_REGEX.findAll(html)) {
            val rawSrc = m.groupValues[1].trim()
            val fullSrc = if (rawSrc.startsWith("http", ignoreCase = true)) {
                rawSrc
            } else {
                runCatching { embedUri?.resolve(rawSrc)?.toString() }.getOrNull() ?: continue
            }
            if (fullSrc.contains("e1-player", ignoreCase = true) ||
                fullSrc.contains("newclient", ignoreCase = true) ||
                fullSrc.contains("app.main", ignoreCase = true)
            ) {
                scriptUrls.add(fullSrc)
            }
        }

        // If a mirror page embeds another host's app script (e.g. vidtube embedding megaplay/lib/app.main.js),
        // also inspect that host's player script path.
        for (src in scriptUrls.toList()) {
            val srcHost = runCatching { URI(src).host.orEmpty().lowercase() }.getOrDefault("")
            if (srcHost.isNotBlank() && srcHost != host) {
                scriptUrls.add("https://$srcHost/lib/e1-player.min.js")
                scriptUrls.add("https://$srcHost/lib/newclient.min.js")
            }
        }

        // Prioritize e1-player*.js before newclient*.js
        val ordered = scriptUrls.sortedWith(
            compareByDescending<String> { it.contains("e1-player", ignoreCase = true) }
                .thenByDescending { it.contains("newclient", ignoreCase = true) }
        )

        for (src in ordered) {
            try {
                val jsText = httpGet(src, embedUrl.ifBlank { referer }, false)
                val extracted = AnikotoStreamCrypto.extractKeysFromScriptText(jsText)
                if (extracted != null) {
                    if (host.isNotBlank()) scriptKeysCache[host] = CachedKeys(extracted, now)
                    return extracted
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun fetchCdnHealth(
        schemeAndHost: String,
        referer: String,
        httpGet: (url: String, ref: String, ajax: Boolean) -> String
    ): CdnHealthInfo? {
        val now = System.currentTimeMillis()
        cdnHealthCache[schemeAndHost]?.let { cached ->
            if (now - cached.fetchedAtMs < HEALTH_TTL_MS) return cached
        }
        return try {
            val jsonStr = httpGet("$schemeAndHost/lib/check_domain.json", referer, false)
            if (jsonStr.isBlank()) return null
            val jo = JSONObject(jsonStr)
            val fallback = jo.optString("fallback", "")
                .trim()
                .lowercase()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .trimEnd('.')
                .takeIf { it.isNotBlank() }
            val failed = linkedSetOf<String>()
            val arr = jo.optJSONArray("failed")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val f = arr.optString(i, "")
                        .trim()
                        .lowercase()
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .substringBefore('/')
                        .trimEnd('.')
                    if (f.isNotBlank()) failed.add(f)
                }
            }
            CdnHealthInfo(fallback, failed, now).also { cdnHealthCache[schemeAndHost] = it }
        } catch (_: Exception) {
            null
        }
    }

    fun resolveMegaplayStream(
        embedUrl: String,
        host: String,
        html: String,
        referer: String,
        serverName: String,
        localDefaultKeys: MegaPlayScriptKeys? = null,
        httpGet: (url: String, ref: String, ajax: Boolean) -> String,
        selectBestSourceFile: (JSONArray?) -> String?,
        extractSubtitlesFromTracks: (JSONArray?) -> List<AnikotoSubtitle>
    ): AnikotoStream {
        val id = FILE_TITLE_REGEX.find(html)?.groupValues?.get(1)
            ?: JSON_ID_REGEX.find(html)?.groupValues?.get(1)
            ?: embedUrl.substringBefore('?').split("/").firstOrNull { seg ->
                seg.isNotEmpty() && seg.all { it.isDigit() }
            }

        val subs = mutableListOf<AnikotoSubtitle>()
        var usedKeys: MegaPlayScriptKeys? = localDefaultKeys
        val scheme = runCatching { URI(embedUrl).scheme }.getOrNull().takeIf { !it.isNullOrBlank() } ?: "https"
        val baseHostUrl = "$scheme://$host"
        val sParam = S_PARAM_REGEX.find(embedUrl)?.groupValues?.get(1)?.let { URLEncoder.encode(it, "UTF-8") }
        val health = fetchCdnHealth(baseHostUrl, referer, httpGet)

        fun fetchSource(cdn: String?): String? {
            if (id.isNullOrBlank()) return null
            val encodedId = URLEncoder.encode(id, "UTF-8")
            val querySuffix = if (cdn != null) "?id=$encodedId&s=$cdn" else "?id=$encodedId"
            val endpoints = listOf(
                "$baseHostUrl/stream/getSources$querySuffix",
                "$baseHostUrl/stream/getSourcesNew$querySuffix"
            )

            for (endpoint in endpoints) {
                try {
                    val dataStr = httpGet(endpoint, referer, true)
                    if (dataStr.isBlank()) continue
                    val data = JSONObject(dataStr)

                    if (cdn == sParam) {
                        val trackSubs = extractSubtitlesFromTracks(data.optJSONArray("tracks"))
                        if (trackSubs.isNotEmpty()) {
                            subs.clear()
                            subs.addAll(trackSubs)
                        }
                    }

                    var resolvedUrl = data.optJSONObject("sources")?.optString("file")?.takeIf { it.isNotBlank() }
                        ?: selectBestSourceFile(data.optJSONArray("sources"))

                    if (resolvedUrl.isNullOrBlank() && data.has("enc")) {
                        val encPayload = data.optString("enc")
                        if (encPayload.isNotBlank()) {
                            var keys = usedKeys ?: resolveKeysForEmbed(embedUrl, html, referer, httpGet)
                            if (keys != null) {
                                val decrypted = AnikotoStreamCrypto.decryptAesCbcString(
                                    encPayload,
                                    keys.sourceEncKey,
                                    keys.sourceEncIv
                                )
                                val candidateUrl = AnikotoStreamCrypto.parseDecryptedSourceUrl(decrypted, selectBestSourceFile)
                                    ?: run {
                                        // Refresh cached script keys once in case keys rotated
                                        keys = resolveKeysForEmbed(embedUrl, html, referer, httpGet, forceRefresh = true)
                                        val retried = keys?.let {
                                            AnikotoStreamCrypto.decryptAesCbcString(
                                                encPayload,
                                                it.sourceEncKey,
                                                it.sourceEncIv
                                            )
                                        }
                                        AnikotoStreamCrypto.parseDecryptedSourceUrl(retried, selectBestSourceFile)
                                    }
                                if (!candidateUrl.isNullOrBlank()) {
                                    usedKeys = keys
                                    resolvedUrl = AnikotoStreamCrypto.signMegaPlayUrl(candidateUrl, keys.cdnTokenSecret)
                                }
                            }
                        }
                    }

                    if (!resolvedUrl.isNullOrBlank()) return resolvedUrl
                } catch (e: Exception) {
                    Log.w(TAG, "MegaPlay getSources error on $endpoint: ${e.message}")
                }
            }
            return null
        }

        val baseStreamUrl = fetchSource(sParam)
        if (baseStreamUrl.isNullOrBlank()) {
            return AnikotoStream(
                embedUrl = embedUrl,
                m3u8 = null,
                referer = referer,
                subtitles = subs,
                serverName = serverName,
                type = "iframe"
            )
        }

        // Replace dead/failed CDN hosts using live check_domain.json fallback (avoiding hardcoded parked domains)
        val fallbackHost = health?.fallbackHost
        val urlHost = runCatching { URI(baseStreamUrl).host?.lowercase().orEmpty() }.getOrDefault("")
        val finalStreamUrl = if (!fallbackHost.isNullOrBlank() &&
            (urlHost == "mewstream.buzz" || health.failedHosts.contains(urlHost))
        ) {
            runCatching {
                val u = URI(baseStreamUrl)
                val pathPart = u.rawPath ?: ""
                val queryPart = u.rawQuery?.let { "?$it" } ?: ""
                "https://$fallbackHost$pathPart$queryPart"
            }.getOrDefault(baseStreamUrl)
        } else {
            baseStreamUrl
        }

        if (usedKeys == null && embedUrl.contains("videojs", ignoreCase = true)) {
            usedKeys = resolveKeysForEmbed(embedUrl, html, referer, httpGet)
        }

        val cdnSecrets = listOfNotNull(
            usedKeys?.cdnTokenSecret,
            localDefaultKeys?.cdnTokenSecret,
            if (usedKeys?.cdnTokenSecret.isNullOrBlank()) {
                runCatching { resolveKeysForEmbed(embedUrl, html, referer, httpGet) }.getOrNull()?.cdnTokenSecret
            } else {
                null
            }
        ).filter { it.isNotBlank() }.distinct()

        // Both Vidstream embeds expose the same file on MegaPlay's alternate CDN.
        // Resolve it only on failure, using this file ID (including its audio choice).
        val mirror = if (serverName.startsWith("Vidstream", ignoreCase = true) &&
            host.equals("megaplay.buzz", ignoreCase = true) && sParam == null
        ) {
            VidstreamMirror(finalStreamUrl, { fetchSource("bcdn") }, { httpGet(it, referer, false) })
        } else null

        return buildPlayableStream(
            embedUrl = embedUrl,
            streamUrl = finalStreamUrl,
            referer = referer,
            subtitles = subs,
            serverName = serverName,
            encKey = usedKeys?.sourceEncKey,
            encIv = usedKeys?.sourceEncIv,
            fallbackHost = fallbackHost,
            cdnTokenSecrets = cdnSecrets,
            mirror = mirror
        )
    }

    fun buildPlayableStream(
        embedUrl: String,
        streamUrl: String,
        referer: String?,
        subtitles: List<AnikotoSubtitle>,
        serverName: String,
        encKey: String? = null,
        encIv: String? = null,
        fallbackHost: String? = null,
        altReferers: List<String> = emptyList(),
        cdnTokenSecrets: List<String> = emptyList(),
        mirror: VidstreamMirror? = null
    ): AnikotoStream {
        val streamType = AnikotoStreamCrypto.inferStreamType(streamUrl)
        Log.w(
            TAG,
            "stream ready server=$serverName type=$streamType url=${streamUrl.substringBefore('?')} " +
                "hasToken=${streamUrl.contains("token=")} secrets=${cdnTokenSecrets.size} referer=$referer"
        )
        val finalUrl = if (streamType == "hls") {
            try {
                AnikotoProxyServer.registerMasterPlaylist(
                    masterUrl = streamUrl,
                    referer = referer ?: "",
                    encKey = encKey,
                    encIv = encIv,
                    fallbackHost = fallbackHost,
                    altReferers = altReferers,
                    cdnTokenSecrets = cdnTokenSecrets,
                    mirror = mirror
                )
            } catch (e: Exception) {
                Log.w(TAG, "Proxy registration failed, returning raw URL: ${e.message}")
                streamUrl
            }
        } else {
            streamUrl
        }
        return AnikotoStream(
            embedUrl = embedUrl,
            m3u8 = finalUrl,
            referer = referer,
            subtitles = subtitles,
            serverName = serverName,
            type = streamType
        )
    }

    fun normalizeEpisodeMapperSlug(parts: List<String>, epNumFallback: String): String {
        val explicitSlug = parts.getOrNull(5)?.trim()
        if (!explicitSlug.isNullOrBlank()) return explicitSlug
        val cleaned = epNumFallback.trim()
        return if (cleaned.endsWith(".0")) cleaned.removeSuffix(".0") else cleaned
    }

    fun normalizeMapperKey(rawKey: String): String {
        val clean = rawKey.trim().lowercase().replace(Regex("""[\s_-]+$"""), "")
        return when (clean) {
            "kiwi-stream", "kiwi" -> "animepahe"
            "vidstream" -> "gogoanime"
            "vibe-stream" -> "anivibe"
            else -> clean
        }
    }

    fun generateMapperSvId(sourceKey: String): String {
        val norm = normalizeMapperKey(sourceKey)
        if (norm.isEmpty()) return ""
        val first = norm[0].code
        return buildString(3) {
            for (i in 0 until 3) {
                append((((first + 100 * i) % 26) + 97).toChar())
            }
        }
    }

    fun isExternalBlockedDownloadUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        if (lower.isBlank()) return true
        val host = runCatching { URI(lower).host.orEmpty() }.getOrDefault("")
        return host == "pahe.nekostream.site" ||
            host.startsWith("testpahe.") ||
            host == "kwik.cx" ||
            host.endsWith(".kwik.cx") ||
            host == "kwik.si" ||
            host.endsWith(".kwik.si") ||
            lower.contains("pahe.nekostream.site") ||
            lower.contains("testpahe.")
    }

    fun selectBestDownloadUrl(downloads: Map<String, String>): String? {
        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE
        for ((quality, rawUrl) in downloads) {
            val url = rawUrl.trim()
            if (url.isBlank() || isExternalBlockedDownloadUrl(url)) continue
            val meta = "$quality $url".lowercase()
            val score = when {
                meta.contains("2160") || meta.contains("4k") || meta.contains("uhd") -> 110
                meta.contains("1440") || meta.contains("qhd") || meta.contains("2k") -> 105
                meta.contains("1080") || meta.contains("fhd") -> 100
                meta.contains("720") || meta.contains("hd") -> 75
                meta.contains("480") -> 50
                meta.contains("360") -> 30
                url.contains(".m3u8", ignoreCase = true) -> 90
                else -> 60
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }

    fun parseMapperCandidates(mapperJsonStr: String): List<MappedServerCandidate> {
        if (mapperJsonStr.isBlank()) return emptyList()
        val data = runCatching { JSONObject(mapperJsonStr) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<MappedServerCandidate>()
        val keys = data.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            if (rawKey.equals("status", ignoreCase = true)) continue
            val sourceObj = data.optJSONObject(rawKey) ?: continue
            val normKey = normalizeMapperKey(rawKey)
            val displayName = when (normKey) {
                "animepahe" -> "Kiwi Stream"
                "gogoanime" -> "Vidstream"
                "anivibe" -> "Vibe-Stream"
                else -> rawKey.trim().replaceFirstChar { it.uppercaseChar() }
            }
            val svId = generateMapperSvId(normKey)

            for (audioType in listOf("sub", "dub")) {
                val entry = sourceObj.optJSONObject(audioType) ?: continue
                val url = entry.optString("url", "")
                    .trim()
                    .takeIf { it.isNotBlank() && !isExternalBlockedDownloadUrl(it) }

                val downloads = LinkedHashMap<String, String>()
                val dlObj = entry.optJSONObject("download")
                if (dlObj != null) {
                    val dlKeys = dlObj.keys()
                    while (dlKeys.hasNext()) {
                        val q = dlKeys.next()
                        val dlUrl = dlObj.optString(q, "").trim()
                        if (dlUrl.startsWith("http", ignoreCase = true) && !isExternalBlockedDownloadUrl(dlUrl)) {
                            downloads[q] = dlUrl
                        }
                    }
                }

                if (!url.isNullOrBlank() || downloads.isNotEmpty()) {
                    out.add(
                        MappedServerCandidate(
                            sourceKey = rawKey,
                            displayName = displayName,
                            audioType = audioType,
                            url = url,
                            svId = svId,
                            downloadUrls = downloads
                        )
                    )
                }
            }
        }
        return out
    }

    fun unwrapKiwiAjaxResult(rawResultUrl: String?): String? {
        val trimmed = rawResultUrl?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val resolved = if (trimmed.contains("#")) {
            val fragment = trimmed.substringAfter("#").trim()
            val decoded = AnikotoStreamCrypto.decodeBase64Flexible(fragment)
                ?.let { String(it, Charsets.UTF_8).trim() }
            if (!decoded.isNullOrBlank() && decoded.startsWith("http", ignoreCase = true)) {
                decoded
            } else if (trimmed.startsWith("http", ignoreCase = true)) {
                trimmed
            } else {
                null
            }
        } else {
            trimmed.takeIf { it.startsWith("http", ignoreCase = true) }
        }
        return resolved?.takeIf { !isExternalBlockedDownloadUrl(it) }
    }
}
