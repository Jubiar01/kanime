package com.kanime.app.data.api

import com.kanime.app.data.manga.MangaRelation
import com.kanime.app.data.anilist.AniListBudget
import com.kanime.app.data.anilist.accountsEnabled
import com.kanime.app.data.model.ExploreSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/**
 * AniList GraphQL API client, ported from SH0MIK/Anivault-API (src/scrapers/anilist.ts & src/utils/mapper.ts)
 * plus catalog discovery queries (trending, top airing, current season, genre/status browse, search).
 *
 * Used for:
 * - ID mapping (MAL ID <-> AniList ID)
 * - Season lists & catalog browsing
 * - Banner art (top banners + per-title banner/cover fallback)
 * - Streaming-episode titles/thumbnails (last-resort fallback)
 */
object AniListApi {

    private const val GRAPHQL_URL = "https://graphql.anilist.co"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    data class AniListNextAiring(
        val episode: Int,
        val airingAtSec: Long
    )

    data class AniListMedia(
        val id: Int,
        val idMal: Int?,
        val titleRomaji: String?,
        val titleEnglish: String?,
        val titleNative: String?,
        val description: String?,
        val bannerImage: String?,
        val coverLarge: String?,
        val coverExtraLarge: String?,
        val genres: List<String>,
        val episodes: Int?,
        val duration: Int?,
        val averageScore: Int?,
        val format: String?,
        val status: String?,
        val season: String?,
        val seasonYear: Int?,
        val studio: String?,
        val nextAiringEpisode: AniListNextAiring? = null
    )

    /** One anime in a prequel/sequel chain (keyless AniList relations graph). */
    data class AniListFranchiseEntry(
        val anilistId: Int,
        val malId: Int?,
        val title: String,
        val cover: String?,
        val format: String?,
        val episodes: Int?,
        val year: Int?
    )

    /** One scheduled (or just-aired) episode from AniList's airing schedule. */
    @androidx.compose.runtime.Immutable
    data class AniListAiringEntry(
        val airingAtSec: Long,
        val episode: Int,
        val anilistId: Int,
        val malId: Int,
        val title: String,
        val cover: String?,
        val format: String?,
        val totalEpisodes: Int?
    )

    /** Combined main-line franchise chain + related movies resolved from AniList relations. */
    @androidx.compose.runtime.Immutable
    data class AniListFranchiseResult(
        val chain: List<AniListFranchiseEntry>,
        val movies: List<AniListFranchiseEntry>
    )

    private data class FranchiseNode(
        val entry: AniListFranchiseEntry,
        val prequels: List<Pair<Int, String?>>,
        val sequels: List<Pair<Int, String?>>,
        val parents: List<Pair<Int, String?>>,
        val relatedMovies: List<AniListFranchiseEntry>
    )

    data class AniListSeasonResult(
        val season: String,
        val seasonYear: Int,
        val media: List<AniListMedia>
    )

    data class AniListStreamingEpisode(
        val title: String?,
        val thumbnail: String?,
        val url: String?,
        val site: String?
    )

    data class AniListAnimeImages(
        val idMal: Int,
        val title: String?,
        val poster: String?,
        val posterOriginal: String?,
        val cover: String?,
        val coverOriginal: String?
    )

    private const val MEDIA_FIELDS = """
        id
        idMal
        title { romaji english native }
        description(asHtml: false)
        bannerImage
        coverImage { large extraLarge }
        genres
        episodes
        duration
        averageScore
        format
        status
        season
        seasonYear
        studios(isMain: true) { nodes { name } }
        nextAiringEpisode { episode airingAt }
    """

    private suspend fun executeGraphQl(query: String, variables: JSONObject = JSONObject()): JSONObject? =
        withContext(Dispatchers.IO) {
            if (accountsEnabled && !AniListBudget.available()) return@withContext null
            try {
                val payload = JSONObject().apply {
                    put("query", query)
                    put("variables", variables)
                }
                val request = Request.Builder()
                    .url(GRAPHQL_URL)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("User-Agent", CatalogConfig.DESKTOP_USER_AGENT)
                    .header("Origin", "https://anilist.co")
                    .header("Referer", "https://anilist.co/")
                    .build()

                CatalogConfig.httpClient.newCall(request).execute().use { response ->
                    if (accountsEnabled) AniListBudget.observe(response)
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body.string()
                    val root = JSONObject(body)
                    if (root.has("errors") && (root.optJSONArray("errors")?.length() ?: 0) > 0) {
                        return@withContext null
                    }
                    root.optJSONObject("data")
                }
            } catch (_: Exception) {
                null
            }
        }

