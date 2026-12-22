package com.kanime.app.data.anilist

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class ListFailure(val code: Int, message: String) : IOException(message)

internal object AniListBudget {
    @Volatile private var until = 0L
    fun available() = System.currentTimeMillis() >= until

    @Synchronized fun observe(r: Response) {
        val now = System.currentTimeMillis()
        val reset = r.header("X-RateLimit-Reset")?.toLongOrNull()?.times(1000)
        if (r.code == 429 || r.header("X-RateLimit-Remaining") == "0") {
            val retry = r.header("Retry-After")?.toLongOrNull()?.let { now + it * 1000 }
            until = maxOf(until, retry ?: reset ?: (now + 60_000))
        }
    }
}

internal object AniListNetwork {
    private val http = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(22, TimeUnit.SECONDS).build()
    const val mediaFields = """id type idMal title { userPreferred english native romaji }
        coverImage { large } format season startDate { year } episodes chapters status nextAiringEpisode { episode airingAt }"""
    private const val entryFields = """id updatedAt status progress progressVolumes score repeat private notes customLists
        startedAt { year month day } completedAt { year month day } media { $mediaFields }"""

    fun request(token: String, query: String, vars: JSONObject = JSONObject()): JSONObject {
        if (!AniListBudget.available()) throw ListFailure(429, "AniList is rate limiting requests. Try again shortly.")
        val body = JSONObject().put("query", query).put("variables", vars).toString()
        val request = Request.Builder().url("https://graphql.anilist.co")
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $token").build()
        http.newCall(request).execute().use { r ->
            AniListBudget.observe(r)
            val root = try { JSONObject(r.body.string()) } catch (_: org.json.JSONException) { JSONObject() }
            val error = root.optJSONArray("errors")?.optJSONObject(0)
            if (!r.isSuccessful || error != null || root.isNull("data")) {
                val code = when {
                    error?.str("message")?.contains("invalid token", true) == true -> 401
                    !r.isSuccessful -> r.code
                    else -> error?.optInt("status", 400) ?: 502
                }
                throw ListFailure(code, when (code) {
                    401 -> "Your AniList session expired. Reconnect to continue."
                    429 -> "AniList is busy. Changes will retry after the rate limit resets."
                    400, 422 -> "AniList rejected the request. Review the entry and retry."
                    else -> "AniList is unavailable ($code). Try again later."
                })
            }
            return root.getJSONObject("data")
        }
    }

    fun viewer(token: String, old: Account): Account {
        val v = request(token, """query { Viewer { id name avatar { medium }
            mediaListOptions { scoreFormat animeList { customLists } mangaList { customLists } }
            statistics { anime { count episodesWatched } manga { count chaptersRead } } } }""").optJSONObject("Viewer")
            ?: throw ListFailure(401, "AniList couldn't verify your account. Sign in again.")
        if (old.viewer != 0 && old.viewer != v.getInt("id"))
            throw ListFailure(401, "Different AniList account. Disconnect the previous account first.")
        val options = v.getJSONObject("mediaListOptions")
        val stats = v.optJSONObject("statistics")
        return old.copy(viewer = v.getInt("id"), name = v.getString("name"),
            avatar = v.optJSONObject("avatar")?.str("medium").orEmpty(), scale = options.str("scoreFormat"),
            animeLists = options.optJSONObject("animeList")?.optJSONArray("customLists").strings(),
            mangaLists = options.optJSONObject("mangaList")?.optJSONArray("customLists").strings(),
            stats = "${stats?.optJSONObject("anime")?.optInt("episodesWatched") ?: 0} episodes watched · " +
                "${stats?.optJSONObject("manga")?.optInt("chaptersRead") ?: 0} chapters read",
            expired = false, error = "")
    }

