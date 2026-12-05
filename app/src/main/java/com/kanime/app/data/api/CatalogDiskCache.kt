package com.kanime.app.data.api

import android.content.Context
import com.kanime.app.data.model.Anime
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Stale-while-revalidate disk cache for Trending, Top Airing, and Seasonal home/explore feeds.
 * Allows cold launch to populate the home and explore UI immediately before live network calls finish.
 */
object CatalogDiskCache {

    data class Snapshot(
        val trending: List<Anime>,
        val topAiring: List<Anime>,
        val seasonal: List<Anime>,
        val updatedAtMs: Long,
    )

    private const val FILE_NAME = "catalog_swr_v1.json"

    @Volatile
    private var cacheDir: File? = null

    private val lock = Any()
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "KAnime-CatalogDiskCache").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    fun init(context: Context) {
        if (cacheDir != null) return
        cacheDir = context.applicationContext.cacheDir
    }

    fun readSnapshot(maxAgeMs: Long = 7L * 24L * 60L * 60L * 1000L): Snapshot? {
        val file = snapshotFile() ?: return null
        val raw = synchronized(lock) {
            if (!file.exists()) return null
            runCatching { file.readText() }.getOrNull()
        } ?: return null
        return decodeSnapshot(raw, maxAgeMs = maxAgeMs)
    }

    fun saveSnapshotAsync(
        trending: List<Anime>,
        topAiring: List<Anime>,
        seasonal: List<Anime>,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val file = snapshotFile() ?: return
        if (trending.isEmpty() && topAiring.isEmpty() && seasonal.isEmpty()) return
        val tCopy = trending.toList()
        val aCopy = topAiring.toList()
        val sCopy = seasonal.toList()
        ioExecutor.execute {
            val payload = encodeSnapshot(
                Snapshot(
                    trending = tCopy,
                    topAiring = aCopy,
                    seasonal = sCopy,
                    updatedAtMs = nowMs,
                )
            )
            synchronized(lock) {
                runCatching {
                    val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                    tmp.writeText(payload)
                    if (!tmp.renameTo(file)) {
                        file.writeText(payload)
                        tmp.delete()
                    }
                }
            }
        }
    }

    fun clear() {
        val file = snapshotFile() ?: return
        synchronized(lock) {
            runCatching {
                file.delete()
                File(file.parentFile, "$FILE_NAME.tmp").delete()
            }
        }
    }

    internal fun encodeSnapshot(snapshot: Snapshot): String {
        val root = JSONObject()
        root.put("updatedAtMs", snapshot.updatedAtMs)
        root.put("trending", encodeAnimeList(snapshot.trending))
        root.put("topAiring", encodeAnimeList(snapshot.topAiring))
        root.put("seasonal", encodeAnimeList(snapshot.seasonal))
        return root.toString()
    }

    internal fun decodeSnapshot(
        raw: String?,
        maxAgeMs: Long = 7L * 24L * 60L * 60L * 1000L,
        nowMs: Long = System.currentTimeMillis(),
    ): Snapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val updatedAt = root.optLong("updatedAtMs", 0L)
            if (updatedAt <= 0L || (maxAgeMs > 0L && nowMs - updatedAt > maxAgeMs)) {
                return null
            }
            val trending = decodeAnimeList(root.optJSONArray("trending"))
            val topAiring = decodeAnimeList(root.optJSONArray("topAiring"))
            val seasonal = decodeAnimeList(root.optJSONArray("seasonal"))
            if (trending.isEmpty() && topAiring.isEmpty() && seasonal.isEmpty()) return null
            Snapshot(
                trending = trending,
                topAiring = topAiring,
                seasonal = seasonal,
                updatedAtMs = updatedAt,
            )
        }.getOrNull()
    }

    private fun encodeAnimeList(list: List<Anime>): JSONArray {
        val ja = JSONArray()
        list.forEach { ja.put(WatchHistoryStore.encodeAnime(it)) }
        return ja
    }

    private fun decodeAnimeList(ja: JSONArray?): List<Anime> {
        if (ja == null || ja.length() == 0) return emptyList()
        return buildList(ja.length()) {
            for (i in 0 until ja.length()) {
                val obj = ja.optJSONObject(i) ?: continue
                val anime = WatchHistoryStore.decodeAnime(obj)
                if (anime.id.isNotBlank()) add(anime)
            }
        }
    }

    private fun snapshotFile(): File? = cacheDir?.let { File(it, FILE_NAME) }
}
