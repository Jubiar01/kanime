package com.kanime.app.data.api

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/**
 * Fallback next-episode preview source: YouTube search results, no API key.
 * Only recent uploads from verified channels that name both the show and the
 * episode are accepted. Parses YouTube's page data, so it can break if YouTube
 * changes its layout.
 */
object YouTubePreviewApi {

    private const val TAG = "EpisodePreview"

    suspend fun findPreview(
        titles: List<String>,
        japaneseTitle: String,
        episode: Int
    ): String? {
        val names = TmdbApi.computeTmdbTitleCandidates(titles + japaneseTitle).titles
        if (names.isEmpty() || episode <= 0) return null
        val cacheKey = "yt:preview:${names.first().lowercase()}:$episode"
        when (val cached = CatalogCache.lookup<String>(cacheKey)) {
            is CatalogCache.CacheLookup.Hit -> return cached.value
            CatalogCache.CacheLookup.Miss -> Unit
        }

        val queries = listOfNotNull(
            japaneseTitle.takeIf { it.isNotBlank() }?.let { "$it 第${episode}話 予告" },
            titles.firstOrNull { it.isNotBlank() }?.let { "$it episode $episode preview" }
        )
        var found: String? = null
        for (query in queries) {
            val html = fetch(query) ?: continue
            found = pickVideo(html, names, episode)
            if (found != null) break
        }
        Log.d(TAG, "YouTube preview for ${names.first()} #$episode: ${found ?: "none"}")
        CatalogCache.set(cacheKey, found, CatalogCache.Bucket.STREAM)
        return found
    }

    private suspend fun fetch(query: String): String? = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.youtube.com/results".toHttpUrl().newBuilder()
                .addQueryParameter("search_query", query)
                .addQueryParameter("hl", "en")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", CatalogConfig.DESKTOP_USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SOCS=CAI")
                .build()
            CatalogConfig.httpClient.newCall(request).execute().use { res ->
                if (res.isSuccessful) res.body.string() else null
            }
        } catch (e: Exception) {
            Log.d(TAG, "YouTube search failed: ${e.message}")
            null
        }
    }

    internal fun pickVideo(html: String, names: List<String>, episode: Int): String? {
        val start = html.indexOf("var ytInitialData = ")
        if (start < 0) return null
        val end = html.indexOf(";</script>", start)
        if (end < 0) return null
        val root = try {
            JSONObject(html.substring(html.indexOf('{', start), end))
        } catch (_: Exception) {
            return null
        }

        val wanted = names.map(::squash).filter { it.length >= 3 }
        val number = Regex("(?:episode|\\bep\\.?|#)\\s*0*$episode(?!\\d)|第\\s*0*$episode\\s*話")
        val videos = mutableListOf<JSONObject>()
        collect(root, videos)

        return videos.firstOrNull { video ->
            val title = normalize(text(video.optJSONObject("title")))
            val age = text(video.optJSONObject("publishedTimeText"))
            (title.contains("preview") || title.contains("予告")) &&
                number.containsMatchIn(title) &&
                wanted.any { squash(title).contains(it) } &&
                // Old uploads usually belong to an earlier season.
                Regex("(minute|hour|day)s? ago|\\b[12] weeks? ago").containsMatchIn(age) &&
                video.optJSONArray("ownerBadges")?.toString()?.contains("VERIFIED") == true
        }?.optString("videoId")?.takeIf { it.isNotBlank() }
    }

    private fun collect(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("videoRenderer")?.let { out.add(it) }
                node.keys().forEach { collect(node.opt(it), out) }
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), out)
        }
    }

    private fun text(obj: JSONObject?): String {
        if (obj == null) return ""
        val runs = obj.optJSONArray("runs") ?: return obj.optString("simpleText")
        return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
    }

    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase()

    private fun squash(value: String) = normalize(value).filter { it.isLetterOrDigit() }
}
