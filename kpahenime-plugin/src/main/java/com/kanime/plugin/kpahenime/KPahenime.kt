package com.kanime.plugin.kpahenime

import android.util.Log
import com.kanime.plugin.kpahenime.models.PahenimeAudioTrack
import com.kanime.plugin.kpahenime.models.PahenimeEpisode
import com.kanime.plugin.kpahenime.models.PahenimeEpisodeRow
import com.kanime.plugin.kpahenime.models.PahenimeSearchResult
import com.kanime.plugin.kpahenime.models.PahenimeSeriesRecord
import com.kanime.plugin.kpahenime.models.PahenimeServer
import com.kanime.plugin.kpahenime.models.PahenimeServerEntry
import com.kanime.plugin.kpahenime.models.PahenimeStream
import com.kanime.plugin.kpahenime.models.PahenimeStreamMetadata
import com.kanime.plugin.kpahenime.models.PahenimeSubtitle
import com.kanime.plugin.kpahenime.net.FallbackDns
import com.kanime.plugin.kpahenime.proxy.PahenimeProxyServer
import com.kanime.plugin.kpahenime.proxy.ProxyFetcher
import com.kanime.plugin.kpahenime.proxy.ProxyUpstreamResponse
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object KPahenime {

    private const val TAG = "KPahenime"
    private const val SITE = "https://pahenime.com"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36"

    private const val CACHE_TTL_MS = 5 * 60_000L
    private const val MAX_SEARCH_PAGES = 4
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val EP_NUM_REGEX = Regex("""^(\d+(?:\.\d+)?)(?:\s|$)""")
    private val COVER_ANILIST_REGEX = Regex("""(?:^|/)bx(\d+)(?:[-/.]|$)""", RegexOption.IGNORE_CASE)
    private val QUALITY_NUM_REGEX = Regex("""\d+(?:\.\d+)?""")
    private val DUB_LANG_REGEX = Regex("""^(?:en|eng|english)$""", RegexOption.IGNORE_CASE)
    private val SUB_LANG_REGEX = Regex("""^(?:ja|jpn|jp|japanese)$""", RegexOption.IGNORE_CASE)

    var baseUrl: String = SITE

    private class MemoryCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            val list = store.getOrPut(url.host) { mutableListOf() }
            synchronized(list) {
                for (cookie in cookies) {
                    list.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                    if (cookie.expiresAt > System.currentTimeMillis()) {
                        list.add(cookie)
                    }
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val out = ArrayList<Cookie>()
            for ((_, list) in store) {
                synchronized(list) {
                    val it = list.iterator()
                    while (it.hasNext()) {
                        val c = it.next()
                        if (c.expiresAt <= now) {
                            it.remove()
                        } else if (c.matches(url)) {
                            out.add(c)
                        }
                    }
                }
            }
            return out
        }
    }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns())
            .cookieJar(MemoryCookieJar())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val streamClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    init {
        PahenimeProxyServer.fetcher = ProxyFetcher { url, headers ->
            val rb = Request.Builder().url(url).get()
            for ((k, v) in headers) rb.header(k, v)
            val resp = streamClient.newCall(rb.build()).execute()
            val h = HashMap<String, String>()
            for (name in resp.headers.names()) {
                resp.header(name)?.let { h[name.lowercase(Locale.ROOT)] = it }
            }
            ProxyUpstreamResponse(
                code = resp.code,
                message = resp.message,
                headers = h,
                body = resp.body.byteStream(),
                closer = { resp.close() }
            )
        }
    }

    private const val EMPTY_SEARCH_CACHE_TTL_MS = 60_000L
    private const val CATALOG_INDEX_TTL_MS = 15 * 60_000L
    private const val RATE_LIMIT_COOLDOWN_MS = 60_000L
    private const val MAX_FIND_API_QUERIES = 4

    private class CacheEntry<T>(val at: Long, val value: T)

    private val searchCache = ConcurrentHashMap<String, CacheEntry<Pair<List<PahenimeSearchResult>, Int>>>()
    private val emptySearchCache = ConcurrentHashMap<String, CacheEntry<Pair<List<PahenimeSearchResult>, Int>>>()
    private val seriesCache = ConcurrentHashMap<String, CacheEntry<PahenimeSeriesRecord>>()
    private val metadataCache = ConcurrentHashMap<String, CacheEntry<PahenimeStreamMetadata>>()
    private val catalogIndexCache = ConcurrentHashMap<String, CacheEntry<List<PahenimeSearchResult>>>()
    private val findCooldownUntilByOrigin = ConcurrentHashMap<String, Long>()
    private val catalogFetchLock = Any()

    internal fun clearCachesForTests() {
        searchCache.clear()
        emptySearchCache.clear()
        seriesCache.clear()
        metadataCache.clear()
        catalogIndexCache.clear()
        findCooldownUntilByOrigin.clear()
    }

    private fun normalizedBaseUrl(): String = baseUrl.trimEnd('/')

    private fun <T> cacheGet(
        map: ConcurrentHashMap<*, CacheEntry<T>>,
        key: Any,
        ttlMs: Long = CACHE_TTL_MS
    ): T? {
        val entry = map[key] ?: return null
        if (System.currentTimeMillis() - entry.at > ttlMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    private fun originOf(url: String): String {
        return try {
            val u = URI(url)
            val port = if (u.port > 0) ":${u.port}" else ""
            "${u.scheme}://${u.host}$port"
        } catch (_: Exception) {
            normalizedBaseUrl()
        }
    }

    private data class HttpResult(val code: Int, val body: String)

    private fun httpGet(
        url: String,
        referer: String = "${normalizedBaseUrl()}/",
        accept: String = "application/json"
    ): HttpResult {
        val rb = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", UA)
            .header("Accept", accept)
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", referer)
        if (originOf(url) == originOf(normalizedBaseUrl())) {
            val isHtml = accept.contains("text/html", ignoreCase = true)
            rb.header("Sec-Fetch-Site", "same-origin")
                .header("Sec-Fetch-Mode", if (isHtml) "navigate" else "cors")
                .header("Sec-Fetch-Dest", if (isHtml) "document" else "empty")
        }
        httpClient.newCall(rb.build()).execute().use { resp ->
            return HttpResult(resp.code, resp.body.string())
        }
    }

    private fun httpPostJson(
        url: String,
        jsonBody: String,
        referer: String
    ): HttpResult {
        val rb = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", UA)
            .header("Accept", "application/json, */*")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", referer)
            .header("Origin", originOf(url))
            .header("Content-Type", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
        httpClient.newCall(rb.build()).execute().use { resp ->
            return HttpResult(resp.code, resp.body.string())
        }
    }

    // ── Connectivity Check ────────────────────────────────────

    fun testConnection(): Pair<Boolean, String> {
        val start = System.currentTimeMillis()
        return try {
            val base = normalizedBaseUrl()
            val origin = originOf(base)
            val cooldownUntil = findCooldownUntilByOrigin[origin] ?: 0L
            var res = if (cooldownUntil > System.currentTimeMillis()) {
                httpGet("$base/api/anime?page=1")
            } else {
                val payload = JSONObject()
                    .put("q", "frieren")
                    .put("page", 1)
                    .toString()
                val findRes = httpPostJson("$base/api/catalog/find", payload, "$base/")
                if (findRes.code == 429) {
                    findCooldownUntilByOrigin[origin] = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                    httpGet("$base/api/anime?page=1")
                } else {
                    findRes
                }
            }
            val ms = System.currentTimeMillis() - start
            val trimmed = res.body.trimStart()
            if (res.code in 200..299 && (res.body.contains("\"data\"") || trimmed.startsWith("["))) {
                Pair(true, "Online (HTTP ${res.code}) • ${ms}ms")
            } else {
                Pair(false, "HTTP ${res.code} • ${ms}ms")
            }
        } catch (e: Exception) {
            Pair(false, "Connection failed: ${e.localizedMessage ?: "timeout"}")
        }
    }

    // ── Search & Catalog Parsing ──────────────────────────────

    internal fun catalogAniListId(item: JSONObject): Int? {
        val direct = listOf(
            item.optInt("anilist_id", 0),
            item.optInt("anilistId", 0),
            item.optJSONObject("series")?.optInt("anilist_id", 0) ?: 0
        ).firstOrNull { it > 0 }
        if (direct != null) return direct

        val cover = item.optString("cover_image").trim()
        if (cover.isNotBlank()) {
            val path = runCatching { URI.create(cover).path }.getOrDefault(cover)
            val aid = COVER_ANILIST_REGEX.find(path)?.groupValues?.get(1)?.toIntOrNull()
            if (aid != null && aid > 0) return aid
        }
        return null
    }

    internal fun parseSearchResults(rawJson: String): Pair<List<PahenimeSearchResult>, Int> {
        if (rawJson.isBlank()) return emptyList<PahenimeSearchResult>() to 1
        return try {
            val root = JSONObject(rawJson)
            val data = root.optJSONArray("data") ?: return emptyList<PahenimeSearchResult>() to 1
            val totalPages = maxOf(1, root.optJSONObject("pagination")?.optInt("total_pages", 1) ?: 1)

            val out = ArrayList<PahenimeSearchResult>(data.length())
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id").trim()
                if (id.isBlank()) continue
                val english = item.optString("english_title").trim().takeIf { it.isNotBlank() }
                val name = item.optString("name").trim().ifBlank { english ?: "" }
                val romaji = item.optString("romaji_title").trim().takeIf { it.isNotBlank() }
                val native = item.optString("native_title").trim().takeIf { it.isNotBlank() }
                val displayTitle = english ?: name.ifBlank { romaji ?: native ?: continue }

                val epCount = listOf("total_episodes", "totalEpisodes", "episode_count", "episodes_count", "episodeCount")
                    .maxOfOrNull { item.optInt(it, 0) } ?: 0
                val year = listOf("year", "release_year", "season_year", "seasonYear")
                    .firstNotNullOfOrNull { k -> item.optInt(k, 0).takeIf { it > 1900 } }

                out.add(
                    PahenimeSearchResult(
                        id = id,
                        title = name.ifBlank { displayTitle },
                        englishTitle = english,
                        nativeTitle = native,
                        romajiTitle = romaji,
                        anilistId = catalogAniListId(item),
                        malId = item.optInt("mal_id", 0).takeIf { it > 0 }
                            ?: item.optInt("malId", 0).takeIf { it > 0 },
                        episodeCount = epCount,
                        year = year
                    )
                )
            }
            out to totalPages
        } catch (e: Exception) {
            Log.w(TAG, "parseSearchResults error: ${e.message}")
            emptyList<PahenimeSearchResult>() to 1
        }
    }

    private data class SearchPageResult(
        val httpCode: Int,
        val results: List<PahenimeSearchResult>,
        val totalPages: Int
    )

    private fun searchPage(query: String, page: Int = 1): SearchPageResult {
        val clean = query.trim()
        if (clean.isEmpty()) return SearchPageResult(200, emptyList(), 1)
        val base = normalizedBaseUrl()
        val cacheKey = "$base|${clean.lowercase(Locale.ROOT)}|$page"
        cacheGet(searchCache, cacheKey)?.let { return SearchPageResult(200, it.first, it.second) }
        cacheGet(emptySearchCache, cacheKey, EMPTY_SEARCH_CACHE_TTL_MS)?.let {
            return SearchPageResult(200, it.first, it.second)
        }

        val origin = originOf(base)
        val cooldownUntil = findCooldownUntilByOrigin[origin] ?: 0L
        if (cooldownUntil > System.currentTimeMillis()) {
            return SearchPageResult(429, emptyList(), 1)
        }

        return try {
            val payload = JSONObject()
                .put("q", clean)
                .put("page", page)
                .toString()
            val res = httpPostJson(
                url = "$base/api/catalog/find",
                jsonBody = payload,
                referer = "$base/"
            )
            if (res.code == 429) {
                findCooldownUntilByOrigin[origin] = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                Log.w(TAG, "search rate-limited HTTP 429 for '$clean' page=$page")
                return SearchPageResult(429, emptyList(), 1)
            }
            if (res.code !in 200..299) {
                Log.w(TAG, "search HTTP ${res.code} for '$clean' page=$page")
                return SearchPageResult(res.code, emptyList(), 1)
            }
            val normalizedJson = if (res.body.trimStart().startsWith("[")) {
                JSONObject()
                    .put("data", JSONArray(res.body))
                    .put("pagination", JSONObject().put("total_pages", 1))
                    .toString()
            } else {
                res.body
            }
            val parsed = parseSearchResults(normalizedJson)
            if (parsed.first.isNotEmpty()) {
                searchCache[cacheKey] = CacheEntry(System.currentTimeMillis(), parsed)
            } else {
                emptySearchCache[cacheKey] = CacheEntry(System.currentTimeMillis(), parsed)
            }
            SearchPageResult(res.code, parsed.first, parsed.second)
        } catch (e: Exception) {
            Log.w(TAG, "search error for '$clean' page=$page: ${e.message}")
            SearchPageResult(0, emptyList(), 1)
        }
    }

    private val decEntityRegex = Regex("&#(\\d+);")
    private val hexEntityRegex = Regex("&#x([0-9a-fA-F]+);")
    private val htmlTagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")

    private fun unescapeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var result = text
            .replace("&quot;", "\"")
            .replace("&#34;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        if (result.contains("&#")) {
            result = decEntityRegex.replace(result) { m ->
                val cp = m.groupValues[1].toIntOrNull()
                if (cp != null && cp > 0) String(Character.toChars(cp)) else m.value
            }
            if (result.contains("&#x", ignoreCase = true)) {
                result = hexEntityRegex.replace(result) { m ->
                    val cp = m.groupValues[1].toIntOrNull(16)
                    if (cp != null && cp > 0) String(Character.toChars(cp)) else m.value
                }
            }
        }
        return result.replace("&amp;", "&")
    }

    private fun extractHtmlAttrFast(source: String, attrName: String): String? {
        if (source.isEmpty()) return null
        val doublePrefix = "$attrName=\""
        val singlePrefix = "$attrName='"
        var quoteChar = '"'
        var start = source.indexOf(doublePrefix, ignoreCase = true)
        var prefixLen = doublePrefix.length
        if (start < 0) {
            start = source.indexOf(singlePrefix, ignoreCase = true)
            quoteChar = '\''
            prefixLen = singlePrefix.length
        }
        if (start < 0) return null
        val valStart = start + prefixLen
        val valEnd = source.indexOf(quoteChar, valStart)
        if (valEnd <= valStart) return null
        return unescapeHtmlEntities(source.substring(valStart, valEnd)).trim().takeIf { it.isNotEmpty() }
    }

    internal fun parseCatalogIndexHtml(html: String): List<PahenimeSearchResult> {
        if (html.isBlank()) return emptyList()
        val byId = LinkedHashMap<String, PahenimeSearchResult>(2048)
        val marker = "/anime?id="
        var pos = 0
        val len = html.length
        while (true) {
            val idx = html.indexOf(marker, pos, ignoreCase = true)
            if (idx < 0) break
            val idStart = idx + marker.length
            var idEnd = idStart
            while (idEnd < len) {
                val c = html[idEnd]
                if (c == '"' || c == '\'' || c == '&' || c == '#' || c == ' ' || c == '>') break
                idEnd++
            }
            val rawId = html.substring(idStart, idEnd).trim()
            val closeAnchor = html.indexOf("</a>", idEnd, ignoreCase = true)
            val blockEnd = if (closeAnchor >= 0) closeAnchor else minOf(len, idEnd + 512)
            pos = if (closeAnchor >= 0) closeAnchor + 4 else idEnd + 1
            if (rawId.isEmpty()) continue
            val id = if ('%' in rawId) {
                runCatching { java.net.URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId).trim()
            } else {
                rawId
            }
            if (id.isEmpty() || byId.containsKey(id)) continue

            val tagStart = html.lastIndexOf("<a", idx, ignoreCase = true)
            if (tagStart < 0 || idx - tagStart > 256) continue
            val openEnd = html.indexOf('>', idEnd)
            val attrs = if (openEnd in tagStart..blockEnd) html.substring(tagStart, openEnd) else ""
            val inner = if (openEnd >= 0 && openEnd + 1 <= blockEnd) html.substring(openEnd + 1, blockEnd) else ""

            val jpName = extractHtmlAttrFast(inner, "data-jp-name")
            val enName = extractHtmlAttrFast(inner, "data-en-name")
                ?: extractHtmlAttrFast(attrs, "title")
                ?: inner.takeIf { it.isNotBlank() }?.let { body ->
                    unescapeHtmlEntities(htmlTagRegex.replace(body, " "))
                        .replace(whitespaceRegex, " ")
                        .trim()
                        .takeIf { it.isNotEmpty() }
                }
            val primary = enName ?: jpName ?: continue
            byId[id] = PahenimeSearchResult(
                id = id,
                title = jpName ?: primary,
                englishTitle = enName,
                romajiTitle = jpName
            )
        }
        return byId.values.toList()
    }

    private fun fetchCatalogIndex(): List<PahenimeSearchResult> {
        val base = normalizedBaseUrl()
        cacheGet(catalogIndexCache, base, CATALOG_INDEX_TTL_MS)?.let { return it }
        synchronized(catalogFetchLock) {
            cacheGet(catalogIndexCache, base, CATALOG_INDEX_TTL_MS)?.let { return it }
            return try {
                val res = httpGet(
                    url = "$base/list",
                    referer = "$base/",
                    accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
                )
                if (res.code !in 200..299) {
                    Log.w(TAG, "catalog index HTTP ${res.code}")
                    return emptyList()
                }
                val parsed = parseCatalogIndexHtml(res.body)
                if (parsed.isNotEmpty()) {
                    catalogIndexCache[base] = CacheEntry(System.currentTimeMillis(), parsed)
                }
                parsed
            } catch (e: Exception) {
                Log.w(TAG, "catalog index error: ${e.message}")
                emptyList()
            }
        }
    }

    private val catalogStopTokens = setOf(
        "the", "and", "for", "with", "from", "into", "that", "this", "season", "part", "cour"
    )

    private fun prefilterCatalogCandidates(
        queryTitle: String,
        catalog: List<PahenimeSearchResult>
    ): List<PahenimeSearchResult> {
        if (catalog.size <= 64) return catalog
        val rawWords = ArrayList<String>(8)
        var wordStart = -1
        for (i in 0..queryTitle.length) {
            val isWordChar = i < queryTitle.length && queryTitle[i].isLetterOrDigit()
            if (isWordChar) {
                if (wordStart < 0) wordStart = i
            } else if (wordStart >= 0) {
                if (i - wordStart >= 2) {
                    rawWords.add(queryTitle.substring(wordStart, i).lowercase(Locale.ROOT))
                }
                wordStart = -1
            }
        }
        val strongWords = rawWords.filter { it.length >= 3 && it !in catalogStopTokens }
        val needles = when {
            strongWords.isNotEmpty() -> strongWords
            rawWords.isNotEmpty() -> rawWords
            else -> {
                val compact = buildString {
                    for (ch in queryTitle.lowercase(Locale.ROOT)) {
                        if (ch.isLetterOrDigit()) append(ch)
                    }
                }
                if (compact.length < 2) return emptyList()
                val grams = ArrayList<String>(8)
                val step = if (compact.length >= 3) 3 else 2
                var g = 0
                while (g + step <= compact.length && grams.size < 8) {
                    grams.add(compact.substring(g, g + step))
                    g++
                }
                grams
            }
        }
        val filtered = ArrayList<PahenimeSearchResult>(32)
        for (item in catalog) {
            var matched = false
            for (n in needles) {
                if (item.title.contains(n, ignoreCase = true) ||
                    (item.englishTitle?.contains(n, ignoreCase = true) == true) ||
                    (item.romajiTitle?.contains(n, ignoreCase = true) == true)
                ) {
                    matched = true
                    break
                }
            }
            if (matched) filtered.add(item)
        }
        return filtered
    }

    private fun selectConciseFindQueries(allQueries: List<String>, maxCount: Int = MAX_FIND_API_QUERIES): List<String> {
        if (allQueries.size <= maxCount) return allQueries
        val picked = LinkedHashSet<String>(maxCount)
        allQueries.firstOrNull()?.let { picked.add(it) }
        // Keep the broad season-stripped query at the end so one fallback hits the base franchise
        val broad = allQueries.lastOrNull()
        for (i in 1 until allQueries.size - 1) {
            if (picked.size >= maxCount - if (broad != null) 1 else 0) break
            picked.add(allQueries[i])
        }
        if (broad != null && picked.size < maxCount) {
            picked.add(broad)
        }
        return picked.toList()
    }

    fun search(query: String, page: Int = 1): List<PahenimeSearchResult> = searchPage(query, page).results

    // ── Series & Episode Parsing ──────────────────────────────

    internal fun parseEpisodeNumber(value: Any?): Double? {
        val raw = value?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val numStr = EP_NUM_REGEX.find(raw)?.groupValues?.get(1) ?: return null
        val num = numStr.toDoubleOrNull() ?: return null
        return if (num.isFinite() && num >= 0.0) num else null
    }

    internal fun normalizeEpisodeRows(rows: JSONArray?): List<PahenimeEpisodeRow> {
        if (rows == null) return emptyList()
        val byNumber = LinkedHashMap<Double, PahenimeEpisodeRow>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val epId = row.optString("id").trim()
            if (epId.isBlank()) continue
            val rawNum = row.opt("episode_number")?.takeUnless { it === JSONObject.NULL }
                ?: row.opt("number")?.takeUnless { it === JSONObject.NULL }
            val number = parseEpisodeNumber(rawNum) ?: continue
            val epTitle = row.optString("title").trim()
                .ifBlank { row.optString("name").trim() }
                .ifBlank { "Episode ${formatEpKey(number)}" }
            val dual = row.optBoolean("is_dual_audio", false)
            val thumb = row.optString("thumbnail").trim().takeIf { it.isNotBlank() }

            val item = PahenimeEpisodeRow(
                id = epId,
                number = number,
                title = epTitle,
                isDualAudio = dual,
                thumbnail = thumb
            )
            val existing = byNumber[number]
            if (existing == null || (item.isDualAudio && !existing.isDualAudio)) {
                byNumber[number] = item
            }
        }
        return byNumber.values.sortedBy { it.number }
    }

    internal fun parseSeriesResponse(rawJson: String, fallbackUuid: String = ""): PahenimeSeriesRecord? {
        if (rawJson.isBlank()) return null
        return try {
            val data = JSONObject(rawJson)
            val series = data.optJSONObject("series") ?: return null
            val episodesArr = data.optJSONArray("episodes") ?: return null
            val episodes = normalizeEpisodeRows(episodesArr)
            val uuid = series.optString("uuid").trim()
                .ifBlank { series.optString("id").trim() }
                .ifBlank { fallbackUuid }
            if (uuid.isBlank()) return null
            val title = series.optString("english_title").trim()
                .ifBlank { series.optString("name").trim() }
                .ifBlank { uuid }
            val aid = series.optInt("anilist_id", 0).takeIf { it > 0 }
                ?: series.optInt("anilistId", 0).takeIf { it > 0 }
            val malId = series.optInt("mal_id", 0).takeIf { it > 0 }
                ?: series.optInt("malId", 0).takeIf { it > 0 }
            PahenimeSeriesRecord(
                uuid = uuid,
                title = title,
                anilistId = aid,
                malId = malId,
                episodes = episodes
            )
        } catch (e: Exception) {
            Log.w(TAG, "parseSeriesResponse error: ${e.message}")
            null
        }
    }

    private fun fetchSeries(uuid: String): PahenimeSeriesRecord? {
        val cleanUuid = uuid.trim()
        if (cleanUuid.isEmpty()) return null
        val base = normalizedBaseUrl()
        val cacheKey = "$base|$cleanUuid"
        cacheGet(seriesCache, cacheKey)?.let { return it }

        return try {
            val enc = URLEncoder.encode(cleanUuid, "UTF-8")
            val res = httpGet("$base/api/anime/$enc", referer = "$base/anime?id=$enc")
            if (res.code !in 200..299) {
                Log.w(TAG, "fetchSeries HTTP ${res.code} for $cleanUuid")
                return null
            }
            val parsed = parseSeriesResponse(res.body, cleanUuid)
            if (parsed != null && parsed.episodes.isNotEmpty()) {
                val entry = CacheEntry(System.currentTimeMillis(), parsed)
                seriesCache[cacheKey] = entry
                seriesCache["$base|${parsed.uuid}"] = entry
            }
            parsed
        } catch (e: Exception) {
            Log.w(TAG, "fetchSeries error for $cleanUuid: ${e.message}")
            null
        }
    }

    fun findSlug(title: String): String? {
        val queries = TitleMatcher.buildSearchQueries(title, limit = 20)
        if (queries.isEmpty()) return null

        val attemptedSeriesIds = HashSet<String>()
        fun verifyCandidate(item: PahenimeSearchResult): String? {
            if (!attemptedSeriesIds.add(item.id)) return null
            val record = fetchSeries(item.id) ?: return null
            return if (record.episodes.isNotEmpty()) record.uuid else null
        }

        // Fast-path when full catalog index is already cached in memory
        val base = normalizedBaseUrl()
        cacheGet(catalogIndexCache, base, CATALOG_INDEX_TTL_MS)?.let { cachedCatalog ->
            val shortlisted = prefilterCatalogCandidates(title, cachedCatalog)
            val bestCached = TitleMatcher.pickBestMatch(title, shortlisted, minIdentity = 0.42)
            if (bestCached != null && TitleMatcher.titleIdentityScore(listOf(title), bestCached.allTitles) >= 0.85) {
                verifyCandidate(bestCached)?.let { return it }
            }
        }

        val candidates = LinkedHashMap<String, PahenimeSearchResult>()
        val multiPageQueries = ArrayList<Pair<String, Int>>()
        val apiQueries = selectConciseFindQueries(queries, MAX_FIND_API_QUERIES)
        var blockedOrLimited = false

        for (query in apiQueries) {
            val page = searchPage(query, 1)
            if (page.httpCode == 429 || page.httpCode == 403) {
                blockedOrLimited = true
                break
            }
            for (item in page.results) {
                candidates.putIfAbsent(item.id, item)
            }
            if (page.totalPages >= 2 && TitleMatcher.rankMatches(title, page.results, minIdentity = 0.42).isNotEmpty()) {
                multiPageQueries.add(query to page.totalPages)
            }
            val early = TitleMatcher.pickBestMatch(title, candidates.values.toList(), minIdentity = 0.42)
            if (early != null && TitleMatcher.titleIdentityScore(listOf(title), early.allTitles) >= 0.85) {
                verifyCandidate(early)?.let { return it }
            }
        }

        for (candidate in TitleMatcher.rankMatches(title, candidates.values.toList(), minIdentity = 0.42)) {
            verifyCandidate(candidate)?.let { return it }
        }

        // Fallback to single-request /list catalog index to cover all 20 title variants & 429 cooldowns
        val catalogItems = fetchCatalogIndex()
        if (catalogItems.isNotEmpty()) {
            val shortlisted = prefilterCatalogCandidates(title, catalogItems)
            for (candidate in TitleMatcher.rankMatches(title, shortlisted, minIdentity = 0.42).take(5)) {
                verifyCandidate(candidate)?.let { return it }
            }
        }

        if (!blockedOrLimited) {
            for ((query, totalPages) in multiPageQueries) {
                val lastPage = minOf(totalPages, MAX_SEARCH_PAGES)
                for (pageNum in 2..lastPage) {
                    val page = searchPage(query, pageNum)
                    if (page.httpCode == 429 || page.httpCode == 403) return null
                    for (item in page.results) {
                        candidates.putIfAbsent(item.id, item)
                    }
                    for (candidate in TitleMatcher.rankMatches(title, page.results, minIdentity = 0.42)) {
                        verifyCandidate(candidate)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    fun getEpisodes(slug: String): List<PahenimeEpisode> {
        val record = fetchSeries(slug) ?: return emptyList()
        return record.episodes.map { row ->
            val encId = URLEncoder.encode(row.id, "UTF-8")
            val dualFlag = if (row.isDualAudio) "1" else "0"
            PahenimeEpisode(
                num = row.number,
                id = "$encId|$dualFlag",
                title = row.title
            )
        }
    }

    // ── Servers & Stream Resolution ───────────────────────────

    internal fun parseQualityNumber(raw: String): Double {
        return QUALITY_NUM_REGEX.find(raw)?.value?.toDoubleOrNull() ?: 0.0
    }

    internal fun sortResolutionsByQuality(resolutions: List<String>): List<String> {
        // Default KAnime target is 1080p first, then higher/lower resolutions sorted cleanly
        return resolutions.distinct().sortedWith(
            compareByDescending<String> {
                val n = parseQualityNumber(it)
                when {
                    n in 1070.0..1090.0 -> 100
                    n >= 2100.0 -> 95
                    n >= 1400.0 -> 92
                    n >= 700.0 -> 70
                    n >= 470.0 -> 50
                    n > 0.0 -> 30
                    else -> 60
                }
            }.thenByDescending { parseQualityNumber(it) }
        )
    }

    internal fun parseStreamMetadata(rawJson: String): PahenimeStreamMetadata? {
        if (rawJson.isBlank()) return null
        return try {
            val data = JSONObject(rawJson)
            val tracks = ArrayList<PahenimeAudioTrack>()
            val tracksArr = data.optJSONArray("audioTracks")
            if (tracksArr != null) {
                for (i in 0 until tracksArr.length()) {
                    val obj = tracksArr.optJSONObject(i) ?: continue
                    val idx = obj.optInt("index", i)
                    val lang = obj.optString("lang").trim()
                        .ifBlank { obj.optString("language").trim() }
                    tracks.add(PahenimeAudioTrack(index = idx, language = lang))
                }
            }

            val rawResolutions = ArrayList<String>()
            val resArr = data.optJSONArray("resolutions")
            if (resArr != null) {
                for (i in 0 until resArr.length()) {
                    val q = when (val item = resArr.opt(i)) {
                        is JSONObject -> item.optString("quality").trim()
                        is String -> item.trim()
                        else -> ""
                    }
                    if (q.isNotBlank()) rawResolutions.add(q)
                }
            }

            val servers = ArrayList<PahenimeServerEntry>()
            val srvArr = data.optJSONArray("servers")
            if (srvArr != null) {
                for (i in 0 until srvArr.length()) {
                    val obj = srvArr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isBlank()) continue
                    val name = obj.optString("name").trim().ifBlank { "Pahenime" }
                    servers.add(PahenimeServerEntry(name = name, url = url))
                }
            }

            val subtitles = parseSubtitles(data.optJSONArray("subtitles") ?: data.optJSONArray("tracks"))
            PahenimeStreamMetadata(
                audioTracks = tracks,
                resolutions = sortResolutionsByQuality(rawResolutions),
                servers = servers,
                subtitles = subtitles
            )
        } catch (e: Exception) {
            Log.w(TAG, "parseStreamMetadata error: ${e.message}")
            null
        }
    }

    internal fun parseSubtitles(arr: JSONArray?): List<PahenimeSubtitle> {
        if (arr == null) return emptyList()
        val subs = ArrayList<PahenimeSubtitle>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val kind = obj.optString("kind").trim().lowercase(Locale.ROOT)
            if (kind in setOf("thumbnails", "thumbnail", "chapters", "metadata", "descriptions")) continue
            val url = obj.optString("url")
                .ifBlank { obj.optString("file") }
                .ifBlank { obj.optString("src") }
                .trim()
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                continue
            }
            val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            if (cleanPath.endsWith(".m3u8")) continue
            val label = obj.optString("label")
                .ifBlank { obj.optString("lang") }
                .ifBlank { obj.optString("language") }
                .trim()
                .ifBlank { "Subtitle" }
            if (label.contains("thumbnail", ignoreCase = true) || label.contains("chapter", ignoreCase = true)) continue
            val langCode = obj.optString("srclang")
                .ifBlank { obj.optString("lang") }
                .ifBlank { obj.optString("language") }
                .trim()
                .takeIf { it.isNotBlank() }
            subs.add(
                PahenimeSubtitle(
                    lang = label,
                    url = url,
                    isDefault = obj.optBoolean("default", false),
                    langCode = langCode
                )
            )
        }
        return subs.distinctBy { it.url }
    }

    private fun fetchMetadata(epId: String): PahenimeStreamMetadata? {
        cacheGet(metadataCache, epId)?.let { return it }
        val encId = URLEncoder.encode(epId, "UTF-8")
        val playerUrl = "$baseUrl/player?id=$encId"
        return try {
            val res = httpGet("$baseUrl/stream/metadata/$encId", referer = playerUrl)
            if (res.code !in 200..299) {
                Log.w(TAG, "metadata HTTP ${res.code} for epId=$epId")
                return null
            }
            parseStreamMetadata(res.body)?.also { parsed ->
                metadataCache[epId] = CacheEntry(System.currentTimeMillis(), parsed)
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchMetadata error for epId=$epId: ${e.message}")
            null
        }
    }

    internal fun selectAudioTrack(metadata: PahenimeStreamMetadata, audioType: String): PahenimeAudioTrack? {
        val tracks = metadata.audioTracks
        if (tracks.isEmpty()) return null
        return if (audioType.equals("dub", ignoreCase = true)) {
            tracks.firstOrNull { DUB_LANG_REGEX.matches(it.language) }
        } else {
            tracks.firstOrNull { SUB_LANG_REGEX.matches(it.language) } ?: tracks.firstOrNull()
        }
    }

    internal fun buildServerList(
        epId: String,
        isDualAudio: Boolean,
        metadata: PahenimeStreamMetadata
    ): List<PahenimeServer> {
        if (metadata.resolutions.isEmpty() || metadata.servers.isEmpty()) return emptyList()
        val encEpId = URLEncoder.encode(epId, "UTF-8")
        val out = ArrayList<PahenimeServer>()
        val multipleQualities = metadata.resolutions.size > 1

        val audioModes = buildList {
            add("sub")
            if (isDualAudio || metadata.audioTracks.any { DUB_LANG_REGEX.matches(it.language) }) {
                add("dub")
            }
        }

        for (audio in audioModes) {
            val trackIndex = selectAudioTrack(metadata, audio)?.index
                ?: if (audio.equals("sub", ignoreCase = true)) 0 else continue
            for (srv in metadata.servers) {
                for (quality in metadata.resolutions) {
                    val cleanQuality = if (QUALITY_NUM_REGEX.containsMatchIn(quality) &&
                        !quality.lowercase(Locale.ROOT).endsWith("p")
                    ) {
                        "${quality}p"
                    } else {
                        quality
                    }
                    val displayName = if (multipleQualities) "${srv.name} ($cleanQuality)" else srv.name
                    val sourceId = listOf(
                        "pahenime",
                        encEpId,
                        audio,
                        trackIndex.toString(),
                        URLEncoder.encode(quality, "UTF-8"),
                        URLEncoder.encode(srv.url, "UTF-8"),
                        URLEncoder.encode(srv.name, "UTF-8")
                    ).joinToString("|")
                    out.add(PahenimeServer(name = displayName, sourceId = sourceId, type = audio))
                }
            }
        }
        return out
    }

    fun getServers(episodeId: String): List<PahenimeServer> {
        val parts = episodeId.split("|")
        val encId = parts.getOrNull(0)?.trim().orEmpty()
        if (encId.isBlank()) return emptyList()
        val epId = runCatching { URLDecoder.decode(encId, "UTF-8") }.getOrDefault(encId)
        val isDualAudio = parts.getOrNull(1) == "1"

        val metadata = fetchMetadata(epId) ?: return emptyList()
        return buildServerList(epId, isDualAudio, metadata)
    }

    fun getStream(sourceId: String): PahenimeStream? {
        val parts = sourceId.split("|")
        if (parts.size < 7 || parts[0] != "pahenime") return null
        val epId = runCatching { URLDecoder.decode(parts[1], "UTF-8") }.getOrDefault(parts[1])
        val audioIndex = parts[3].toIntOrNull() ?: 0
        val quality = runCatching { URLDecoder.decode(parts[4], "UTF-8") }.getOrDefault(parts[4])
        val preferredServerUrl = runCatching { URLDecoder.decode(parts[5], "UTF-8") }.getOrDefault(parts[5])
        val serverName = runCatching { URLDecoder.decode(parts[6], "UTF-8") }.getOrDefault("Pahenime")

        val encEpId = URLEncoder.encode(epId, "UTF-8")
        val playerUrl = "$baseUrl/player?id=$encEpId"
        val startUrl = "$baseUrl/stream/start/$encEpId"

        val cachedMeta = cacheGet(metadataCache, epId)
        val serverCandidates = buildList {
            if (preferredServerUrl.isNotBlank()) add(preferredServerUrl)
            cachedMeta?.servers?.forEach { srv ->
                if (srv.url.isNotBlank() && srv.url != preferredServerUrl) add(srv.url)
            }
        }.distinct()

        for (serverUrl in serverCandidates) {
            try {
                val payload = JSONObject().apply {
                    put("quality", quality)
                    put("audioIndex", audioIndex)
                    put("serverUrl", serverUrl)
                }.toString()
                val res = httpPostJson(startUrl, payload, playerUrl)
                if (res.code !in 200..299 || res.body.isBlank()) continue
                val startJson = JSONObject(res.body)
                val streamUrl = startJson.optString("streamUrl").trim()
                val scheme = runCatching { URI(streamUrl).scheme?.lowercase(Locale.ROOT) }.getOrNull()
                if (scheme != "http" && scheme != "https") continue

                val proxiedStreamUrl = PahenimeProxyServer.registerManifest(streamUrl, playerUrl)
                val rawSubs = parseSubtitles(
                    startJson.optJSONArray("subtitles") ?: startJson.optJSONArray("tracks")
                ).ifEmpty { cachedMeta?.subtitles.orEmpty() }
                val proxiedSubs = rawSubs.map { sub ->
                    val cleanPath = sub.url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
                    val ext = when {
                        cleanPath.endsWith(".ass") || cleanPath.endsWith(".ssa") -> "ass"
                        cleanPath.endsWith(".srt") -> "srt"
                        else -> "vtt"
                    }
                    sub.copy(url = PahenimeProxyServer.registerSubtitle(sub.url, playerUrl, ext))
                }

                return PahenimeStream(
                    embedUrl = playerUrl,
                    streamUrl = proxiedStreamUrl,
                    referer = playerUrl,
                    subtitles = proxiedSubs,
                    serverName = serverName,
                    type = if (streamUrl.contains(".mp4", ignoreCase = true)) "mp4" else "hls"
                )
            } catch (e: Exception) {
                Log.w(TAG, "stream/start failed on $serverUrl: ${e.message}")
            }
        }
        return null
    }

    private fun formatEpKey(num: Double): String {
        val asInt = num.toInt()
        return if (num == asInt.toDouble()) asInt.toString() else num.toString()
    }
}
