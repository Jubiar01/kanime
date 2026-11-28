package com.kanime.plugin.kreanime

import android.util.Log
import com.kanime.plugin.kreanime.crypto.FlixCrypto
import com.kanime.plugin.kreanime.models.*
import com.kanime.plugin.kreanime.proxy.FlixProxyServer
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

object KReanime {

    private const val TAG = "KReanime"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5

    var baseUrl: String = "https://reanime.cz"
    private const val FALLBACK_BASE_URL: String = "https://reanime.to"
    private const val FLIX_BASE_URL: String = "https://flixcloud.cc"

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private fun openConnection(
        url: String,
        method: String = "GET",
        referer: String? = null,
        isAjax: Boolean = false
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
                setRequestProperty(
                    "Accept",
                    if (isAjax) "*/*" else "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                )
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Connection", "keep-alive")
                setRequestProperty("Referer", referer ?: "$baseUrl/")
                if (isAjax) {
                    setRequestProperty("X-Requested-With", "XMLHttpRequest")
                }
            }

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

    private fun httpGet(url: String, referer: String? = null, isAjax: Boolean = false): String {
        val conn = openConnection(url, method = "GET", referer = referer, isAjax = isAjax)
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

    internal fun getEmbedHtmlForTest(url: String): String {
        return httpGet(url, referer = "$baseUrl/")
    }

    // ── Title Scoring ──────────────────────────────────────────
    private fun normalizeTitle(title: String): String {
        return title.lowercase()
            .replace("&", " and ")
            .replace(Regex("[’']"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    fun scoreTitle(query: String, title: String): Int {
        val needle = normalizeTitle(query)
        val hay = normalizeTitle(title)
        if (needle.isBlank() || hay.isBlank()) return 0
        if (hay == needle) return 100
        if (hay.startsWith("$needle ") || hay.startsWith("$needle:")) return 90

        val queryTokens = needle.split(" ").filter { it.isNotBlank() }
        val titleTokens = hay.split(" ").filter { it.isNotBlank() }
        if (queryTokens.isEmpty() || titleTokens.isEmpty()) return 0

        val overlap = queryTokens.count { titleTokens.contains(it) }
        val queryCoverage = overlap.toDouble() / queryTokens.size
        val titleCoverage = overlap.toDouble() / titleTokens.size

        if (queryTokens.size == 1 && titleTokens.contains(queryTokens.first())) return 80
        if (queryCoverage >= 0.9 && titleCoverage >= 0.6) return 75
        if (queryCoverage >= 0.8) return 65
        return 0
    }

    // ── Connection Test ────────────────────────────────────────
    fun testConnection(): Pair<Boolean, String> {
        val start = System.currentTimeMillis()
        val hosts = listOf(baseUrl, FALLBACK_BASE_URL)
        for (host in hosts) {
            try {
                val url = "$host/api/v1/search?q=frieren&limit=1"
                val json = httpGet(url, referer = "$host/", isAjax = true)
                if (json.isNotBlank() && json.contains("results")) {
                    baseUrl = host
                    val elapsed = System.currentTimeMillis() - start
                    return Pair(true, "Connected to ReAnime (${elapsed}ms)")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Connection probe failed for $host: ${e.message}")
            }
        }
        return Pair(false, "Failed to connect to ReAnime servers")
    }

    // ── Search & Slug Resolution ───────────────────────────────
    fun search(query: String): List<ReanimeSearchResult> {
        if (query.isBlank()) return emptyList()
        val enc = URLEncoder.encode(query, "UTF-8")
        val endpoints = listOf(
            "$baseUrl/api/v1/search?q=$enc&limit=20",
            "$FALLBACK_BASE_URL/api/v1/search?q=$enc&limit=20",
            "$baseUrl/api/search?q=$enc&limit=20"
        )

        for (url in endpoints) {
            try {
                val raw = httpGet(url, referer = "$baseUrl/", isAjax = true)
                if (raw.isBlank()) continue
                val jo = JSONObject(raw)
                val resultsArray = jo.optJSONArray("results") ?: jo.optJSONArray("data") ?: continue
                val list = mutableListOf<ReanimeSearchResult>()
                for (i in 0 until resultsArray.length()) {
                    val item = resultsArray.getJSONObject(i)
                    val animeId = item.optString("anime_id").ifBlank { item.optString("id") }
                    if (animeId.isBlank()) continue

                    val titleObj = item.optJSONObject("title")
                    val title = titleObj?.optString("english")?.takeIf { it.isNotBlank() }
                        ?: titleObj?.optString("romaji")?.takeIf { it.isNotBlank() }
                        ?: item.optString("title", animeId)

                    val romaji = titleObj?.optString("romaji")
                    val anilistId = item.optInt("anilist_id", 0).takeIf { it > 0 }
                    val malId = item.optInt("mal_id", 0).takeIf { it > 0 }
                    val cover = item.optJSONObject("cover_image")?.optString("large")
                        ?: item.optJSONObject("cover_image")?.optString("extra_large")
                        ?: item.optString("thumbnail")

                    val episodesCount = item.optInt("episodes", 0).takeIf { it > 0 }
                    val subbedCount = item.optInt("subbed", 0).takeIf { it > 0 }
                    val dubbedCount = item.optInt("dubbed", 0).takeIf { it > 0 }

                    list.add(
                        ReanimeSearchResult(
                            animeId = animeId,
                            title = title,
                            romajiTitle = romaji,
                            anilistId = anilistId,
                            malId = malId,
                            coverImage = cover,
                            episodesCount = episodesCount,
                            subbedCount = subbedCount,
                            dubbedCount = dubbedCount
                        )
                    )
                }
                if (list.isNotEmpty()) return list
            } catch (e: Exception) {
                Log.w(TAG, "Search error on $url: ${e.message}")
            }
        }
        return emptyList()
    }

    fun findSlug(title: String): String? {
        val results = search(title)
        if (results.isEmpty()) return null

        var bestMatch: ReanimeSearchResult? = null
        var bestScore = 0

        for (item in results) {
            val scoreTitle = scoreTitle(title, item.title)
            val scoreRomaji = item.romajiTitle?.let { scoreTitle(title, it) } ?: 0
            val maxScore = maxOf(scoreTitle, scoreRomaji)

            if (maxScore > bestScore) {
                bestScore = maxScore
                bestMatch = item
            }
        }

        val chosen = if (bestScore >= 60) bestMatch else results.firstOrNull()
        return chosen?.let {
            val aid = it.anilistId ?: 0
            "${it.animeId}|$aid"
        }
    }

    // ── Episode Nodes ──────────────────────────────────────────
    fun getEpisodes(slugParam: String): List<ReanimeEpisode> {
        val parts = slugParam.split("|")
        val animeId = parts[0]
        var anilistId = parts.getOrNull(1)?.toIntOrNull() ?: 0

        if (anilistId <= 0) {
            anilistId = fetchAnilistId(animeId)
        }

        val endpoints = listOf(
            "$baseUrl/api/v1/anime/$animeId/episodes?limit=2000",
            "$FALLBACK_BASE_URL/api/v1/anime/$animeId/episodes?limit=2000",
            "$baseUrl/api/episodes/$animeId"
        )

        for (url in endpoints) {
            try {
                val raw = httpGet(url, referer = "$baseUrl/", isAjax = true)
                if (raw.isBlank()) continue
                val parsed = if (raw.trim().startsWith("[")) {
                    JSONArray(raw)
                } else {
                    val jo = JSONObject(raw)
                    jo.optJSONArray("data") ?: jo.optJSONArray("episodes")
                } ?: continue

                val list = mutableListOf<ReanimeEpisode>()
                for (i in 0 until parsed.length()) {
                    val epObj = parsed.getJSONObject(i)
                    val epNum = epObj.optDouble("episode_number", (i + 1).toDouble())
                    val epTitle = epObj.optString("title").ifBlank { "Episode ${epNum.toInt()}" }
                    val epThumb = epObj.optString("thumbnail").takeIf { it.isNotBlank() }
                    val compoundId = "$animeId:${epNum.toInt()}:$anilistId"

                    list.add(
                        ReanimeEpisode(
                            num = epNum,
                            id = compoundId,
                            title = epTitle,
                            thumbnail = epThumb
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    return list.sortedBy { it.num }
                }
            } catch (e: Exception) {
                Log.w(TAG, "getEpisodes error on $url: ${e.message}")
            }
        }
        return emptyList()
    }

    private fun fetchAnilistId(animeId: String): Int {
        if (animeId.all { it.isDigit() } && animeId.isNotBlank()) {
            val num = animeId.toIntOrNull() ?: 0
            if (num > 0) return num
        }

        val urls = listOf(
            "$baseUrl/api/v1/anime/$animeId",
            "$FALLBACK_BASE_URL/api/v1/anime/$animeId"
        )
        for (u in urls) {
            try {
                val raw = httpGet(u, referer = "$baseUrl/", isAjax = true)
                if (raw.isNotBlank()) {
                    val jo = JSONObject(raw)
                    val aid = jo.optInt("anilist_id", 0).takeIf { it > 0 }
                        ?: jo.optInt("anilist", 0).takeIf { it > 0 }
                    if (aid != null && aid > 0) return aid

                    // Fallback to AniList CDN pattern in cover image (e.g. /bx154587-)
                    val cover = jo.optJSONObject("cover_image")?.toString() ?: ""
                    val m = Regex("""/bx(\d+)-""").find(cover)
                    if (m != null) {
                        val parsed = m.groupValues[1].toIntOrNull()
                        if (parsed != null && parsed > 0) return parsed
                    }
                }
            } catch (_: Exception) {}
        }

        // Fallback: search for the slug/title
        try {
            val searchResults = search(animeId.replace("-", " "))
            val found = searchResults.firstOrNull { it.animeId.equals(animeId, ignoreCase = true) }
                ?: searchResults.firstOrNull()
            if (found?.anilistId != null && found.anilistId > 0) {
                return found.anilistId
            }
        } catch (_: Exception) {}

        return 0
    }

    // ── Server Nodes ───────────────────────────────────────────
    fun getServers(episodeId: String): List<ReanimeServer> {
        val delimiter = when {
            episodeId.contains(":") -> ":"
            episodeId.contains("/") -> "/"
            episodeId.contains("|") -> "|"
            else -> ":"
        }
        val parts = episodeId.split(delimiter)
        val animeId = parts.getOrNull(0)?.trim() ?: episodeId
        var epNum = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 1
        var anilistId = parts.getOrNull(2)?.trim()?.toIntOrNull() ?: 0

        if (epNum <= 0) {
            val numMatch = Regex("""\b(\d+)\b""").find(episodeId)
            if (numMatch != null) {
                epNum = numMatch.groupValues[1].toIntOrNull() ?: 1
            }
        }

        if (anilistId <= 0) {
            anilistId = fetchAnilistId(animeId)
        }

        val serverList = mutableListOf<ReanimeServer>()
        val seenLinks = mutableSetOf<String>()

        // 1. Primary: Query /api/flix/{anilist_id}/{ep}
        if (anilistId > 0) {
            val flixUrls = listOf(
                "$baseUrl/api/flix/$anilistId/$epNum",
                "$FALLBACK_BASE_URL/api/flix/$anilistId/$epNum"
            )
            for (u in flixUrls) {
                try {
                    val raw = httpGet(u, referer = "$baseUrl/", isAjax = true)
                    if (raw.isNotBlank()) {
                        val jo = JSONObject(raw)
                        val serversArray = jo.optJSONArray("servers")
                        if (serversArray != null) {
                            for (i in 0 until serversArray.length()) {
                                val s = serversArray.getJSONObject(i)
                                val link = s.optString("dataLink")
                                if (link.isNotBlank() && !seenLinks.contains(link)) {
                                    seenLinks.add(link)
                                    val name = s.optString("serverName", "HD-2")
                                    val type = s.optString("dataType", "sub").lowercase().let {
                                        if (it.contains("dub")) "dub" else "sub"
                                    }
                                    serverList.add(ReanimeServer(name = name, sourceId = link, type = type))
                                }
                            }
                        }
                    }
                    if (serverList.isNotEmpty()) break
                } catch (e: Exception) {
                    Log.w(TAG, "Error fetching flix servers: ${e.message}")
                }
            }
        }

        // 2. Secondary: Query /api/watch/{slug}/{ep}
        val watchUrls = listOf(
            "$baseUrl/api/watch/$animeId/$epNum",
            "$FALLBACK_BASE_URL/api/watch/$animeId/$epNum"
        )
        for (watchUrl in watchUrls) {
            try {
                val raw = httpGet(watchUrl, referer = "$baseUrl/", isAjax = true)
                if (raw.isNotBlank()) {
                    val jo = JSONObject(raw)
                    val links = jo.optJSONArray("episode_links")
                    if (links != null) {
                        for (i in 0 until links.length()) {
                            val s = links.getJSONObject(i)
                            val link = s.optString("dataLink")
                            if (link.isNotBlank() && !seenLinks.contains(link)) {
                                seenLinks.add(link)
                                val name = s.optString("serverName", "HD-1")
                                val type = s.optString("dataType", "sub").lowercase().let {
                                    if (it.contains("dub")) "dub" else "sub"
                                }
                                serverList.add(ReanimeServer(name = name, sourceId = link, type = type))
                            }
                        }
                    }
                }
                if (serverList.isNotEmpty()) break
            } catch (_: Exception) {}
        }

        // Sort: HD-2 first, then HD-1, then others
        val order = mapOf("HD-2" to 0, "HD-1" to 1, "H-SUB" to 2)
        return serverList.sortedWith(
            compareBy<ReanimeServer> { order[it.name] ?: 9 }
                .thenBy { it.type }
        )
    }

    // ── Stream Extraction ──────────────────────────────────────
    fun getStream(sourceId: String): ReanimeStream? {
        val embedUrl = if (sourceId.startsWith("http")) {
            sourceId
        } else {
            "$FLIX_BASE_URL/e/$sourceId?v=2"
        }

        try {
            val embedHtml = httpGet(embedUrl, referer = "$baseUrl/")
            if (embedHtml.isBlank()) return null

            val result = FlixCrypto.extractFlixcloud(embedHtml, apiBase = FLIX_BASE_URL, referer = "$baseUrl/")

            // If an AES playlistKey is present, proxy through local FlixProxyServer for in-flight manifest decryption
            val playableUrl = if (!result.playlistKey.isNullOrBlank()) {
                try {
                    FlixProxyServer.getProxiedUrl(result.url, result.playlistKey)
                } catch (pe: Exception) {
                    Log.w(TAG, "Proxy setup failed, falling back to direct url: ${pe.message}")
                    result.url
                }
            } else {
                result.url
            }

            val serverName = when {
                embedUrl.contains("v=1") -> "HD-1"
                embedUrl.contains("v=2") -> "HD-2"
                else -> result.serverName
            }

            return ReanimeStream(
                embedUrl = embedUrl,
                streamUrl = playableUrl,
                referer = "$FLIX_BASE_URL/",
                subtitles = result.subtitles,
                serverName = serverName,
                type = "hls"
            )
        } catch (e: Exception) {
            Log.e(TAG, "getStream error for $sourceId: ${e.message}", e)
            return null
        }
    }
}
