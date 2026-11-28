package com.kanime.plugin.kopensubtitle

import android.util.Log
import com.kanime.plugin.kopensubtitle.models.CinemetaEpisode
import com.kanime.plugin.kopensubtitle.models.ImdbMatch
import com.kanime.plugin.kopensubtitle.models.OpenSubtitleTrack
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.math.abs

/**
 * Precision online OpenSubtitles resolver for Kanime anime episodes.
 *
 * Resolution pipeline (100% keyless):
 * 1. Exact ID mapping via ARM (arm.haglund.dev) from MAL / AniList / Kitsu ID -> IMDb ID + exact TVDB/TMDB season.
 * 2. Fallback title search via Cinemeta with anime/animation verification & tight match scoring.
 * 3. Episode-level mapping via Cinemeta `/meta/series/{imdbId}.json` using episode air date, episode title,
 *    season-year cour detection (e.g. Final Season Part 2), and absolute episode indexing (e.g. One Piece Ep 1100).
 * 4. Query OpenSubtitles v3 with strict season/episode verification and anime streaming release ranking
 *    (prioritizing Crunchyroll / SubsPlease / Erai-raws / WEB-DL over Netflix / BluRay / HDTV / SDH).
 * 5. Fallback to OpenSubtitles REST API with strict season/episode verification.
 */
object KOpenSubtitle {

    private const val TAG = "KOpenSubtitle"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val CACHE_TTL_MS = 15 * 60_000L
    private const val MAX_TRACKS_PER_LANGUAGE = 3
    private const val MAX_TRACKS_PER_EPISODE = 18
    private const val MAX_RUNTIME_CHECKS = 12
    private const val SUB_PEEK_TIMEOUT_SEC = 14L
    private const val CONSENSUS_START_TOLERANCE_MS = 1_500L
    private const val CONSENSUS_END_TOLERANCE_MS = 4_000L
    private const val CONSENSUS_BONUS = 12

    private const val ARM_API_BASE = "https://arm.haglund.dev/api/v2/ids"
    private const val CINEMETA_BASE = "https://v3-cinemeta.strem.io"
    private const val OPENSUBTITLES_V3_BASE = "https://opensubtitles-v3.strem.io"
    private const val OPENSUBTITLES_REST_BASE = "https://rest.opensubtitles.org"
    private const val UA = "TemporaryUserAgent"

    private data class CacheEntry<T>(val value: T, val expiresAtMs: Long)
    private val imdbCache = ConcurrentHashMap<String, CacheEntry<ImdbMatch>>()
    private val metaEpisodesCache = ConcurrentHashMap<String, CacheEntry<List<CinemetaEpisode>>>()
    private val subtitleCache = ConcurrentHashMap<String, CacheEntry<List<OpenSubtitleTrack>>>()
    internal data class CueSpan(val firstStartMs: Long, val lastEndMs: Long, val count: Int)
    private val cueSpanCache = ConcurrentHashMap<String, CacheEntry<CueSpan>>()
    private val CUE_RANGE_REGEX = Regex(
        """((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})"""
    )
    private val ASS_CUE_RANGE_REGEX = Regex(
        """^Dialogue:\s*[^,]+,\s*(\d+:\d{1,2}:\d{2}\.\d{1,2})\s*,\s*(\d+:\d{1,2}:\d{2}\.\d{1,2})\s*,""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val ENGLISH_DATE_REGEX = Regex(
        """\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\s+(\d{1,2}),?\s+(\d{4})\b""",
        RegexOption.IGNORE_CASE
    )

    private val SEASON_REGEX = Regex(
        """(?:season\s*(\d+)|(\d+)(?:st|nd|rd|th)\s+season|\bS(\d{1,2})\b)""",
        RegexOption.IGNORE_CASE
    )
    private val ROMAN_SEASON_REGEX = Regex("""\s+(II|III|IV|V|VI)$""")
    private val PART_NUMBER_REGEX = Regex("""\b(?:part|cour)\s*(\d+|II|III)\b""", RegexOption.IGNORE_CASE)
    private val STRIP_SEASON_SUFFIX_REGEX = Regex(
        """\s*(?:[:\-–—]\s*)?(?:season\s*\d+|\d+(?:st|nd|rd|th)\s+season|part\s*(?:\d+|II|III)|cour\s*\d+|final\s+season|\bS\d{1,2}\b|\b(?:II|III|IV|V)\b)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val ISO_DATE_REGEX = Regex("""(\d{4})-(\d{2})-(\d{2})""")
    private val GENERIC_EPISODE_TITLE_REGEX = Regex("""^(?:episode|ep\.?)\s*\d+\s*$""", RegexOption.IGNORE_CASE)

    private val PREFERRED_LANG_ORDER = listOf(
        "eng", "spa", "por", "pob", "fre", "ind", "msa", "deu", "ita", "ara", "jpn", "kor", "zho", "vie", "tha", "rus"
    )

    private fun <T> cacheGet(map: ConcurrentHashMap<String, CacheEntry<T>>, key: String): T? {
        val entry = map[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    private fun <T> cacheSet(map: ConcurrentHashMap<String, CacheEntry<T>>, key: String, value: T) {
        map[key] = CacheEntry(value, System.currentTimeMillis() + CACHE_TTL_MS)
    }

    internal fun httpGet(url: String, extraHeaders: Map<String, String> = emptyMap()): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Accept-Encoding", "gzip")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            if (conn.responseCode !in 200..299) return ""
            val raw = conn.inputStream
            val stream = if ("gzip".equals(conn.contentEncoding, ignoreCase = true)) {
                GZIPInputStream(raw)
            } else {
                raw
            }
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            Log.w(TAG, "httpGet failed for $url: ${e.message}")
            ""
        } finally {
            conn?.disconnect()
        }
    }

    // ── Title & Date Utilities ─────────────────────────────────

    internal fun inferSeasonNumber(title: String, explicitSeason: Int): Int {
        if (explicitSeason > 1) return explicitSeason
        SEASON_REGEX.find(title)?.let { match ->
            val num = match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toIntOrNull()
            if (num != null && num >= 1) return num
        }
        ROMAN_SEASON_REGEX.find(title.trim())?.let { match ->
            return when (match.groupValues[1]) {
                "II" -> 2
                "III" -> 3
                "IV" -> 4
                "V" -> 5
                "VI" -> 6
                else -> 1
            }
        }
        return explicitSeason.coerceAtLeast(1)
    }

    private fun inferPartNumber(titles: List<String>): Int {
        for (t in titles) {
            val m = PART_NUMBER_REGEX.find(t) ?: continue
            val raw = m.groupValues[1].uppercase(Locale.ROOT)
            val part = when (raw) {
                "II" -> 2
                "III" -> 3
                else -> raw.toIntOrNull() ?: 1
            }
            if (part > 1) return part
        }
        return 1
    }

    internal fun stripSeasonFromTitle(title: String): String {
        var cur = title.trim()
        repeat(2) {
            val stripped = cur.replace(STRIP_SEASON_SUFFIX_REGEX, "").trim()
            if (stripped.isNotBlank() && stripped != cur) cur = stripped
        }
        return cur.ifBlank { title.trim() }
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    private fun scoreMatch(query: String, candidate: String): Int {
        val q = normalize(query)
        val c = normalize(candidate)
        if (q.isEmpty() || c.isEmpty()) return 0
        if (q == c) return 100
        val ratio = minOf(q.length, c.length).toDouble() / maxOf(q.length, c.length).toDouble()
        if (c.startsWith(q) || q.startsWith(c)) return (75 + ratio * 20).toInt()
        if (c.contains(q) || q.contains(c)) return (50 + ratio * 30).toInt()
        // Token overlap for subtitles/punctuation differences
        val qWords = query.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }.toSet()
        val cWords = candidate.lowercase(Locale.ROOT).split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }.toSet()
        if (qWords.isNotEmpty() && cWords.isNotEmpty()) {
            val shared = qWords.intersect(cWords).size
            val jaccard = shared.toDouble() / qWords.union(cWords).size.toDouble()
            if (jaccard >= 0.5) return (50 + jaccard * 40).toInt()
        }
        return 0
    }

