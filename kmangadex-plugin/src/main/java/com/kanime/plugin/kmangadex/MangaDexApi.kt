package com.kanime.plugin.kmangadex

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

internal class MangaDexFailure(message: String) : Exception(message)

private fun JSONObject.field(key: String) = if (isNull(key)) "" else optString(key).trim()
private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

internal class MangaDexApi {
    private var nextRequest = 0L
    private var nextChapter = 0L
    private var blockedUntil = 0L

    // Serialize calls from Binder threads and keep below the public API and chapter limits.
    @Synchronized
    private fun request(path: String): String {
        val now = System.currentTimeMillis()
        val chapter = path.startsWith("/at-home/")
        if (blockedUntil > now) throw MangaDexFailure("MangaDex is limiting requests. Try again later.")
        val wait = maxOf(nextRequest, if (chapter) nextChapter else 0L) - now
        if (wait > 0) Thread.sleep(wait.coerceAtMost(1600))
        nextRequest = System.currentTimeMillis() + 260
        if (chapter) nextChapter = System.currentTimeMillis() + 1600
        val connection = URL("https://api.mangadex.org$path").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "KAnime-KMangaDex/1.1.0 (Android)")
            connection.setRequestProperty("Accept", "application/json, text/plain")
            when (val status = connection.responseCode) {
                200 -> Unit
                401, 403 -> throw MangaDexFailure("MangaDex restricted guest access. Try later or visit MangaDex.")
                404, 410 -> throw MangaDexFailure("This title or chapter is no longer available on MangaDex.")
                429 -> {
                    val retry = connection.getHeaderField("Retry-After")?.toLongOrNull() ?: 60L
                    blockedUntil = maxOf(System.currentTimeMillis() + retry.coerceIn(1, 86400) * 1000,
                        (connection.getHeaderField("X-RateLimit-Retry-After")?.toLongOrNull() ?: 0L) * 1000)
                    throw MangaDexFailure("MangaDex request limit reached. Try again later.")
                }
                else -> throw MangaDexFailure("MangaDex returned HTTP $status. Try again later.")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun ping() {
        if (!request("/ping").trim().equals("pong", true)) throw MangaDexFailure("MangaDex is unavailable.")
    }

    private fun id(value: String) = UUID.fromString(value).toString()

    fun search(title: String): JSONObject {
        require(title.isNotBlank() && title.length <= 300)
        val query = URLEncoder.encode(title.trim(), "UTF-8")
        val response = JSONObject(request("/manga?title=$query&limit=50&includes[]=cover_art" +
            "&contentRating[]=safe&contentRating[]=suggestive&order[relevance]=desc"))
        val matches = response.getJSONArray("data").objects().map { series(it) }
        return JSONObject().put("items", JSONArray(matches))
    }

    fun details(manga: String): JSONObject =
        series(JSONObject(request("/manga/${id(manga)}?includes[]=cover_art")).getJSONObject("data"))

    private fun series(data: JSONObject): JSONObject {
        val key = id(data.getString("id"))
        val attr = data.getJSONObject("attributes")
        if (attr.field("contentRating") !in setOf("safe", "suggestive")) {
            throw MangaDexFailure("This title is unavailable.")
        }
        val title = attr.getJSONObject("title")
        val names = (listOf(title) + attr.optJSONArray("altTitles")?.objects().orEmpty())
            .flatMap { obj -> obj.keys().asSequence().map { obj.field(it) }.toList() }
            .filter { it.isNotBlank() }.distinct().take(60)
        val links = attr.optJSONObject("links")
        val cover = data.getJSONArray("relationships").objects()
            .firstOrNull { it.field("type") == "cover_art" }?.optJSONObject("attributes")?.field("fileName")
        return JSONObject().apply {
            put("id", key)
            put("title", title.field("en").ifBlank { names.firstOrNull() ?: "Untitled" })
            put("aliases", JSONArray(names))
            put("status", attr.field("status"))
            put("lastChapter", attr.field("lastChapter"))
            put("derivative", attr.optJSONArray("tags")?.objects().orEmpty().any { tag ->
                tag.optJSONObject("attributes")?.optJSONObject("name")?.field("en") in
                    setOf("Doujinshi", "Fan Colored")
            })
            put("anilistId", links?.optInt("al"))
            put("malId", links?.optInt("mal"))
            if (!cover.isNullOrBlank()) put("cover", "https://uploads.mangadex.org/covers/$key/$cover.256.jpg")
        }
    }

    fun chapters(manga: String, language: String?, offset: Int, descending: Boolean): JSONObject {
        val response = JSONObject(request(feedPath(id(manga), language, offset, descending)))
        return parseFeed(response, language)
    }

    fun pages(chapter: String): JSONObject {
        val response = JSONObject(request("/at-home/server/${id(chapter)}?forcePort443=true"))
        val base = response.getString("baseUrl").trimEnd('/')
        require(base.startsWith("https://"))
        val info = response.getJSONObject("chapter")
        val hash = info.getString("hash")
        val files = info.getJSONArray("data")
        if (files.length() == 0) throw MangaDexFailure("This chapter has no readable pages.")
        return JSONObject().put("pages", JSONArray((0 until files.length()).map {
            "$base/data/$hash/${files.getString(it)}"
        }))
    }
}

// Add verified scanlation group opt-outs here so MangaDex excludes their releases before pagination.
private val excludedGroupIds = setOf<String>()

private val languageCode = Regex("[a-z]{2,3}(-[a-z]{2,3})?")

internal fun feedPath(id: String, language: String?, offset: Int, descending: Boolean): String {
    require((language == null || language.matches(languageCode)) && offset in 0..9950)
    val order = if (descending) "desc" else "asc"
    val filter = if (language == null) "" else "&translatedLanguage[]=$language"
    // Return compact records in bounded Binder transactions, including other translations.
    val limit = if (language == null) 250 else 50
    return "/manga/$id/feed?limit=$limit&offset=$offset$filter&includes[]=scanlation_group" +
        "&order[chapter]=$order&order[volume]=$order&order[publishAt]=$order" +
        excludedGroupIds.joinToString("") { "&excludedGroups[]=$it" }
}

internal fun parseFeed(response: JSONObject, language: String?): JSONObject {
    val rows = response.getJSONArray("data").objects()
    val items = rows.mapNotNull { row ->
        val attr = row.getJSONObject("attributes")
        val code = attr.field("translatedLanguage")
        if (!code.matches(languageCode) || (language != null && code != language)) return@mapNotNull null
        val available = !attr.optBoolean("isUnavailable") && attr.field("externalUrl").isBlank() &&
            attr.optInt("pages") > 0
        // Older clients only ask for one language and expect every row to be readable.
        if (!available && language != null) return@mapNotNull null
        val credits = row.optJSONArray("relationships")?.objects().orEmpty()
            .filter { it.field("type") == "scanlation_group" }
            .mapNotNull { it.optJSONObject("attributes")?.field("name") }.filter { it.isNotBlank() }
        JSONObject().apply {
            put("id", row.getString("id"))
            put("number", attr.field("chapter").take(32))
            put("volume", attr.field("volume").take(32))
            put("title", attr.field("title").take(240))
            put("group", credits.joinToString(", ").take(240))
            put("language", code)
            put("available", available)
        }
    }
    return JSONObject().put("items", JSONArray(items)).put("total", response.getInt("total"))
        .put("limit", response.getInt("limit"))
}
