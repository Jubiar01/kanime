package com.kanime.plugin.kanimeheaven

import android.util.Log
import com.kanime.plugin.kanimeheaven.models.HeavenEpisode
import com.kanime.plugin.kanimeheaven.models.HeavenSearchResult
import com.kanime.plugin.kanimeheaven.models.HeavenServer
import com.kanime.plugin.kanimeheaven.models.HeavenStream
import com.kanime.plugin.kanimeheaven.models.HeavenSubtitle
import org.jsoup.Jsoup
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

object KAnimeHeaven {

    private const val TAG = "KAnimeHeaven"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5
    private const val MIN_ACCEPT_SCORE = 60
    private const val EPISODE_CACHE_TTL_MS = 5 * 60_000L
    private const val STREAM_CACHE_TTL_MS = 10 * 60_000L

    var baseUrl: String = "https://animeheaven.me"

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private val TYPE_INDICATOR_WORDS = setOf(
        "ova", "ona", "special", "specials", "movie", "film", "recap", "picture", "pv",
        "season", "part", "cour", "saga"
    )

    // First-party session cookies persisted across search -> anime.php -> gate.php requests
    private val cookieJar = ConcurrentHashMap<String, String>()

    private data class CacheEntry<T>(val value: T, val expiresAtMs: Long)
    private val searchCache = ConcurrentHashMap<String, CacheEntry<List<HeavenSearchResult>>>()
    private val episodesCache = ConcurrentHashMap<String, CacheEntry<List<HeavenEpisode>>>()
    private val streamCache = ConcurrentHashMap<String, CacheEntry<HeavenStream>>()

