package com.kanime.plugin.kanimarevival

import android.util.Log
import com.kanime.plugin.kanimarevival.crypto.AbyssCrypto
import com.kanime.plugin.kanimarevival.extractor.BloggerExtractor
import com.kanime.plugin.kanimarevival.extractor.GoogleDriveExtractor
import com.kanime.plugin.kanimarevival.extractor.OkRuExtractor
import com.kanime.plugin.kanimarevival.models.*
import com.kanime.plugin.kanimarevival.net.FallbackDns
import com.kanime.plugin.kanimarevival.proxy.OkHttpFetcher
import com.kanime.plugin.kanimarevival.proxy.StreamProxy
import com.kanime.plugin.kanimarevival.proxy.PieceFile
import com.kanime.plugin.kanimarevival.crypto.AbyssLayout
import com.kanime.plugin.kanimarevival.proxy.Upstream
import java.net.URI
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object KAnimeRevival {

    private const val TAG = "KAnimeRevival"
    var baseUrl: String = "https://animerevival.xyz"

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(FallbackDns())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /** Client used by the local stream proxy for the actual media download (long-lived reads). */
    private val streamClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    init {
        StreamProxy.fetcher = OkHttpFetcher(streamClient)
    }

    // ── Small in-memory cache (the site is flaky; avoids re-hitting it for every server click) ──
    private class CacheEntry(val at: Long, val value: Any)
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> cached(key: String, ttlMs: Long, valid: (T) -> Boolean, loader: () -> T): T {
        val now = System.currentTimeMillis()
        cache[key]?.let { if (now - it.at < ttlMs) return it.value as T }
        val v = loader()
        if (valid(v)) cache[key] = CacheEntry(now, v)
        return v
    }

    private val redirectClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private const val MAX_HTML_CHARS = 3 * 1024 * 1024
    private const val MAX_PROBE_CHARS = 512 * 1024

    private fun readCappedBody(response: okhttp3.Response, maxChars: Int): String {
        val reader = response.body.charStream()
        val buf = CharArray(8192)
        val sb = StringBuilder()
        while (sb.length < maxChars) {
            val n = reader.read(buf, 0, minOf(buf.size, maxChars - sb.length))
            if (n <= 0) break
            sb.append(buf, 0, n)
        }
        return sb.toString()
    }

    fun httpGet(url: String, referer: String? = null, isAjax: Boolean = false): String {
        var attempt = 0
        while (attempt < 3) {
            attempt++
            try {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", UA)
                    .header(
                        "Accept",
                        if (isAjax) "*/*" else "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                    )
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Referer", referer ?: "$baseUrl/")

                if (isAjax) {
                    reqBuilder.header("X-Requested-With", "XMLHttpRequest")
                }

                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (response.isSuccessful) return readCappedBody(response, MAX_HTML_CHARS)
                    Log.w(TAG, "httpGet HTTP ${response.code} for $url (attempt $attempt)")
                    if (response.code == 404 || response.code == 410 || response.code == 403) return ""
                }
            } catch (e: Exception) {
                Log.w(TAG, "httpGet error for $url (attempt $attempt): ${e.message}")
            }
            if (attempt < 3) {
                try { Thread.sleep(400L * attempt) } catch (_: InterruptedException) { return "" }
            }
        }
        return ""
    }

    /**
     * Pre-resolves 301/302/307 redirects ahead of time so ExoPlayer connects directly
     * to the final storage/CDN endpoint without losing Referer or authentication headers
     * across cross-domain redirects (e.g., sssrr.org -> trycloudflare.com, archive.org nodes).
     */
    fun resolveRedirect(
        url: String,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        if (url.isBlank()) return url
        var currentUrl = url
        var hops = 0
        val maxHops = 5

        while (hops < maxHops) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-Agent", UA)
                .header("Referer", referer ?: "$baseUrl/")
                .header("Range", "bytes=0-0")

            for ((k, v) in extraHeaders) {
                reqBuilder.header(k, v)
            }

            try {
                redirectClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isRedirect) {
                        val loc = resp.header("Location")
                        if (!loc.isNullOrBlank()) {
                            currentUrl = if (loc.startsWith("http://") || loc.startsWith("https://")) {
                                loc
                            } else {
                                val uri = java.net.URI(currentUrl)
                                uri.resolve(loc).toString()
                            }
                            hops++
                            continue
                        }
                    }
                    return currentUrl
                }
            } catch (e: Exception) {
                Log.w(TAG, "resolveRedirect error at hop $hops ($currentUrl): ${e.message}")
                break
            }
        }
        return currentUrl
    }

    internal data class UrlInspection(
        val finalUrl: String,
        val code: Int,
        val contentType: String
    ) {
        val isHtml: Boolean
            get() = contentType.contains("text/html") || contentType.contains("application/xhtml")
        val isError: Boolean
            get() = code == 403 || code == 404 || code == 410 || code >= 500
    }

    internal fun inspectFinalUrl(
        url: String,
        referer: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): UrlInspection? {
        if (url.isBlank()) return null
        var currentUrl = normalizeProtocol(url)
        var hops = 0
        while (hops < 5) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .get()
                .header("User-Agent", UA)
                .header("Referer", referer ?: "$baseUrl/")
                .header("Range", "bytes=0-0")
            for ((k, v) in extraHeaders) reqBuilder.header(k, v)

            try {
                redirectClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.isRedirect) {
                        val loc = resp.header("Location")
                        if (!loc.isNullOrBlank()) {
                            currentUrl = if (loc.startsWith("http://") || loc.startsWith("https://")) {
                                loc
                            } else if (loc.startsWith("//")) {
                                "https:$loc"
                            } else {
                                URI(currentUrl).resolve(loc).toString()
                            }
                            hops++
                            continue
                        }
                    }
                    // Some hosts reject Range=0-0 with 416 while serving GET cleanly; re-check without Range.
                    if (resp.code == 416) {
                        val plainReq = Request.Builder()
                            .url(currentUrl)
                            .get()
                            .header("User-Agent", UA)
                            .header("Referer", referer ?: "$baseUrl/")
                            .apply { for ((k, v) in extraHeaders) header(k, v) }
                            .build()
                        redirectClient.newCall(plainReq).execute().use { r2 ->
                            return UrlInspection(
                                finalUrl = currentUrl,
                                code = r2.code,
                                contentType = r2.header("Content-Type")?.lowercase() ?: ""
                            )
                        }
                    }
                    return UrlInspection(
                        finalUrl = currentUrl,
                        code = resp.code,
                        contentType = resp.header("Content-Type")?.lowercase() ?: ""
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "inspectFinalUrl error at hop $hops ($currentUrl): ${e.message}")
                return null
            }
        }
        return null
    }

    private val archiveNodeItemsRegex = Regex(
        """^https?://ia\d+\.(?:us|ca)\.archive\.org/\d+/items/(.+)$""",
        RegexOption.IGNORE_CASE
    )

    internal fun archiveDownloadFallback(url: String): String? {
        val path = archiveNodeItemsRegex.find(url)?.groupValues?.getOrNull(1) ?: return null
        return "https://archive.org/download/$path"
    }

    internal fun normalizeProtocol(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
    }

    // ── Title Scoring ──────────────────────────────────────────
    private val combiningMarksRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val yearTokenRegex = Regex("""\b(?:19|20)\d{2}\b""")
    private val spinOffOrSequelTokens = setOf(
        "shippuden", "boruto", "junior", "hanma", "dou", "ova", "special", "specials",
        "movie", "film", "brotherhood", "gt", "super", "kai", "next", "generations",
        "reboot", "z", "ii", "iii", "iv"
    )

    private fun normalizeTitle(title: String): String {
        val ascii = Normalizer.normalize(title, Normalizer.Form.NFD)
            .replace(combiningMarksRegex, "")
        return ascii.lowercase()
            .replace("×", " x ")
            .replace("✕", " x ")
            .replace("&", " and ")
            .replace(Regex("[’‘'`]"), "")
            .replace(Regex("""\btagalog(?:\s+dub(?:bed)?)?\b"""), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    fun scoreTitle(query: String, title: String): Int {
        val needle = normalizeTitle(query)
        val hay = normalizeTitle(title)
        if (needle.isBlank() || hay.isBlank()) return 0
        if (hay == needle) return 100

        // Year-tolerant exact match (e.g. "Hunter x Hunter (2011)" vs "Hunter x Hunter (1999)")
        val needleNoYear = needle.replace(yearTokenRegex, "").replace(Regex("\\s+"), " ").trim()
        val hayNoYear = hay.replace(yearTokenRegex, "").replace(Regex("\\s+"), " ").trim()
        if (needleNoYear.isNotBlank() && hayNoYear == needleNoYear) {
            val qYears = yearTokenRegex.findAll(needle).map { it.value }.toSet()
            val hYears = yearTokenRegex.findAll(hay).map { it.value }.toSet()
            return if (qYears.isNotEmpty() && hYears.isNotEmpty() && qYears != hYears) 85 else 92
        }

        val queryTokens = needle.split(" ").filter { it.isNotBlank() }
        val titleTokens = hay.split(" ").filter { it.isNotBlank() }
        if (queryTokens.isEmpty() || titleTokens.isEmpty()) return 0

        if (hay.startsWith("$needle ")) {
            val extraTokens = titleTokens.drop(queryTokens.size)
            val hasUnaskedSpinOff = extraTokens.any { it in spinOffOrSequelTokens && it !in queryTokens }
            if (hasUnaskedSpinOff) return 62
            return 90 - minOf(8, extraTokens.size * 2)
        }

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
        return try {
            val html = httpGet("$baseUrl/")
            if (html.isNotBlank() && (html.contains("Anime Revival") || html.contains("animerevival"))) {
                val elapsed = System.currentTimeMillis() - start
                Pair(true, "Connected to Anime Revival (${elapsed}ms)")
            } else {
                Pair(false, "Received invalid response from Anime Revival")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Connection probe failed: ${e.message}")
            Pair(false, "Failed to connect to Anime Revival: ${e.message}")
        }
    }

    // ── Search & Slug Resolution ───────────────────────────────
    fun search(query: String): List<AnimeRevivalSearchResult> {
        if (query.isBlank()) return emptyList()
        return cached("search::${query.trim().lowercase()}", 10 * 60_000L, { r: List<AnimeRevivalSearchResult> -> r.isNotEmpty() }) {
            searchUncached(query)
        }
    }

    private fun searchUncached(query: String): List<AnimeRevivalSearchResult> {
        if (query.isBlank()) return emptyList()
        return try {
            // Normalize curly apostrophes, multiplication sign, and macrons so WordPress SQL matches.
            val siteQuery = Normalizer.normalize(query, Normalizer.Form.NFD)
                .replace(combiningMarksRegex, "")
                .replace("×", "x")
                .replace("✕", "x")
                .replace('’', '\'')
                .replace('‘', '\'')
            val enc = URLEncoder.encode(siteQuery, "UTF-8")
            val general = parseSearchPage("$baseUrl/?s=$enc")
            val wantsMovie = Regex("""\b(?:movie|film|ova|special)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(query)
            val hasGoodTv = general.any { it.type == "tvshows" && scoreTitle(query, it.title) >= 75 }
            if (hasGoodTv || wantsMovie) return general

            // WordPress default search mixes movies ahead of TV series (e.g., Detective Conan
            // has 10+ movies before the TV series); query post_type=tvshows to surface it.
            val tvOnly = parseSearchPage("$baseUrl/?s=$enc&post_type=tvshows")
            if (tvOnly.isEmpty()) return general
            val seen = general.mapTo(HashSet()) { it.slug }
            general + tvOnly.filter { it.slug !in seen }
        } catch (e: Exception) {
            Log.w(TAG, "Search error for $query: ${e.message}")
            emptyList()
        }
    }

    private fun parseSearchPage(url: String): List<AnimeRevivalSearchResult> {
        val html = httpGet(url, referer = "$baseUrl/")
        if (html.isBlank()) return emptyList()

        val doc = Jsoup.parse(html)
        val results = mutableListOf<AnimeRevivalSearchResult>()
        val items = doc.select(".result-item, article.item, .item")
        for (item in items) {
            val linkEl = item.selectFirst("a[href*='/movies/'], a[href*='/tvshows/']")
                ?: item.selectFirst("a[href]")
                ?: continue
            val href = linkEl.attr("href").trimEnd('/')
            if (!href.contains("/movies/") && !href.contains("/tvshows/")) continue

            val isMovie = href.contains("/movies/")
            val type = if (isMovie) "movies" else "tvshows"
            val slugPart = href.substringAfterLast('/')
            val imgEl = item.selectFirst("img")
            val thumb = imgEl?.attr("src")?.takeIf { it.isNotBlank() }
            val title = item.selectFirst(".title a, h3 a, .data h3")?.text()?.trim()
                ?: imgEl?.attr("alt")?.trim()
                ?: slugPart.replace("-", " ").replaceFirstChar { it.uppercase() }

            results.add(
                AnimeRevivalSearchResult(
                    slug = "$type::$slugPart",
                    title = title,
                    type = type,
                    thumbnail = thumb
                )
            )
        }
        return results
    }

    internal data class SeasonHint(val baseQuery: String, val season: Int)

    private val seasonExplicitRegex = Regex("""(?i)\bSeason\s+(\d+)\b""")
    private val seasonOrdinalNumRegex = Regex("""(?i)\b(\d+)\s*(?:st|nd|rd|th)\s+Season\b""")
    private val seasonOrdinalWordRegex = Regex("""(?i)\b(Second|Third|Fourth|Fifth)\s+Season\b""")
    private val seasonShortSRegex = Regex("""(?i)\bS([1-9])\b""")
    private val seasonRomanEndRegex = Regex("""\s+(II|III|IV)(?=\s*(?:$|\(|:))""")
    private val seasonTrailingNumRegex = Regex("""(?i)(?<!No\.?\s)(?<!Number\s)(?<!Part\s)\s+([2-6])\s*$""")

    internal fun extractSeasonHint(query: String): SeasonHint? {
        val norm = normalizeTitle(query)
        when {
            norm == "fairy tail 2014" || norm == "fairy tail series 2" ->
                return SeasonHint("Fairy Tail", 5)
            norm.contains("ippo") && norm.contains("new challenger") ->
                return SeasonHint("Ippo", 2)
            norm.contains("ippo") && norm.contains("rising") ->
                return SeasonHint("Ippo", 3)
            norm.contains("dr stone") && norm.contains("stone wars") ->
                return SeasonHint("Dr. Stone", 2)
            norm.contains("dr stone") && norm.contains("new world") ->
                return SeasonHint("Dr. Stone", 3)
            norm.contains("dr stone") && norm.contains("science future") ->
                return SeasonHint("Dr. Stone", 4)
            norm.startsWith("inazuma eleven go") -> return when {
                norm.contains("chrono stone") -> SeasonHint("Inazuma Eleven", 3)
                norm.contains("galaxy") -> SeasonHint("Inazuma Eleven", 4)
                else -> SeasonHint("Inazuma Eleven", 2)
            }
            norm.startsWith("free") && norm.contains("eternal summer") ->
                return SeasonHint("Free", 2)
            norm.startsWith("free") && norm.contains("dive to the future") ->
                return SeasonHint("Free", 3)
            norm.startsWith("haikyu") && norm.contains("to the top") ->
                return SeasonHint("Haikyu", 4)
            norm.startsWith("fruits basket") && norm.contains("the final") ->
                return SeasonHint("Fruits Basket", 3)
            norm.contains("familiar of zero") || norm.contains("zero no tsukaima") -> {
                if (norm.contains("twin moons") || norm.contains("futatsuki")) {
                    return SeasonHint("The Familiar of Zero", 2)
                }
                if (norm.contains("rondo") || norm.contains("princess")) {
                    return SeasonHint("The Familiar of Zero", 3)
                }
                if (norm == "the familiar of zero f" || norm == "zero no tsukaima f") {
                    return SeasonHint("The Familiar of Zero", 4)
                }
            }
            norm.startsWith("code geass") && (norm.endsWith(" r2") || norm.contains(" r2 ")) ->
                return SeasonHint("Code Geass: Lelouch of the Rebellion", 2)
        }

        fun stripMatch(pattern: Regex, toSeason: (MatchResult) -> Int?): SeasonHint? {
            val m = pattern.find(query) ?: return null
            val s = toSeason(m) ?: return null
            val stripped = (query.substring(0, m.range.first) + " " + query.substring(m.range.last + 1))
                .replace(Regex("""[:\-–—]+\s*$"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (stripped.isBlank()) return null
            return SeasonHint(stripped, s)
        }

        return stripMatch(seasonExplicitRegex) { it.groupValues[1].toIntOrNull() }
            ?: stripMatch(seasonOrdinalNumRegex) { it.groupValues[1].toIntOrNull() }
            ?: stripMatch(seasonOrdinalWordRegex) {
                when (it.groupValues[1].lowercase()) {
                    "second" -> 2
                    "third" -> 3
                    "fourth" -> 4
                    "fifth" -> 5
                    else -> null
                }
            }
            ?: stripMatch(seasonShortSRegex) { it.groupValues[1].toIntOrNull() }
            ?: stripMatch(seasonRomanEndRegex) {
                when (it.groupValues[1]) {
                    "II" -> 2
                    "III" -> 3
                    "IV" -> 4
                    else -> null
                }
            }
            ?: stripMatch(seasonTrailingNumRegex) { it.groupValues[1].toIntOrNull() }
    }

    private fun expandQueryAliases(query: String): List<String> {
        val norm = normalizeTitle(query)
        val aliases = mutableListOf<String>()
        when {
            norm == "yu yu hakusho" || norm.startsWith("yu yu hakusho ") -> aliases.add("Ghost Fighter")
            norm == "hajime no ippo" || norm.startsWith("hajime no ippo ") -> aliases.add("Ippo")
            norm == "rurouni kenshin" || norm.startsWith("rurouni kenshin ") -> aliases.add("Samurai X")
            norm == "meitantei conan" || norm == "case closed" -> aliases.add("Detective Conan")
            norm == "shingeki no kyojin" -> aliases.add("Attack on Titan")
            norm == "boku no hero academia" -> aliases.add("My Hero Academia")
            norm == "kimetsu no yaiba" -> aliases.add("Demon Slayer")
            norm == "yakusoku no neverland" -> aliases.add("The Promised Neverland")
            norm == "sousou no frieren" -> aliases.add("Frieren: Beyond Journey's End")
            norm == "zero no tsukaima" -> aliases.add("The Familiar of Zero")
            norm == "dan da dan" -> aliases.add("Dandadan")
            norm == "dandadan" -> aliases.add("Dan Da Dan")
        }
        if (norm.contains("haikyuu")) aliases.add(query.replace(Regex("""haikyuu""", RegexOption.IGNORE_CASE), "Haikyu"))
        if (norm.startsWith("code geass ") && norm != "code geass") aliases.add("Code Geass")
        // Year-suffixed AniList titles like "Hunter × Hunter (2011)" often get 0 hits from WordPress if year isn't in title
        val noYear = query.replace(Regex("""\s*\(\s*(?:19|20)\d{2}\s*\)\s*$"""), "").trim()
        if (noYear.isNotBlank() && !noYear.equals(query, ignoreCase = true)) {
            aliases.add(noYear)
        }
        return aliases.distinct().filter { !it.equals(query, ignoreCase = true) }
    }

    private fun resolveForQuery(query: String, minScore: Int, attachSeason: Int?): String? {
        val results = search(query)
        if (results.isEmpty()) return null

        val bestScore = results.maxOf { scoreTitle(query, it.title) }
        if (bestScore < minScore) return null

        if (attachSeason == null) {
            val group = tiedTvGroup(query, results)
            if (group.size >= 2) {
                val composite = "multi::" + group.take(8).joinToString("|") { it.slug }
                Log.w(TAG, "findSlug('$query') -> $composite (${group.size} tied series: " + group.take(8).joinToString(" | ") { it.title } + ")")
                return composite
            }
        }

        val pick = pickSeriesDetailed(query, results) { slug -> countEpisodes(slug) }
        val chosen = applyPickMemo("${query.trim().lowercase()}#${attachSeason ?: 0}", pick, results) ?: return null
        val slug = chosen.slug
        if (attachSeason == null) {
            Log.w(TAG, "findSlug('$query') -> $slug '${chosen.title}' (complete=${pick.complete}) from ${results.size} results")
            return slug
        }
        val alreadySeasonScoped = Regex("""(?:season-?|s)$attachSeason\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(slug) ||
            Regex("""\bSeason\s+$attachSeason\b""", RegexOption.IGNORE_CASE).containsMatchIn(chosen.title)
        val scopedSlug = if (alreadySeasonScoped) slug else "$slug#s=$attachSeason"
        Log.w(TAG, "findSlug('$query', s=$attachSeason) -> $scopedSlug '${chosen.title}'")
        return scopedSlug
    }

    fun findSlug(title: String): String? {
        if (title.isBlank()) return null
        val hint = extractSeasonHint(title)

        // When the query carries an explicit season/sequel marker (e.g. "Fairy Tail (2014)",
        // "My Hero Academia Season 2"), only short-circuit on full title if the site has a
        // dedicated page for that exact season (>= 95); otherwise resolve base series + #s=N.
        val exactMin = if (hint != null) 95 else 75
        resolveForQuery(title, minScore = exactMin, attachSeason = null)?.let { return it }

        if (hint != null) {
            resolveForQuery(hint.baseQuery, minScore = 75, attachSeason = hint.season)?.let { return it }
            for (alias in expandQueryAliases(hint.baseQuery)) {
                resolveForQuery(alias, minScore = 75, attachSeason = hint.season)?.let { return it }
            }
        } else {
            for (alias in expandQueryAliases(title)) {
                resolveForQuery(alias, minScore = 75, attachSeason = null)?.let { return it }
            }
        }

        return resolveForQuery(title, minScore = 60, attachSeason = null)
    }

    private val liveActionMarker = Regex(
        """live[\s-]?action|netflix""",
        RegexOption.IGNORE_CASE
    )

    private fun looksLiveAction(query: String, r: AnimeRevivalSearchResult): Boolean {
        if (liveActionMarker.containsMatchIn(query)) return false // the user asked for it explicitly
        return liveActionMarker.containsMatchIn(r.title) || liveActionMarker.containsMatchIn(r.slug)
    }

    /**
     * Picks the series for [query] among the site's search results. The app only sends a title, and the site
     * can hold several series with the same name (the anime AND the live-action show both called "One Piece"):
     *  1. best title score wins (as before);
     *  2. entries explicitly marked live-action / Netflix / a year are dropped when others exist;
     *  3. among exact ties the longer series wins (an anime runs far longer than one live-action season);
     *  4. then a "Tagalog" title/slug, then the order the site returned.
     */
    /** TV series sharing the best title score (live-action/year-marked ones removed when others exist). */
    fun tiedTvGroup(query: String, results: List<AnimeRevivalSearchResult>): List<AnimeRevivalSearchResult> {
        if (results.isEmpty()) return emptyList()
        val scored = results.map { it to scoreTitle(query, it.title) }
        val best = scored.maxOf { it.second }
        if (best < 60) return emptyList()
        var pool = scored.filter { it.second == best }.map { it.first }
        val nonLive = pool.filter { !looksLiveAction(query, it) }
        if (nonLive.isNotEmpty()) pool = nonLive
        return pool.filter { it.slug.startsWith("tvshows::") }
    }

    class SeriesPick(val series: AnimeRevivalSearchResult?, val complete: Boolean)

    fun pickSeries(
        query: String,
        results: List<AnimeRevivalSearchResult>,
        episodeCount: (String) -> Int
    ): AnimeRevivalSearchResult? = pickSeriesDetailed(query, results, episodeCount).series

    /** [SeriesPick.complete] is false when a tie was decided with missing episode counts (flaky network). */
    fun pickSeriesDetailed(
        query: String,
        results: List<AnimeRevivalSearchResult>,
        episodeCount: (String) -> Int
    ): SeriesPick {
        if (results.isEmpty()) return SeriesPick(null, true)
        val scored = results.map { it to scoreTitle(query, it.title) }
        val best = scored.maxOf { it.second }
        if (best < 60) return SeriesPick(results.first(), true)

        var pool = scored.filter { it.second == best }.map { it.first }
        val nonLive = pool.filter { !looksLiveAction(query, it) }
        if (nonLive.isNotEmpty()) pool = nonLive
        if (pool.size == 1) return SeriesPick(pool[0], true)

        val counts = HashMap<String, Int>()
        for (c in pool.take(4)) counts[c.slug] = try { episodeCount(c.slug) } catch (_: Exception) { 0 }
        val complete = pool.take(4).all { (counts[it.slug] ?: 0) > 0 }
        Log.w(TAG, "pickSeries('$query'): tie among " + pool.take(4).joinToString(" | ") { "${it.slug}=${counts[it.slug]} eps" } + " complete=$complete")

        val chosen = pool.withIndex().sortedWith(
            compareByDescending<IndexedValue<AnimeRevivalSearchResult>> { counts[it.value.slug] ?: 0 }
                .thenByDescending {
                    it.value.title.contains("tagalog", true) || it.value.slug.contains("tagalog", true)
                }
                .thenBy { it.index }
        ).first().value
        return SeriesPick(chosen, complete)
    }

    /** Last pick that was made with complete information, per query – so a flaky network can't flip the series. */
    private val pickMemo = ConcurrentHashMap<String, String>()

    fun applyPickMemo(key: String, pick: SeriesPick, results: List<AnimeRevivalSearchResult>): AnimeRevivalSearchResult? {
        val chosen = pick.series ?: return null
        if (pick.complete) {
            pickMemo[key] = chosen.slug
            return chosen
        }
        val remembered = pickMemo[key]?.let { slug -> results.firstOrNull { it.slug == slug } }
        return remembered ?: chosen
    }

    private fun countEpisodes(slugCompound: String): Int {
        if (slugCompound.startsWith("movies::")) return 1
        val cleanSlug = slugCompound.substringBefore("#")
        return cached("epcount::$cleanSlug", 10 * 60_000L, { n: Int -> n > 0 }) {
            getEpisodes(cleanSlug).size
        }
    }

    // ── Episode List ───────────────────────────────────────────
    fun getEpisodes(slugParam: String): List<AnimeRevivalEpisode> {
        if (slugParam.isBlank()) return emptyList()
        if (slugParam.startsWith("multi::")) return mergedEpisodes(slugParam.removePrefix("multi::"))
        var loaded = false
        val list = cached("eps::$slugParam", 5 * 60_000L, { r: List<AnimeRevivalEpisode> -> r.isNotEmpty() }) {
            loaded = true
            getEpisodesUncached(slugParam)
        }
        if (!loaded) Log.w(TAG, "(cached) " + (episodeSummary[slugParam.substringAfter("::")] ?: "getEpisodes($slugParam): ${list.size} episodes"))
        return list
    }

    private val episodeSummary = ConcurrentHashMap<String, String>()

    /** Series whose slugs carry the site's absolute episode numbers (one-piece-579 ... one-piece-616). */
    private val absoluteSeries: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * If every episode slug ends in its own number and those numbers form ONE contiguous run, that run is the
     * site's absolute numbering – use it instead of the per-season label ("16 - 5" -> 579+4). Returns null when
     * the slugs don't look like that (e.g. "...-3x1" season-episode slugs), leaving numbering untouched.
     */
    fun absoluteNumbering(episodes: List<AnimeRevivalEpisode>): List<AnimeRevivalEpisode>? {
        if (episodes.size < 5) return null
        val nums = episodes.map { e ->
            val slug = e.id.removePrefix("ep::").substringBefore("|")
            if (Regex("""\d+x\d+$""").containsMatchIn(slug)) return null
            Regex("""-(\d+)$""").find(slug)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        }
        if (nums.toSet().size != nums.size) return null
        if (nums.max() - nums.min() + 1 != nums.size.toDouble()) return null
        return episodes.mapIndexed { i, e -> e.copy(num = nums[i]) }
    }

    /** Merges series lists that all use absolute numbering; otherwise falls back to the biggest single series. */
    fun mergeLoaded(
        loaded: List<Pair<String, List<AnimeRevivalEpisode>>>,
        isAbsolute: (String) -> Boolean
    ): Pair<List<AnimeRevivalEpisode>, Boolean> {
        val nonEmpty = loaded.filter { it.second.isNotEmpty() }
        if (nonEmpty.isEmpty()) return emptyList<AnimeRevivalEpisode>() to false
        if (nonEmpty.all { isAbsolute(it.first) }) {
            val merged = nonEmpty.flatMap { it.second }.distinctBy { it.num }.sortedBy { it.num }
            return merged to true
        }
        return nonEmpty.maxByOrNull { it.second.size }!!.second to false
    }

    private val mergeFallbackMemo = ConcurrentHashMap<String, String>()

    private fun mergedEpisodes(joined: String): List<AnimeRevivalEpisode> {
        val slugs = joined.split("|").filter { it.isNotBlank() }
        val loaded = slugs.map { it to getEpisodes(it) }
        val (list, merged) = mergeLoaded(loaded) { absoluteSeries.contains(it.substringAfter("::").substringBefore("#")) }
        if (merged) {
            Log.w(TAG, "mergedEpisodes: ${loaded.size} series -> ${list.size} episodes (absolute numbering ${list.firstOrNull()?.num?.toInt()}..${list.lastOrNull()?.num?.toInt()}); " +
                loaded.joinToString(" | ") { "${it.first.substringAfter("::")}=${it.second.size}" })
            return list
        }
        val key = joined
        val complete = loaded.all { it.second.isNotEmpty() }
        val chosenSlug = if (complete) {
            loaded.maxByOrNull { it.second.size }!!.first.also { mergeFallbackMemo[key] = it }
        } else {
            mergeFallbackMemo[key] ?: loaded.maxByOrNull { it.second.size }?.first
        }
        Log.w(TAG, "mergedEpisodes: numbering is not absolute -> using $chosenSlug only (complete=$complete)")
        return loaded.firstOrNull { it.first == chosenSlug }?.second ?: list
    }

    /** One episode per number: prefers the lowest non-empty season (e.g. Season 1 before Season 2). */
    fun chooseEpisodes(episodes: List<AnimeRevivalEpisode>, seasonById: Map<String, Int>): List<AnimeRevivalEpisode> {
        if (episodes.isEmpty()) return emptyList()
        val lowestSeason = episodes.minOf { seasonById[it.id] ?: 1 }
        return episodes
            .sortedWith(compareBy<AnimeRevivalEpisode>(
                { if ((seasonById[it.id] ?: 1) == lowestSeason) 0 else 1 },
                { seasonById[it.id] ?: 1 },
                { it.num }
            ))
            .distinctBy { it.num }
            .sortedBy { it.num }
    }

    internal data class RawEpisodeRow(
        val season: Int,
        val epSlug: String,
        val numText: String,
        val visibleText: String,
        val commentTitle: String?,
        val order: Int
    )

    private val cumulativeSeriesKeywords = listOf(
        "dragon-ball-z",
        "fairy-tail",
        "ghost-fighter",
        "yu-yu-hakusho",
        "gintama",
        "naruto-shippuden",
        "cardcaptor-sakura",
        "yakitate-japan",
        "hunter-x-hunter",
        "samurai-x",
        "rurouni-kenshin",
        "avatar-the-last-airbender",
        "the-loud-house"
    )

    internal fun isCumulativeSeries(rawSlug: String): Boolean {
        val lower = rawSlug.lowercase()
        return cumulativeSeriesKeywords.any { lower.contains(it) }
    }

    private fun slugShowPrefix(epSlug: String): String {
        return epSlug.lowercase()
            .replace(Regex("""-(?:\d*x\d*(?:-\d+)?|ep-?\d+(?:-\d+)?|\d+)$"""), "")
            .trim('-')
    }

    private val htmlCommentRegex = Regex("""<!--([\s\S]*?)-->""")
    private val slugSeasonEpRegex = Regex("""-(\d+)x(\d+)(?:-\d+)?$""", RegexOption.IGNORE_CASE)
    private val dupSuffixSlugRegex = Regex("""\d+x\d+-\d+$""", RegexOption.IGNORE_CASE)

    /**
     * Extracts `(numerando, title)` metadata from commented-out `<!--li>...` blocks inside `#seasons .se-c`
     * without resurrecting disabled links as active episodes.
     */
    private fun extractCommentedMeta(blockHtml: String): Map<String, Pair<String, String>> {
        val meta = HashMap<String, Pair<String, String>>()
        for (m in htmlCommentRegex.findAll(blockHtml)) {
            val inner = m.groupValues[1]
            if (!inner.contains("/episodes/", ignoreCase = true)) continue
            var fixed = inner.trim()
            if (fixed.startsWith("li>", ignoreCase = true) || fixed.startsWith("li ", ignoreCase = true)) {
                fixed = "<$fixed"
            }
            if (fixed.endsWith("</li", ignoreCase = true)) {
                fixed = "$fixed>"
            }
            val frag = Jsoup.parseBodyFragment(fixed)
            for (anchor in frag.select("a[href*='/episodes/']")) {
                val epSlug = anchor.attr("href").trimEnd('/').substringAfterLast('/')
                if (epSlug.isBlank()) continue
                val parentLi = anchor.parents().firstOrNull { it.tagName() == "li" }
                val numText = parentLi?.selectFirst(".numerando")?.text()?.trim().orEmpty()
                val titleText = anchor.text().trim()
                if (!meta.containsKey(epSlug)) {
                    meta[epSlug] = numText to titleText
                }
            }
        }
        return meta
    }

    private fun getEpisodesUncached(slugParam: String): List<AnimeRevivalEpisode> {
        val requestedSeason = Regex("""#s=(\d+)""").find(slugParam)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val baseParam = slugParam.substringBefore("#")

        val type: String
        val rawSlug: String
        if (baseParam.contains("::")) {
            val parts = baseParam.split("::")
            type = parts[0]
            rawSlug = parts[1]
        } else {
            type = if (baseParam.contains("movie")) "movies" else "tvshows"
            rawSlug = baseParam
        }

        if (type == "movies") {
            return listOf(
                AnimeRevivalEpisode(
                    num = 1.0,
                    id = "movie::$rawSlug",
                    title = "Full Movie (Tagalog Dub)"
                )
            )
        }

        val rows = mutableListOf<RawEpisodeRow>()
        val url = "$baseUrl/tvshows/$rawSlug/"
        try {
            val html = httpGet(url, referer = "$baseUrl/")
            if (html.isNotBlank()) {
                val doc = Jsoup.parse(html)
                val seasonBlocks = doc.select("#seasons .se-c")
                if (seasonBlocks.isNotEmpty()) {
                    for ((blkIndex, blk) in seasonBlocks.withIndex()) {
                        val seasonNum = blk.selectFirst(".se-t")?.text()?.trim()?.toIntOrNull() ?: (blkIndex + 1)
                        val commentMeta = extractCommentedMeta(blk.html())
                        val anchors = blk.select(".se-a a[href*='/episodes/'], ul.episodios a[href*='/episodes/'], a[href*='/episodes/']")
                        val seenInBlock = HashSet<String>()
                        for (a in anchors) {
                            if (a.parents().any { it.id() == "sidebar" || it.hasClass("sidebar") || it.tagName() == "aside" }) continue
                            val href = a.attr("href").trimEnd('/')
                            val epSlug = href.substringAfterLast('/')
                            if (epSlug.isBlank() || !seenInBlock.add(epSlug)) continue

                            val parentLi = a.parents().firstOrNull { it.tagName() == "li" }
                            val liNum = parentLi?.selectFirst(".numerando")?.text()?.trim().orEmpty()
                            val liTitle = parentLi?.selectFirst(".episodiotitle a")?.text()?.trim().orEmpty()
                            val meta = commentMeta[epSlug]
                            val numText = liNum.ifBlank { meta?.first.orEmpty() }
                            val commentTitle = liTitle.ifBlank { meta?.second.orEmpty() }.takeIf { it.isNotBlank() }

                            rows.add(
                                RawEpisodeRow(
                                    season = seasonNum,
                                    epSlug = epSlug,
                                    numText = numText,
                                    visibleText = a.text().trim(),
                                    commentTitle = commentTitle,
                                    order = rows.size
                                )
                            )
                        }
                    }
                } else {
                    // Fallback for shows without #seasons: scope strictly to main content, never sidebar widgets.
                    val mainArea = (doc.selectFirst("#single, .sbox, .content, main") ?: doc.body())?.clone()
                    if (mainArea != null) {
                        mainArea.select("#sidebar, .sidebar, aside, .widget").remove()
                        val epElements = mainArea.select(".episodiotitle, li.mark-1, li[class*='mark-']")
                        val seen = HashSet<String>()
                        if (epElements.isNotEmpty()) {
                            for (el in epElements) {
                                val anchor = if (el.tagName() == "a") el else el.selectFirst("a[href*='/episodes/']") ?: el.selectFirst("a") ?: continue
                                val href = anchor.attr("href").trimEnd('/')
                                if (!href.contains("/episodes/")) continue
                                val epSlug = href.substringAfterLast('/')
                                if (epSlug.isBlank() || !seen.add(epSlug)) continue

                                val parentLi = el.parents().firstOrNull { it.tagName() == "li" } ?: el
                                val numText = parentLi.selectFirst(".numerando")?.text()?.trim().orEmpty()
                                val titleText = anchor.text().trim().ifBlank { parentLi.selectFirst(".episodiotitle")?.text()?.trim().orEmpty() }
                                val seasonNum = Regex("""(\d+)\s*-\s*\d+""").find(numText)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                                rows.add(RawEpisodeRow(seasonNum, epSlug, numText, titleText, titleText.takeIf { it.isNotBlank() }, rows.size))
                            }
                        } else {
                            for (a in mainArea.select("a[href*='/episodes/']")) {
                                val epSlug = a.attr("href").trimEnd('/').substringAfterLast('/')
                                if (epSlug.isBlank() || !seen.add(epSlug)) continue
                                val seasonNum = slugSeasonEpRegex.find(epSlug)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                                rows.add(RawEpisodeRow(seasonNum, epSlug, "", a.text().trim(), null, rows.size))
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getEpisodes error on $url: ${e.message}")
        }

        // If no episodes found and no explicit season requested, check if it exists as a movie.
        if (rows.isEmpty() && requestedSeason == null) {
            try {
                val movieHtml = httpGet("$baseUrl/movies/$rawSlug/", referer = "$baseUrl/")
                if (movieHtml.isNotBlank() && !movieHtml.contains("404")) {
                    return listOf(
                        AnimeRevivalEpisode(
                            num = 1.0,
                            id = "movie::$rawSlug",
                            title = "Full Movie (Tagalog Dub)"
                        )
                    )
                }
            } catch (_: Exception) {}
        }

        val unique = buildSeasonedEpisodes(rawSlug, rows, requestedSeason)
        val summary = "getEpisodes($rawSlug${requestedSeason?.let { "#s=$it" } ?: ""}): raw=${rows.size} out=${unique.size} " +
            "first=" + unique.take(3).joinToString(",") { "${it.num}:'${it.title.take(28)}':${it.id}" } +
            " last=" + unique.takeLast(2).joinToString(",") { "${it.num}:'${it.title.take(28)}':${it.id}" }
        episodeSummary[rawSlug] = summary
        Log.w(TAG, summary)
        return unique
    }

    internal fun buildSeasonedEpisodes(
        rawSlug: String,
        rawRows: List<RawEpisodeRow>,
        requestedSeason: Int?
    ): List<AnimeRevivalEpisode> {
        if (rawRows.isEmpty()) return emptyList()

        // 1. Filter isolated cross-anime outliers planted in #seasons (e.g. major-4x1 inside DBZ).
        val prefixCounts = rawRows.groupingBy { slugShowPrefix(it.epSlug) }.eachCount()
        val rawSeasonSizes = rawRows.groupingBy { it.season }.eachCount()
        val topPrefixCount = prefixCounts.values.maxOrNull() ?: 0
        val showFiltered = if (rawRows.size >= 6 && topPrefixCount >= 4) {
            rawRows.filter { row ->
                val pc = prefixCounts[slugShowPrefix(row.epSlug)] ?: 0
                val ss = rawSeasonSizes[row.season] ?: 1
                !(pc <= 2 && pc * 5 < ss)
            }
        } else {
            rawRows
        }

        // 2. Build episodes per season, filtering isolated out-of-season pastes and merging duplicate slugs.
        val groupedBySeason = showFiltered.groupBy { it.season }
        val seasonEpisodes = LinkedHashMap<Int, List<AnimeRevivalEpisode>>()
        val seasonById = HashMap<String, Int>()
        val allEpisodes = mutableListOf<AnimeRevivalEpisode>()

        for ((seasonNum, list) in groupedBySeason) {
            val matchCount = list.count {
                slugSeasonEpRegex.find(it.epSlug)?.groupValues?.get(1)?.toIntOrNull() == seasonNum
            }
            val enforceSlugSeason = list.size >= 3 && matchCount * 10 >= list.size * 6
            val seasonClean = if (enforceSlugSeason) {
                list.filter { row ->
                    val s = slugSeasonEpRegex.find(row.epSlug)?.groupValues?.get(1)?.toIntOrNull()
                    s == null || s == seasonNum
                }
            } else {
                list
            }

            var prevNum = 0
            val numbered = seasonClean.mapIndexed { idx, row ->
                val epNum = resolveSeasonEpNumber(row, idx + 1, prevNum)
                prevNum = epNum
                epNum to row
            }

            val mergedForSeason = numbered.groupBy { it.first }
                .entries
                .sortedBy { it.key }
                .map { (epNum, pairs) ->
                    val sortedRows = pairs.map { it.second }.sortedWith(
                        compareBy<RawEpisodeRow>(
                            { if (dupSuffixSlugRegex.containsMatchIn(it.epSlug)) 1 else 0 },
                            { it.epSlug.length },
                            { it.order }
                        )
                    )
                    val primary = sortedRows.first()
                    val combinedId = "ep::" + sortedRows.map { it.epSlug }.distinct().joinToString("|")
                    val epTitle = sortedRows.firstNotNullOfOrNull { it.commentTitle }
                        ?: primary.visibleText.takeIf { it.isNotBlank() && !it.all(Char::isDigit) }
                        ?: "Episode $epNum"
                    seasonById[combinedId] = seasonNum
                    val ep = AnimeRevivalEpisode(num = epNum.toDouble(), id = combinedId, title = epTitle)
                    allEpisodes.add(ep)
                    ep
                }

            if (mergedForSeason.isNotEmpty()) {
                seasonEpisodes[seasonNum] = mergedForSeason
            }
        }

        if (seasonEpisodes.isEmpty()) return emptyList()

        // 3. Explicit season requested (#s=N): return only that season.
        if (requestedSeason != null) {
            return seasonEpisodes[requestedSeason].orEmpty().sortedBy { it.num }
        }

        // 4. Single-season page: check absoluteNumbering (used for One Piece arc merging).
        if (seasonEpisodes.size == 1) {
            val single = seasonEpisodes.values.first()
            val absolute = absoluteNumbering(single)
            return if (absolute != null) {
                absoluteSeries.add(rawSlug)
                absolute
            } else {
                absoluteSeries.remove(rawSlug)
                single
            }
        }

        absoluteSeries.remove(rawSlug)

        // 5. Multi-season cumulative series (e.g. DBZ, Fairy Tail S1..S4, Gintama, Ghost Fighter, HxH).
        if (isCumulativeSeries(rawSlug)) {
            val keys = seasonEpisodes.keys.sorted().let { sorted ->
                if (rawSlug.contains("fairy-tail", ignoreCase = true) &&
                    !rawSlug.contains("2014") &&
                    sorted.any { it <= 4 }
                ) {
                    sorted.filter { it <= 4 }
                } else {
                    sorted
                }
            }
            var offset = 0
            val cumulative = mutableListOf<AnimeRevivalEpisode>()
            for (s in keys) {
                val eps = seasonEpisodes[s].orEmpty().sortedBy { it.num }
                if (eps.isEmpty()) continue
                val minNum = eps.minOf { it.num.toInt() }
                val shifted = if (minNum <= offset) eps.map { it.copy(num = it.num + offset) } else eps
                offset = maxOf(offset, shifted.maxOf { it.num.toInt() })
                cumulative.addAll(shifted)
            }
            return cumulative.distinctBy { it.num }.sortedBy { it.num }
        }

        // 6. Split-season series without #s=N: return lowest non-empty season only (do not mix S2 onto S1).
        val lowestSeason = seasonEpisodes.keys.min()
        return seasonEpisodes[lowestSeason].orEmpty().sortedBy { it.num }
    }

    private fun resolveSeasonEpNumber(row: RawEpisodeRow, fallbackIndex: Int, prevEpNum: Int): Int {
        val visibleDigits = row.visibleText.trim().takeIf { it.isNotEmpty() && it.length <= 4 && it.all(Char::isDigit) }
            ?.toIntOrNull()
        if (visibleDigits != null) {
            // Correct copy-paste button typo (e.g. One Piece 16x605 labeled "604" right after 16x604)
            if (visibleDigits == prevEpNum && prevEpNum > 0) {
                val slugTailNum = Regex("""(?:\d+x|-ep-?)(\d+)(?:-\d+)?$""", RegexOption.IGNORE_CASE)
                    .find(row.epSlug)?.groupValues?.get(1)?.toIntOrNull()
                if (slugTailNum == prevEpNum + 1) return slugTailNum
            }
            return visibleDigits
        }

        return parseEpisodeNumber(
            row.numText,
            row.epSlug,
            row.commentTitle ?: row.visibleText,
            fallbackIndex
        ).toInt()
    }

    private fun parseEpisodeNumber(numText: String, slug: String, title: String, fallbackIndex: Int): Double {
        val epRegex = Regex("""EP\s*(\d+)""", RegexOption.IGNORE_CASE)
        epRegex.find(numText)?.let {
            return it.groupValues[1].toDoubleOrNull() ?: fallbackIndex.toDouble()
        }

        val seasonEpRegex = Regex("""\d+\s*-\s*(\d+)""")
        seasonEpRegex.find(numText)?.let {
            return it.groupValues[1].toDoubleOrNull() ?: fallbackIndex.toDouble()
        }

        val slugRegex = Regex("""(?:x|-ep-?)(\d+)(?:-\d+)?$""", RegexOption.IGNORE_CASE)
        slugRegex.find(slug)?.let {
            return it.groupValues[1].toDoubleOrNull() ?: fallbackIndex.toDouble()
        }

        val titleRegex = Regex("""(?:Episode|Ep\.?)\s*(\d+)""", RegexOption.IGNORE_CASE)
        titleRegex.find(title)?.let {
            return it.groupValues[1].toDoubleOrNull() ?: fallbackIndex.toDouble()
        }

        return fallbackIndex.toDouble()
    }

    // ── Server List ────────────────────────────────────────────
    fun getServers(episodeId: String): List<AnimeRevivalServer> {
        var loaded = false
        val list = cached("srv::$episodeId", 2 * 60_000L, { r: List<AnimeRevivalServer> -> r.isNotEmpty() }) {
            loaded = true
            getServersUncached(episodeId)
        }
        if (!loaded) Log.w(TAG, "(cached) getServers($episodeId) -> ${list.size} servers")
        return list
    }

    private fun getServersUncached(episodeId: String): List<AnimeRevivalServer> {
        val targetUrls = when {
            episodeId.startsWith("movie::") -> listOf("$baseUrl/movies/${episodeId.removePrefix("movie::")}/")
            episodeId.startsWith("tv::") -> listOf("$baseUrl/tvshows/${episodeId.removePrefix("tv::")}/")
            episodeId.startsWith("ep::") -> episodeId.removePrefix("ep::")
                .split("|")
                .filter { it.isNotBlank() }
                .take(2)
                .map { "$baseUrl/episodes/$it/" }
            episodeId.startsWith("http") -> listOf(episodeId)
            episodeId.startsWith("//") -> listOf("https:$episodeId")
            else -> listOf("$baseUrl/episodes/$episodeId/")
        }

        val servers = mutableListOf<AnimeRevivalServer>()
        for (targetUrl in targetUrls) {
            try {
                val html = httpGet(targetUrl, referer = "$baseUrl/")
                if (html.isBlank()) continue
                collectServersFromHtml(html, servers)
            } catch (e: Exception) {
                Log.w(TAG, "getServers error on $targetUrl: ${e.message}")
            }
        }

        val unique = servers.distinctBy { it.sourceId }
        Log.w(TAG, "getServers($episodeId) -> ${unique.size} servers: " + unique.joinToString(" | ") { it.sourceId.take(48) })
        return unique
    }

    private fun collectServersFromHtml(html: String, servers: MutableList<AnimeRevivalServer>) {
        val doc = Jsoup.parse(html)

        // 1. Scan iframes
        for (ifr in doc.select("iframe[src]")) {
            val src = ifr.attr("src").trim()
            if (src.isBlank()) continue
            addServerFromSource(servers, src)
        }

        // 2. Scan HTML5 <video> and <source> tags (Video.js, etc.)
        for (v in doc.select("source[src], video[src]")) {
            val src = v.attr("src").trim()
            if (src.isBlank()) continue
            addServerFromSource(servers, src)
        }

        // 3. Scan media links case-insensitively (covers .MP4, ok.ru, playhydrax, drive.google, /player/p.php)
        for (a in doc.select("a[href]")) {
            val href = a.attr("href").trim()
            if (href.isBlank()) continue
            val lower = href.lowercase()
            val isMediaLink = lower.contains(".mp4") ||
                lower.contains(".m3u8") ||
                lower.contains("archive.org") ||
                lower.contains("abysscdn.com") ||
                lower.contains("playhydrax.com") ||
                lower.contains("blogger.com") ||
                lower.contains("ok.ru/video") ||
                lower.contains("odnoklassniki.ru/video") ||
                lower.contains("drive.google.com") ||
                lower.contains("drive.usercontent.google.com") ||
                lower.contains("/player/p.php")
            if (isMediaLink) {
                addServerFromSource(servers, href)
            }
        }

        // 4. Fallback regex for direct MP4 / M3U8 URLs in scripts
        val mp4Regex = Regex("""https?://[^\s"'<>]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE)
        for (m in mp4Regex.findAll(html)) {
            val url = m.value.trim()
            if (!servers.any { it.sourceId.contains(url) }) {
                addServerFromSource(servers, url)
            }
        }
    }

    private fun addServerFromSource(servers: MutableList<AnimeRevivalServer>, rawSrc: String, depth: Int = 0) {
        if (depth > 2) return
        val src = normalizeProtocol(rawSrc)
        val lower = src.lowercase()
        if (src.isBlank() ||
            lower.contains("youtube.com") ||
            lower.contains("youtu.be") ||
            lower.contains("googletagmanager") ||
            lower.contains("mediafire.com") ||
            lower.contains("openload")
        ) return

        when {
            // Unwrap AnimeRevival internal redirect player before archive.org/direct matching
            lower.contains("/player/p.php") -> {
                val inner = UriQueryParser.getQueryParam(src, "v")
                if (inner.isNotBlank() && (inner.startsWith("http") || inner.startsWith("//"))) {
                    addServerFromSource(servers, inner, depth + 1)
                } else if (src.startsWith("http")) {
                    servers.add(
                        AnimeRevivalServer(
                            name = "AnimeRevival Player (Tagalog Dub)",
                            sourceId = "pphp::$src",
                            type = "dub"
                        )
                    )
                }
            }

            lower.contains("abysscdn.com") || lower.contains("playhydrax.com") -> {
                val v = UriQueryParser.getQueryParam(src, "v")
                if (v.isNotBlank()) {
                    val host = try {
                        URI(src).host?.lowercase()?.takeIf { it.isNotBlank() }
                    } catch (_: Exception) {
                        null
                    } ?: "abysscdn.com"
                    val hostSuffix = if (host == "abysscdn.com" || host == "www.abysscdn.com") "" else "::$host"
                    servers.add(
                        AnimeRevivalServer(
                            name = "Abyss - 2160p (Tagalog Dub)",
                            sourceId = "abyss::$v::2160$hostSuffix",
                            type = "dub"
                        )
                    )
                    servers.add(
                        AnimeRevivalServer(
                            name = "Abyss - 1440p (Tagalog Dub)",
                            sourceId = "abyss::$v::1440$hostSuffix",
                            type = "dub"
                        )
                    )
                    servers.add(
                        AnimeRevivalServer(
                            name = "Abyss - 1080p (Tagalog Dub)",
                            sourceId = "abyss::$v::1080$hostSuffix",
                            type = "dub"
                        )
                    )
                    servers.add(
                        AnimeRevivalServer(
                            name = "Abyss - 720p (Tagalog Dub)",
                            sourceId = "abyss::$v::720$hostSuffix",
                            type = "dub"
                        )
                    )
                    servers.add(
                        AnimeRevivalServer(
                            name = "Abyss - 360p (Tagalog Dub)",
                            sourceId = "abyss::$v::360$hostSuffix",
                            type = "dub"
                        )
                    )
                }
            }

            lower.contains("ok.ru/video") || lower.contains("odnoklassniki.ru/video") -> {
                servers.add(
                    AnimeRevivalServer(
                        name = "OK.ru (Tagalog Dub)",
                        sourceId = "okru::$src",
                        type = "dub"
                    )
                )
            }

            lower.contains("archive.org") -> {
                servers.add(
                    AnimeRevivalServer(
                        name = "Archive.org (Tagalog Dub)",
                        sourceId = "archive::$src",
                        type = "dub"
                    )
                )
            }

            lower.contains("blogger.com") -> {
                val token = UriQueryParser.getQueryParam(src, "token")
                val sid = if (token.isNotBlank()) token else src
                servers.add(
                    AnimeRevivalServer(
                        name = "Blogger (Tagalog Dub)",
                        sourceId = "blogger::$sid",
                        type = "dub"
                    )
                )
            }

            lower.contains("drive.google.com") || lower.contains("drive.usercontent.google.com") -> {
                servers.add(
                    AnimeRevivalServer(
                        name = "Google Drive (Tagalog Dub)",
                        sourceId = "gdrive::$src",
                        type = "dub"
                    )
                )
            }

            lower.endsWith(".mp4") || lower.contains(".mp4?") -> {
                servers.add(
                    AnimeRevivalServer(
                        name = "Direct MP4 (Tagalog Dub)",
                        sourceId = "direct::$src",
                        type = "dub"
                    )
                )
            }

            lower.endsWith(".m3u8") || lower.contains(".m3u8?") -> {
                servers.add(
                    AnimeRevivalServer(
                        name = "Direct HLS (Tagalog Dub)",
                        sourceId = "direct::$src",
                        type = "dub"
                    )
                )
            }

            src.startsWith("http") -> {
                servers.add(
                    AnimeRevivalServer(
                        name = "Stream Source (Tagalog Dub)",
                        sourceId = "embed::$src",
                        type = "dub"
                    )
                )
            }
        }
    }

    // ── Stream Extraction ──────────────────────────────────────
    fun getStream(sourceId: String): AnimeRevivalStream? = resolveStreamInternal(sourceId, depth = 0)

    private fun resolveStreamInternal(sourceId: String, depth: Int): AnimeRevivalStream? {
        if (sourceId.isBlank() || depth > 2) return null

        return try {
            when {
                sourceId.startsWith("abyss::") -> {
                    val parts = sourceId.split("::")
                    val v = parts.getOrNull(1) ?: return null
                    val desiredQuality = parts.getOrNull(2) // "1080", "720", "360"
                    val host = parts.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "abysscdn.com"

                    val embedUrl = "https://$host/?v=$v"
                    val (file, resolvedLabel) = resolveAbyssFileWithLabel(v, desiredQuality, host) ?: run {
                        Log.w(TAG, "Abyss: no playable source for $v ($host)")
                        return null
                    }

                    // Abyss/PlayHydrax never serve one plain MP4; local proxy rebuilds seekable MP4 from chunks/parts.
                    val localUrl = StreamProxy.registerFile(file) ?: run {
                        Log.w(TAG, "Abyss: local proxy unavailable")
                        return null
                    }

                    val label = resolvedLabel.ifBlank { desiredQuality?.let { "${it}p" } ?: "Auto" }
                    AnimeRevivalStream(
                        embedUrl = embedUrl,
                        streamUrl = localUrl,
                        referer = "https://$host/",
                        serverName = "Abyss - $label (Tagalog Dub)",
                        type = "mp4"
                    )
                }

                sourceId.startsWith("okru::") -> {
                    val embedUrl = normalizeProtocol(sourceId.removePrefix("okru::"))
                    val (upstream, streamType) = resolveOkRuUpstream(embedUrl) ?: run {
                        Log.w(TAG, "OK.ru: no playable source for $embedUrl")
                        return null
                    }
                    val localUrl = StreamProxy.register(upstream) { resolveOkRuUpstream(embedUrl)?.first }
                    AnimeRevivalStream(
                        embedUrl = embedUrl,
                        streamUrl = localUrl ?: upstream.url,
                        referer = "https://ok.ru/",
                        serverName = "OK.ru (Tagalog Dub)",
                        type = streamType
                    )
                }

                sourceId.startsWith("archive::") -> {
                    val url = normalizeProtocol(sourceId.removePrefix("archive::"))
                    var info = inspectFinalUrl(url, referer = "https://archive.org/")
                    // Archive.org storage nodes (iaXXXXXX.us.archive.org) are periodically retired;
                    // retry via archive.org/download/<item>/<file> if direct node times out or fails.
                    if (info == null || info.isError || info.isHtml) {
                        val fallback = archiveDownloadFallback(url)
                        if (fallback != null) {
                            info = inspectFinalUrl(fallback, referer = "https://archive.org/")
                        }
                    }
                    if (info == null || info.isError || info.isHtml) {
                        Log.w(TAG, "Archive.org unplayable (${info?.code}, ${info?.contentType}) for $url")
                        return null
                    }
                    AnimeRevivalStream(
                        embedUrl = url,
                        streamUrl = info.finalUrl,
                        referer = "https://archive.org/",
                        serverName = "Archive.org (Tagalog Dub)",
                        type = if (url.lowercase().contains(".m3u8") || info.contentType.contains("mpegurl")) "hls" else "mp4"
                    )
                }

                sourceId.startsWith("blogger::") -> {
                    val tokenOrUrl = sourceId.removePrefix("blogger::")
                    val upstream = resolveBloggerUpstream(tokenOrUrl)
                    if (upstream != null) {
                        val localUrl = StreamProxy.register(upstream) { resolveBloggerUpstream(tokenOrUrl) }
                        val embedUrl = if (tokenOrUrl.startsWith("http")) tokenOrUrl else "https://www.blogger.com/video.g?token=$tokenOrUrl"
                        AnimeRevivalStream(
                            embedUrl = embedUrl,
                            streamUrl = localUrl ?: upstream.url,
                            referer = BloggerExtractor.BLOGGER_REFERER,
                            serverName = "Blogger (Tagalog Dub)",
                            type = "mp4"
                        )
                    } else {
                        Log.w(TAG, "Blogger stream extraction failed for $tokenOrUrl")
                        null
                    }
                }

                sourceId.startsWith("gdrive::") -> {
                    val url = normalizeProtocol(sourceId.removePrefix("gdrive::"))
                    val upstream = GoogleDriveExtractor.resolveUpstream(url, httpClient, UA) ?: run {
                        Log.w(TAG, "Google Drive unavailable/quota exceeded for $url")
                        return null
                    }
                    val localUrl = StreamProxy.register(upstream) {
                        GoogleDriveExtractor.resolveUpstream(url, httpClient, UA)
                    }
                    AnimeRevivalStream(
                        embedUrl = url,
                        streamUrl = localUrl ?: upstream.url,
                        referer = "https://drive.google.com/",
                        serverName = "Google Drive (Tagalog Dub)",
                        type = "mp4"
                    )
                }

                sourceId.startsWith("direct::") -> {
                    val url = normalizeProtocol(sourceId.removePrefix("direct::"))
                    val info = inspectFinalUrl(url, referer = "$baseUrl/") ?: return null
                    if (info.isError || info.isHtml) {
                        Log.w(TAG, "Direct stream unplayable (${info.code}, ${info.contentType}) for $url")
                        return null
                    }
                    val isHls = url.lowercase().contains(".m3u8") || info.contentType.contains("mpegurl")
                    AnimeRevivalStream(
                        embedUrl = url,
                        streamUrl = info.finalUrl,
                        referer = "$baseUrl/",
                        serverName = "Direct Stream (Tagalog Dub)",
                        type = if (isHls) "hls" else "mp4"
                    )
                }

                sourceId.startsWith("pphp::") || sourceId.startsWith("embed::") -> {
                    val raw = sourceId.removePrefix("pphp::").removePrefix("embed::")
                    resolveEmbedHtmlStream(normalizeProtocol(raw), depth)
                }

                else -> {
                    if (sourceId.startsWith("http") || sourceId.startsWith("//")) {
                        resolveEmbedHtmlStream(normalizeProtocol(sourceId), depth)
                    } else {
                        null
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "getStream error for $sourceId: ${e.message}", e)
            null
        }
    }

    /**
     * Verifies an unknown embed URL: returns direct media if non-HTML, or extracts inner playable
     * `<source>` / `<video>` / known nested iframe streams; returns null for HTML placeholders
     * (`[ C O M I N G  S O O N ]`, `4funbox`, unsupported JS players) so ExoPlayer never hangs.
     */
    private fun resolveEmbedHtmlStream(url: String, depth: Int): AnimeRevivalStream? {
        if (depth >= 2) return null
        val info = inspectFinalUrl(url, referer = "$baseUrl/") ?: return null
        if (info.isError) return null

        if (!info.isHtml) {
            val isHls = info.finalUrl.lowercase().contains(".m3u8") || info.contentType.contains("mpegurl")
            return AnimeRevivalStream(
                embedUrl = url,
                streamUrl = info.finalUrl,
                referer = "$baseUrl/",
                serverName = "Web Player (Tagalog Dub)",
                type = if (isHls) "hls" else "mp4"
            )
        }

        val html = httpGet(info.finalUrl, referer = "$baseUrl/")
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, info.finalUrl)

        val innerServers = mutableListOf<AnimeRevivalServer>()
        for (v in doc.select("video[src], source[src]")) {
            val s = v.absUrl("src").ifBlank { v.attr("src").trim() }
            if (s.isNotBlank() && s != info.finalUrl) addServerFromSource(innerServers, s, depth + 1)
        }
        val inlineMedia = Regex("""https?://[^\s"'<>]+\.(?:mp4|m3u8)(?:\?[^\s"'<>]*)?""", RegexOption.IGNORE_CASE)
        for (m in inlineMedia.findAll(html)) {
            if (m.value != info.finalUrl) addServerFromSource(innerServers, m.value, depth + 1)
        }
        for (ifr in doc.select("iframe[src]")) {
            val s = ifr.absUrl("src").ifBlank { ifr.attr("src").trim() }
            if (s.isNotBlank() && s != info.finalUrl && s != url) {
                addServerFromSource(innerServers, s, depth + 1)
            }
        }

        for (candidate in innerServers.distinctBy { it.sourceId }) {
            val stream = resolveStreamInternal(candidate.sourceId, depth + 1)
            if (stream != null) return stream
        }
        Log.w(TAG, "Embed returned non-playable HTML without extractable media: $url")
        return null
    }

    // ── Upstream resolvers (Abyss / Blogger / OK.ru) ───────────
    private fun cdnHeaders(referer: String, origin: String): Map<String, String> = mapOf(
        "User-Agent" to UA,
        "Referer" to referer,
        "Origin" to origin,
        "Accept" to "*/*",
        "Accept-Language" to "en-US,en;q=0.9",
        "Accept-Encoding" to "identity" // never let OkHttp gzip a video: it breaks Content-Length / Range
    )

    private fun bloggerHeaders() = cdnHeaders("https://www.blogger.com/", "https://www.blogger.com")
    private fun abyssHeaders(host: String = "abysscdn.com") = cdnHeaders("https://$host/", "https://$host")

    /** Picks the first candidate whose first bytes really are a video container; otherwise best effort. */
    private fun pickWorking(urls: List<String>, headers: Map<String, String>, maxProbes: Int): Upstream? {
        if (urls.isEmpty()) return null
        var fallback: Upstream? = null
        for (url in urls.take(maxProbes)) {
            val up = Upstream(url, headers)
            if (fallback == null) fallback = up
            if (StreamProxy.probe(up).ok) return up
        }
        return fallback
    }

    private fun resolveBloggerUpstream(tokenOrUrl: String): Upstream? {
        val urls = BloggerExtractor.extractCandidates(tokenOrUrl, referer = "$baseUrl/")
        return pickWorking(urls, bloggerHeaders(), maxProbes = 4)
    }

    private fun resolveOkRuUpstream(embedUrl: String): Pair<Upstream, String>? {
        val result = OkRuExtractor.extract(embedUrl, httpClient, UA) ?: return null
        val headers = OkRuExtractor.playbackHeaders(UA)
        for (c in result.mp4Candidates.take(4)) {
            val up = Upstream(c.url, headers)
            if (StreamProxy.probe(up).ok) return up to "mp4"
        }
        val hls = result.hlsUrl
        if (!hls.isNullOrBlank()) {
            val info = inspectFinalUrl(hls, referer = "https://ok.ru/", extraHeaders = headers)
            if (info != null && !info.isError && !info.isHtml) {
                return Upstream(info.finalUrl, headers) to "hls"
            }
        }
        return null
    }

    /**
     * Finds an Abyss / PlayHydrax source that really answers: tries requested quality first (H.264 preferred),
     * then other qualities from high to low, probing each for real MP4 bytes.
     */
    private fun resolveAbyssFile(v: String, desiredQuality: String?, host: String = "abysscdn.com"): PieceFile? =
        resolveAbyssFileWithLabel(v, desiredQuality, host)?.first

    private fun resolveAbyssFileWithLabel(
        v: String,
        desiredQuality: String?,
        host: String = "abysscdn.com"
    ): Pair<PieceFile, String>? {
        val embedUrl = "https://$host/?v=$v"
        val key = "abyss-embed::$host::$v"
        val embedHtml = cached(key, 3 * 60_000L, { h: String -> h.isNotBlank() }) {
            httpGet(embedUrl, referer = "$baseUrl/")
        }
        if (embedHtml.isBlank()) return null

        val match = Regex("""const\s+datas\s*=\s*"([^"]+)"""").find(embedHtml)
        if (match == null) {
            Log.w(TAG, "Abyss ($host): no 'datas' blob in embed page")
            return null
        }

        try {
            val jsonStr = String(AbyssCrypto.decodeBase64Latin1(match.groupValues[1]), Charsets.ISO_8859_1)
            val jo = org.json.JSONObject(jsonStr)
            val slug = jo.optString("slug")
            val md5Id = jo.optLong("md5_id", 0L)
            val userId = jo.optLong("user_id", 0L)
            val rawMedia = jo.optString("media")
            if (slug.isBlank() || md5Id == 0L || rawMedia.isBlank()) return null
            Log.w(TAG, "Abyss $v ($host): title='${jo.optString("title")}' name='${jo.optString("name")}' md5_id=$md5Id")

            val media = AbyssCrypto.decryptMedia(userId, slug, md5Id, rawMedia)
            if (media == null || media.sources.isEmpty()) {
                Log.w(TAG, "Abyss: media decrypt failed or empty")
                return null
            }

            fun isH264(s: AbyssCrypto.QualitySource) =
                s.codec.contains("h264", true) || s.codec.contains("avc", true)

            val wanted = if (!desiredQuality.isNullOrBlank())
                media.sources.filter { it.label.contains(desiredQuality) }
            else emptyList()

            Regex("""<title>([^<]*)</title>""", RegexOption.IGNORE_CASE).find(embedHtml)?.let {
                Log.w(TAG, "Abyss $v: page title='${it.groupValues[1].trim().take(120)}'")
            }
            for (src in media.sources) Log.w(TAG, "Abyss $v: raw source ${src.raw.take(500)}")
            Log.w(TAG, "Abyss $v: domains=${media.domains.joinToString(",")}")
            Log.w(TAG, "Abyss $v: slug=$slug sources=" + media.sources.joinToString(" ") {
                "[${it.label} res=${it.resId} size=${it.size} ${it.codec} ok=${it.status} ${if (it.path.isBlank()) "sora" else "parts"}]"
            } + " domains=${media.domains.size}")

            val ordered = buildList {
                addAll(wanted.sortedWith(compareByDescending<AbyssCrypto.QualitySource> { it.status }.thenByDescending { isH264(it) }))
                addAll(
                    media.sources.filter { it !in wanted }
                        .sortedWith(compareByDescending<AbyssCrypto.QualitySource> { it.status }
                            .thenByDescending { it.resId }
                            .thenByDescending { isH264(it) })
                )
            }

            var probes = 0
            var reachable: Pair<PieceFile, String>? = null
            for (src in ordered) {
                for (file in AbyssLayout.candidates(src, media.domains, md5Id, abyssHeaders(host))) {
                    if (probes >= 16) break
                    probes++
                    Log.w(TAG, "Abyss try ($host): label=${src.label} res=${src.resId} codec=${src.codec} layout=${if (src.path.isBlank()) "sora" else "parts"}")
                    val pr = StreamProxy.probeFile(file)
                    if (pr.ok) {
                        Log.w(TAG, "Abyss chosen: label=${src.label} res=${src.resId} size=${src.size} codec=${src.codec}")
                        return file to src.label
                    }
                    if (pr.reachable && reachable == null) reachable = file to src.label
                }
                if (probes >= 16) break
            }
            if (reachable != null) {
                Log.w(TAG, "Abyss: no source passed the MP4 check, using first reachable one")
            }
            if (reachable == null) Log.w(TAG, "Abyss $v ($host): no source answered after $probes probes")
            return reachable
        } catch (e: Exception) {
            Log.w(TAG, "Abyss resolve error ($host): ${e.message}")
            return null
        }
    }

    private object UriQueryParser {
        fun getQueryParam(url: String, key: String): String {
            val qIdx = url.indexOf('?')
            if (qIdx == -1) return ""
            val query = url.substring(qIdx + 1)
            for (param in query.split("&")) {
                val pair = param.split("=", limit = 2)
                if (pair.size == 2 && pair[0] == key) {
                    return try { java.net.URLDecoder.decode(pair[1], "UTF-8") } catch (_: Exception) { pair[1] }
                }
            }
            return ""
        }
    }
}
