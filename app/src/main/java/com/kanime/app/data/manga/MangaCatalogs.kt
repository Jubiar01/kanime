package com.kanime.app.data.manga

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class CatalogResult(val catalog: ChapterCatalog, val notice: String? = null)

// Only metadata is cached. Page URLs are resolved at read time and can expire.
internal object MangaCatalogs {
    private data class Key(val source: String, val backup: String?, val manga: String, val language: String)
    private data class Cached(val result: CatalogResult, val created: Long = System.nanoTime())
    private val cache = LinkedHashMap<Key, Cached>(4, 0.75f, true)

    suspend fun load(
        bridge: MangaBridge, backup: MangaBridge?, manga: Manga, preferred: String,
        force: Boolean = false, progress: (Int, Int) -> Unit = { _, _ -> }
    ): CatalogResult = withContext(Dispatchers.Default) {
        val key = Key(bridge.cacheKey, backup?.cacheKey, manga.id, preferred)
        val cached = synchronized(cache) { if (force) { cache.remove(key); null } else cache[key] }
        if (cached != null && System.nanoTime() - cached.created < 180_000_000_000L) {
            return@withContext cached.result
        }
        val extra = backup?.let { source ->
            async {
                try {
                    Result.success(source.findEnglishCatalog(manga, force))
                } catch (e: IOException) {
                    Result.failure(e)
                }
            }
        }
        val main = try {
            bridge.catalog(manga.id, preferred, force, progress)
        } catch (e: IOException) {
            if (extra == null) throw e
            null
        }
        val fetched = extra?.await()
        val english = fetched?.getOrNull()
        val merged = combinedCatalog(main, english)
        merged.prepareForReading()
        val added = (merged.counts["en"] ?: 0) - (main?.counts?.get("en") ?: 0)
        val notice = when {
            backup == null -> null
            main == null -> "MangaDex is unavailable. Showing English chapters from ${backup.name}."
            fetched?.isFailure == true -> "${backup.name} is unavailable. Showing MangaDex only."
            english == null -> "No matching series on ${backup.name}. Showing MangaDex only."
            added > 0 -> "${backup.name} fills $added English chapter gaps."
            else -> "${backup.name} is available as an English backup."
        }
        val result = CatalogResult(merged, notice)
        if (main != null && fetched?.isFailure != true && merged.slots.isNotEmpty()) {
            synchronized(cache) {
                cache[key] = Cached(result)
                if (cache.size > 3) cache.remove(cache.keys.first())
            }
        }
        result
    }
}