    private fun parse(o: JSONObject): Entry {
        val fields = buildMap {
            put("status", o.str("status"))
            for (k in listOf("progress", "progressVolumes", "repeat")) put(k, o.optInt(k).toString())
            put("score", o.optDouble("score", 0.0).toString())
            put("private", o.optBoolean("private").toString())
            put("notes", o.str("notes"))
            val lists = o.optJSONObject("customLists") ?: JSONObject()
            put("customLists", JSONArray(lists.keys().asSequence().filter { lists.optBoolean(it) }.sorted().toList()).toString())
            for (k in listOf("startedAt", "completedAt")) {
                val date = o.optJSONObject(k)
                put(k, listOf("year", "month", "day").joinToString("-") { date?.str(it).orEmpty() }.trimEnd('-'))
            }
        }
        return Entry(Media.parse(o.getJSONObject("media")), o.getInt("id"), o.optLong("updatedAt"), fields)
    }

    fun page(token: String, user: Int, type: String, page: Int): Pair<List<Entry>, Boolean> {
        val p = request(token, """query { Page(page:$page,perPage:50) { pageInfo { hasNextPage }
            mediaList(userId:$user,type:$type,sort:UPDATED_TIME_DESC) { $entryFields } } }""").getJSONObject("Page")
        return p.getJSONArray("mediaList").objects().map(::parse) to p.getJSONObject("pageInfo").getBoolean("hasNextPage")
    }

    fun single(token: String, viewer: Int, media: Media): Entry? {
        val rows = request(token, """query { Page(perPage:1) {
            mediaList(userId:$viewer,mediaId:${media.id}) { $entryFields } } }""")
            .getJSONObject("Page").getJSONArray("mediaList")
        return rows.optJSONObject(0)?.let(::parse)
    }

    fun find(token: String, t: Target): List<Media> {
        val type = if (t.manga) "MANGA" else "ANIME"
        val arg = when {
            t.id != null -> "id:${t.id}"
            t.mal != null -> "idMal:${t.mal}"
            else -> "search:\$text"
        }
        val search = t.id == null && t.mal == null
        val params = if (search) "(\$text:String!)" else ""
        return request(token, "query$params { Page(perPage:15) { media(type:$type,$arg) { $mediaFields } } }",
            if (search) JSONObject().put("text", t.title) else JSONObject())
            .getJSONObject("Page").getJSONArray("media").objects().map(Media::parse)
    }

    fun write(token: String, edit: Pending, remote: Entry?): Entry? {
        if (edit.delete) {
            val result = request(token, "mutation { DeleteMediaListEntry(id:${requireNotNull(remote).entryId}) { deleted } }")
            if (!result.getJSONObject("DeleteMediaListEntry").getBoolean("deleted")) throw ListFailure(400, "Delete failed.")
            return null
        }
        val args = mutableListOf(remote?.let { "id:${it.entryId}" } ?: "mediaId:${edit.base.media.id}")
        val vars = JSONObject()
        val types = edit.changes.map { (k, v) ->
            val (type, value) = when (k) {
                "status" -> "MediaListStatus" to v
                "notes" -> "String" to v
                "progress", "repeat", "progressVolumes" -> "Int" to v.toInt()
                "private" -> "Boolean" to v.toBoolean()
                "score" -> "Float" to v.toDouble()
                "customLists" -> "[String]" to JSONArray(v)
                "startedAt", "completedAt" -> "FuzzyDateInput" to JSONObject().apply {
                    val parts = v.split("-")
                    listOf("year","month","day").forEachIndexed { i, name ->
                        put(name, parts.getOrNull(i)?.toIntOrNull() ?: JSONObject.NULL)
                    }
                }
                else -> error("Unknown field")
            }
            args.add("$k:\$$k")
            vars.put(k, value)
            "\$$k:$type"
        }
        val query = "mutation(${types.joinToString()}) { SaveMediaListEntry(${args.joinToString()}) { $entryFields } }"
        return parse(request(token, query, vars).getJSONObject("SaveMediaListEntry"))
    }
}
