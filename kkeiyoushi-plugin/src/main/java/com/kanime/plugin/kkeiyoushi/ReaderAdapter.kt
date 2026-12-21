package com.kanime.plugin.kkeiyoushi

import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.concurrent.TimeUnit

private val numbered = Regex("""(?i)\b(?:chapter|ch)[.]?\s*#?(\d{1,8}(?:\.\d+)?)\b""")
private val standalone = Regex("""^\s*#?(\d{1,8}(?:\.\d+)?)\s*$""")

internal fun chapterNumber(name: String, supplied: Float): String {
    if (supplied.isFinite() && supplied >= 0) return supplied.toString().removeSuffix(".0")
    return (numbered.find(name) ?: standalone.matchEntire(name))?.groupValues?.get(1).orEmpty()
}

internal fun relativeId(value: String): String {
    require(value.length in 2..512 && value.startsWith("/") && !value.startsWith("//"))
    require(value.none { it.isISOControl() || it == '\\' } && ".." !in value.split('/'))
    return value
}

private fun image(value: String?): String? {
    val url = value?.takeIf { it.length <= 4096 }?.toHttpUrlOrNull() ?: return null
    return url.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }?.toString()
}

// Verified against MangaPill's series page and AniList's manga record. The query
// chooses search terms only. Only a returned source ID can identify an adaptation.
private data class TitleLink(val path: String, val aniList: Int, val titles: List<String>)
private val pillLinks = listOf(
    TitleLink("/manga/7143/hotaru-no-yomeiri", 159142,
        listOf("Hotaru no Yomeiri", "Firefly Wedding", "Firefly Marriage", "ホタルの嫁入り"))
)
private fun String.titleKey() = Normalizer.normalize(this, Normalizer.Form.NFKC)
    .lowercase().filter { it.isLetterOrDigit() }
private val byTitle = pillLinks.flatMap { link -> link.titles.map { it.titleKey() to link } }.toMap()
private val byPath = pillLinks.associateBy { it.path }

private fun SManga.metadata(id: String, pilot: Pilot) = JSONObject()
    .put("id", relativeId(id)).put("title", title.take(300)).put("cover", image(thumbnail_url).orEmpty())
    .put("status", when (status) {
        1 -> "Ongoing"
        2, 4 -> "Completed"
        5 -> "Cancelled"
        6 -> "On hiatus"
        else -> ""
    }).apply {
        if (pilot == Pilot.PILL) byPath[id]?.let { link ->
            put("anilistId", link.aniList)
            put("aliases", JSONArray(link.titles))
            if (title.isBlank()) put("title", link.titles.first())
        }
    }

internal class ReaderAdapter(private val pilot: Pilot, private val source: HttpSource) {
    private data class Series(val id: String, val details: SManga, val releases: List<SChapter>, val at: Long)
    private var series: Series? = null
    private val lock = Mutex()

    suspend fun checkConnection() {
        if (source.getPopularManga(1).mangas.isEmpty()) {
            throw PilotFailure("Source returned no titles. Check for an extension update.")
        }
    }

    suspend fun search(query: String): JSONObject {
        require(query.isNotBlank() && query.length <= 300 && "://" !in query)
        val link = if (pilot == Pilot.PILL) byTitle[query.titleKey()] else null
        val first = link?.titles?.first() ?: query
        val results = source.getSearchManga(1, first, FilterList()).mangas.toMutableList()
        if (link != null && !first.equals(query, true) && results.none { it.url == link.path }) {
            results.addAll(source.getSearchManga(1, query, FilterList()).mangas)
        }
        // Some searches omit a series even when its own listing is live. Confirm
        // a release belonging to the expected catalog entry before surfacing it.
        if (link != null && results.none { it.url == link.path }) {
            val listing = load(link.path)
            val seriesId = link.path.substringAfter("/manga/").substringBefore('/')
            if (listing.releases.any { it.url.startsWith("/chapters/$seriesId-") }) {
                val found = SManga.create().apply {
                    url = link.path
                    title = link.titles.first()
                    status = listing.details.status
                    thumbnail_url = listing.details.thumbnail_url
                }
                results.add(found)
            }
        }
        val rows = results.asSequence().filter { it.title.isNotBlank() }.distinctBy { it.url }
            .sortedByDescending { it.url == link?.path }
            .take(30).map { it.metadata(it.url, pilot) }.toList()
        return JSONObject().put("items", JSONArray(rows))
    }

    // The extensions return the entire series at once. Serialize refreshes and serve
    // subsequent Binder windows from one immutable snapshot, never from cached pages.
    private suspend fun load(id: String, force: Boolean = false): Series = lock.withLock {
        val now = System.nanoTime()
        series?.takeIf { !force && it.id == id && now - it.at < TimeUnit.MINUTES.toNanos(2) }?.let { return@withLock it }
        val manga = SManga.create().apply { url = relativeId(id) }
        val update = source.getMangaUpdate(manga, emptyList(), true, true)
        val details = update.manga()
        val releases = update.chapters().distinctBy { it.url }
        Series(id, details, releases, now).also { series = it }
    }

    suspend fun details(id: String, savedTitle: String): JSONObject {
        val details = load(id).details
        val json = details.metadata(id, pilot)
        // Some extensions only return changed fields and echo the input title.
        if (json.optString("title").isBlank()) json.put("title", savedTitle.ifBlank { pilot.title }.take(300))
        return json
    }

    suspend fun chapters(
        id: String, offset: Int, descending: Boolean, language: String?, force: Boolean = false
    ): JSONObject {
        require(offset in 0..10000)
        val releases = if (language == null || language == "en") load(id, force && offset == 0).releases else emptyList()
        val limit = 60
        val items = JSONArray()
        val ordered = if (descending) releases else releases.asReversed()
        for (i in offset until minOf(offset + limit, ordered.size)) {
            val chapter = ordered[i]
            val number = chapterNumber(chapter.name, chapter.chapter_number)
            val title = chapter.name.take(180).takeUnless { numbered.matches(it) || it == number }.orEmpty()
            items.put(JSONObject().put("id", relativeId(chapter.url)).put("number", number)
                .put("title", title).put("language", "en").put("available", true)
                .put("group", chapter.scanlators.joinToString(", ").take(96).ifBlank {
                    if (pilot == Pilot.TCB) pilot.title else ""
                }))
        }
        return JSONObject().put("items", items).put("limit", limit).put("total", releases.size)
    }

    suspend fun pages(id: String): JSONObject {
        val chapter = SChapter.create().apply { url = relativeId(id) }
        val pages = source.getPageList(chapter).sortedBy { it.index }
        if (pages.isEmpty()) throw PilotFailure("No native pages. Choose another translation or source.")
        val urls = pages.map {
            image(it.imageUrl) ?: throw PilotFailure("This release needs unsupported image handling. Choose another source.")
        }
        return JSONObject().put("pages", JSONArray(urls)).apply {
            if (pilot == Pilot.PILL && id.startsWith("/chapters/")) put("referer", "https://mangapill.com$id")
        }
    }
}
