package com.kanime.plugin.kmangafire

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder

internal const val SITE = "https://mangafire.to"
private val seriesPath = Regex("""/title/[A-Za-z0-9_-]+""")
private val chapterPath = Regex("""(/title/[A-Za-z0-9_-]+)/chapter/[A-Za-z0-9_-]+""")
private val publicHost = Regex("""(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}""")

internal class MangaFireFailure(message: String) : Exception(message)

internal data class Request(
    val path: String,
    val operation: String,
    val offset: Int = 0,
    val descending: Boolean = false,
    val refresh: Boolean = false
)

internal fun interface MangaFireSite {
    fun read(request: Request): JSONObject
}

internal class MangaFireApi(private val site: MangaFireSite) {
    fun ping() {
        site.read(Request("/browse", "search", refresh = true))
    }

    fun search(query: String): JSONObject {
        require(query.isNotBlank() && query.length <= 300)
        val keyword = URLEncoder.encode(query.trim().take(250), "UTF-8")
        val rows = site.read(Request("/browse?keyword=$keyword&sort=relevance%3Adesc", "search"))
            .getJSONArray("items")
        val matches = linkedMapOf<String, JSONObject>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val id = row.optString("id")
            if (seriesPath.matches(id) && row.optString("title").isNotBlank()) {
                matches[id] = series(id, row)
            }
        }
        if (rows.length() > 0 && matches.isEmpty()) throw MangaFireFailure("Invalid MangaFire search results.")
        return JSONObject().put("items", JSONArray(matches.values.toList()))
    }

    fun details(path: String): JSONObject {
        require(seriesPath.matches(path))
        return series(path, site.read(Request(path, "details")))
    }

    private fun series(path: String, row: JSONObject): JSONObject {
        val title = row.getString("title").trim()
        if (title.isEmpty()) throw MangaFireFailure("MangaFire title unavailable.")
        return JSONObject().apply {
            put("id", path)
            put("title", title)
            put("status", row.optString("status"))
            put("cover", row.optString("cover").takeIf(::validImage).orEmpty())
            put("aliases", row.optJSONArray("aliases") ?: JSONArray())
            for (key in listOf("anilistId", "malId")) {
                row.optInt(key).takeIf { it > 0 }?.let { put(key, it) }
            }
            put("derivative", title.contains("Colored", true) || title.contains("Doujinshi", true))
        }
    }

    fun chapters(path: String, language: String?, offset: Int, descending: Boolean, refresh: Boolean): JSONObject {
        require(seriesPath.matches(path) && offset in 0..10000)
        if (language != null && language != "en") {
            return JSONObject().put("items", JSONArray()).put("total", 0).put("limit", 1)
        }
        val batch = site.read(Request(path, "chapters", offset, descending, refresh))
        val rows = batch.getJSONArray("items")
        val total = batch.getInt("total")
        val limit = batch.getInt("limit")
        if (limit !in 1..250 || total < 0 || rows.length() != (total - offset).coerceIn(0, limit)) {
            throw MangaFireFailure("MangaFire's chapter list changed. Refresh and retry.")
        }
        val chapters = JSONArray()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val id = row.getString("id")
            if (chapterPath.matchEntire(id)?.groupValues?.get(1) != path || row.getString("language") != "en") {
                throw MangaFireFailure("Unexpected MangaFire chapter.")
            }
            chapters.put(JSONObject().apply {
                put("id", id)
                put("number", row.getString("number"))
                put("title", row.optString("title"))
                put("volume", row.optString("volume"))
                put("group", row.optString("group"))
                put("language", "en")
                put("available", true)
            })
        }
        return JSONObject().put("items", chapters).put("total", total).put("limit", limit)
    }

    fun pages(path: String): JSONObject {
        require(chapterPath.matches(path))
        val images = site.read(Request(path, "pages")).getJSONArray("pages")
        if (images.length() == 0 || (0 until images.length()).any { !validImage(images.optString(it)) }) {
            throw MangaFireFailure("MangaFire returned an incomplete chapter.")
        }
        return JSONObject().put("pages", images).put("referer", "$SITE/")
    }

    private fun validImage(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            publicHost.matches(host) && !host.endsWith(".local") && !host.endsWith(".internal")
    }
}
