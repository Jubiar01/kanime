package com.kanime.app.data.extension

import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.*
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class SourceAdaptersTest {
    @Test fun largeEpisodeResultsRoundTripThroughTheBridge() {
        val data = "episode/1234567890".repeat(20000)
        val bundle = Bundle().apply { putString("result", data) }
        bundle.packLargeResponse()
        assertFalse(bundle.containsKey("result"))
        bundle.unpackLargeResponse()
        assertEquals(data, bundle.getString("result"))
    }

    private abstract class SampleSource : AnimeHttpSource() {
        override val name = "Example"
        override val baseUrl = "https://example.org"
        override val lang = "en"
    }

    @Test fun anikotoMatchesOnlyTheFourthSeasonAndPreservesItsEpisodeIdentifier() = runBlocking {
        val authority = "ext:eu.kanade.tachiyomi.animeextension.en.anikoto:4697393375201558791"
        val titles = listOf("Tokyo Revengers", "Tokyo Revengers: War of the Three Titans Arc")
        val candidates = extensionTitleCandidates(authority, null, titles)
        assertEquals(listOf("Tokyo Revengers: War of the Three Titan Arc"), candidates)
        assertEquals(candidates, extensionTitleCandidates(authority, 178083, listOf("Tokyo Revengers")))
        assertEquals(titles, extensionTitleCandidates("other", 178083, titles))
        val queries = mutableListOf<String>()
        val episodeId = "server-ids&epurl=/season-four/ep-1&slug=episode-1"
        val adapter = AnimeAdapter(object : SampleSource() {
            override val name = "Anikoto"
            override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
                queries.add(query)
                val results = mutableListOf(SAnime.create().apply { title = "Tokyo Revengers"; url = "/first" })
                if (query == "Tokyo Revengers") {
                    results.add(SAnime.create().apply { title = candidates.single(); url = "/fourth#123" })
                }
                return AnimesPage(results, false)
            }
            override suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
                assertEquals("/fourth#123", anime.url)
                return listOf(SEpisode.create().apply { episode_number = 1f; url = episodeId })
            }
            override suspend fun getHosterList(episode: SEpisode): List<Hoster> {
                assertEquals(episodeId, episode.url)
                return listOf(Hoster(hosterName = "Sub", videoList = listOf(
                    Video(videoUrl = "https://example.org/season-four.m3u8", initialized = true))))
            }
        }, preferHosters = true)
        suspend fun call(method: String, value: String) = adapter.call(method, value, Bundle())
        val slug = requireNotNull(call("findSlug", candidates.single()).getString("slug"))
        assertEquals(candidates + "Tokyo Revengers", queries)
        val episode = JSONArray(call("getEpisodes", slug).getString("result")).getJSONObject(0)
        val server = JSONArray(call("getServers", episode.getString("id")).getString("result")).getJSONObject(0)
        assertEquals("https://example.org/season-four.m3u8",
            JSONObject(call("getStream", server.getString("sourceId")).getString("result")).getString("m3u8"))
    }

    @Test fun anikotoDoesNotGuessWhenOnlyAnEarlierSeasonIsAvailable() = runBlocking {
        val source = object : SampleSource() {
            override val name = "Anikoto"
            override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) =
                AnimesPage(listOf(SAnime.create().apply { title = "Tokyo Revengers: Tenjiku-hen"; url = "/s3" }), false)
        }
        val adapter = AnimeAdapter(source)
        for (title in listOf("Tokyo Revengers Season 4", "Tokyo Revengers: Santen Sensou-hen")) {
            assertNull(adapter.call("findSlug", title, Bundle()).getString("slug"))
        }
        assertEquals("/s3", adapter.call("findSlug", "Tokyo Revengers: Tenjiku-hen", Bundle()).getString("slug"))
    }

    @Test fun v16LoadsEmptyHosterListsAndSurvivesOneBrokenHost() = runBlocking {
        val source = object : SampleSource() {
            override suspend fun getHosterList(episode: SEpisode) = listOf(
                Hoster(hosterName = "Broken"),
                Hoster(hosterName = "Other", videoList = emptyList())
            )
            override suspend fun getVideoList(hoster: Hoster): List<Video> {
                if (hoster.hosterName == "Broken") throw NoClassDefFoundError("Optional host library")
                return listOf(Video(videoTitle = "Dub 1080p", internalData = "pending"))
            }
            override suspend fun resolveVideo(video: Video): Video {
                check(video.internalData == "pending")
                return video.copy(videoUrl = "http://127.0.0.1:8765/playlist.m3u8", initialized = true)
            }
        }
        val adapter = AnimeAdapter(source, preferHosters = true)
        val servers = JSONArray(adapter.call("getServers", "/watch:1", Bundle()).getString("result"))
        assertEquals(1, servers.length())
        val server = servers.getJSONObject(0)
        assertEquals("Other · Dub 1080p", server.getString("name"))
        assertEquals("dub", server.getString("type"))
        val result = adapter.call("getStream", server.getString("sourceId"), Bundle())
        val stream = JSONObject(result.getString("result"))
        assertEquals("hls", stream.getString("type"))
        assertEquals("http://127.0.0.1:8765/playlist.m3u8", stream.getString("m3u8"))
        assertNull("http://external.example.org/bad.mp4".playableUrl())
        assertNull("file:///tmp/video.mp4".playableUrl())
    }

    @Test fun initializedVideoKeepsItsHeadersAndDoesNotResolveTwice() = runBlocking {
        var resolveCalls = 0
        val source = object : SampleSource() {
            override suspend fun getHosterList(episode: SEpisode) = listOf(Hoster(videoList = listOf(
                Video(videoUrl = "https://cdn.example.org/stream.mpd", videoTitle = "1080p", initialized = true,
                    headers = Headers.Builder().add("Referer", "https://example.org/show/1")
                        .add("Origin", baseUrl).add("User-Agent", "Test client")
                        .add("Cookie", "session=test").add("Authorization", "Bearer example").build(),
                    subtitleTracks = listOf(Track("/english.vtt", "English")))
            )))
            override suspend fun resolveVideo(video: Video): Video? {
                resolveCalls++
                return null
            }
        }
        val adapter = AnimeAdapter(source, preferHosters = true)
        val data = JSONObject(adapter.call("getStream", "0:/episode", Bundle()).getString("result"))
        assertEquals(0, resolveCalls)
        assertEquals("dash", data.getString("type"))
        assertEquals("https://cdn.example.org/english.vtt",
            data.getJSONArray("subtitles").getJSONObject(0).getString("url"))
        val headers = ExtensionPlaybackHeaders(data.getString("m3u8"), data.getJSONObject("headers"))
        val same = headers.applyTo(Request.Builder().url("https://cdn.example.org/segment").build())
        assertEquals("session=test", same.header("Cookie"))
        assertEquals("Bearer example", same.header("Authorization"))
        val other = headers.applyTo(same.newBuilder().url("https://edge.example.org/segment").build())
        assertNull(other.header("Cookie"))
        assertNull(other.header("Authorization"))
        assertEquals("https://example.org", other.header("Origin"))
        assertEquals("Test client", other.header("User-Agent"))
    }

    @Test fun legacyResolutionStillWorksWhenHostersAreEmpty() = runBlocking {
        val source = object : SampleSource() {
            override suspend fun getHosterList(episode: SEpisode) = emptyList<Hoster>()
            override suspend fun getVideoList(episode: SEpisode) = listOf(Video(videoTitle = "Legacy"))
            override suspend fun resolveVideo(video: Video): Video? = null
            override suspend fun getVideoUrl(video: Video) = "https://example.org/stream.mp4"
        }
        val result = AnimeAdapter(source, preferHosters = true).call("getStream", "0:/episode", Bundle())
        assertEquals("https://example.org/stream.mp4", JSONObject(result.getString("result")).getString("m3u8"))
    }

    @Test fun mapsAnAnimeSourceToThePlayerProtocol() = runBlocking {
        val source = object : AnimeHttpSource() {
            override val name = "Example"
            override val baseUrl = "https://example.org"
            override val lang = "en"
            override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList) =
                AnimesPage(listOf(SAnime.create().apply { title = "Test Show"; url = "/show" }), false)
            override suspend fun getEpisodeList(anime: SAnime) =
                listOf(SEpisode.create().apply { name = "Episode 3"; url = "/watch:3"; episode_number = 3f })
            override suspend fun getVideoList(episode: SEpisode) =
                listOf(Video(videoUrl = "$baseUrl/movie.mp4", videoTitle = "Dub 720p",
                    subtitleTracks = listOf(Track("$baseUrl/english.vtt", "English"))))
        }
        val adapter = AnimeAdapter(source)
        suspend fun call(method: String, arg: String) = adapter.call(method, arg, Bundle())
        assertNull(call("findSlug", "Unrelated show").getString("slug"))
        assertEquals("/show", call("findSlug", "Test Show!").getString("slug"))
        val episode = JSONArray(call("getEpisodes", "/show").getString("result")).getJSONObject(0)
        assertEquals(3, episode.getInt("num"))
        val server = JSONArray(call("getServers", episode.getString("id")).getString("result")).getJSONObject(0)
        assertEquals("dub", server.getString("type"))
        val stream = JSONObject(call("getStream", server.getString("sourceId")).getString("result"))
        assertEquals("https://example.org/movie.mp4", stream.getString("m3u8"))
        assertEquals("English", stream.getJSONArray("subtitles").getJSONObject(0).getString("lang"))
    }

    private open class Books(override val id: Long, override val lang: String) : HttpSource() {
        override val name = "Books"
        override val baseUrl = "https://example.org"
        override val supportsLatest = false
        override fun getMangaUrl(manga: SManga) = baseUrl + manga.url
        override fun getChapterUrl(chapter: SChapter) = baseUrl + chapter.url
        override suspend fun getPopularManga(page: Int) = MangasPage(emptyList(), false)
        override suspend fun getLatestUpdates(page: Int) = getPopularManga(page)
        override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
            MangasPage(listOf(SManga.create().apply { title = query; url = "/book" }), false)
        override suspend fun getMangaUpdate(manga: SManga, chapters: List<SChapter>,
            fetchDetails: Boolean, fetchChapters: Boolean) = SMangaUpdate(manga, (61 downTo 1).map { n ->
            SChapter.create().apply { chapter_number = n.toFloat(); url = "/chapter/$n" }
        })
        override suspend fun getPageList(chapter: SChapter) = listOf(Page(0, imageUrl = "$baseUrl/p.jpg"))
    }

    private class ConfigurableBooks(id: Long, lang: String) : Books(id, lang), ConfigurableSource {
        override fun setupPreferenceScreen(screen: PreferenceScreen) = Unit
    }

    @Test fun mangaActivationRecognizesSingleSourcesAndLanguageFactories() {
        val english = ConfigurableBooks(1, "en")
        val single = ExtensionSessions.describe(english, Medium.MANGA, "1.6.10").single()
        assertNotNull(single.setupPreferences)
        val factory = object : SourceFactory {
            override fun createSources() = listOf(english, ConfigurableBooks(2, "es-419"))
        }
        val entries = ExtensionSessions.describe(factory, Medium.MANGA, "1.6.44")
        assertEquals(listOf(1L, 2L), entries.map { it.id })
        assertEquals(listOf("en", "es-419"), entries.map { it.lang })
        assertTrue(entries.all { it.setupPreferences != null })
        assertTrue(ExtensionSessions.describe(factory, Medium.ANIME, "1.6.44").isEmpty())
    }

    @Test fun keiyoushiCanReplaceTheHeaderDelegateAndRoundTripMangaMetadata() {
        val source = Books(1, "en")
        val field = HttpSource::class.java.getDeclaredField("headers\$delegate")
        field.isAccessible = true
        field.set(source, lazy { Headers.Builder().add("X-Test", "sample").build() })
        assertEquals("sample", source.headers["X-Test"])
        val manga = SManga.create().apply {
            contentRating = SManga.ContentRating.Teen
            readingMode = SManga.ReadingMode.LongStrip
            trackers = mapOf(SManga.Tracker.AniList to "42")
        }
        assertEquals(SManga.ContentRating.Teen, manga.contentRating)
        assertEquals(SManga.ReadingMode.LongStrip, manga.readingMode)
        assertEquals("42", manga.trackers[SManga.Tracker.AniList])
    }

    @Test fun activationReportsMissingClassesWithoutLeakingTheClassPath() {
        val missing = NoClassDefFoundError("Failed resolution of: Leu/kanade/tachiyomi/source/ConfigurableSource;")
        missing.initCause(ClassNotFoundException("private apk path"))
        val failure = extensionFailure("list", java.lang.reflect.InvocationTargetException(missing))
        assertTrue(failure.message.contains("eu.kanade.tachiyomi.source.ConfigurableSource"))
        assertTrue(failure.diagnostic.contains("NoClassDefFoundError"))
        assertFalse(failure.diagnostic.contains("private apk path"))
        assertFalse(failure.message.contains("private apk path"))
    }

    @Test fun mangaSourceReturnsOrderedBatchesAndPages() = runBlocking {
        val entry = ExtensionSessions.describe(Books(1, "en"), Medium.MANGA, "1.6.1").single()
        assertNull(entry.setupPreferences)
        val adapter = entry.adapter
        suspend fun call(method: String, arg: String, offset: Int = 0) =
            JSONObject(adapter.call(method, arg, Bundle().apply { putInt("offset", offset) }).getString("data"))
        val id = call("searchManga", "Book").getJSONArray("items").getJSONObject(0).getString("id")
        assertEquals("Book", call("getMangaDetails", id).getString("title"))
        assertEquals(60, call("getChapters", id).getJSONArray("items").length())
        val last = call("getChapters", id, 60).getJSONArray("items").getJSONObject(0)
        assertEquals("61", last.getString("number"))
        val pages = call("getChapterPages", last.getString("id"))
        assertEquals(1, pages.getInt("count"))
        assertTrue(pages.getString("batch").isNotBlank())
        assertFalse(pages.has("pages"))
    }

    @Test fun mangaDownloadsUseTheSourceRequestAndInterceptorsOnlyForRequestedPages() = runBlocking {
        val resolved = mutableListOf<Int>()
        val source = object : Books(1, "en") {
            override suspend fun getPageList(chapter: SChapter) = listOf(
                Page(1, "/later"), Page(0, "/first", "https://example.org/first")
            )
            override suspend fun getImageUrl(page: Page): String {
                resolved.add(page.index)
                return baseUrl + page.url
            }
            override fun imageRequest(page: Page): Request = super.imageRequest(page).newBuilder()
                .header("Referer", baseUrl).build()
            override val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                assertEquals(baseUrl, request.header("Referer"))
                val bytes = "processed:${request.url.encodedPath}".toByteArray()
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(bytes.toResponseBody("image/jpeg".toMediaType())).build()
            }.build()
        }
        val adapter = MangaAdapter(source)
        suspend fun load() = JSONObject(adapter.call("getChapterPages", "/book", Bundle())
            .getString("data")).getString("batch")
        val first = load()
        val output = ByteArrayOutputStream()
        adapter.writePage(first, 0, output)
        assertEquals("processed:/first", output.toString())
        assertTrue(resolved.isEmpty())
        val target = File.createTempFile("page", ".tmp")
        try {
            ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_WRITE_ONLY).use { file ->
                val extras = Bundle().apply {
                    putInt("index", 1)
                    putParcelable("output", file)
                }
                adapter.call("getMangaPage", first, extras)
            }
            assertEquals("processed:/later", target.readText())
        } finally {
            target.delete()
        }
        assertEquals(listOf(1), resolved)
        repeat(3) { load() }
        val expired = runCatching { adapter.writePage(first, 0, output) }.exceptionOrNull()
        assertTrue(expired is SourceFailure)
    }

    @Test fun mangaPageRequestsRejectInsecureUrlsBeforeTheClientRuns() = runBlocking {
        val adapter = MangaAdapter(object : Books(1, "en") {
            override suspend fun getPageList(chapter: SChapter) =
                listOf(Page(0, imageUrl = "http://example.org/insecure"))
            override val client: OkHttpClient get() = error("Unexpected network call")
        })
        val batch = JSONObject(adapter.call("getChapterPages", "/book", Bundle())
            .getString("data")).getString("batch")
        val error = runCatching { adapter.writePage(batch, 0, ByteArrayOutputStream()) }.exceptionOrNull()
        assertTrue(error is SourceFailure)
    }
}
