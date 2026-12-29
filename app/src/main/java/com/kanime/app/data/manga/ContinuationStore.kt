package com.kanime.app.data.manga

import android.content.Context
import android.util.Log
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.backup.BackupCodec
import com.kanime.app.data.backup.ContinuationPayload
import com.kanime.app.data.backup.RestoreMode
import com.kanime.app.data.model.Anime
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

internal data class SavedContinuation(val anime: Anime, val target: Continuation?, val changed: Boolean)

internal class ContinuationStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("manga-continuations", 0)
    companion object {
        val revision = MutableStateFlow(0)
        @Volatile private var cached: List<Continuation>? = null
    }

    val records get() = cached ?: runCatching {
        app.assets.open("manga_continuations.v1.json").bufferedReader().use { ContinuationResolver.parse(it.readText()) }
    }.onFailure { Log.e("Continuations","Invalid mapping asset",it) }.getOrDefault(emptyList()).also { cached = it }

    fun hidden(id: String) = prefs.getBoolean("hidden:$id",false)
    fun hide(id: String, value: Boolean) {
        prefs.edit().putBoolean("hidden:$id",value).apply()
        revision.value++
    }

    fun contains(id: String) = prefs.contains("saved:$id")
    fun remove(id: String) {
        prefs.edit().remove("saved:$id").apply()
        revision.value++
    }

    fun save(anime: Anime, target: Continuation) {
        val json = WatchHistoryStore.encodeAnime(anime.copy(synopsis = "")).put("revision",target.revision)
            .put("manga",target.manga).put("mangaMal",target.mangaMal).put("chapter",target.chapter)
        prefs.edit().putString("saved:${anime.id}",json.toString()).apply()
        revision.value++
    }

    fun exportRaw(): ContinuationPayload {
        val all = prefs.all
        return ContinuationPayload(
            saved = all.entries.mapNotNull { (key, value) ->
                if (key.startsWith("saved:") && value is String) key.removePrefix("saved:") to value else null
            }.toMap(),
            hidden = all.entries.filter { it.key.startsWith("hidden:") && it.value == true }
                .map { it.key.removePrefix("hidden:") }.toSet(),
        )
    }

    fun applyRaw(payload: ContinuationPayload, mode: RestoreMode) {
        val target = if (mode == RestoreMode.REPLACE) payload
        else BackupCodec.mergeContinuations(exportRaw(), payload)
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith("saved:") || it.startsWith("hidden:") }.forEach { editor.remove(it) }
        target.saved.forEach { (id, row) -> editor.putString("saved:$id", row) }
        target.hidden.forEach { editor.putBoolean("hidden:$it", true) }
        check(editor.commit()) { "Could not save continuations" }
        revision.value++
    }

    fun saved() = prefs.all.filterKeys { it.startsWith("saved:") }.values.mapNotNull { raw ->
        runCatching {
            val row = JSONObject(raw as String)
            val anime = WatchHistoryStore.decodeAnime(row)
            val target = ContinuationResolver.resolve(anime,records)
            SavedContinuation(anime,target,target == null || row.optInt("revision") != target.revision ||
                row.optInt("manga") != target.manga || row.optInt("mangaMal") != target.mangaMal ||
                row.optString("chapter") != target.chapter)
        }.getOrNull()
    }.sortedBy { it.anime.title }
}
