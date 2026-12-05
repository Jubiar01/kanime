package com.kanime.plugin.kanipm

import android.util.Log
import com.kanime.plugin.kanipm.models.*
import com.kanime.plugin.kanipm.net.FallbackDns
import com.kanime.plugin.kanipm.proxy.AnipmProxyServer
import com.kanime.plugin.kanipm.proxy.ProxyFetcher
import com.kanime.plugin.kanipm.proxy.ProxyUpstreamResponse
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object KAnipm {

    private const val TAG = "KAnipm"
    private const val SITE = "https://anipm.pk"
    private const val EMBED = "https://embed.settlar.io"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36"

    private const val CACHE_TTL_MS = 5 * 60_000L
    private const val BETA_CACHE_TTL_MS = 10 * 60_000L

    var baseUrl: String = SITE

    /** Persistent session cookie jar matching wreqFetch(session = "anipm"). */
    private class AnipmCookieJar : CookieJar {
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

    private val cookieJar = AnipmCookieJar()

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns())
            .cookieJar(cookieJar)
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
        AnipmProxyServer.fetcher = ProxyFetcher { url, headers ->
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

    private class CacheEntry<T>(val at: Long, val value: T)

    private val searchCache = ConcurrentHashMap<String, CacheEntry<List<AnipmSearchResult>>>()
    private val bootstrapCache = ConcurrentHashMap<String, CacheEntry<AnipmBootstrapResult>>()
    private val betaCache = ConcurrentHashMap<Int, CacheEntry<String>>()

    private fun <T> cacheGet(map: ConcurrentHashMap<*, CacheEntry<T>>, key: Any, ttlMs: Long): T? {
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
            baseUrl.trimEnd('/')
        }
    }

    private data class HttpResult(val code: Int, val body: String)

    private fun httpGet(
        url: String,
        referer: String = "$baseUrl/",
        accept: String = "application/json, text/plain, */*",
        includeOrigin: Boolean = true
    ): HttpResult {
        val rb = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", UA)
            .header("Accept", accept)
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Referer", referer)
        if (includeOrigin) {
            rb.header("Origin", originOf(referer))
        }
        httpClient.newCall(rb.build()).execute().use { resp ->
            val body = resp.body.string()
            return HttpResult(resp.code, body)
        }
    }

    private fun requestJsonObject(url: String, referer: String = "$baseUrl/"): JSONObject? {
        val res = httpGet(url, referer = referer)
        if (res.code !in 200..299 || res.body.isBlank()) {
            Log.w(TAG, "HTTP ${res.code} for $url")
            return null
        }
        return try {
            JSONObject(res.body)
        } catch (e: Exception) {
            Log.w(TAG, "Invalid JSON from $url: ${e.message}")
            null
        }
    }

    // ── Connectivity Check ────────────────────────────────────

    fun testConnection(): Pair<Boolean, String> {
        val start = System.currentTimeMillis()
        return try {
            val res = httpGet("$baseUrl/api/anime/search?q=frieren")
            val ms = System.currentTimeMillis() - start
            if (res.code in 200..299 && res.body.contains("items")) {
                Pair(true, "Online (HTTP ${res.code}) • ${ms}ms")
            } else {
                Pair(false, "HTTP ${res.code} • ${ms}ms")
            }
        } catch (e: Exception) {
            Pair(false, "Connection failed: ${e.localizedMessage ?: "timeout"}")
        }
    }

    // ── Search & Slug Resolution ──────────────────────────────

    internal fun parseSearchResults(rawJson: String): List<AnipmSearchResult> {
        if (rawJson.isBlank()) return emptyList()
        val trimmed = rawJson.trim()
        val array = try {
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("items")
                    ?: root.optJSONArray("results")
                    ?: root.optJSONArray("data")
                    ?: return emptyList()
            }
        } catch (_: Exception) {
            return emptyList()
        }

        val out = ArrayList<AnipmSearchResult>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val rawId = item.optString("id").trim()
            if (rawId.isBlank()) continue
            val source = item.optString("source").ifBlank { item.optString("provider") }.trim()
            if (source.isBlank()) continue

            val anilistId = item.optInt("anilistId", 0).takeIf { it > 0 }
                ?: item.optInt("anilist_id", 0).takeIf { it > 0 }
            val sourceId = if (source.equals("anilist", ignoreCase = true) && anilistId != null) {
                anilistId.toString()
            } else {
                rawId
            }

            val title = item.optString("title").ifBlank { item.optString("name") }.trim()
            if (title.isBlank()) continue

            val native = item.optString("native").trim().takeIf { it.isNotBlank() }
            val slug = item.optString("slug").trim().ifBlank { sourceId }
            val malId = item.optInt("malId", 0).takeIf { it > 0 }
                ?: item.optInt("mal_id", 0).takeIf { it > 0 }

            val providerTitles = ArrayList<String>()
            val ptArr = item.optJSONArray("providerTitles")
            if (ptArr != null) {
                for (j in 0 until ptArr.length()) {
                    ptArr.optString(j).trim().takeIf { it.isNotBlank() }?.let { providerTitles.add(it) }
                }
            }

            out.add(
                AnipmSearchResult(
                    id = sourceId,
                    source = source,
                    slug = slug,
                    title = title,
                    nativeTitle = native,
                    anilistId = anilistId,
                    malId = malId,
                    episodeCount = item.optInt("episodeCount", 0),
                    subCount = item.optInt("subCount", 0),
                    dubCount = item.optInt("dubCount", 0),
                    type = item.optString("type").trim().takeIf { it.isNotBlank() },
                    year = item.optInt("year", 0).takeIf { it > 0 },
                    providerTitles = providerTitles
                )
            )
        }
        return out
    }

    fun search(query: String): List<AnipmSearchResult> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val cacheKey = clean.lowercase(Locale.ROOT)
        cacheGet(searchCache, cacheKey, CACHE_TTL_MS)?.let { return it }

        return try {
            val enc = URLEncoder.encode(clean, "UTF-8")
            val res = httpGet("$baseUrl/api/anime/search?q=$enc")
            if (res.code !in 200..299) return emptyList()
            val list = parseSearchResults(res.body)
            if (list.isNotEmpty()) {
                searchCache[cacheKey] = CacheEntry(System.currentTimeMillis(), list)
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "search error for '$clean': ${e.message}")
            emptyList()
        }
    }

    fun findSlug(title: String): String? {
        val queries = TitleMatcher.buildSearchQueries(title, limit = 8)
        if (queries.isEmpty()) return null

        val deduped = LinkedHashMap<String, AnipmSearchResult>()
        val deadCandidates = HashSet<String>()
        for (q in queries) {
            val hits = search(q)
            for (item in hits) {
                deduped.putIfAbsent("${item.source}:${item.id}", item)
            }
            val early = TitleMatcher.pickBestMatch(title, deduped.values.toList())
            if (early != null && early.hasAnyEpisodes &&
                !deadCandidates.contains("${early.source}|${early.id}") &&
                TitleMatcher.titleIdentityScore(listOf(title), listOf(early.title) + early.providerTitles) >= 0.90
            ) {
                when (verifyAndCacheBootstrap(early.source, early.id)) {
                    true -> return early.compoundSlug
                    false -> deadCandidates.add("${early.source}|${early.id}")
                    null -> return early.compoundSlug
                }
            }
        }

        val ranked = TitleMatcher.rankMatches(title, deduped.values.toList())
        if (ranked.isEmpty()) return null

        var firstTransientFallback: AnipmSearchResult? = null
        for (candidate in ranked.take(4)) {
            if (deadCandidates.contains("${candidate.source}|${candidate.id}")) continue
            when (verifyAndCacheBootstrap(candidate.source, candidate.id)) {
                true -> return candidate.compoundSlug
                false -> deadCandidates.add("${candidate.source}|${candidate.id}")
                null -> if (firstTransientFallback == null) firstTransientFallback = candidate
            }
        }
        return firstTransientFallback?.compoundSlug
    }

    // ── Bootstrap & Episodes ──────────────────────────────────

    internal fun parseBootstrapResponse(rawJson: String, fallbackSource: String, fallbackId: String, fallbackAnilistId: Int): AnipmBootstrapResult? {
        if (rawJson.isBlank()) return null
        return try {
            val data = JSONObject(rawJson)
            val core = data.optJSONObject("core")
                ?: data.optJSONObject("anime")
                ?: data.optJSONObject("data")?.optJSONObject("core")
                ?: return null

            val aid = core.optInt("anilistId", 0).takeIf { it > 0 } ?: fallbackAnilistId
            val malId = core.optInt("malId", 0).takeIf { it > 0 }
            val title = core.optString("title").trim().ifBlank { fallbackId }
            val selection = data.optString("settlarSelection").trim().takeIf { it.isNotBlank() }

            val packagesMap = LinkedHashMap<String, AnipmEpisodePackage>()
            val pkgEpisodes = data.optJSONObject("anipmPackages")?.optJSONObject("episodes")
                ?: data.optJSONObject("packages")?.optJSONObject("episodes")
            if (pkgEpisodes != null) {
                val keys = pkgEpisodes.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = pkgEpisodes.optJSONObject(key) ?: continue
                    packagesMap[key] = AnipmEpisodePackage(
                        sub = obj.optBoolean("sub", false),
                        dub = obj.optBoolean("dub", false),
                        subHard = obj.optBoolean("subhard", false),
                        subHardFirst = obj.optBoolean("subhardFirst", false),
                        dubHard = obj.optBoolean("dubhard", false),
                        dubHardFirst = obj.optBoolean("dubhardFirst", false)
                    )
                }
            }

            val epList = ArrayList<AnipmBootstrapEpisode>()
            val epArr = core.optJSONArray("episodes")
            if (epArr != null) {
                for (i in 0 until epArr.length()) {
                    val epObj = epArr.optJSONObject(i) ?: continue
                    val num = listOf("number", "episode", "ep", "id")
                        .firstNotNullOfOrNull { k ->
                            if (epObj.has(k) && !epObj.isNull(k)) {
                                epObj.optDouble(k, Double.NaN).takeIf { !it.isNaN() && it >= 0.0 }
                            } else null
                        } ?: continue
                    val epTitle = epObj.optString("title").trim().ifBlank {
                        "Episode ${formatEpKey(num)}"
                    }
                    epList.add(
                        AnipmBootstrapEpisode(
                            number = num,
                            title = epTitle,
                            sub = epObj.optBoolean("sub", false),
                            dub = epObj.optBoolean("dub", false)
                        )
                    )
                }
            }

            AnipmBootstrapResult(
                source = fallbackSource,
                id = fallbackId,
                anilistId = aid,
                malId = malId,
                title = title,
                settlarSelection = selection,
                episodes = epList,
                packages = packagesMap
            )
        } catch (e: Exception) {
            Log.w(TAG, "parseBootstrapResponse error: ${e.message}")
            null
        }
    }

    private data class BootstrapFetchOutcome(val httpCode: Int, val result: AnipmBootstrapResult?)

    private fun fetchBootstrapWithStatus(source: String, id: String, epKey: String, audio: String): BootstrapFetchOutcome {
        val lang = if (audio.equals("dub", ignoreCase = true)) "dub" else "sub"
        val encSource = URLEncoder.encode(source, "UTF-8")
        val encId = URLEncoder.encode(id, "UTF-8")
        val encEp = URLEncoder.encode(epKey, "UTF-8")
        val url = "$baseUrl/api/anime/playback-bootstrap/$encSource/$encId?ep=$encEp&lang=$lang&routes=e4"
        val res = httpGet(url)
        if (res.code !in 200..299) {
            Log.w(TAG, "bootstrap HTTP ${res.code} for $source/$id ep=$epKey lang=$lang")
            return BootstrapFetchOutcome(res.code, null)
        }
        return BootstrapFetchOutcome(res.code, parseBootstrapResponse(res.body, source, id, 0))
    }

    private fun fetchBootstrap(source: String, id: String, epKey: String, audio: String): AnipmBootstrapResult? {
        return fetchBootstrapWithStatus(source, id, epKey, audio).result
    }

    /**
     * Checks whether [source]/[id] actually returns a playable bootstrap payload and populates [bootstrapCache].
     * Returns `true` if valid episodes exist, `false` if definitively unavailable (404 / empty), or `null` on transient errors.
     */
    private fun verifyAndCacheBootstrap(source: String, id: String): Boolean? {
        val cacheKey = "$source|$id"
        cacheGet(bootstrapCache, cacheKey, CACHE_TTL_MS)?.let { cached ->
            return cached.episodes.isNotEmpty() || cached.packages.isNotEmpty()
        }
        return try {
            val subRes = fetchBootstrapWithStatus(source, id, "1", "sub")
            val chosen = subRes.result?.takeIf { it.episodes.isNotEmpty() || it.packages.isNotEmpty() }
                ?: fetchBootstrapWithStatus(source, id, "1", "dub").also { dubRes ->
                    if (subRes.httpCode == 404 && dubRes.httpCode == 404) {
                        return false
                    }
                }.result
            if (chosen != null && (chosen.episodes.isNotEmpty() || chosen.packages.isNotEmpty())) {
                bootstrapCache[cacheKey] = CacheEntry(System.currentTimeMillis(), chosen)
                true
            } else if (subRes.httpCode in 200..299 || subRes.httpCode == 404) {
                false
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "verifyAndCacheBootstrap error for $source/$id: ${e.message}")
            null
        }
    }

    private fun formatEpKey(num: Double): String {
        val asInt = num.toInt()
        return if (num == asInt.toDouble()) asInt.toString() else num.toString()
    }

    private fun parseSeriesSlug(slugParam: String): Triple<String, String, Int> {
        val parts = slugParam.split("|")
        return when {
            parts.size >= 3 -> Triple(parts[0].trim(), parts[1].trim(), parts[2].trim().toIntOrNull() ?: 0)
            parts.size == 2 -> Triple(parts[0].trim(), parts[1].trim(), 0)
            else -> Triple("settlar", slugParam.trim(), 0)
        }
    }

    fun getEpisodes(slugParam: String): List<AnipmEpisode> {
        val (source, id, anilistIdHint) = parseSeriesSlug(slugParam)
        if (source.isBlank() || id.isBlank()) return emptyList()

        val cacheKey = "$source|$id"
        val boot = cacheGet(bootstrapCache, cacheKey, CACHE_TTL_MS)
            ?: (fetchBootstrap(source, id, "1", "sub") ?: fetchBootstrap(source, id, "1", "dub"))?.also {
                if (it.episodes.isNotEmpty() || it.packages.isNotEmpty()) {
                    bootstrapCache[cacheKey] = CacheEntry(System.currentTimeMillis(), it)
                }
            } ?: return emptyList()

        val resolvedAid = if (boot.anilistId > 0) boot.anilistId else anilistIdHint
        var lazyBetaRecords: List<AnipmBetaRecord>? = null
        fun hasBetaEpisode(epNum: Int): Boolean {
            val records = lazyBetaRecords ?: getBetaRecords(resolvedAid).also { lazyBetaRecords = it }
            return records.any { rec ->
                (rec.subAvailable || rec.dubAvailable) && (rec.episodes == null || epNum in rec.episodes)
            }
        }

        val out = ArrayList<AnipmEpisode>(maxOf(boot.episodes.size, boot.packages.size))
        for (ep in boot.episodes) {
            val epKey = formatEpKey(ep.number)
            val pkg = boot.packages[epKey]
            val settlarAvailable = if (pkg != null) {
                pkg.sub || pkg.dub || pkg.subHard || pkg.dubHard
            } else {
                ep.sub || ep.dub || boot.packages.isEmpty()
            }
            val available = settlarAvailable || hasBetaEpisode(ep.number.toInt())
            if (!available) continue

            out.add(
                AnipmEpisode(
                    num = ep.number,
                    id = "$source|$id|$resolvedAid|$epKey",
                    title = ep.title
                )
            )
        }

        if (out.isEmpty() && boot.packages.isNotEmpty()) {
            for ((epKey, pkg) in boot.packages) {
                val epNum = epKey.toDoubleOrNull() ?: continue
                if (!(pkg.sub || pkg.dub || pkg.subHard || pkg.dubHard || hasBetaEpisode(epNum.toInt()))) continue
                out.add(
                    AnipmEpisode(
                        num = epNum,
                        id = "$source|$id|$resolvedAid|$epKey",
                        title = "Episode ${formatEpKey(epNum)}"
                    )
                )
            }
        }
        return out.distinctBy { it.num }.sortedBy { it.num }
    }

    // ── Servers ───────────────────────────────────────────────

    internal fun parseBetaRecords(rawJson: String): List<AnipmBetaRecord> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            val data = JSONObject(rawJson)
            if (!data.optBoolean("available", false)) return emptyList()

            val defaultOrigin = data.optString("origin").trim()
            val defaultPath = data.optString("path").trim()
            val defaultSub = data.optBoolean("sub", false)
            val defaultDub = data.optBoolean("dub", false)
            val defaultEpisodes = parseEpisodeIntSet(data.optJSONArray("episodes"))

            val records = ArrayList<Pair<String?, JSONObject>>()
            val serversAny = data.opt("servers")
            when (serversAny) {
                is JSONArray -> {
                    for (i in 0 until serversAny.length()) {
                        serversAny.optJSONObject(i)?.let { records.add(null to it) }
                    }
                }
                is JSONObject -> {
                    val keys = serversAny.keys()
                    while (keys.hasNext()) {
                        val name = keys.next()
                        serversAny.optJSONObject(name)?.let { records.add(name to it) }
                    }
                }
                else -> records.add(null to data)
            }

            val parsed = ArrayList<AnipmBetaRecord>()
            for ((mapName, srv) in records) {
                if (srv.has("available") && !srv.optBoolean("available", true)) continue
                val origin = srv.optString("origin").trim().ifBlank { defaultOrigin }
                val path = srv.optString("path").trim().ifBlank { defaultPath }
                if (origin.isBlank() || path.isBlank()) continue

                val subAvail = if (srv.has("sub")) srv.optBoolean("sub", false) else defaultSub
                val dubAvail = if (srv.has("dub")) srv.optBoolean("dub", false) else defaultDub
                val epSet = if (srv.has("episodes")) parseEpisodeIntSet(srv.optJSONArray("episodes")) else defaultEpisodes

                val serverName = srv.optString("serverName").trim()
                    .ifBlank { srv.optString("label").trim() }
                    .ifBlank { srv.optString("name").trim() }
                    .ifBlank { mapName.orEmpty() }
                    .ifBlank { "Beta" }

                val masterTpl = srv.optString("masterUrl").trim()
                    .ifBlank { srv.optString("hlsUrl").trim() }
                    .ifBlank { srv.optString("master").trim() }
                    .takeIf { it.isNotBlank() }

                parsed.add(
                    AnipmBetaRecord(
                        serverName = serverName,
                        origin = origin,
                        path = path,
                        masterUrlTemplate = masterTpl,
                        subAvailable = subAvail,
                        dubAvailable = dubAvail,
                        episodes = epSet
                    )
                )
            }
            parsed
        } catch (e: Exception) {
            Log.w(TAG, "parseBetaRecords error: ${e.message}")
            emptyList()
        }
    }

    private fun parseEpisodeIntSet(arr: JSONArray?): Set<Int>? {
        if (arr == null) return null
        val set = HashSet<Int>(arr.length())
        for (i in 0 until arr.length()) {
            val n = arr.optInt(i, -1)
            if (n > 0) set.add(n)
        }
        return set
    }

    private fun getBetaRecords(anilistId: Int): List<AnipmBetaRecord> {
        if (anilistId <= 0) return emptyList()
        cacheGet(betaCache, anilistId, BETA_CACHE_TTL_MS)?.let { return parseBetaRecords(it) }
        return try {
            val res = httpGet("$baseUrl/api/anime/beta-server/$anilistId")
            if (res.code !in 200..299 || res.body.isBlank()) return emptyList()
            val records = parseBetaRecords(res.body)
            if (records.isNotEmpty()) {
                betaCache[anilistId] = CacheEntry(System.currentTimeMillis(), res.body)
            }
            records
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun buildBetaEndpoints(record: AnipmBetaRecord, anilistId: Int, epInt: Int, audio: String): Triple<String, String, String>? {
        return try {
            val originUri = URI(record.origin)
            val scheme = originUri.scheme?.lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") return null
            val originStr = "${originUri.scheme}://${originUri.host}" + if (originUri.port > 0) ":${originUri.port}" else ""

            val cleanRoute = record.path.trimEnd('/')
            val playerBase = originUri.resolve("$cleanRoute/$epInt")
            val playerUrl = "${playerBase.scheme}://${playerBase.host}" +
                (if (playerBase.port > 0) ":${playerBase.port}" else "") +
                "${playerBase.rawPath}?lang=${URLEncoder.encode(audio, "UTF-8")}&embed=ani"

            val paddedEp = epInt.toString().padStart(4, '0')
            val masterUri = if (!record.masterUrlTemplate.isNullOrBlank()) {
                val replaced = Regex("""\{(?:episode|ep)\}""", RegexOption.IGNORE_CASE)
                    .replace(record.masterUrlTemplate, paddedEp)
                originUri.resolve(replaced)
            } else {
                val routePath = originUri.resolve(cleanRoute).rawPath ?: return null
                val m = Regex("""^/watch/(.+)-(\d+)/?$""", RegexOption.IGNORE_CASE).matchEntire(routePath) ?: return null
                val routeAid = m.groupValues[2].toIntOrNull() ?: return null
                if (routeAid != anilistId) return null
                val catalogSlug = m.groupValues[1]
                originUri.resolve("/hls/$routeAid-$catalogSlug/E$paddedEp/master.m3u8")
            }

            if (originOf(playerUrl) != originStr || originOf(masterUri.toString()) != originStr) return null
            Triple(masterUri.toString(), playerUrl, "$originStr/")
        } catch (_: Exception) {
            null
        }
    }

    fun getServers(episodeId: String): List<AnipmServer> {
        val parts = episodeId.split("|")
        if (parts.size < 4) return emptyList()
        val source = parts[0].trim()
        val id = parts[1].trim()
        var anilistId = parts[2].trim().toIntOrNull() ?: 0
        val epKey = parts[3].trim()
        val epInt = epKey.toDoubleOrNull()?.toInt() ?: 1

        val cacheKey = "$source|$id"
        val boot = cacheGet(bootstrapCache, cacheKey, CACHE_TTL_MS)
            ?: (fetchBootstrap(source, id, epKey, "sub") ?: fetchBootstrap(source, id, epKey, "dub"))?.also {
                bootstrapCache[cacheKey] = CacheEntry(System.currentTimeMillis(), it)
            }
        if (anilistId <= 0 && boot != null) anilistId = boot.anilistId

        val pkg = boot?.packages?.get(epKey)
        val epMeta = boot?.episodes?.firstOrNull { formatEpKey(it.number) == epKey }
        val betaRecords = getBetaRecords(anilistId)

        val servers = ArrayList<AnipmServer>()
        for (audio in listOf("sub", "dub")) {
            val hasSoft = when {
                pkg != null -> if (audio == "dub") pkg.dub else pkg.sub
                epMeta != null -> if (audio == "dub") epMeta.dub else epMeta.sub
                else -> audio == "sub"
            }
            val hasHard = pkg?.let { if (audio == "dub") it.dubHard else it.subHard } ?: false

            // 1. Primary softsub Settlar stream (ranked highest for KAnime caption/sync support)
            if (hasSoft) {
                servers.add(
                    AnipmServer(
                        name = "Settlar Softsub",
                        sourceId = "settlar|$source|$id|$epKey|$audio|$audio",
                        type = audio
                    )
                )
            }

            // 2. Beta HLS servers when available for this episode & audio
            for (rec in betaRecords) {
                val audioOk = if (audio == "dub") rec.dubAvailable else rec.subAvailable
                if (!audioOk) continue
                if (rec.episodes != null && epInt !in rec.episodes) continue
                val (masterUrl, playerUrl, originSlash) = buildBetaEndpoints(rec, anilistId, epInt, audio) ?: continue
                val encName = URLEncoder.encode(rec.serverName, "UTF-8")
                val encMaster = URLEncoder.encode(masterUrl, "UTF-8")
                val encPlayer = URLEncoder.encode(playerUrl, "UTF-8")
                val encOrigin = URLEncoder.encode(originSlash, "UTF-8")
                servers.add(
                    AnipmServer(
                        name = "${rec.serverName} (Beta)",
                        sourceId = "beta|$audio|$encName|$encMaster|$encPlayer|$encOrigin",
                        type = audio
                    )
                )
            }

            // 3. Hardsub Settlar fallback when available
            if (hasHard) {
                servers.add(
                    AnipmServer(
                        name = "Settlar Hardsub",
                        sourceId = "settlar|$source|$id|$epKey|$audio|${audio}hard",
                        type = audio
                    )
                )
            }
        }
        return servers
    }

    // ── Stream Extraction ─────────────────────────────────────

    internal fun mapSubtitles(arr: JSONArray?, referer: String): List<AnipmSubtitle> {
        if (arr == null) return emptyList()
        val subs = ArrayList<AnipmSubtitle>()
        for (i in 0 until arr.length()) {
            val raw = arr.opt(i) ?: continue
            if (raw is String) {
                val u = raw.trim()
                if (isPlayableSubtitleUrl(u)) {
                    subs.add(AnipmSubtitle(lang = "Subtitle", url = u, isDefault = false, langCode = "und"))
                }
                continue
            }
            val obj = raw as? JSONObject ?: continue
            val kind = obj.optString("kind").trim().lowercase(Locale.ROOT)
            if (kind in setOf("thumbnails", "thumbnail", "chapters", "metadata", "descriptions")) continue

            val plainUrl = obj.optString("url").ifBlank { obj.optString("src") }.ifBlank { obj.optString("file") }.trim()
            val assUrl = obj.optString("assUrl").trim()
            val chosenUrl = when {
                isPlayableSubtitleUrl(plainUrl) -> plainUrl
                isPlayableSubtitleUrl(assUrl) -> assUrl
                else -> continue
            }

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
                AnipmSubtitle(
                    lang = label,
                    url = chosenUrl,
                    isDefault = obj.optBoolean("default", false),
                    langCode = langCode
                )
            )
        }
        return subs.distinctBy { it.url }
    }

    private fun isPlayableSubtitleUrl(url: String): Boolean {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return false
        if (url.contains("thumbnail", ignoreCase = true) || url.contains("sprite", ignoreCase = true)) return false
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return !cleanPath.endsWith(".m3u8")
    }

    internal fun scoreVariantQuality(source: String, type: String, qualityHint: String): Int {
        val hintLower = qualityHint.lowercase(Locale.ROOT)
        val urlRes = Regex("""\b(2160p|1440p|1080p|720p|480p|360p|4k|master)\b""")
            .findAll(source.lowercase(Locale.ROOT))
            .joinToString(" ") { it.value }
        val combined = "$hintLower $urlRes".trim()
        val isHls = type.equals("hls", ignoreCase = true) ||
            source.contains(".m3u8", ignoreCase = true) ||
            source.contains("media.settlar.io", ignoreCase = true)
        if (isHls && (combined.contains("auto") || combined.contains("master") ||
                !Regex("""\b(360|480|720|1080|1440|2160|4k)p?\b""").containsMatchIn(combined))
        ) {
            return 200
        }
        return when {
            Regex("""\b(2160p?|4k|uhd)\b""").containsMatchIn(combined) -> 150
            Regex("""\b(1440p?|qhd|2k)\b""").containsMatchIn(combined) -> 140
            Regex("""\b(1080p?|fhd)\b""").containsMatchIn(combined) -> 130
            isHls -> 120
            Regex("""\b720p?\b""").containsMatchIn(combined) -> 90
            Regex("""\b480p?\b""").containsMatchIn(combined) -> 60
            Regex("""\b360p?\b""").containsMatchIn(combined) -> 30
            else -> 80
        }
    }

    internal fun selectBestVariant(variants: List<SettlarVariant>): SettlarVariant? {
        if (variants.isEmpty()) return null
        return variants.maxWithOrNull(
            compareBy<SettlarVariant> { it.type == "hls" || it.url.contains(".m3u8", ignoreCase = true) }
                .thenBy { it.qualityScore }
        )
    }

    internal fun parsePlaybackSources(
        data: JSONObject,
        embedData: JSONObject,
        embedUrl: String
    ): List<SettlarVariant> {
        val variants = LinkedHashMap<String, SettlarVariant>()

        fun add(value: Any?, fallbackLabel: String = "") {
            val item: JSONObject = when (value) {
                is String -> JSONObject().put("url", value)
                is JSONObject -> value
                else -> return
            }
            val source = listOf("url", "src", "file", "source", "streamUrl")
                .firstNotNullOfOrNull { k -> item.optString(k).trim().takeIf { it.isNotBlank() } }
                ?: return
            val scheme = try {
                URI(source).scheme?.lowercase(Locale.ROOT)
            } catch (_: Exception) {
                null
            }
            if (scheme != "http" && scheme != "https") return

            val serverName = listOfNotNull(
                item.optString("serverName").trim().takeIf { it.isNotBlank() },
                item.optJSONObject("server")?.optString("name")?.trim()?.takeIf { it.isNotBlank() },
                item.optString("server").trim().takeIf { it.isNotBlank() && !it.startsWith("{") },
                item.optString("name").trim().takeIf { it.isNotBlank() },
                fallbackLabel.trim().takeIf { it.isNotBlank() },
                embedData.optString("serverName").trim().takeIf { it.isNotBlank() },
                embedData.optJSONObject("server")?.optString("name")?.trim()?.takeIf { it.isNotBlank() },
                embedData.optString("provider").trim().takeIf { it.isNotBlank() },
                data.optString("serverName").trim().takeIf { it.isNotBlank() },
                data.optString("provider").trim().takeIf { it.isNotBlank() }
            ).firstOrNull() ?: "Ani.pm"

            val referer = item.optString("referer").trim().ifBlank { "${originOf(embedUrl)}/" }
            val type = item.optString("type")
                .ifBlank { item.optString("kind") }
                .ifBlank { embedData.optString("kind") }
                .trim()
                .ifBlank { if (source.contains(".mp4", ignoreCase = true)) "mp4" else "hls" }
                .lowercase(Locale.ROOT)

            val subsArr = item.optJSONArray("subtitles")
                ?: item.optJSONArray("tracks")
                ?: embedData.optJSONArray("subtitles")
                ?: embedData.optJSONArray("tracks")

            val audioLang = item.optString("audioLang")
                .ifBlank { item.optString("audio") }
                .ifBlank { embedData.optString("audioLang") }
                .ifBlank { embedData.optString("audio") }
                .trim()
                .takeIf { it.isNotBlank() }

            val qualityHint = listOf(
                item.optString("quality"),
                item.optString("label"),
                item.optString("res"),
                item.optString("resolution"),
                item.optInt("height", 0).takeIf { it > 0 }?.let { "${it}p" }.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" ")
            val qualityScore = scoreVariantQuality(source, type, qualityHint)

            variants.putIfAbsent(
                source,
                SettlarVariant(
                    url = source,
                    server = serverName,
                    type = type,
                    referer = referer,
                    embedUrl = item.optString("embedUrl").trim().ifBlank { embedUrl },
                    audioLang = audioLang,
                    subtitles = mapSubtitles(subsArr, referer),
                    qualityScore = qualityScore
                )
            )
        }

        embedData.optJSONArray("sources")?.let { arr ->
            for (i in 0 until arr.length()) add(arr.opt(i))
        }
        when (val srv = embedData.opt("servers")) {
            is JSONArray -> for (i in 0 until srv.length()) add(srv.opt(i))
            is JSONObject -> {
                val keys = srv.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    add(srv.opt(name), name)
                }
            }
        }
        val embedDirect = embedData.opt("source") ?: embedData.opt("url") ?: embedData.opt("file")
        add(embedDirect, embedData.optString("serverName").ifBlank { embedData.optString("server") })

        data.optJSONArray("sources")?.let { arr ->
            for (i in 0 until arr.length()) add(arr.opt(i))
        }
        val dataDirect = data.opt("source") ?: data.opt("url") ?: data.opt("file")
        add(dataDirect, data.optString("serverName").ifBlank { data.optString("server") })

        return variants.values.toList()
    }

    private fun extractQueryParam(url: String, key: String): String? {
        return try {
            val rawQuery = URI(url).rawQuery ?: return null
            for (pair in rawQuery.split('&')) {
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                    if (k == key) return URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getStream(sourceId: String): AnipmStream? {
        val parts = sourceId.split("|")
        if (parts.isEmpty()) return null
        return when (parts[0]) {
            "settlar" -> resolveSettlarStream(parts)
            "beta" -> resolveBetaStream(parts)
            else -> null
        }
    }

    private fun resolveSettlarStream(parts: List<String>): AnipmStream? {
        if (parts.size < 6) return null
        val source = parts[1]
        val id = parts[2]
        val epKey = parts[3]
        val audio = parts[4]
        val channel = parts[5]

        return try {
            // Re-bootstrap for exact (epKey, audio) because settlarSelection is episode+lang bound
            val boot = fetchBootstrap(source, id, epKey, audio) ?: return null
            val selection = boot.settlarSelection ?: return null

            val sessionReqUrl = "$baseUrl/api/anime/settlar/session" +
                "?selection=${URLEncoder.encode(selection, "UTF-8")}" +
                "&provider=anipm" +
                "&ep=${URLEncoder.encode(epKey, "UTF-8")}" +
                "&channel=${URLEncoder.encode(channel, "UTF-8")}" +
                "&telemetry=0"

            val result = requestJsonObject(sessionReqUrl) ?: return null
            val embedUrl = result.optString("embedUrl").ifBlank { result.optString("url") }.trim()

            val variants = if (embedUrl.isBlank()) {
                parsePlaybackSources(result, result, "$baseUrl/")
            } else {
                val token = extractQueryParam(embedUrl, "t") ?: return null
                val embedSessionUrl = "$EMBED/api/embed/session?t=${URLEncoder.encode(token, "UTF-8")}"
                var res = httpGet(embedSessionUrl, referer = embedUrl)
                if (res.code == 403 || res.code == 401) {
                    // Warm embed origin + embed page once and retry if Cloudflare requires cookies
                    runCatching { httpGet("$EMBED/", referer = embedUrl, accept = "text/html,*/*") }
                    runCatching { httpGet(embedUrl, referer = "$baseUrl/", accept = "text/html,*/*") }
                    res = httpGet(embedSessionUrl, referer = embedUrl)
                }
                if (res.code !in 200..299 || res.body.isBlank()) {
                    Log.w(TAG, "Settlar embed session HTTP ${res.code} for channel=$channel")
                    return null
                }
                val embedData = JSONObject(res.body)
                parsePlaybackSources(result, embedData, embedUrl)
            }

            val chosen = selectBestVariant(variants)
                ?: return null

            val isHls = chosen.type == "hls" || chosen.url.contains(".m3u8", ignoreCase = true) ||
                chosen.url.contains("media.settlar.io", ignoreCase = true)
            val streamType = if (isHls) "hls" else chosen.type

            val playableUrl = if (isHls) {
                AnipmProxyServer.registerManifest(chosen.url, chosen.referer)
            } else {
                chosen.url
            }

            val proxiedSubs = if (channel.endsWith("hard")) {
                emptyList()
            } else {
                chosen.subtitles.map { sub ->
                    val cleanPath = sub.url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
                    val ext = if (cleanPath.endsWith(".ass") || cleanPath.endsWith(".ssa")) "ass" else "vtt"
                    sub.copy(url = AnipmProxyServer.registerSubtitle(sub.url, chosen.referer, ext = ext))
                }
            }

            val labelSuffix = if (channel.endsWith("hard")) "Hardsub" else "Softsub"
            val serverLabel = if (chosen.server.equals("anipm", ignoreCase = true) || chosen.server.equals("Ani.pm", ignoreCase = true)) {
                "Settlar $labelSuffix"
            } else {
                "${chosen.server} ($labelSuffix)"
            }

            AnipmStream(
                embedUrl = chosen.embedUrl,
                streamUrl = playableUrl,
                referer = chosen.referer,
                subtitles = proxiedSubs,
                serverName = serverLabel,
                type = streamType
            )
        } catch (e: Exception) {
            Log.e(TAG, "resolveSettlarStream error for $source/$id ep=$epKey ch=$channel: ${e.message}", e)
            null
        }
    }

    private fun resolveBetaStream(parts: List<String>): AnipmStream? {
        if (parts.size < 6) return null
        return try {
            val audio = parts[1]
            val serverName = URLDecoder.decode(parts[2], "UTF-8")
            val masterUrl = URLDecoder.decode(parts[3], "UTF-8")
            val playerUrl = URLDecoder.decode(parts[4], "UTF-8")

            val res = httpGet(
                url = masterUrl,
                referer = playerUrl,
                accept = "application/vnd.apple.mpegurl,application/x-mpegURL,*/*"
            )
            if (res.code !in 200..299) {
                Log.w(TAG, "Beta master HTTP ${res.code} for $masterUrl")
                return null
            }
            val manifest = res.body.removePrefix("\uFEFF").trimStart()
            if (!manifest.startsWith("#EXTM3U")) {
                Log.w(TAG, "Beta master response is not #EXTM3U for $masterUrl")
                return null
            }

            val proxiedMaster = AnipmProxyServer.registerManifest(
                url = masterUrl,
                referer = playerUrl,
                betaAudio = audio
            )

            AnipmStream(
                embedUrl = playerUrl,
                streamUrl = proxiedMaster,
                referer = playerUrl,
                subtitles = emptyList(), // Beta master.m3u8 includes native HLS subtitle playlists
                serverName = "$serverName (Beta)",
                type = "hls"
            )
        } catch (e: Exception) {
            Log.w(TAG, "resolveBetaStream error: ${e.message}")
            null
        }
    }
}
