@file:Suppress("unused")

package eu.kanade.tachiyomi.animesource.online

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.network.*
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Element
import rx.Observable
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Common HTTP hooks used by both coroutine and legacy Rx sources. */
abstract class AnimeHttpSource : AnimeCatalogueSource {
    protected val network = NetworkHelper(SourceCookies())
    abstract val baseUrl: String
    open val versionId = 1
    open fun getHomeUrl() = baseUrl
    override val id by lazy { generateId(name, lang, versionId) }
    protected fun generateId(name: String, lang: String, versionId: Int): Long {
        // Aniyomi's stable source identifier, unrelated to APK verification.
        val key = "${name.lowercase()}/$lang/$versionId"
        return ByteBuffer.wrap(MessageDigest.getInstance("MD5").digest(key.toByteArray())).long and Long.MAX_VALUE
    }

    open val client: OkHttpClient get() = network.client
    val headers: Headers by lazy { headersBuilder().build() }
    protected open fun headersBuilder() = Headers.Builder().add("User-Agent", NetworkHelper.USER_AGENT)
    override fun getFilterList() = AnimeFilterList()
    private fun absolute(path: String) = path.toHttpUrlOrNull()?.toString() ?: baseUrl + path
    private fun relative(path: String): String = path.toHttpUrlOrNull()?.let {
        it.encodedPath + (it.encodedQuery?.let { query -> "?$query" } ?: "")
    } ?: path

    fun SAnime.setUrlWithoutDomain(url: String) { this.url = relative(url) }
    fun SEpisode.setUrlWithoutDomain(url: String) { this.url = relative(url) }
    open fun getAnimeUrl(anime: SAnime) = absolute(anime.url)
    open fun getEpisodeUrl(episode: SEpisode) = absolute(episode.url)

    private fun <T : Any> fetch(request: Request, parse: (Response) -> T): Observable<T> =
        client.newCall(request).asObservableSuccess().map { it.use(parse) }

    override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage =
        fetchSearchAnime(page, query, filters).toBlocking().single()
    open fun fetchSearchAnime(page: Int, query: String, filters: AnimeFilterList) =
        fetch(searchAnimeRequest(page, query, filters), ::searchAnimeParse)
    protected open fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request =
        throw UnsupportedOperationException()
    protected open fun searchAnimeParse(response: Response): AnimesPage = throw UnsupportedOperationException()

    override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> =
        fetchEpisodeList(anime).toBlocking().single()
    open fun fetchEpisodeList(anime: SAnime) = fetch(episodeListRequest(anime), ::episodeListParse)
    protected open fun episodeListRequest(anime: SAnime) = GET(absolute(anime.url), headers)
    protected open fun episodeListParse(response: Response): List<SEpisode> = throw UnsupportedOperationException()

    override suspend fun getVideoList(episode: SEpisode): List<Video> =
        fetchVideoList(episode).toBlocking().single()
    open fun fetchVideoList(episode: SEpisode) = fetch(videoListRequest(episode)) { videoListParse(it) }
    protected open fun videoListRequest(episode: SEpisode) = GET(absolute(episode.url), headers)
    protected open fun videoListParse(response: Response): List<Video> = throw UnsupportedOperationException()

    override suspend fun getHosterList(episode: SEpisode): List<Hoster> =
        client.newCall(hosterListRequest(episode)).awaitSuccess().use { hosterListParse(it) }
    protected open fun hosterListRequest(episode: SEpisode) = GET(absolute(episode.url), headers)
    protected open fun hosterListParse(response: Response): List<Hoster> = throw UnsupportedOperationException()

    override suspend fun getVideoList(hoster: Hoster): List<Video> =
        client.newCall(videoListRequest(hoster)).awaitSuccess().use { videoListParse(it, hoster) }
    protected open fun videoListRequest(hoster: Hoster) = GET(absolute(hoster.hosterUrl), headers)
    protected open fun videoListParse(response: Response, hoster: Hoster): List<Video> =
        throw UnsupportedOperationException()
    open suspend fun resolveVideo(video: Video): Video? = video
    open suspend fun getVideoUrl(video: Video): String = fetchVideoUrl(video).toBlocking().single()
    open fun fetchVideoUrl(video: Video) = fetch(videoUrlRequest(video), ::videoUrlParse)
    protected open fun videoUrlRequest(video: Video) = GET(absolute(video.url), video.headers ?: headers)
    protected open fun videoUrlParse(response: Response): String = throw UnsupportedOperationException()
    open fun List<Hoster>.sortHosters(): List<Hoster> = this
    open fun List<Video>.sortVideos(): List<Video> = sort()
    protected open fun List<Video>.sort(): List<Video> = this
}

abstract class ParsedAnimeHttpSource : AnimeHttpSource() {
    protected abstract fun searchAnimeSelector(): String
    protected abstract fun searchAnimeFromElement(element: Element): SAnime
    protected abstract fun searchAnimeNextPageSelector(): String?
    protected abstract fun episodeListSelector(): String
    protected abstract fun episodeFromElement(element: Element): SEpisode
    protected abstract fun videoListSelector(): String
    protected abstract fun videoFromElement(element: Element): Video
    protected abstract fun videoUrlParse(document: org.jsoup.nodes.Document): String

    override fun searchAnimeParse(response: Response): AnimesPage {
        val doc = response.asJsoup()
        return AnimesPage(doc.select(searchAnimeSelector()).map(::searchAnimeFromElement),
            searchAnimeNextPageSelector()?.let { doc.selectFirst(it) != null } == true)
    }

    override fun episodeListParse(response: Response) =
        response.asJsoup().select(episodeListSelector()).map(::episodeFromElement)

    override fun videoListParse(response: Response) =
        response.asJsoup().select(videoListSelector()).map(::videoFromElement)

    override fun videoUrlParse(response: Response) = videoUrlParse(response.asJsoup())
}
