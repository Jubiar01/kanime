package com.kanime.plugin.kmangapill

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import java.net.URLEncoder

internal class MangaPillFailure(message: String) : Exception(message)

private const val SITE = "https://mangapill.com"
private const val LIMIT = 250
private val seriesPath = Regex("""/manga/(\d+)/[a-zA-Z0-9._~-]+""")
private val chapterPath = Regex("""/chapters/(\d+)-\d+/[a-zA-Z0-9._~-]+""")
private val numberPattern = Regex("""^Chapter\s+(\d+(?:\.\d+)?)\b""", RegexOption.IGNORE_CASE)

internal class MangaPillApi {
    private var cached: Listing? = null
    private var expires = 0L

    private fun load(path: String): Document {
        val response = Jsoup.connect(SITE + path)
            .userAgent("KAnime-Manga/1.0.0 (Android)")
            .timeout(18000).maxBodySize(6 * 1024 * 1024)
            .followRedirects(false).ignoreHttpErrors(true).execute()
        if (response.statusCode() != 200) throw MangaPillFailure("MangaPill returned HTTP ${response.statusCode()}.")
        return response.parse()
    }

    fun ping() {
        if (load("/").selectFirst("a[href^=/manga/]") == null) throw MangaPillFailure("MangaPill is unavailable.")
    }

    fun search(query: String): JSONObject {
        require(query.isNotBlank() && query.length <= 300)
        val doc = load("/search?q=" + URLEncoder.encode(query.trim(), "UTF-8"))
        return JSONObject().put("items", JSONArray(parseSearch(doc)))
    }

    // A series page contains every chapter. Keep one parsed listing across Binder batches.
    @Synchronized
    private fun listing(path: String): Listing {
        require(seriesPath.matches(path))
        cached?.takeIf { it.path == path && System.nanoTime() < expires }?.let { return it }
        val result = parseListing(path, load(path))
        cached = result
        expires = System.nanoTime() + 120_000_000_000L
        return result
    }

    fun details(path: String) = listing(path).info

    fun chapters(path: String, language: String?, offset: Int, descending: Boolean): JSONObject {
        require(offset in 0..10000)
        val rows = if (language == null || language == "en") listing(path).chapters else emptyList()
        val ordered = if (descending) rows.asReversed() else rows
        return JSONObject().put("total", rows.size).put("limit", LIMIT)
            .put("items", JSONArray(ordered.drop(offset).take(LIMIT)))
    }

    fun pages(path: String): JSONObject {
        require(chapterPath.matches(path))
        return parsePages(path, load(path))
    }
}

internal data class Listing(val path: String, val info: JSONObject, val chapters: List<JSONObject>)

private fun series(path: String, title: String, cover: String, status: String): JSONObject =
    JSONObject().apply {
        put("id", path)
        put("title", title)
        put("cover", cover)
        put("status", status)
        put("aliases", JSONArray())
        // Canonical identifiers for the original serialization, excluding color and spin-off editions.
        if (path == "/manga/2/one-piece" && title.equals("One Piece", true)) {
            put("anilistId", 30013)
            put("malId", 13)
        }
        put("derivative", title.contains("Digital Colored Comics", true) || title.contains("Doujinshi", true))
    }

internal fun parseSearch(doc: Document): List<JSONObject> {
    val matches = linkedMapOf<String, JSONObject>()
    val covers = mutableMapOf<String, String>()
    for (link in doc.select("a[href^=/manga/]")) {
        val path = link.attr("href")
        if (!seriesPath.matches(path)) continue
        link.selectFirst("img[data-src]")?.let { covers[path] = it.attr("data-src") }
        val title = link.selectFirst("div")?.text()?.trim().orEmpty()
        if (title.isBlank() || path in matches) continue
        matches[path] = series(path, title, covers[path].orEmpty(), "")
        if (matches.size == 50) break
    }
    return matches.values.toList()
}

internal fun parseListing(path: String, doc: Document): Listing {
    val seriesId = requireNotNull(seriesPath.matchEntire(path)).groupValues[1]
    val title = doc.selectFirst("h1")?.text()?.trim().orEmpty()
    val status = doc.selectFirst("label:matchesOwn(^Status$)")?.nextElementSibling()?.text().orEmpty()
    val cover = doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty()
    val chapters = doc.select("a[href^=/chapters/]").mapNotNull { link ->
        val id = link.attr("href")
        if (chapterPath.matchEntire(id)?.groupValues?.get(1) != seriesId) return@mapNotNull null
        val number = numberPattern.find(link.text().trim())?.groupValues?.get(1) ?: return@mapNotNull null
        JSONObject().put("id", id).put("number", number).put("language", "en").put("available", true)
    }.distinctBy { it.getString("id") }.sortedBy { it.getString("number").toBigDecimal() }
    if (title.isEmpty() || chapters.isEmpty()) throw MangaPillFailure("No chapter list available from MangaPill.")
    return Listing(path, series(path, title, cover, status), chapters)
}

internal fun parsePages(path: String, doc: Document): JSONObject {
    require(chapterPath.matches(path))
    val images = doc.select("img.js-page")
    if (images.isEmpty()) throw MangaPillFailure("MangaPill has no pages for this chapter.")
    val pages = images.map { image ->
        val url = image.attr("data-src").ifBlank { image.attr("src") }
        val uri = runCatching { URI(url) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.userInfo != null ||
            uri.host !in setOf("cdn.readdetectiveconan.com", "mangapill.com")) {
            throw MangaPillFailure("MangaPill returned an incomplete chapter.")
        }
        url
    }
    return JSONObject().put("pages", JSONArray(pages)).put("referer", SITE + path)
}