    /**
     * Converts any ISO date prefix (e.g. "2024-01-07T15:00:00Z" or "2024-01-07") into a Julian Day Number
     * without requiring API 26+ java.time APIs.
     */
    private fun toJulianDay(y: Long, mo: Long, d: Long): Long? {
        if (mo !in 1..12 || d !in 1..31) return null
        val a = (14 - mo) / 12
        val yy = y + 4800 - a
        val mm = mo + 12 * a - 3
        return d + (153 * mm + 2) / 5 + 365 * yy + yy / 4 - yy / 100 + yy / 400 - 32045
    }

    /**
     * Converts ISO dates ("2024-01-07") or MAL air dates ("Jan 7, 2024") into a Julian Day Number
     * without requiring API 26+ java.time APIs.
     */
    internal fun parseIsoDateToDayNumber(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        ISO_DATE_REGEX.find(raw)?.let { m ->
            val y = m.groupValues[1].toLongOrNull() ?: return null
            val mo = m.groupValues[2].toLongOrNull() ?: return null
            val d = m.groupValues[3].toLongOrNull() ?: return null
            return toJulianDay(y, mo, d)
        }
        ENGLISH_DATE_REGEX.find(raw)?.let { m ->
            val mo = when (m.groupValues[1].lowercase(Locale.ROOT).take(3)) {
                "jan" -> 1L
                "feb" -> 2L
                "mar" -> 3L
                "apr" -> 4L
                "may" -> 5L
                "jun" -> 6L
                "jul" -> 7L
                "aug" -> 8L
                "sep" -> 9L
                "oct" -> 10L
                "nov" -> 11L
                "dec" -> 12L
                else -> return null
            }
            val d = m.groupValues[2].toLongOrNull() ?: return null
            val y = m.groupValues[3].toLongOrNull() ?: return null
            return toJulianDay(y, mo, d)
        }
        return null
    }