    private fun <T> cacheGet(map: ConcurrentHashMap<String, CacheEntry<T>>, key: String): T? {
        val entry = map[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    private fun <T> cacheSet(map: ConcurrentHashMap<String, CacheEntry<T>>, key: String, value: T, ttlMs: Long) {
        map[key] = CacheEntry(value, System.currentTimeMillis() + ttlMs)
    }

    private fun captureCookies(conn: HttpURLConnection) {
        try {
            for ((headerName, values) in conn.headerFields) {
                if (headerName != null && headerName.equals("Set-Cookie", ignoreCase = true) && values != null) {
                    for (raw in values) {
                        val pair = raw.substringBefore(";").trim()
                        val eqIdx = pair.indexOf('=')
                        if (eqIdx > 0) {
                            val name = pair.substring(0, eqIdx).trim()
                            val value = pair.substring(eqIdx + 1).trim()
                            if (name.isNotEmpty() && value.isNotEmpty()) {
                                cookieJar[name] = value
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Ignore malformed Set-Cookie headers
        }
    }

    private fun buildCookieHeader(episodeKey: String? = null): String {
        val merged = LinkedHashMap<String, String>(cookieJar)
        if (!episodeKey.isNullOrBlank()) {
            merged["key"] = episodeKey
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun absoluteUrl(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            URI(baseUrl).resolve(raw).toString()
        } catch (_: Exception) {
            raw
        }
    }

    private fun openConnection(
        url: String,
        method: String = "GET",
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var currentUrl = url
        repeat(MAX_REDIRECTS + 1) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Referer", "$baseUrl/")
                val cookies = buildCookieHeader()
                if (cookies.isNotBlank()) {
                    setRequestProperty("Cookie", cookies)
                }
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            captureCookies(conn)
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                if (!location.isNullOrBlank()) {
                    conn.disconnect()
                    currentUrl = URI(currentUrl).resolve(location).toString()
                    return@repeat
                }
            }
            return conn
        }
        throw IOException("Too many redirects for $url")
    }

    private fun httpGet(url: String, extraHeaders: Map<String, String> = emptyMap()): String {
        val conn = openConnection(url, method = "GET", extraHeaders = extraHeaders)
        return try {
            if (conn.responseCode !in 200..299) return ""
            val rawStream = conn.inputStream
            val stream = if ("gzip".equals(conn.contentEncoding, ignoreCase = true)) {
                GZIPInputStream(rawStream)
            } else {
                rawStream
            }
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    // ── Title Normalization & Scoring (ported from Anivault animeheaven.ts) ──

    private fun normalizeTitle(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun significantWords(s: String): List<String> =
        s.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }

    private fun addsUnrequestedTypeIndicator(query: String, candidateTitle: String): Boolean {
        val queryWords = significantWords(query).toSet()
        return significantWords(candidateTitle).any { w ->
            TYPE_INDICATOR_WORDS.contains(w) && !queryWords.contains(w)
        }
    }

    fun scoreTitle(query: String, title: String): Int {
        val needle = normalizeTitle(query)
        val hay = normalizeTitle(title)
        if (needle.isBlank() || hay.isBlank()) return 0
        if (hay == needle) return 100

        val ratio = minOf(needle.length, hay.length).toDouble() / maxOf(needle.length, hay.length).toDouble()
        val queryIsLonger = needle.length > hay.length
        val missingWords = if (queryIsLonger) {
            significantWords(query).size - significantWords(title).size
        } else {
            0
        }

        val candidateAddsSpinoffMarker = !queryIsLonger && addsUnrequestedTypeIndicator(query, title)

        if (hay.startsWith(needle) || needle.startsWith(hay)) {
            if (queryIsLonger && missingWords >= 2) return (ratio * 30).toInt()
            if (candidateAddsSpinoffMarker) return (ratio * 30).toInt()
            return if (ratio >= 0.6) 80 else (ratio * 60).toInt()
        }
        if (hay.contains(needle) || needle.contains(hay)) {
            if (queryIsLonger && missingWords >= 2) return (ratio * 25).toInt()
            if (candidateAddsSpinoffMarker) return (ratio * 25).toInt()
            return if (ratio >= 0.6) 60 else (ratio * 45).toInt()
        }

        var matches = 0
        for (ch in needle) {
            if (hay.contains(ch)) matches++
        }
        return ((matches.toDouble() / maxOf(needle.length, 1).toDouble()) * 40).toInt()
    }

    // ── Search & ID Resolution ─────────────────────────────────

    fun searchAnimeHeaven(query: String): List<HeavenSearchResult> {
        val cacheKey = query.lowercase().trim()
        cacheGet(searchCache, cacheKey)?.let { return it }

        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val html = httpGet(
                url = "$baseUrl/fastsearch.php?xhr=1&s=$encoded",
                extraHeaders = mapOf(
                    "Accept" to "text/html,*/*",
                    "Referer" to "$baseUrl/"
                )
            )
            if (html.isBlank()) return emptyList()

            val doc = Jsoup.parse(html)
            val results = mutableListOf<HeavenSearchResult>()

            for (el in doc.select("""a[href*="anime.php?"]""")) {
                val href = el.attr("href")
                val id = href.substringAfter("?", "").trim()
                val title = el.selectFirst(".fastname")?.text()?.trim().orEmpty()
                    .ifBlank { el.selectFirst("img")?.attr("alt")?.trim().orEmpty() }
                if (id.isBlank() || title.isBlank()) continue
                val imgSrc = el.selectFirst("img")?.attr("src").orEmpty()
                results.add(
                    HeavenSearchResult(
                        id = id,
                        title = title,
                        url = absoluteUrl("/anime.php?$id"),
                        image = imgSrc.takeIf { it.isNotBlank() }?.let { absoluteUrl(it) }
                    )
                )
            }

            if (results.isNotEmpty()) {
                cacheSet(searchCache, cacheKey, results, EPISODE_CACHE_TTL_MS)
            }
            results
        } catch (e: Exception) {
            Log.e(TAG, "searchAnimeHeaven error", e)
            emptyList()
        }
    }

    fun findAnimeHeavenId(title: String): String? {
        val noPossessive = title.replace(Regex("[’']s\\b", RegexOption.IGNORE_CASE), "")
        val noApostrophe = title.replace(Regex("[’']"), "")
        val rawVariants = listOf(
            title,
            noPossessive,
            noApostrophe,
            noPossessive.replace("+", " "),
            title.replace("+", " "),
            title.split(Regex("[:(|-]")).firstOrNull()?.trim(),
            noPossessive.split(Regex("[:(|-]")).firstOrNull()?.trim(),
            noApostrophe.split(Regex("\\s+")).take(2).joinToString(" "),
            noPossessive.split(Regex("\\s+")).take(2).joinToString(" "),
            noApostrophe.split(Regex("\\s+")).firstOrNull(),
            noPossessive.split(Regex("\\s+")).firstOrNull()
        )
        val variants = rawVariants
            .mapNotNull { it?.trim() }
            .filter { it.length >= 3 }
            .distinct()

        val allResults = mutableListOf<HeavenSearchResult>()
        for (variant in variants) {
            val hits = searchAnimeHeaven(variant)
            allResults.addAll(hits)
            if (hits.any { scoreTitle(title, it.title) >= 80 }) break
        }

        val unique = allResults.distinctBy { it.id }
        if (unique.isEmpty()) return null

        val best = unique
            .map { it to scoreTitle(title, it.title) }
            .maxByOrNull { it.second } ?: return null

        return if (best.second >= MIN_ACCEPT_SCORE) best.first.id else null
    }

    // ── Episode List ───────────────────────────────────────────

    fun getHeavenEpisodes(animeId: String): List<HeavenEpisode> {
        cacheGet(episodesCache, animeId)?.let { return it }

        val episodes = mutableListOf<HeavenEpisode>()
        try {
            val html = httpGet("$baseUrl/anime.php?$animeId")
            if (html.isBlank()) return emptyList()

            val doc = Jsoup.parse(html)
            val gateCheckRegex = Regex("""(?:gate[ha]\s*\(|gate\.php|episode)""", RegexOption.IGNORE_CASE)
            val quotedKeyRegex = Regex("""gate[ha]\s*\(\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            val unquotedKeyRegex = Regex("""gate[ha]\s*\(\s*([^,)\s]+)""", RegexOption.IGNORE_CASE)
            val hrefKeyRegex = Regex("""[?&](?:key|id)=([^&#]+)""", RegexOption.IGNORE_CASE)
            val epWordNumRegex = Regex("""episode\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
            val bareNumRegex = Regex("""^([0-9]+(?:\.[0-9]+)?)$""")

            for (el in doc.select("a")) {
                val onmouseover = el.attr("onmouseover")
                val onclick = el.attr("onclick")
                val href = el.attr("href")
                val text = el.text().replace(Regex("\\s+"), " ").trim()
                val attrs = "$onmouseover $onclick $href"

                if (!gateCheckRegex.containsMatchIn("$attrs $text")) continue

                val rawKey = quotedKeyRegex.find(attrs)?.groupValues?.get(1)
                    ?: unquotedKeyRegex.find(attrs)?.groupValues?.get(1)?.trim('\'', '"')
                    ?: hrefKeyRegex.find(href)?.groupValues?.get(1)
                    ?: continue

                val rawNum = el.selectFirst(".watch2")?.text()?.trim().orEmpty()
                    .ifBlank { epWordNumRegex.find(text)?.groupValues?.get(1).orEmpty() }
                    .ifBlank { bareNumRegex.find(text)?.groupValues?.get(1).orEmpty() }

                val num = rawNum.replaceFirst(Regex("^0+(\\d)"), "$1").toDoubleOrNull() ?: continue
                val decodedKey = try {
                    URLDecoder.decode(rawKey, "UTF-8")
                } catch (_: Exception) {
                    rawKey
                }
                if (decodedKey.isBlank()) continue

                episodes.add(
                    HeavenEpisode(
                        num = num,
                        id = "$animeId::$decodedKey",
                        title = "Episode $rawNum"
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "getHeavenEpisodes error", e)
        }

        val unique = episodes.distinctBy { it.id }.sortedBy { it.num }
        if (unique.isNotEmpty()) {
            cacheSet(episodesCache, animeId, unique, EPISODE_CACHE_TTL_MS)
        }
        return unique
    }

    // ── Server List ────────────────────────────────────────────

    fun getHeavenServers(episodeId: String): List<HeavenServer> {
        if (episodeId.isBlank()) return emptyList()
        return listOf(
            HeavenServer(
                name = "AnimeHeaven",
                sourceId = episodeId,
                type = "sub"
            )
        )
    }

    // ── Stream Extraction (gate.php -> direct MP4) ─────────────

    fun getHeavenStream(sourceId: String): HeavenStream? {
        if (sourceId.isBlank()) return null

        val parts = sourceId.split("::", limit = 2)
        val animeId = if (parts.size == 2) parts[0] else null
        val episodeKey = if (parts.size == 2) parts[1] else sourceId
        if (episodeKey.isBlank()) return null

        cacheGet(streamCache, episodeKey)?.let { return it }

        val referer = if (!animeId.isNullOrBlank()) "$baseUrl/anime.php?$animeId" else "$baseUrl/"

        return try {
            // Prime first-party cookies if the ContentProvider process started fresh
            if (cookieJar.isEmpty() && !animeId.isNullOrBlank()) {
                httpGet("$baseUrl/anime.php?$animeId")
            }

            val html = httpGet(
                url = "$baseUrl/gate.php",
                extraHeaders = mapOf(
                    "Cookie" to buildCookieHeader(episodeKey),
                    "Referer" to referer,
                    "Origin" to baseUrl,
                    "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                    "Cache-Control" to "no-cache",
                    "Sec-Fetch-Dest" to "document",
                    "Sec-Fetch-Mode" to "navigate",
                    "Sec-Fetch-Site" to "same-origin"
                )
            )
            if (html.isBlank()) return null

            val doc = Jsoup.parse(html)
            val normalizedBody = doc.text().replace(Regex("\\s+"), " ")

            // Reject AnimeHeaven's gate placeholder player page
            if (Regex("""watch\s+episode\s+on\s+animeheaven\.me""", RegexOption.IGNORE_CASE)
                    .containsMatchIn(normalizedBody)
            ) {
                return null
            }

            val primary = selectBestVideoSource(doc) ?: return null

            // Extract soft subtitle tracks (<track kind="subtitles|captions" src="...">) so the player can toggle them cleanly
            val extractedSubtitles = doc.select("video track[src], track[src]")
                .mapNotNull { track ->
                    val kind = track.attr("kind").trim().lowercase()
                    if (kind == "thumbnails" || kind == "chapters" || kind == "metadata" || kind == "descriptions") {
                        return@mapNotNull null
                    }
                    val rawSrc = track.attr("src").trim()
                    if (rawSrc.isBlank()) return@mapNotNull null
                    val subUrl = absoluteUrl(rawSrc)
                    if (!subUrl.startsWith("http://", ignoreCase = true) && !subUrl.startsWith("https://", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    if (subUrl.contains("thumbnail", ignoreCase = true) || subUrl.contains("sprite", ignoreCase = true)) {
                        return@mapNotNull null
                    }
                    val label = track.attr("label").trim()
                        .ifBlank {
                            when (track.attr("srclang").trim().lowercase()) {
                                "en", "eng", "en-us", "en-gb" -> "English"
                                "es", "spa" -> "Spanish"
                                "pt", "por" -> "Portuguese"
                                "fr", "fre", "fra" -> "French"
                                "id", "ind" -> "Indonesian"
                                "ja", "jpn" -> "Japanese"
                                "" -> "English"
                                else -> track.attr("srclang").trim().uppercase()
                            }
                        }
                    HeavenSubtitle(
                        lang = label,
                        url = subUrl,
                        isDefault = track.hasAttr("default")
                    )
                }
                .distinctBy { it.url }

            val stream = HeavenStream(
                embedUrl = primary,
                streamUrl = primary,
                referer = referer,
                subtitles = extractedSubtitles,
                serverName = "AnimeHeaven",
                type = "mp4"
            )
            cacheSet(streamCache, episodeKey, stream, STREAM_CACHE_TTL_MS)
            stream
        } catch (e: Exception) {
            Log.e(TAG, "getHeavenStream error", e)
            null
        }
    }

    internal fun selectBestVideoSource(doc: org.jsoup.nodes.Document): String? {
        val candidates = doc.select("video source")
            .mapNotNull { el ->
                val rawSrc = el.attr("src").trim()
                if (rawSrc.isBlank()) return@mapNotNull null
                val url = absoluteUrl(rawSrc)
                if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                    return@mapNotNull null
                }
                val meta = listOf(
                    url,
                    el.attr("label"),
                    el.attr("res"),
                    el.attr("data-res"),
                    el.attr("size"),
                    el.attr("title")
                ).joinToString(" ").lowercase()
                val isMp4 = Regex("""\.mp4(?:$|\?)""", RegexOption.IGNORE_CASE).containsMatchIn(url) ||
                    el.attr("type").contains("mp4", ignoreCase = true)
                val isHardsub = meta.contains("hardsub")
                val resScore = when {
                    Regex("""\b(2160p?|4k|uhd)\b""").containsMatchIn(meta) -> 500
                    Regex("""\b(1440p?|qhd|2k)\b""").containsMatchIn(meta) -> 400
                    Regex("""\b1080p?\b|fhd""").containsMatchIn(meta) -> 300
                    Regex("""\b720p?\b|\bhd\b""").containsMatchIn(meta) -> 200
                    Regex("""\b480p?\b|\bsd\b""").containsMatchIn(meta) -> 100
                    Regex("""\b360p?\b""").containsMatchIn(meta) -> 50
                    else -> 150
                }
                Triple(url, isMp4 to !isHardsub, resScore)
            }
            .distinctBy { it.first }

        return candidates
            .sortedWith(
                compareByDescending<Triple<String, Pair<Boolean, Boolean>, Int>> { it.second.first }
                    .thenByDescending { it.second.second }
                    .thenByDescending { it.third }
            )
            .firstOrNull()
            ?.first
    }

    // ── Connectivity Check ─────────────────────────────────────

    fun testConnection(): Pair<Boolean, String> {
        val start = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(baseUrl, method = "HEAD")
            val code = conn.responseCode
            val ms = System.currentTimeMillis() - start
            if (code in 200..399) {
                Pair(true, "Online (HTTP $code) • ${ms}ms")
            } else {
                Pair(false, "HTTP $code • ${ms}ms")
            }
        } catch (e: Exception) {
            Pair(false, "Connection failed: ${e.localizedMessage ?: "timeout"}")
        } finally {
            conn?.disconnect()
        }
    }
}
