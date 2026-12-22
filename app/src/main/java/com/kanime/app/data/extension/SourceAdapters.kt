package com.kanime.app.data.extension

import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.core.os.BundleCompat
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.util.UUID

private fun String?.webUrl(): String? = this?.takeIf { it.length <= 8192 }?.toHttpUrlOrNull()
    ?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }?.toString()

private fun String.titleKey() = lowercase().filter { it.isLetterOrDigit() }

// AniKoto's English listing uses singular "Titan". Keep these aliases specific to
// the fourth season so a franchise search cannot silently open the original show.
private const val ANIKOTO_WAR_ARC = "Tokyo Revengers: War of the Three Titan Arc"
private val warArcTitles = listOf(
    ANIKOTO_WAR_ARC, "Tokyo Revengers: War of the Three Titans Arc",
    "Tokyo Revengers: War of the Three Titans Arc Season 4",
    "Tokyo Revengers: Santen Sensou-hen", "Tokyo Revengers: Santen Senso-hen",
    "Tokyo Revengers: Santen Sensō-hen",
    "東京リベンジャーズ 三天戦争編", "Tokyo Revengers Season 4",
    "Tokyo Revengers 4th Season", "Tokyo Revengers S4",
).mapTo(hashSetOf()) { it.titleKey() }

internal fun extensionTitleCandidates(authority: String, anilistId: Int?, titles: List<String>): List<String> {
    if (!authority.startsWith("${EXT_PREFIX}eu.kanade.tachiyomi.animeextension.en.anikoto:")) return titles
    // Some catalog records put the franchise name before the more specific season name.
    return if (anilistId == 178083 || titles.any { it.titleKey() in warArcTitles }) listOf(ANIKOTO_WAR_ARC)
        else titles
}

internal class SourceFailure(message: String) : Exception(message)

// Some v16 sources run an HTTP relay inside the extension process.
internal fun String?.playableUrl(): String? {
    val url = this?.trim()?.takeIf { it.length <= 16384 }?.toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    return url.takeIf { it.isHttps || it.host in setOf("127.0.0.1", "localhost", "::1") }?.toString()
}

private val episodeNumber = Regex("""(?i)(?:episode|ep\.?|^)\s*(\d+(?:\.\d+)?)\b""")