    internal fun hasCachedMangaRelation(anilistId: Int?, malId: Int?): Boolean {
        val id = anilistId ?: malId ?: return false
        val field = if (anilistId == null) "idMal" else "id"
        return !CatalogCache.get<List<MangaRelation>>("manga-relations:$field:$id").isNullOrEmpty()
    }

    internal suspend fun mangaRelations(anilistId: Int?, malId: Int?): List<MangaRelation> {
        val id = anilistId ?: malId ?: return emptyList()
        val field = if (anilistId == null) "idMal" else "id"
        val key = "manga-relations-v2:$field:$id"
        CatalogCache.get<List<MangaRelation>>(key)?.let { return it }
        val node = "type format id idMal isAdult title { english romaji native } synonyms"
        val query = """
            query { Media($field: $id, type: ANIME) {
                relations { edges { relationType node {
                    $node relations { edges { relationType node { $node } } }
                } } }
            } }
        """.trimIndent()
        val edges = executeGraphQl(query)?.optJSONObject("Media")?.optJSONObject("relations")
            ?.optJSONArray("edges") ?: return emptyList()
        val matches = mangaSources(edges).ifEmpty {
            (0 until edges.length()).mapNotNull { edges.optJSONObject(it) }
                .filter { it.optString("relationType") in setOf("PREQUEL", "PARENT") }
                .flatMap { edge ->
                    edge.optJSONObject("node")?.optJSONObject("relations")?.optJSONArray("edges")
                        ?.let(::mangaSources).orEmpty()
                }.distinctBy { it.aniList }
        }
        CatalogCache.set(key, matches)
        return matches
    }

    private fun mangaSources(edges: org.json.JSONArray): List<MangaRelation> =
        (0 until edges.length()).mapNotNull { edges.optJSONObject(it) }
            .filter { it.optString("relationType") in setOf("ADAPTATION", "SOURCE") }
            .mapNotNull { it.optJSONObject("node") }
            .filter { !it.optBoolean("isAdult") && it.optString("type") == "MANGA" && it.optString("format") != "NOVEL" }
            .sortedBy { if (it.optString("format") == "MANGA") 0 else 1 }
            .mapNotNull { node ->
                val title = node.optJSONObject("title") ?: return@mapNotNull null
                val mangaId = node.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
                val aliases = node.optJSONArray("synonyms")
                val titles = listOf("english", "romaji", "native").filterNot { title.isNull(it) }
                    .map { title.optString(it) } +
                    List(minOf(aliases?.length() ?: 0, 4)) { aliases?.optString(it).orEmpty() }
                MangaRelation(mangaId, node.optInt("idMal").takeIf { it > 0 }, titles)
            }


    private fun parseMedia(obj: JSONObject): AniListMedia {
        val titleObj = obj.optJSONObject("title")
        val coverObj = obj.optJSONObject("coverImage")
        val genresArr = obj.optJSONArray("genres")
        val genres = mutableListOf<String>()
        if (genresArr != null) {
            for (i in 0 until genresArr.length()) {
                val g = genresArr.optString(i).trim()
                if (g.isNotBlank()) genres.add(g)
            }
        }
        val studioName = obj.optJSONObject("studios")
            ?.optJSONArray("nodes")
            ?.optJSONObject(0)
            ?.optString("name")
            ?.takeIf { it.isNotBlank() }

        val rawDesc = obj.optString("description", "").takeIf { it.isNotBlank() && it != "null" }
            ?.replace(Regex("<[^>]+>"), "")
            ?.replace("&quot;", "\"")
            ?.replace("&amp;", "&")
            ?.replace("&#39;", "'")
            ?.trim()

        val nextAiringObj = obj.optJSONObject("nextAiringEpisode")
        val nextAiring = nextAiringObj?.let { na ->
            val ep = na.optInt("episode", 0)
            val at = na.optLong("airingAt", 0L)
            if (ep > 0 && at > 0L) AniListNextAiring(episode = ep, airingAtSec = at) else null
        }

        return AniListMedia(
            id = obj.optInt("id", 0),
            idMal = if (obj.isNull("idMal")) null else obj.optInt("idMal").takeIf { it > 0 },
            titleRomaji = titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" },
            titleEnglish = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" },
            titleNative = titleObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" },
            description = rawDesc,
            bannerImage = obj.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
            coverLarge = coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
            coverExtraLarge = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" },
            genres = genres,
            episodes = if (obj.isNull("episodes")) null else obj.optInt("episodes").takeIf { it > 0 },
            duration = if (obj.isNull("duration")) null else obj.optInt("duration").takeIf { it > 0 },
            averageScore = if (obj.isNull("averageScore")) null else obj.optInt("averageScore").takeIf { it > 0 },
            format = obj.optString("format").takeIf { it.isNotBlank() && it != "null" },
            status = obj.optString("status").takeIf { it.isNotBlank() && it != "null" },
            season = obj.optString("season").takeIf { it.isNotBlank() && it != "null" },
            seasonYear = if (obj.isNull("seasonYear")) null else obj.optInt("seasonYear").takeIf { it > 0 },
            studio = studioName,
            nextAiringEpisode = nextAiring
        )
    }

