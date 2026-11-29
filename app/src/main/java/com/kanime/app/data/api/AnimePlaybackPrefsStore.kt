package com.kanime.app.data.api

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class AnimePlaybackPrefs(
    val animeId: String,
    val audioType: String? = null,
    val subtitleTrack: String? = null,
    val pictureModeName: String? = null,
    val playbackSpeed: Float? = null,
    val updatedAtMs: Long = 0L,
)

/**
 * Persists per-anime playback choices (Sub/Dub audio, subtitle track, picture mode, speed)
 * so returning to any series restores the viewer's preferred setup automatically.
 */
object AnimePlaybackPrefsStore {
    private const val PREFS_NAME = "kanime_anime_playback_prefs"
    private const val KEY_ENTRIES = "entries_json_v1"
    private const val MAX_ENTRIES = 200

    private var prefs: SharedPreferences? = null
    private val cache = LinkedHashMap<String, AnimePlaybackPrefs>()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val raw = sp.getString(KEY_ENTRIES, null)
        synchronized(cache) {
            cache.clear()
            decodeEntries(raw).forEach { entry ->
                cache[entry.animeId] = entry
            }
        }
    }

    fun get(animeId: String): AnimePlaybackPrefs? {
        if (animeId.isBlank()) return null
        return synchronized(cache) { cache[animeId] }
    }

    fun update(
        animeId: String,
        audioType: String? = null,
        subtitleTrack: String? = null,
        pictureModeName: String? = null,
        playbackSpeed: Float? = null,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (animeId.isBlank()) return
        val encoded: String = synchronized(cache) {
            val prev = cache[animeId]
            val merged = AnimePlaybackPrefs(
                animeId = animeId,
                audioType = audioType ?: prev?.audioType,
                subtitleTrack = subtitleTrack ?: prev?.subtitleTrack,
                pictureModeName = pictureModeName ?: prev?.pictureModeName,
                playbackSpeed = playbackSpeed ?: prev?.playbackSpeed,
                updatedAtMs = nowMs,
            )
            cache[animeId] = merged
            trimCacheLocked()
            encodeEntries(cache.values.toList())
        }
        prefs?.edit()?.putString(KEY_ENTRIES, encoded)?.apply()
    }

    internal fun clearInMemoryForTest() {
        synchronized(cache) {
            cache.clear()
        }
    }

    private fun trimCacheLocked() {
        if (cache.size <= MAX_ENTRIES) return
        val oldestKeys = cache.values
            .sortedBy { it.updatedAtMs }
            .take(cache.size - MAX_ENTRIES)
            .map { it.animeId }
        oldestKeys.forEach { cache.remove(it) }
    }

    internal fun encodeEntries(entries: List<AnimePlaybackPrefs>): String {
        val arr = JSONArray()
        entries.take(MAX_ENTRIES).forEach { item ->
            val obj = JSONObject().apply {
                put("animeId", item.animeId)
                item.audioType?.let { put("audioType", it) }
                item.subtitleTrack?.let { put("subtitleTrack", it) }
                item.pictureModeName?.let { put("pictureModeName", it) }
                item.playbackSpeed?.let { put("playbackSpeed", it.toDouble()) }
                put("updatedAtMs", item.updatedAtMs)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun decodeEntries(raw: String?): List<AnimePlaybackPrefs> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("animeId").trim()
                    if (id.isBlank()) continue
                    val audio = obj.optString("audioType").takeIf { it.isNotBlank() && it != "null" }
                    val sub = obj.optString("subtitleTrack").takeIf { it.isNotBlank() && it != "null" }
                    val pic = obj.optString("pictureModeName").takeIf { it.isNotBlank() && it != "null" }
                    val spd = if (obj.has("playbackSpeed") && !obj.isNull("playbackSpeed")) {
                        obj.optDouble("playbackSpeed", Double.NaN).takeIf { !it.isNaN() }?.toFloat()
                    } else {
                        null
                    }
                    add(
                        AnimePlaybackPrefs(
                            animeId = id,
                            audioType = audio,
                            subtitleTrack = sub,
                            pictureModeName = pic,
                            playbackSpeed = spd,
                            updatedAtMs = obj.optLong("updatedAtMs", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