    private fun extractIsoYear(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        return ISO_DATE_REGEX.find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    // ── Step 1: Exact IMDb + Season Resolution (ARM -> Cinemeta) ──

    private fun resolveViaArm(
        malId: Int?,
        anilistId: Int?,
        kitsuId: Int?,
        isMovie: Boolean
    ): ImdbMatch? {
        val lookups = buildList {
            if (malId != null && malId > 0) add("myanimelist" to malId)
            if (anilistId != null && anilistId > 0) add("anilist" to anilistId)
            if (kitsuId != null && kitsuId > 0) add("kitsu" to kitsuId)
        }
        for ((source, id) in lookups) {
            val cacheKey = "arm_${source}_$id"
            cacheGet(imdbCache, cacheKey)?.let { return it }

            val raw = httpGet("$ARM_API_BASE?source=$source&id=$id")
            if (raw.isBlank() || !raw.trimStart().startsWith("{")) continue
            try {
                val obj = JSONObject(raw)
                val imdbId = obj.optString("imdb", "").trim()
                if (!imdbId.startsWith("tt")) continue
                val media = obj.optString("media", "").uppercase(Locale.ROOT)
                val type = when {
                    media == "MOVIE" || isMovie -> "movie"
                    else -> "series"
                }
                val tvdbSeason = obj.optInt("thetvdb-season", 0)
                val tmdbSeason = obj.optInt("themoviedb-season", 0)
                val seasonHint = when {
                    tvdbSeason > 0 -> tvdbSeason
                    tmdbSeason > 0 -> tmdbSeason
                    else -> 0
                }
                val match = ImdbMatch(
                    imdbId = imdbId,
                    type = type,
                    name = obj.optString("anime-planet", imdbId),
                    seasonHint = seasonHint
                )
                cacheSet(imdbCache, cacheKey, match)
                return match
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun verifyIsAnimeOrAnimation(imdbId: String, type: String): Boolean {
        val raw = httpGet("$CINEMETA_BASE/meta/$type/$imdbId.json")
        if (raw.isBlank()) return true // fail open if Cinemeta meta unavailable
        return try {
            val meta = JSONObject(raw).optJSONObject("meta") ?: return true
            val genres = meta.optJSONArray("genres") ?: meta.optJSONArray("genre")
            if (genres != null && genres.length() > 0) {
                for (i in 0 until genres.length()) {
                    val g = genres.optString(i, "").lowercase(Locale.ROOT)
                    if (g.contains("anim")) return true
                }
                val country = meta.optString("country", "").lowercase(Locale.ROOT)
                if (country.contains("japan")) return true
                return false
            }
            true
        } catch (_: Exception) {
            true
        }
    }

    private fun resolveImdbViaCinemetaSearch(
        titles: List<String>,
        year: Int,
        isMovie: Boolean
    ): ImdbMatch? {
        val cleanQueries = titles
            .flatMap { t ->
                val stripped = stripSeasonFromTitle(t)
                val beforeColon = stripped.substringBefore(':').trim()
                listOf(stripped, t.trim(), beforeColon)
            }
            .filter { it.length >= 2 }
            .distinct()

        val kinds = if (isMovie) listOf("movie", "series") else listOf("series", "movie")

        for (query in cleanQueries) {
            val cacheKey = "cm_${query.lowercase(Locale.ROOT)}_${year}_$isMovie"
            cacheGet(imdbCache, cacheKey)?.let { return it }

            val encoded = URLEncoder.encode(query, "UTF-8")
            for (kind in kinds) {
                val jsonStr = httpGet("$CINEMETA_BASE/catalog/$kind/top/search=$encoded.json")
                if (jsonStr.isBlank()) continue
                try {
                    val metas = JSONObject(jsonStr).optJSONArray("metas") ?: continue
                    val candidates = mutableListOf<Pair<ImdbMatch, Int>>()
                    for (i in 0 until minOf(metas.length(), 10)) {
                        val obj = metas.optJSONObject(i) ?: continue
                        val id = obj.optString("imdb_id").ifBlank { obj.optString("id") }
                        if (!id.startsWith("tt")) continue
                        val name = obj.optString("name", "")
                        var score = scoreMatch(query, name)
                        if (score < 65) continue
                        val relYear = obj.optString("releaseInfo", "").take(4).toIntOrNull() ?: 0
                        if (year > 0 && relYear > 0) {
                            when {
                                abs(year - relYear) <= 1 -> score += 12
                                // Sequel seasons air later than the series premiere year; that's normal
                                kind == "series" && relYear < year -> score += 2
                                relYear > year + 1 -> score -= 15
                            }
                        }
                        candidates.add(ImdbMatch(imdbId = id, type = kind, name = name) to score)
                    }
                    val sorted = candidates.sortedByDescending { it.second }
                    // Verify top candidates are actually Animation/Japanese anime so live-action shows don't hijack
                    for ((cand, sc) in sorted.take(3)) {
                        if (sc < 72) continue
                        if (verifyIsAnimeOrAnimation(cand.imdbId, cand.type)) {
                            cacheSet(imdbCache, cacheKey, cand)
                            return cand
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    // ── Step 2: Pinpoint Exact (Season, Episode) via Cinemeta Episode Metadata ──

    private fun fetchCinemetaEpisodes(imdbId: String): List<CinemetaEpisode> {
        cacheGet(metaEpisodesCache, imdbId)?.let { return it }
        val raw = httpGet("$CINEMETA_BASE/meta/series/$imdbId.json")
        if (raw.isBlank()) return emptyList()
        return try {
            val videos = JSONObject(raw).optJSONObject("meta")?.optJSONArray("videos") ?: return emptyList()
            val out = mutableListOf<CinemetaEpisode>()
            for (i in 0 until videos.length()) {
                val v = videos.optJSONObject(i) ?: continue
                val s = v.optInt("season", 0)
                val ep = v.optInt("episode", v.optInt("number", 0))
                if (s < 1 || ep < 1) continue // ignore specials (season 0)
                val name = v.optString("name", "").ifBlank { v.optString("title", "") }.trim()
                val released = v.optString("released", "").ifBlank { v.optString("firstAired", "") }.trim()
                out.add(CinemetaEpisode(season = s, episode = ep, name = name, releasedDate = released))
            }
            val sorted = out.sortedWith(compareBy<CinemetaEpisode> { it.season }.thenBy { it.episode })
            if (sorted.isNotEmpty()) {
                cacheSet(metaEpisodesCache, imdbId, sorted)
            }
            sorted
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun resolveSeasonEpisodePair(
        imdbId: String,
        requestedEpisode: Int,
        armSeasonHint: Int,
        inferredSeason: Int,
        partNumber: Int,
        animeYear: Int,
        episodeTitle: String?,
        episodeAired: String?
    ): Pair<Int, Int> {
        val preferredSeason = if (armSeasonHint > 0) armSeasonHint else inferredSeason.coerceAtLeast(1)
        val videos = fetchCinemetaEpisodes(imdbId)
        if (videos.isEmpty()) {
            return preferredSeason to requestedEpisode
        }

        // Priority A: Episode air date match (±2 days) — only trusted when it points to exactly ONE episode.
        // Batch-released seasons and double-episode premieres share the same date; picking "the first one in the
        // window" made every skip return the subtitle of the first episode of that batch.
        val targetDay = parseIsoDateToDayNumber(episodeAired)
        if (targetDay != null) {
            val inWindow = videos.mapNotNull { v ->
                val vDay = parseIsoDateToDayNumber(v.releasedDate) ?: return@mapNotNull null
                val diff = abs(vDay - targetDay)
                if (diff <= 2L) v to diff else null
            }
            val minDiff = inWindow.minOfOrNull { it.second }
            if (minDiff != null) {
                val closest = inWindow.filter { it.second == minDiff }.map { it.first }
                if (closest.size == 1) {
                    return closest[0].season to closest[0].episode
                }
                // Ambiguous (same-day release): only accept the entry whose number agrees with the requested episode
                closest.firstOrNull { it.season == preferredSeason && it.episode == requestedEpisode }?.let {
                    return it.season to it.episode
                }
            }
        }

        // Priority B: Episode Title match — EXACT normalized title only (ignoring generic "Episode N" placeholders).
        // Fuzzy/prefix matching let short titles like "The Beginning" jump to the wrong episode.
        val cleanEpTitle = episodeTitle?.trim()?.takeIf {
            it.length >= 3 && !GENERIC_EPISODE_TITLE_REGEX.matches(it)
        }
        if (cleanEpTitle != null && normalize(cleanEpTitle).length >= 4) {
            val key = normalize(cleanEpTitle)
            val exact = videos.filter { normalize(it.name) == key }
            val pick = exact.singleOrNull() ?: exact.filter { it.season == preferredSeason }.singleOrNull()
            if (pick != null) return pick.season to pick.episode
        }

        // Priority C: Split-cour / Part 2 offset inside the same IMDb season (e.g. AOT S4 Part 2 in 2022)
        val seasonVideos = videos.filter { it.season == preferredSeason }
        if (seasonVideos.isNotEmpty()) {
            // Detect cour breaks (air-date gap >= 60 days inside the same IMDb season)
            val courStarts = mutableListOf(0)
            for (idx in 1 until seasonVideos.size) {
                val prevDay = parseIsoDateToDayNumber(seasonVideos[idx - 1].releasedDate)
                val curDay = parseIsoDateToDayNumber(seasonVideos[idx].releasedDate)
                if (prevDay != null && curDay != null && (curDay - prevDay) >= 60L) {
                    courStarts.add(idx)
                }
            }
            if (courStarts.size > 1) {
                val yearMatches = if (animeYear > 0) {
                    courStarts.filter { startIdx ->
                        extractIsoYear(seasonVideos[startIdx].releasedDate) == animeYear
                    }
                } else emptyList()
                val chosenStart: Int? = when {
                    yearMatches.size == 1 -> yearMatches[0]
                    partNumber in 2..courStarts.size -> courStarts[partNumber - 1]
                    else -> null
                }
                if (chosenStart != null && chosenStart > 0) {
                    val courEnd = courStarts.firstOrNull { it > chosenStart } ?: seasonVideos.size
                    val targetIdx = chosenStart + (requestedEpisode - 1)
                    // Never spill into the next cour
                    if (targetIdx < courEnd && targetIdx in seasonVideos.indices) {
                        val ep = seasonVideos[targetIdx]
                        return ep.season to ep.episode
                    }
                }
            }
            // Direct hit inside preferredSeason
            seasonVideos.firstOrNull { it.episode == requestedEpisode }?.let {
                return it.season to it.episode
            }
        }

        // Priority D: Match season by animeYear (for named sequel arcs when ARM seasonHint wasn't available)
        if (armSeasonHint == 0 && animeYear > 0) {
            val seasonsByNum = videos.groupBy { it.season }
            val yearSeason = seasonsByNum.entries.firstOrNull { (_, eps) ->
                extractIsoYear(eps.firstOrNull()?.releasedDate) == animeYear
            }
            if (yearSeason != null) {
                yearSeason.value.firstOrNull { it.episode == requestedEpisode }?.let {
                    return it.season to it.episode
                }
            }
        }

        // Priority E: Absolute episode numbering (e.g. One Piece Ep 1100 or Bleach Ep 120 mapped across IMDb seasons)
        if (requestedEpisode in 1..videos.size) {
            val maxInPreferred = seasonVideos.maxOfOrNull { it.episode } ?: 0
            if (requestedEpisode > maxInPreferred) {
                val absEp = videos[requestedEpisode - 1]
                return absEp.season to absEp.episode
            }
        }

        return preferredSeason to requestedEpisode
    }

    // ── Public Entry Point ─────────────────────────────────────

    fun getSubtitles(
        title: String,
        episode: Int,
        season: Int = 1,
        englishTitle: String? = null,
        romajiTitle: String? = null,
        year: Int = 0,
        malId: Int? = null,
        anilistId: Int? = null,
        kitsuId: Int? = null,
        mediaType: String? = null,
        episodeTitle: String? = null,
        episodeAired: String? = null,
        runtimeMin: Int = 0
    ): List<OpenSubtitleTrack> {
        val allTitles = listOfNotNull(englishTitle, title, romajiTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (allTitles.isEmpty() && malId == null && anilistId == null) return emptyList()

        val isMovie = mediaType.equals("Movie", ignoreCase = true)
        val inferredSeason = allTitles.firstNotNullOfOrNull { t ->
            val s = inferSeasonNumber(t, season)
            if (s > 1) s else null
        } ?: season.coerceAtLeast(1)
        val partNumber = inferPartNumber(allTitles)

        val cacheKey = "v4_${malId ?: 0}_${anilistId ?: 0}_${kitsuId ?: 0}_${allTitles.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()}" +
            "_y${year}_s${inferredSeason}_p${partNumber}_e${episode}_${episodeAired.orEmpty()}_${episodeTitle.orEmpty().lowercase(Locale.ROOT)}_r${runtimeMin}"
        cacheGet(subtitleCache, cacheKey)?.let { return it }

        // 1. Resolve IMDb ID (ARM exact ID mapping first -> Cinemeta anime-verified search fallback)
        val imdb = resolveViaArm(malId, anilistId, kitsuId, isMovie)
            ?: resolveImdbViaCinemetaSearch(allTitles, year, isMovie)

        val collected = mutableListOf<OpenSubtitleTrack>()
        var resolvedSeason = inferredSeason
        var resolvedEpisode = episode

        if (imdb != null) {
            if (imdb.type == "movie") {
                collected.addAll(
                    fetchFromOpenSubtitlesV3(
                        url = "$OPENSUBTITLES_V3_BASE/subtitles/movie/${imdb.imdbId}.json",
                        expectedSeason = 0,
                        expectedEpisode = 0
                    )
                )
            } else {
                val (s, e) = resolveSeasonEpisodePair(
                    imdbId = imdb.imdbId,
                    requestedEpisode = episode,
                    armSeasonHint = imdb.seasonHint,
                    inferredSeason = inferredSeason,
                    partNumber = partNumber,
                    animeYear = year,
                    episodeTitle = episodeTitle,
                    episodeAired = episodeAired
                )
                resolvedSeason = s
                resolvedEpisode = e

                collected.addAll(
                    fetchFromOpenSubtitlesV3(
                        url = "$OPENSUBTITLES_V3_BASE/subtitles/series/${imdb.imdbId}:$resolvedSeason:$resolvedEpisode.json",
                        expectedSeason = resolvedSeason,
                        expectedEpisode = resolvedEpisode
                    )
                )

                // NOTE: no "season 1 same episode number" fallback anymore — it returned subtitles of a
                // different episode/season, which is exactly the "subtitle doesn't match the video" bug.
            }
        }

        // 2. Fallback: OpenSubtitles REST API (strictly verified on season + episode)
        if (collected.isEmpty() && allTitles.isNotEmpty()) {
            val baseQuery = stripSeasonFromTitle(allTitles.first())
            collected.addAll(
                fetchFromOpenSubtitlesRest(
                    query = baseQuery,
                    imdbId = imdb?.imdbId,
                    season = resolvedSeason,
                    episode = resolvedEpisode,
                    isMovie = imdb?.type == "movie" || isMovie
                )
            )
        }

        val checked = applyRuntimeCheck(collected.distinctBy { it.url }, runtimeMin)
        val ranked = rankAndDeduplicate(checked)
        if (ranked.isNotEmpty()) {
            cacheSet(subtitleCache, cacheKey, ranked)
        }
        return ranked
    }

    // ── Step 3: OpenSubtitles v3 Fetch + Streaming-Cut Scoring ──

    internal fun scoreAndTagRelease(
        fileName: String,
        releaseName: String,
        matchType: String,
        fpsMilli: Int
    ): Pair<Int, String> {
        val combined = "$fileName $releaseName"
        val upper = combined.uppercase(Locale.ROOT)
        var score = 50

        // Match quality from OpenSubtitles v3 ("h" = hash, "i" = exact imdb id, "q" = fuzzy query)
        score += when (matchType.lowercase(Locale.ROOT)) {
            "h" -> 25
            "i" -> 15
            else -> 0
        }

        // Standard anime 23.976 / 24.000 fps
        if (fpsMilli in 23_900..24_050) score += 8

        val isNetflix = Regex("""\bNF\b|NETFLIX""").containsMatchIn(upper)
        val isCrunchyroll = Regex("""\bCR\b|CRUNCHYROLL""").containsMatchIn(upper)
        val isSubsPlease = upper.contains("SUBSPLEASE")
        val isErai = upper.contains("ERAI-RAWS") || upper.contains("ERAIRAWS") || Regex("""\bERAI\b""").containsMatchIn(upper)
        val isAnimeWebGroup = upper.contains("HORRIBLESUBS") || upper.contains("TOONSHUB") ||
            Regex("""\b(ASW|JUDAS|EMBER|VARYG|DBE|KAA)\b""").containsMatchIn(upper)
        val isWebDl = upper.contains("WEB-DL") || upper.contains("WEBDL")
        val isWebRip = upper.contains("WEBRIP") || upper.contains("WEB.RIP")
        val isBluRay = upper.contains("BLURAY") || upper.contains("BLU-RAY") || upper.contains("BDRIP") || Regex("""\bBD\b""").containsMatchIn(upper)
        val isSdh = Regex("""\b(SDH|HI)\b|\bCC\b""").containsMatchIn(upper)

        // Anime streaming sources (Anikoto, AnimeHeaven, etc.) almost always use Crunchyroll / SubsPlease / Erai / WEB-DL cuts
        when {
            isSubsPlease -> score += 40
            isErai -> score += 38
            isCrunchyroll -> score += 36
            isAnimeWebGroup -> score += 32
            isWebDl && !isNetflix -> score += 26
            isWebRip && !isNetflix -> score += 16
        }

        // Netflix rips frequently have a 4-6s Netflix bumper offset; BluRay rips often differ from TV/Web timing
        if (isNetflix) score -= 22
        if (isBluRay) score -= 18
        if (upper.contains("HDTV") || upper.contains("DVDRIP") || upper.contains("TS.")) score -= 15
        if (isSdh) score -= 8

        val tag = buildString {
            when {
                isSubsPlease -> append("SubsPlease")
                isErai -> append("Erai")
                isCrunchyroll -> append("CR WEB-DL")
                isNetflix && isWebDl -> append("NF WEB-DL")
                isNetflix -> append("NF")
                isAnimeWebGroup -> append("WEB-DL")
                isWebDl -> append("WEB-DL")
                isWebRip -> append("WEBRip")
                isBluRay -> append("BluRay")
            }
            if (isSdh) {
                if (isNotEmpty()) append(" ")
                append("SDH")
            }
        }

        return score to tag
    }

    private fun fetchFromOpenSubtitlesV3(
        url: String,
        expectedSeason: Int,
        expectedEpisode: Int
    ): List<OpenSubtitleTrack> {
        val raw = httpGet(url)
        if (raw.isBlank()) return emptyList()
        return try {
            val subs = JSONObject(raw).optJSONArray("subtitles") ?: return emptyList()
            val out = mutableListOf<OpenSubtitleTrack>()
            for (i in 0 until subs.length()) {
                val obj = subs.optJSONObject(i) ?: continue
                val subUrl = obj.optString("url", "").trim()
                if (!subUrl.startsWith("http://", ignoreCase = true) && !subUrl.startsWith("https://", ignoreCase = true)) {
                    continue
                }

                // Strictly reject wrong season / wrong episode tracks when OpenSubtitles provides them
                val subSeason = obj.optInt("season", 0)
                val subEpisode = obj.optInt("episode", 0)
                if (expectedSeason > 0 && subSeason > 0 && subSeason != expectedSeason) continue
                if (expectedEpisode > 0 && subEpisode > 0 && subEpisode != expectedEpisode) continue

                val code = obj.optString("lang", "eng").trim().lowercase(Locale.ROOT).ifBlank { "eng" }
                val fileName = obj.optString("subtitleFileName", "")
                val releaseName = obj.optString("movieReleaseName", "")
                val matchType = obj.optString("m", "")
                val fpsMilli = obj.optInt("fpsMilli", 0)

                val (qualityScore, tag) = scoreAndTagRelease(fileName, releaseName, matchType, fpsMilli)
                val langName = languageLabel(code)
                val baseLabel = if (tag.isNotBlank()) {
                    "$langName · $tag (OpenSubtitles)"
                } else {
                    "$langName (OpenSubtitles)"
                }

                out.add(
                    OpenSubtitleTrack(
                        lang = baseLabel,
                        langCode = code,
                        url = subUrl,
                        isDefault = code == "eng" || code == "en",
                        releaseTag = tag,
                        qualityScore = qualityScore
                    )
                )
            }
            out
        } catch (e: Exception) {
            Log.w(TAG, "Error parsing OpenSubtitles v3 response: ${e.message}")
            emptyList()
        }
    }

    // ── Step 4: OpenSubtitles REST Fallback (Strict Episode Check) ──

    private fun fetchFromOpenSubtitlesRest(
        query: String,
        imdbId: String?,
        season: Int,
        episode: Int,
        isMovie: Boolean
    ): List<OpenSubtitleTrack> {
        val url = if (!imdbId.isNullOrBlank()) {
            val numericImdb = imdbId.removePrefix("tt")
            if (isMovie) {
                "$OPENSUBTITLES_REST_BASE/search/imdbid-$numericImdb"
            } else {
                "$OPENSUBTITLES_REST_BASE/search/episode-$episode/imdbid-$numericImdb/season-$season"
            }
        } else {
            val encoded = URLEncoder.encode(query.lowercase(Locale.ROOT), "UTF-8").replace("+", "%20")
            if (isMovie) {
                "$OPENSUBTITLES_REST_BASE/search/query-$encoded"
            } else {
                "$OPENSUBTITLES_REST_BASE/search/episode-$episode/query-$encoded/season-$season"
            }
        }

        val raw = httpGet(url, extraHeaders = mapOf("X-User-Agent" to "VLSub 0.11.1"))
        if (raw.isBlank() || !raw.trimStart().startsWith("[")) return emptyList()

        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<OpenSubtitleTrack>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val format = obj.optString("SubFormat", "").lowercase(Locale.ROOT)
                if (format.isNotBlank() && format != "srt" && format != "vtt" && format != "ass") continue

                if (!isMovie) {
                    val s = obj.optString("SeriesSeason", "").toIntOrNull() ?: 0
                    val e = obj.optString("SeriesEpisode", "").toIntOrNull() ?: 0
                    // Strict: a series result with unknown season/episode could be ANY episode -> reject it
                    if (s <= 0 || e <= 0) continue
                    if (season > 0 && s != season) continue
                    if (episode > 0 && e != episode) continue
                    // Title-only search can return other shows: verify the series name
                    if (imdbId.isNullOrBlank()) {
                        val movieName = obj.optString("MovieName", "")
                        val seriesName = Regex("^\"(.*?)\"").find(movieName)?.groupValues?.get(1) ?: movieName
                        if (scoreMatch(query, seriesName) < 65) continue
                    }
                }

                val rawLink = obj.optString("SubDownloadLink", "").trim()
                if (rawLink.isBlank()) continue
                val directUrl = if (rawLink.endsWith(".gz", ignoreCase = true)) {
                    rawLink.removeSuffix(".gz")
                } else {
                    rawLink
                }

                val code = obj.optString("SubLanguageID", "eng").trim().lowercase(Locale.ROOT)
                val name = obj.optString("LanguageName", "").trim().ifBlank { languageLabel(code) }
                val fileName = obj.optString("SubFileName", "")
                val releaseName = obj.optString("MovieReleaseName", "")
                val (qualityScore, tag) = scoreAndTagRelease(fileName, releaseName, "i", 23976)
                val baseLabel = if (tag.isNotBlank()) {
                    "$name · $tag (OpenSubtitles)"
                } else {
                    "$name (OpenSubtitles)"
                }

                out.add(
                    OpenSubtitleTrack(
                        lang = baseLabel,
                        langCode = code,
                        url = directUrl,
                        isDefault = code == "eng" || code == "en",
                        releaseTag = tag,
                        qualityScore = qualityScore
                    )
                )
            }
            out
        } catch (e: Exception) {
            Log.w(TAG, "Error parsing OpenSubtitles REST response: ${e.message}")
            emptyList()
        }
    }

    // ── Step 5: Timing sanity check (catches wrong-episode / wrong-cut subtitle files) ──

    internal fun parseCueSpanFromText(rawText: String): CueSpan? {
        val text = rawText.removePrefix("\uFEFF")
        if (text.isBlank()) return null
        var minStart = Long.MAX_VALUE
        var maxEnd = 0L
        var count = 0
        for (m in CUE_RANGE_REGEX.findAll(text)) {
            val start = SubtitleSync.parseTs(m.groupValues[1]) ?: continue
            val end = SubtitleSync.parseTs(m.groupValues[2]) ?: continue
            if (end < start) continue
            count++
            if (start < minStart) minStart = start
            if (end > maxEnd) maxEnd = end
        }
        if (count == 0) {
            for (m in ASS_CUE_RANGE_REGEX.findAll(text)) {
                val start = SubtitleSync.parseAssTs(m.groupValues[1]) ?: continue
                val end = SubtitleSync.parseAssTs(m.groupValues[2]) ?: continue
                if (end < start) continue
                count++
                if (start < minStart) minStart = start
                if (end > maxEnd) maxEnd = end
            }
        }
        if (count < 10 || maxEnd <= 0L) return null
        return CueSpan(minStart, maxEnd, count)
    }

    /** Returns the end time (ms) of the last cue found in the subtitle file, or null if it can't be read. */
    private fun fetchCueSpan(url: String): CueSpan? {
        cacheGet(cueSpanCache, url)?.let { return it }
        val text = httpGet(url, extraHeaders = mapOf("Accept" to "*/*"))
        val span = parseCueSpanFromText(text) ?: return null
        cacheSet(cueSpanCache, url, span)
        return span
    }

    /**
     * Looks at when each candidate's dialogue starts and ends and re-scores the candidates:
     *  - Runtime: a file that ends far past the episode runtime (wrong episode / merged episodes) or far before
     *    it (partial / wrong episode) is demoted.
     *  - Consensus: files of the same language that agree on first-line and last-line time are almost always
     *    the same cut of the episode. The majority cut gets a bonus and an outlier is demoted, which keeps
     *    the early/late one-off uploads out of the auto-selected slot.
     * Never removes tracks.
     */
    private fun applyRuntimeCheck(tracks: List<OpenSubtitleTrack>, runtimeMin: Int): List<OpenSubtitleTrack> {
        if (tracks.isEmpty() || (runtimeMin < 5 && tracks.size < 3)) return tracks
        val runtimeMs = runtimeMin * 60_000L
        val toCheck = tracks
            .sortedWith(
                compareBy<OpenSubtitleTrack> { t ->
                    val idx = PREFERRED_LANG_ORDER.indexOf(t.langCode)
                    if (idx >= 0) idx else PREFERRED_LANG_ORDER.size + 1
                }.thenByDescending { it.qualityScore }
            )
            .take(MAX_RUNTIME_CHECKS)
        val results = ConcurrentHashMap<String, CueSpan>()
        val pool = Executors.newFixedThreadPool(6)
        try {
            toCheck.forEach { t ->
                pool.execute {
                    try {
                        fetchCueSpan(t.url)?.let { results[t.url] = it }
                    } catch (_: Exception) {
                    }
                }
            }
            pool.shutdown()
            pool.awaitTermination(SUB_PEEK_TIMEOUT_SEC, TimeUnit.SECONDS)
        } finally {
            pool.shutdownNow()
        }
        if (results.isEmpty()) return tracks
        return tracks.map { t ->
            val span = results[t.url] ?: return@map t
            var delta = 0

            if (runtimeMin >= 5) {
                val last = span.lastEndMs
                delta += when {
                    last > runtimeMs + runtimeMs / 6 + 60_000L -> -60   // runs way past the episode
                    last < runtimeMs / 2 -> -40                          // ends far too early
                    last in (runtimeMs * 7 / 10)..(runtimeMs + 60_000L) -> 8
                    else -> 0
                }
            }

            val peers = tracks.asSequence()
                .filter { it.url != t.url && it.langCode == t.langCode }
                .mapNotNull { results[it.url] }
                .toList()
            if (peers.size >= 2) {
                val agreeing = peers.count { p ->
                    abs(p.firstStartMs - span.firstStartMs) <= CONSENSUS_START_TOLERANCE_MS &&
                        abs(p.lastEndMs - span.lastEndMs) <= CONSENSUS_END_TOLERANCE_MS
                }
                delta += when {
                    agreeing * 2 >= peers.size -> CONSENSUS_BONUS   // part of the majority cut
                    agreeing == 0 -> -CONSENSUS_BONUS               // timing outlier
                    else -> 0
                }
            }

            if (delta == 0) t else t.copy(qualityScore = t.qualityScore + delta)
        }
    }

    private fun rankAndDeduplicate(tracks: List<OpenSubtitleTrack>): List<OpenSubtitleTrack> {
        if (tracks.isEmpty()) return emptyList()
        val deduped = tracks.distinctBy { it.url }
        val sorted = deduped.sortedWith(
            compareBy<OpenSubtitleTrack> { track ->
                val idx = PREFERRED_LANG_ORDER.indexOf(track.langCode)
                if (idx >= 0) idx else PREFERRED_LANG_ORDER.size + 1
            }.thenByDescending { it.qualityScore }
        )

        val perLangCount = mutableMapOf<String, Int>()
        val usedLabels = mutableMapOf<String, Int>()
        val filtered = mutableListOf<OpenSubtitleTrack>()
        var hasDefault = false

        for (t in sorted) {
            val count = perLangCount[t.langCode] ?: 0
            if (count >= MAX_TRACKS_PER_LANGUAGE) continue
            perLangCount[t.langCode] = count + 1

            val labelSeen = usedLabels[t.lang] ?: 0
            usedLabels[t.lang] = labelSeen + 1
            val finalLabel = if (labelSeen == 0) t.lang else "${t.lang} #${labelSeen + 1}"

            val markDefault = !hasDefault && (t.langCode == "eng" || t.langCode == "en")
            if (markDefault) hasDefault = true
            filtered.add(t.copy(lang = finalLabel, isDefault = markDefault))
            if (filtered.size >= MAX_TRACKS_PER_EPISODE) break
        }
        return filtered
    }

    internal fun languageLabel(code: String): String {
        return when (code.lowercase(Locale.ROOT)) {
            "eng", "en" -> "English"
            "spa", "es" -> "Spanish"
            "por", "pt" -> "Portuguese"
            "pob", "pb", "pt-br" -> "Portuguese (BR)"
            "fre", "fra", "fr" -> "French"
            "ind", "id" -> "Indonesian"
            "msa", "may", "ms" -> "Malay"
            "deu", "ger", "de" -> "German"
            "ita", "it" -> "Italian"
            "ara", "ar" -> "Arabic"
            "jpn", "ja" -> "Japanese"
            "kor", "ko" -> "Korean"
            "zho", "chi", "zh", "zht" -> "Chinese"
            "vie", "vi" -> "Vietnamese"
            "tha", "th" -> "Thai"
            "rus", "ru" -> "Russian"
            "tur", "tr" -> "Turkish"
            "pol", "pl" -> "Polish"
            "dut", "nld", "nl" -> "Dutch"
            "tgl", "fil", "tl" -> "Filipino"
            else -> Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
                .takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
                ?.replaceFirstChar { it.uppercase() }
                ?: code.uppercase(Locale.ROOT)
        }
    }

    fun testConnection(): Pair<Boolean, String> {
        val start = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$OPENSUBTITLES_V3_BASE/manifest.json").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", UA)
            }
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