    private fun parseMediaList(data: JSONObject?): List<AniListMedia> {
        val mediaArr = data?.optJSONObject("Page")?.optJSONArray("media") ?: return emptyList()
        val list = mutableListOf<AniListMedia>()
        for (i in 0 until mediaArr.length()) {
            val item = mediaArr.optJSONObject(i) ?: continue
            val parsed = parseMedia(item)
            if (parsed.id > 0) list.add(parsed)
        }
        return list
    }

    fun currentSeason(): Pair<String, Int> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val month = cal.get(Calendar.MONTH) + 1
        val year = cal.get(Calendar.YEAR)
        val season = when {
            month <= 3 -> "WINTER"
            month <= 6 -> "SPRING"
            month <= 9 -> "SUMMER"
            else -> "FALL"
        }
        return season to year
    }

    // ── Season Now ───────────────────────────────────────────────────────────

    suspend fun getSeasonNow(perPage: Int = 30, forceRefresh: Boolean = false): AniListSeasonResult {
        val (season, seasonYear) = currentSeason()
        val cacheKey = "anilist:season:$season:$seasonYear:$perPage"
        if (!forceRefresh) {
            CatalogCache.get<List<AniListMedia>>(cacheKey)?.let {
                return AniListSeasonResult(season, seasonYear, it)
            }
        }

        val query = """
            query (${'$'}season: MediaSeason, ${'$'}seasonYear: Int, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(season: ${'$'}season, seasonYear: ${'$'}seasonYear, type: ANIME, sort: POPULARITY_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("season", season)
            put("seasonYear", seasonYear)
            put("perPage", perPage)
        }
        val media = parseMediaList(executeGraphQl(query, vars))
        if (media.isNotEmpty()) {
            CatalogCache.set(cacheKey, media, CatalogCache.Bucket.EPISODES)
        }
        return AniListSeasonResult(season, seasonYear, media)
    }

    // ── Trending & Top Airing & Browse Catalog ───────────────────────────────

    suspend fun getTrending(page: Int = 1, perPage: Int = 20, forceRefresh: Boolean = false): List<AniListMedia> {
        val cacheKey = "anilist:trending:$page:$perPage"
        if (!forceRefresh) {
            CatalogCache.get<List<AniListMedia>>(cacheKey)?.let { return it }
        }

        val query = """
            query (${'$'}page: Int, ${'$'}perPage: Int) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                media(type: ANIME, sort: TRENDING_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
        }
        val media = parseMediaList(executeGraphQl(query, vars))
        if (media.isNotEmpty()) {
            CatalogCache.set(cacheKey, media, CatalogCache.Bucket.EPISODES)
        }
        return media
    }

    suspend fun getTopAiring(page: Int = 1, perPage: Int = 20, forceRefresh: Boolean = false): List<AniListMedia> {
        val cacheKey = "anilist:airing:$page:$perPage"
        if (!forceRefresh) {
            CatalogCache.get<List<AniListMedia>>(cacheKey)?.let { return it }
        }

        val query = """
            query (${'$'}page: Int, ${'$'}perPage: Int) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                media(type: ANIME, status: RELEASING, sort: POPULARITY_DESC, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
        }
        val media = parseMediaList(executeGraphQl(query, vars))
        if (media.isNotEmpty()) {
            CatalogCache.set(cacheKey, media, CatalogCache.Bucket.EPISODES)
        }
        return media
    }

    suspend fun browseCatalog(
        genre: String? = null,
        status: String? = null,
        sort: ExploreSort = ExploreSort.POPULAR,
        page: Int = 1,
        perPage: Int = 30
    ): List<AniListMedia> {
        val normGenre = genre?.takeIf { it.isNotBlank() && !it.equals("All", ignoreCase = true) }
        val aniStatus = when (status?.lowercase()) {
            "airing" -> "RELEASING"
            "completed" -> "FINISHED"
            "upcoming" -> "NOT_YET_RELEASED"
            else -> null
        }
        val aniSort = when (sort) {
            ExploreSort.TRENDING -> "TRENDING_DESC"
            ExploreSort.TOP_RATED -> "SCORE_DESC"
            ExploreSort.POPULAR, ExploreSort.SEASONAL -> "POPULARITY_DESC"
        }

        val cacheKey = "anilist:browse:${normGenre ?: "all"}:${aniStatus ?: "all"}:${sort.name}:$page:$perPage"
        CatalogCache.get<List<AniListMedia>>(cacheKey)?.let { return it }

        val varDecls = mutableListOf("${'$'}page: Int", "${'$'}perPage: Int")
        val args = mutableListOf("type: ANIME", "sort: $aniSort", "isAdult: false")
        val vars = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
        }
        if (sort == ExploreSort.SEASONAL) {
            val (season, seasonYear) = currentSeason()
            varDecls.add("${'$'}season: MediaSeason")
            varDecls.add("${'$'}seasonYear: Int")
            args.add("season: ${'$'}season")
            args.add("seasonYear: ${'$'}seasonYear")
            vars.put("season", season)
            vars.put("seasonYear", seasonYear)
        }
        if (normGenre != null) {
            varDecls.add("${'$'}genre: String")
            args.add("genre: ${'$'}genre")
            vars.put("genre", normGenre)
        }
        if (aniStatus != null) {
            varDecls.add("${'$'}status: MediaStatus")
            args.add("status: ${'$'}status")
            vars.put("status", aniStatus)
        }

        val query = """
            query (${varDecls.joinToString(", ")}) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                media(${args.joinToString(", ")}) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val media = parseMediaList(executeGraphQl(query, vars))
        if (media.isNotEmpty()) {
            CatalogCache.set(cacheKey, media, CatalogCache.Bucket.EPISODES)
        }
        return media
    }

    // ── Search ───────────────────────────────────────────────────────────────

    suspend fun searchAnime(queryText: String, perPage: Int = 20): List<AniListMedia> {
        val q = queryText.trim()
        if (q.isBlank()) return emptyList()
        val cacheKey = "anilist:search:${q.lowercase()}:$perPage"
        CatalogCache.get<List<AniListMedia>>(cacheKey)?.let { return it }

        val query = """
            query (${'$'}search: String, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(search: ${'$'}search, type: ANIME, sort: SEARCH_MATCH, isAdult: false) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("search", q)
            put("perPage", perPage)
        }
        val media = parseMediaList(executeGraphQl(query, vars))
        if (media.isNotEmpty()) {
            CatalogCache.set(cacheKey, media, CatalogCache.Bucket.EPISODES)
        }
        return media
    }

    // ── ID Mapping (MAL ID -> AniList ID / Media) ────────────────────────────

    suspend fun malToAnilist(malId: Int): Int? {
        val cacheKey = "mal2al:$malId"
        when (val cached = CatalogCache.lookup<Int>(cacheKey)) {
            is CatalogCache.CacheLookup.Hit -> return cached.value
            CatalogCache.CacheLookup.Miss -> Unit
        }

        val query = """
            query (${'$'}malId: Int) {
              Media(idMal: ${'$'}malId, type: ANIME) { id idMal }
            }
        """.trimIndent()
        val vars = JSONObject().apply { put("malId", malId) }
        val id = executeGraphQl(query, vars)?.optJSONObject("Media")?.optInt("id")?.takeIf { it > 0 }
        CatalogCache.set(cacheKey, id, CatalogCache.Bucket.MAPPING)
        return id
    }

    suspend fun getMediaByMalId(malId: Int): AniListMedia? {
        val cacheKey = "anilist:media:mal:$malId"
        when (val cached = CatalogCache.lookup<AniListMedia>(cacheKey)) {
            is CatalogCache.CacheLookup.Hit -> return cached.value
            CatalogCache.CacheLookup.Miss -> Unit
        }

        val query = """
            query (${'$'}malId: Int) {
              Media(idMal: ${'$'}malId, type: ANIME) {
                $MEDIA_FIELDS
              }
            }
        """.trimIndent()
        val vars = JSONObject().apply { put("malId", malId) }
        val mediaObj = executeGraphQl(query, vars)?.optJSONObject("Media")
        val media = mediaObj?.let { parseMedia(it) }?.takeIf { it.id > 0 }
        CatalogCache.set(cacheKey, media, CatalogCache.Bucket.MAPPING)
        return media
    }

    /**
     * Fetches the live next airing episode timestamp from AniList by AniList ID or MAL ID.
     * Cached briefly (20 min) and auto-invalidated once [airingAtSec] has passed.
     */
    suspend fun getNextAiringEpisode(
        anilistId: Int? = null,
        malId: Int? = null,
        forceRefresh: Boolean = false
    ): AniListNextAiring? {
        val validAl = anilistId?.takeIf { it > 0 }
        val validMal = malId?.takeIf { it > 0 }
        if (validAl == null && validMal == null) return null

        val cacheKey = "anilist:nextAiring:v1:${validAl ?: "mal_$validMal"}"
        val nowSec = System.currentTimeMillis() / 1000L
        if (!forceRefresh) {
            when (val cached = CatalogCache.lookup<AniListNextAiring>(cacheKey)) {
                is CatalogCache.CacheLookup.Hit -> {
                    val value = cached.value
                    if (value == null || value.airingAtSec > nowSec) return value
                    CatalogCache.remove(cacheKey)
                }
                CatalogCache.CacheLookup.Miss -> Unit
            }
        }

        val (query, vars) = if (validAl != null) {
            """
                query (${'$'}id: Int) {
                  Media(id: ${'$'}id, type: ANIME) {
                    nextAiringEpisode { episode airingAt }
                  }
                }
            """.trimIndent() to JSONObject().apply { put("id", validAl) }
        } else {
            """
                query (${'$'}malId: Int) {
                  Media(idMal: ${'$'}malId, type: ANIME) {
                    nextAiringEpisode { episode airingAt }
                  }
                }
            """.trimIndent() to JSONObject().apply { put("malId", validMal) }
        }

        val data = executeGraphQl(query, vars) ?: return null
        val na = data.optJSONObject("Media")?.optJSONObject("nextAiringEpisode")
        val nextAiring = na?.let {
            val ep = it.optInt("episode", 0)
            val at = it.optLong("airingAt", 0L)
            if (ep > 0 && at > nowSec) AniListNextAiring(episode = ep, airingAtSec = at) else null
        }
        CatalogCache.set(cacheKey, nextAiring, CatalogCache.Bucket.SCHEDULE)
        return nextAiring
    }

    // ── Airing schedule (release calendar + new-episode alerts) ──────────────

    /**
     * Every episode airing between [startSec] and [endSec] (unix seconds), sorted by time.
     * Keyless. Entries without a MAL id (cannot be opened in the app) and adult titles are dropped.
     * Returns null when the very first request fails, so callers can tell "nothing airs" from "offline".
     */
    suspend fun getAiringSchedule(
        startSec: Long,
        endSec: Long,
        useCache: Boolean = true
    ): List<AniListAiringEntry>? {
        val cacheKey = "anilist:airing:v1:${startSec / 900L}:${endSec / 900L}"
        if (useCache) CatalogCache.get<List<AniListAiringEntry>>(cacheKey)?.let { return it }

        val query = "query (\$start: Int, \$end: Int, \$page: Int) { " +
            "Page(page: \$page, perPage: 50) { " +
            "pageInfo { hasNextPage } " +
            "airingSchedules(airingAt_greater: \$start, airingAt_lesser: \$end, sort: TIME) { " +
            "airingAt episode " +
            "media { id idMal title { romaji english } coverImage { large extraLarge } format episodes isAdult } " +
            "} } }"

        val result = ArrayList<AniListAiringEntry>()
        val seen = HashSet<String>()
        var page = 1
        while (page <= 6) {
            val vars = JSONObject().apply {
                put("start", startSec)
                put("end", endSec)
                put("page", page)
            }
            val pageObj = executeGraphQl(query, vars)?.optJSONObject("Page")
            if (pageObj == null) {
                if (page == 1) return null
                break
            }
            val schedules = pageObj.optJSONArray("airingSchedules")
            if (schedules != null) {
                for (i in 0 until schedules.length()) {
                    val item = schedules.optJSONObject(i) ?: continue
                    val media = item.optJSONObject("media") ?: continue
                    if (media.optBoolean("isAdult", false)) continue
                    val malId = if (media.isNull("idMal")) 0 else media.optInt("idMal")
                    val anilistId = media.optInt("id")
                    if (malId <= 0 || anilistId <= 0) continue
                    val episode = item.optInt("episode")
                    if (episode <= 0) continue
                    if (!seen.add("$anilistId:$episode")) continue

                    val titleObj = media.optJSONObject("title")
                    val title = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: continue
                    val coverObj = media.optJSONObject("coverImage")
                    val cover = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }

                    result.add(
                        AniListAiringEntry(
                            airingAtSec = item.optLong("airingAt"),
                            episode = episode,
                            anilistId = anilistId,
                            malId = malId,
                            title = title,
                            cover = cover,
                            format = media.optString("format").takeIf { it.isNotBlank() && it != "null" },
                            totalEpisodes = if (media.isNull("episodes")) null else media.optInt("episodes").takeIf { it > 0 }
                        )
                    )
                }
            }
            if (pageObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) != true) break
            page++
        }

        result.sortBy { it.airingAtSec }
        if (useCache) CatalogCache.set(cacheKey, result, CatalogCache.Bucket.SCHEDULE)
        return result
    }

    // ── Franchise chain (prequel -> sequel) & related movies ─────────────────

    private const val FRANCHISE_FIELDS = """
        id
        idMal
        title { romaji english }
        coverImage { large extraLarge }
        format
        episodes
        seasonYear
        relations {
            edges {
                relationType
                node {
                    id
                    idMal
                    type
                    format
                    title { romaji english }
                    coverImage { large extraLarge }
                    episodes
                    seasonYear
                    isAdult
                }
            }
        }
    """

    private fun parseFranchiseEntry(media: JSONObject): AniListFranchiseEntry? {
        val id = media.optInt("id").takeIf { it > 0 } ?: return null
        val titleObj = media.optJSONObject("title")
        val title = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
            ?: titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
            ?: "Unknown"
        val coverObj = media.optJSONObject("coverImage")
        val cover = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
            ?: coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }

        return AniListFranchiseEntry(
            anilistId = id,
            malId = if (media.isNull("idMal")) null else media.optInt("idMal").takeIf { it > 0 },
            title = title,
            cover = cover,
            format = media.optString("format").takeIf { it.isNotBlank() && it != "null" },
            episodes = if (media.isNull("episodes")) null else media.optInt("episodes").takeIf { it > 0 },
            year = if (media.isNull("seasonYear")) null else media.optInt("seasonYear").takeIf { it > 0 }
        )
    }

    private suspend fun fetchFranchiseNode(argName: String, value: Int): FranchiseNode? {
        val query = "query (\$v: Int) { Media($argName: \$v, type: ANIME) { $FRANCHISE_FIELDS } }"
        val vars = JSONObject().apply { put("v", value) }
        val media = executeGraphQl(query, vars)?.optJSONObject("Media") ?: return null
        val entry = parseFranchiseEntry(media) ?: return null

        val prequels = ArrayList<Pair<Int, String?>>()
        val sequels = ArrayList<Pair<Int, String?>>()
        val parents = ArrayList<Pair<Int, String?>>()
        val relatedMovies = ArrayList<AniListFranchiseEntry>()
        val edges = media.optJSONObject("relations")?.optJSONArray("edges")
        if (edges != null) {
            for (i in 0 until edges.length()) {
                val edge = edges.optJSONObject(i) ?: continue
                val node = edge.optJSONObject("node") ?: continue
                if (node.optString("type") != "ANIME" || node.optBoolean("isAdult", false)) continue
                val nodeId = node.optInt("id").takeIf { it > 0 } ?: continue
                val nodeFormat = node.optString("format").takeIf { it.isNotBlank() && it != "null" }
                when (edge.optString("relationType")) {
                    "PREQUEL" -> prequels.add(nodeId to nodeFormat)
                    "SEQUEL" -> sequels.add(nodeId to nodeFormat)
                    "PARENT" -> parents.add(nodeId to nodeFormat)
                }
                if (nodeFormat == "MOVIE") {
                    parseFranchiseEntry(node)?.takeIf { it.malId != null }?.let { relatedMovies.add(it) }
                }
            }
        }
        return FranchiseNode(entry, prequels, sequels, parents, relatedMovies)
    }

    private fun isMainSeriesFormat(format: String?): Boolean =
        format == "TV" || format == "TV_SHORT" || format == "ONA"

    /** Prefer a main-line show (TV / short / ONA) over movies, OVAs and specials when a node has several links. */
    private fun pickFranchiseLink(links: List<Pair<Int, String?>>, visited: Set<Int>): Int? {
        val open = links.filter { it.first !in visited }
        if (open.isEmpty()) return null
        return (open.firstOrNull { isMainSeriesFormat(it.second) } ?: open.first()).first
    }

    /**
     * Walks the prequel -> sequel chain around [malId] and collects all related anime movies
     * (`SIDE_STORY`, `SPIN_OFF`, `SEQUEL`, `PREQUEL`, `PARENT`, `ALTERNATIVE`, `SUMMARY`, `OTHER`).
     * Keyless; cached for 24h under v2.
     */
    suspend fun getFranchiseWithMovies(malId: Int): AniListFranchiseResult {
        val cacheKey = "anilist:franchise:v2:mal:$malId"
        CatalogCache.get<AniListFranchiseResult>(cacheKey)?.let { return it }

        val start = fetchFranchiseNode("idMal", malId)
            ?: return AniListFranchiseResult(emptyList(), emptyList())

        val moviesByMalId = LinkedHashMap<Int, AniListFranchiseEntry>()
        fun recordNodeMovies(node: FranchiseNode) {
            if (node.entry.format == "MOVIE") {
                node.entry.malId?.let { id -> moviesByMalId.putIfAbsent(id, node.entry) }
            }
            for (movie in node.relatedMovies) {
                movie.malId?.let { id -> moviesByMalId.putIfAbsent(id, movie) }
            }
        }

        recordNodeMovies(start)

        // If opened directly on a movie/OVA with a TV PARENT (side-story link), anchor on the TV series
        // so both Seasons and sibling Movies across the franchise populate automatically.
        val hasDirectSeriesChain = isMainSeriesFormat(start.entry.format) ||
            start.prequels.any { isMainSeriesFormat(it.second) } ||
            start.sequels.any { isMainSeriesFormat(it.second) }
        val anchor: FranchiseNode = if (!hasDirectSeriesChain && start.parents.isNotEmpty()) {
            val parentId = pickFranchiseLink(start.parents, setOf(start.entry.anilistId))
            val parentNode = parentId?.let { fetchFranchiseNode("id", it) }
            if (parentNode != null) {
                recordNodeMovies(parentNode)
                parentNode
            } else {
                start
            }
        } else {
            start
        }

        val visited = mutableSetOf(anchor.entry.anilistId)
        val before = ArrayList<AniListFranchiseEntry>()
        var cursor = anchor
        var hops = 0
        while (hops < 8) {
            val prevId = pickFranchiseLink(cursor.prequels, visited) ?: break
            val prev = fetchFranchiseNode("id", prevId) ?: break
            visited += prev.entry.anilistId
            recordNodeMovies(prev)
            before.add(0, prev.entry)
            cursor = prev
            hops++
        }

        val chain = ArrayList<AniListFranchiseEntry>(before)
        chain += anchor.entry
        cursor = anchor
        hops = 0
        while (hops < 12) {
            val nextId = pickFranchiseLink(cursor.sequels, visited) ?: break
            val next = fetchFranchiseNode("id", nextId) ?: break
            visited += next.entry.anilistId
            recordNodeMovies(next)
            chain += next.entry
            cursor = next
            hops++
        }

        // If opened directly on a movie that chained to other movies (e.g. a multi-part movie trilogy)
        // and anchor switched to its parent TV show, also walk any movie sequels/prequels from start.
        if (anchor.entry.anilistId != start.entry.anilistId && start.entry.format == "MOVIE") {
            val movieVisited = mutableSetOf(start.entry.anilistId)
            for (forward in listOf(false, true)) {
                var mCursor = start
                var mHops = 0
                while (mHops < 6) {
                    val links = if (forward) mCursor.sequels else mCursor.prequels
                    val nextId = links.firstOrNull { it.second == "MOVIE" && it.first !in movieVisited }?.first ?: break
                    val nextNode = fetchFranchiseNode("id", nextId) ?: break
                    movieVisited += nextNode.entry.anilistId
                    recordNodeMovies(nextNode)
                    mCursor = nextNode
                    mHops++
                }
            }
        }

        val sortedMovies = moviesByMalId.values.sortedWith(
            compareBy<AniListFranchiseEntry>({ it.year ?: Int.MAX_VALUE }, { it.anilistId })
        )
        val result = AniListFranchiseResult(chain = chain, movies = sortedMovies)
        CatalogCache.set(cacheKey, result, CatalogCache.Bucket.MAPPING)
        return result
    }

    /**
     * The whole prequel -> sequel chain this anime belongs to, oldest first (including this anime).
     * Keyless; one small AniList request per hop, cached for 24h.
     */
    suspend fun getFranchise(malId: Int): List<AniListFranchiseEntry> =
        getFranchiseWithMovies(malId).chain

    // ── Top Banners (malId -> bannerImage) ───────────────────────────────────

    suspend fun getTopBanners(limit: Int = 100): Map<Int, String> {
        val cacheKey = "anilist:top-banners:$limit"
        CatalogCache.get<Map<Int, String>>(cacheKey)?.let { return it }

        val query = """
            query (${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                media(type: ANIME, sort: POPULARITY_DESC, isAdult: false) {
                  idMal
                  bannerImage
                }
              }
            }
        """.trimIndent()

        val map = LinkedHashMap<Int, String>()
        val pages = ((limit + 49) / 50).coerceAtLeast(1)
        for (page in 1..pages) {
            val vars = JSONObject().apply { put("page", page) }
            val pageObj = executeGraphQl(query, vars)?.optJSONObject("Page") ?: break
            val arr = pageObj.optJSONArray("media") ?: break
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val idMal = if (m.isNull("idMal")) null else m.optInt("idMal").takeIf { it > 0 }
                val banner = m.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" }
                if (idMal != null && banner != null) {
                    map[idMal] = banner
                }
            }
            if (!pageObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false)!!) break
        }
        if (map.isNotEmpty()) {
            CatalogCache.set(cacheKey, map, CatalogCache.Bucket.MAPPING)
        }
        return map
    }

    // ── Streaming Episodes (last-resort episode title + thumbnail fallback) ──

    suspend fun getStreamingEpisodes(malId: Int): List<AniListStreamingEpisode> {
        val cacheKey = "anilist:episodes:$malId"
        CatalogCache.get<List<AniListStreamingEpisode>>(cacheKey)?.let { return it }

        val query = """
            query (${'$'}malId: Int) {
              Media(idMal: ${'$'}malId, type: ANIME) {
                streamingEpisodes { title thumbnail url site }
              }
            }
        """.trimIndent()
        val vars = JSONObject().apply { put("malId", malId) }
        val arr = executeGraphQl(query, vars)
            ?.optJSONObject("Media")
            ?.optJSONArray("streamingEpisodes")
            ?: return emptyList()

        val list = mutableListOf<AniListStreamingEpisode>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                AniListStreamingEpisode(
                    title = obj.optString("title").takeIf { it.isNotBlank() && it != "null" },
                    thumbnail = obj.optString("thumbnail").takeIf { it.isNotBlank() && it != "null" },
                    url = obj.optString("url").takeIf { it.isNotBlank() && it != "null" },
                    site = obj.optString("site").takeIf { it.isNotBlank() && it != "null" }
                )
            )
        }
        CatalogCache.set(cacheKey, list, CatalogCache.Bucket.EPISODES)
        return list
    }

    fun matchAnilistEpisode(episodes: List<AniListStreamingEpisode>, epNum: Int): AniListStreamingEpisode? {
        val epRegex = Regex("(?:episode|ep\\.?)\\s*(\\d+)", RegexOption.IGNORE_CASE)
        return episodes.firstOrNull { ep ->
            val m = epRegex.find(ep.title.orEmpty())
            m?.groupValues?.getOrNull(1)?.toIntOrNull() == epNum
        }
    }

    // ── Anime Images (poster + banner art fallback) ──────────────────────────

    suspend fun getAnimeImages(malId: Int): AniListAnimeImages? {
        val cacheKey = "anilist:images:$malId"
        when (val cached = CatalogCache.lookup<AniListAnimeImages>(cacheKey)) {
            is CatalogCache.CacheLookup.Hit -> return cached.value
            CatalogCache.CacheLookup.Miss -> Unit
        }

        val query = """
            query (${'$'}malId: Int) {
              Media(idMal: ${'$'}malId, type: ANIME) {
                idMal
                title { romaji english }
                coverImage { large extraLarge }
                bannerImage
              }
            }
        """.trimIndent()
        val vars = JSONObject().apply { put("malId", malId) }
        val media = executeGraphQl(query, vars)?.optJSONObject("Media")
        if (media == null) {
            CatalogCache.set(cacheKey, null, CatalogCache.Bucket.MAPPING)
            return null
        }

        val coverObj = media.optJSONObject("coverImage")
        val titleObj = media.optJSONObject("title")
        val poster = coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" }
            ?: coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" }
        val posterOriginal = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" } ?: poster
        val cover = media.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" }

        if (poster == null && cover == null) {
            CatalogCache.set(cacheKey, null, CatalogCache.Bucket.MAPPING)
            return null
        }

        val result = AniListAnimeImages(
            idMal = malId,
            title = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                ?: titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" },
            poster = poster,
            posterOriginal = posterOriginal,
            cover = cover,
            coverOriginal = cover
        )
        CatalogCache.set(cacheKey, result, CatalogCache.Bucket.MAPPING)
        return result
    }
}