internal class AnimeAdapter(
    private val source: AnimeSource,
    private val preferHosters: Boolean = false
) : Adapter {
    private val lock = Mutex()
    private val http = source as? AnimeHttpSource
    private var series: SAnime? = null
    private var episodes = emptyMap<String, SEpisode>()
    private data class Choice(val video: Video, val label: String)
    private val byEpisode = LinkedHashMap<String, List<Choice>>(4, 0.75f, true)

    private suspend fun findSeries(title: String): SAnime? {
        val key = title.titleKey()
        if (key.isEmpty()) return null
        suspend fun search(query: String) = source.getSearchAnime(1, query, source.getFilterList()).animes
            .filter { it.url.isNotBlank() }
        if (key in warArcTitles && source.name.equals("Anikoto", ignoreCase = true)) {
            for (query in listOf(ANIKOTO_WAR_ARC, "Tokyo Revengers")) {
                val candidates = search(query).filter { it.title.titleKey() in warArcTitles }.distinctBy { it.url }
                if (candidates.isNotEmpty()) {
                    return candidates.singleOrNull { it.title.titleKey() == key } ?: candidates.singleOrNull()
                }
            }
            return null
        }
        val matches = search(title)
        return matches.firstOrNull { it.title.titleKey() == key }
            ?: matches.singleOrNull { it.title.titleKey().startsWith(key) }
    }

    override suspend fun call(method: String, arg: String, extras: Bundle): Bundle = lock.withLock {
        val result = Bundle()
        when (method) {
            "findSlug" -> {
                val selected = findSeries(arg)
                if (selected != null) {
                    series = selected
                    result.putString("slug", selected.url)
                }
            }
            "getEpisodes" -> {
                val anime = series?.takeIf { it.url == arg } ?: SAnime.create().apply { url = arg }
                val list = source.getEpisodeList(anime).asReversed()
                episodes = list.associateBy { it.url }
                val rows = list.mapIndexed { i, episode ->
                    val n = episode.episode_number.takeIf { it.isFinite() && it >= 0 }
                        ?: episodeNumber.find(episode.name)?.groupValues?.get(1)?.toFloatOrNull() ?: (i + 1).toFloat()
                    JSONObject().put("num", n.toDouble()).put("title", episode.name.take(160)).put("id", episode.url)
                }.sortedBy { it.getDouble("num") }
                result.putString("result", JSONArray(rows).toString())
            }
            "getServers" -> {
                val servers = videos(arg).mapIndexed { index, choice ->
                    JSONObject().put("sourceId", "$index:$arg").put("name", choice.label)
                        .put("type", if (choice.label.contains("dub", true)) "dub" else "sub")
                }
                result.putString("result", JSONArray(servers).toString())
            }
            "getStream" -> {
                val episode = arg.substringAfter(':')
                val videos = byEpisode[episode] ?: videos(episode)
                val choice = videos.getOrNull(arg.substringBefore(':').toInt())
                    ?: throw SourceFailure("The server list changed. Retry the episode.")
                result.putString("result", stream(choice).toString())
            }
            else -> error("Unknown anime operation")
        }
        result
    }

    // A failed optional operation must not hide a working alternative. Preserve cancellation
    // and remember the cause when no host or fallback succeeds.
    private class Attempts {
        var last: Throwable? = null
        suspend fun <T> tryOne(block: suspend () -> T): T? = try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e !is Exception && e !is LinkageError) throw e
            if (e !is UnsupportedOperationException) last = e
            null
        }
    }

    private suspend fun stream(choice: Choice): JSONObject {
        val original = choice.video
        val attempts = Attempts()
        val resolved = if (http != null && (!original.initialized || original.videoUrl.playableUrl() == null)) {
            attempts.tryOne { http.resolveVideo(original) }
        } else null
        val video = resolved ?: original
        val url = video.videoUrl.playableUrl() ?: original.videoUrl.playableUrl()
            ?: attempts.tryOne { http?.getVideoUrl(video).playableUrl() }
            ?: video.url.playableUrl() ?: original.url.playableUrl()
            ?: throw (attempts.last ?: SourceFailure("Server returned no playable HTTPS or local stream."))
        val media = requireNotNull(url.toHttpUrlOrNull())
        val headers = video.headers ?: original.headers
        val defaults = attempts.tryOne { http?.headers }
        val request = JSONObject()
        for (name in listOf("User-Agent", "Referer", "Origin", "Accept", "Accept-Language")) {
            val value = headers?.get(name) ?: defaults?.get(name)
            if (!value.isNullOrBlank()) request.put(name, value)
        }
        // Only credentials explicitly attached to this video or scoped to its URL are eligible.
        if (media.isHttps) {
            headers?.get("Authorization")?.let { request.put("Authorization", it) }
            val cookies = headers?.get("Cookie") ?: attempts.tryOne {
                http?.client?.cookieJar?.loadForRequest(media)?.joinToString("; ") { "${it.name}=${it.value}" }
            }
            if (!cookies.isNullOrBlank()) request.put("Cookie", cookies)
        }
        val subs = video.subtitleTracks.ifEmpty { original.subtitleTracks }.mapNotNull { track ->
            if (track.url.isBlank()) return@mapNotNull null
            media.resolve(track.url)?.toString().playableUrl()?.let {
                JSONObject().put("url", it).put("lang", track.lang)
            }
        }
        val audio = video.audioTracks.ifEmpty { original.audioTracks }.mapNotNull { track ->
            if (track.url.isBlank()) return@mapNotNull null
            media.resolve(track.url)?.toString().playableUrl()?.let {
                JSONObject().put("url", it).put("lang", track.lang)
            }
        }
        val type = when {
            url.contains(".m3u8", true) || media.queryParameter("type").equals("hls", true) -> "hls"
            media.encodedPath.endsWith(".mp4", true) -> "mp4"
            media.encodedPath.endsWith(".mpd", true) -> "dash"
            choice.label.contains("HLS", true) -> "hls"
            else -> "direct"
        }
        return JSONObject().put("m3u8", url).put("embedUrl", url).put("type", type)
            .put("serverName", choice.label).put("subtitles", JSONArray(subs))
            .put("audioTracks", JSONArray(audio))
            .put("headers", request).put("referer", request.optString("Referer"))
    }

    private suspend fun videos(id: String): List<Choice> {
        val episode = episodes[id] ?: SEpisode.create().apply { url = id }
        val attempts = Attempts()
        val names = java.util.IdentityHashMap<Video, String>()
        val items = mutableListOf<Video>()
        if (preferHosters) {
            // Do not reflect on APK methods. Optional host types may be absent from the app.
            val hosts = attempts.tryOne { source.getHosterList(episode) }.orEmpty()
            val ordered = attempts.tryOne { http?.run { hosts.sortHosters() } } ?: hosts
            val permits = Semaphore(4)
            val batches = coroutineScope {
                ordered.take(16).map { host ->
                    async {
                        val attempt = Attempts()
                        val videos = host.videoList?.takeIf { it.isNotEmpty() } ?: attempt.tryOne {
                            withTimeoutOrNull(18000L) {
                                permits.withPermit { source.getVideoList(host) }
                            }
                        }.orEmpty()
                        Triple(host.hosterName, videos, attempt.last)
                    }
                }.awaitAll()
            }
            for ((name, videos, error) in batches) {
                if (error != null) attempts.last = error
                if (name.isNotBlank() && name != Hoster.NO_HOSTER_LIST) videos.forEach { names[it] = name }
                items.addAll(videos)
            }
        }
        if (items.isEmpty()) {
            items.addAll(attempts.tryOne { source.getVideoList(episode) }.orEmpty())
        }
        if (items.isEmpty() && attempts.last != null) throw requireNotNull(attempts.last)
        val sorted = attempts.tryOne { http?.run { items.sortVideos() } } ?: items
        val choices = sorted.mapIndexed { index, video ->
            val label = listOfNotNull(names[video], video.videoTitle.takeIf { it.isNotBlank() })
                .distinct().joinToString(" · ").ifBlank { "Server ${index + 1}" }
            Choice(video, label.take(160))
        }
        byEpisode[id] = choices
        if (byEpisode.size > 4) byEpisode.remove(byEpisode.keys.first())
        return choices
    }
}

