package com.kanime.app.data.manga

import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.kanime.app.data.api.CatalogCache
import com.kanime.app.data.plugin.AnimeSourcePlugin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

internal data class ChapterPages(val urls: List<String>, val referer: String? = null)

internal fun chapterFromJson(row: JSONObject, fallback: String = "en", sourceId: String = ""): Chapter {
    // Old plugins may still send publisher URLs. Treat those as unavailable and discard the URL.
    val external = !row.isNull("externalUrl") && row.optString("externalUrl").isNotBlank()
    return Chapter(row.getString("id"), row.optString("number"), row.optString("volume"),
        row.optString("title"), row.optString("group"), row.optString("language", fallback),
        available = !external && row.optBoolean("available", true), sourceId = sourceId)
}

private fun JSONArray.strings() = List(length()) { getString(it) }
private fun JSONObject.series() = Manga(
    getString("id"), getString("title"), optString("cover").takeIf { it.startsWith("https://") }.orEmpty(),
    optString("status"), optJSONArray("aliases")?.strings().orEmpty(),
    optInt("anilistId").takeIf { it > 0 }, optInt("malId").takeIf { it > 0 },
    optString("lastChapter"), optBoolean("derivative")
)

/** Provider calls carry identifiers and small JSON records. Images never cross Binder. */
internal class MangaBridge(context: Context, private val plugin: AnimeSourcePlugin) {
    val cacheKey = "${plugin.id}:${plugin.providerAuthority}:${plugin.installedVersion}"
    val name = plugin.name
    private val app = context.applicationContext
    private val resolver = app.contentResolver
    private val uri = Uri.Builder().scheme("content").authority(plugin.providerAuthority).build()

    private suspend fun <T> call(
        method: String, arg: String, extras: Bundle? = null, parse: (JSONObject) -> T
    ): T = withContext(Dispatchers.IO) {
        try {
            val arguments = if (plugin.id in keiLabels) {
                if (plugin.providerAuthority != "$KEI_PACKAGE.provider" || !app.hasKeiProvider()) {
                    throw IOException("Check your KKeiyoushi installation.")
                }
                (extras ?: Bundle()).apply { putString("source", plugin.id) }
            } else extras
            val result = (if (plugin.id in keiLabels) {
                // An extension may stop independently of the app, even during an update.
                resolver.acquireUnstableContentProviderClient(uri)?.use { it.call(method, arg, arguments) }
            } else resolver.call(uri, method, arg, arguments))
                ?: throw IOException("Manga plugin unavailable. Check Plugins and retry.")
            if (!result.getBoolean("success")) {
                throw IOException(result.getString("message") ?: "Manga source unavailable.")
            }
            parse(JSONObject(result.getString("data") ?: throw JSONException("Missing data")))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Check that ${plugin.name} is installed and up to date.", e)
        }
    }

    suspend fun search(title: String, force: Boolean = false): List<Manga> {
        val key = "manga:search:$cacheKey:$title"
        if (force) CatalogCache.remove(key)
        CatalogCache.get<List<Manga>>(key)?.let { return it }
        val matches = call("searchManga", title) { data ->
            val items = data.getJSONArray("items")
            List(items.length()) { items.getJSONObject(it).series() }.distinctBy { it.id }
        }
        if (matches.isNotEmpty()) CatalogCache.set(key, matches, CatalogCache.Bucket.STREAM)
        return matches
    }

    suspend fun details(id: String, title: String? = null) =
        call("getMangaDetails", id, title?.let { Bundle().apply { putString("title", it) } }) { it.series() }

    suspend fun catalog(
        id: String, preferred: String, force: Boolean = false, onBatch: (Int, Int) -> Unit
    ): ChapterCatalog =
        withContext(Dispatchers.Default) {
            loadChapterCatalog(onBatch) { offset ->
                val extras = Bundle().apply {
                    putBoolean("allLanguages", true)
                    putString("language", preferred)
                    putInt("offset", offset)
                    if (plugin.id in keiLabels && offset == 0 && force) putBoolean("refresh", true)
                    putBoolean("descending", false)
                }
                call("getChapters", id, extras) { data ->
                    val items = data.getJSONArray("items")
                    ChapterBatch(List(items.length()) { chapterFromJson(items.getJSONObject(it), preferred, plugin.id) },
                        data.getInt("total"), data.getInt("limit"))
                }
            }
        }

    suspend fun pages(chapter: Chapter): ChapterPages {
        if (chapter.sourceId != plugin.id) throw IOException("Chapter source is unavailable.")
        if (!chapter.available) throw IOException("No native pages for this chapter.")
        return call("getChapterPages", chapter.id) { data ->
            val urls = data.getJSONArray("pages").strings()
            if (urls.isEmpty() || urls.any { !it.startsWith("https://") }) {
                throw IOException("This chapter has no available pages.")
            }
            val referer = data.optString("referer").takeIf {
                (plugin.id == MANGA_PILL || plugin.id == KEI_PILL) &&
                    it == "https://mangapill.com${chapter.id}" && chapter.id.startsWith("/chapters/")
            }
            ChapterPages(urls, referer)
        }
    }
}