internal class MangaAdapter(private val source: HttpSource) : Adapter {
    private val lock = Mutex()
    private var matches = emptyList<SManga>()
    private var current: String? = null
    private var details: SManga? = null
    private var chapters = emptyList<SChapter>()
    // A refresh gets a new handle. An old request must never read the same index
    // from a different chapter, even if the user switches chapters mid-download.
    private val pageSets = linkedMapOf<String, List<Page>>()
    private val pageClient by lazy {
        source.client.newBuilder().followSslRedirects(false).build()
    }

    private fun SManga.row(id: String = url) = JSONObject().put("id", id).put("title", title)
        .put("cover", thumbnail_url.webUrl().orEmpty())

    private suspend fun load(id: String, force: Boolean = false) {
        if (!force && current == id) return
        val manga = matches.firstOrNull { it.url == id } ?: SManga.create().apply { url = id }
        val update = source.getMangaUpdate(manga, emptyList(), true, true)
        val info = update.manga()
        val releases = update.chapters().distinctBy { it.url }
        details = info
        chapters = releases
        current = id
    }

    override suspend fun call(method: String, arg: String, extras: Bundle): Bundle {
        if (method == "getMangaPage") {
            val file = requireNotNull(BundleCompat.getParcelable(extras, "output", ParcelFileDescriptor::class.java))
            ParcelFileDescriptor.AutoCloseOutputStream(file).use { output ->
                writePage(arg, extras.getInt("index", -1), output)
            }
            return Bundle()
        }
        return metadata(method, arg, extras)
    }

    private suspend fun metadata(method: String, arg: String, extras: Bundle): Bundle = lock.withLock {
        val data = when (method) {
            "searchManga" -> {
                matches = source.getSearchManga(1, arg, source.getFilterList()).mangas.take(40)
                JSONObject().put("items", JSONArray(matches.map { it.row() }))
            }
            "getMangaDetails" -> {
                load(arg)
                val manga = requireNotNull(details)
                manga.row(arg).put("title", manga.title.ifBlank { extras.getString("title") ?: source.name })
            }
            "getChapters" -> {
                val offset = extras.getInt("offset")
                load(arg, offset == 0 && extras.getBoolean("refresh"))
                val ordered = if (extras.getBoolean("descending")) chapters else chapters.asReversed()
                val items = ordered.drop(offset).take(60).map {
                    val number = it.chapter_number.takeIf { n -> n.isFinite() && n >= 0 }
                        ?.toString()?.removeSuffix(".0").orEmpty()
                    JSONObject().put("id", it.url).put("title", it.name).put("number", number)
                        .put("group", it.scanlators.joinToString()).put("language", source.lang)
                }
                JSONObject().put("items", JSONArray(items)).put("limit", 60).put("total", chapters.size)
            }
            "getChapterPages" -> {
                val chapter = chapters.firstOrNull { it.url == arg } ?: SChapter.create().apply { url = arg }
                val pages = source.getPageList(chapter)
                if (pages.isEmpty()) throw SourceFailure("This chapter has no available pages.")
                if (pages.size > MAX_CHAPTER_PAGES) throw SourceFailure("This chapter has too many pages.")
                val handle = UUID.randomUUID().toString()
                pageSets[handle] = pages.sortedBy { it.index }
                if (pageSets.size > 3) pageSets.remove(pageSets.keys.first())
                JSONObject().put("batch", handle).put("count", pages.size)
            }
            else -> error("Unknown reader operation")
        }
        Bundle().apply { putString("data", data.toString()) }
    }

    internal suspend fun writePage(handle: String, index: Int, output: OutputStream) {
        val request = lock.withLock {
            val page = pageSets[handle]?.getOrNull(index)
                ?: throw SourceFailure("Page session expired. Reload the chapter.")
            if (page.imageUrl.isNullOrBlank()) page.imageUrl = source.getImageUrl(page)
            source.pageRequest(page)
        }
        if (request.url.toString().webUrl() == null) throw SourceFailure("Invalid HTTPS page request.")
        // Leave the lock before network I/O. The source's own client supplies cookies,
        // rate limits and transformations such as stitching sliced pages together.
        pageClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw eu.kanade.tachiyomi.network.HttpException(response.code)
            val body = response.body
            if (body.contentType()?.subtype in setOf("html", "json")) {
                throw SourceFailure("The source returned a document instead of an image.")
            }
            body.byteStream().copyLimited(output, 32 * 1024 * 1024) {
                throw SourceFailure("The page exceeds the 32 MiB image limit.")
            }
        }
    }
}

internal const val MAX_CHAPTER_PAGES = 5000
