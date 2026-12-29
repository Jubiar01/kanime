package com.kanime.app.data.manga

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.kanime.app.data.backup.BackupCodec
import com.kanime.app.data.backup.RestoreMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class ReadingSeries(
    val animeId: String, val primary: String, val manga: Manga, val auto: Boolean
) {
    val key: String get() = manga.aniList?.let { "al:$it" } ?: manga.mal?.let { "mal:$it" }
        ?: "$primary:${manga.id}"
}

internal data class ReadingEntry(
    val series: ReadingSeries, val chapter: Chapter, val page: Int, val pages: Int,
    val next: Chapter?, val updated: Long = System.currentTimeMillis()
) {
    val id get() = "${series.key}:${chapter.sourceId}:${chapter.id}"
    val finished get() = page == pages - 1
    val continueWith get() = if (finished) next ?: chapter else chapter
    val continuePage get() = if (finished) 0 else page

    private fun Chapter.json() = JSONObject().put("id", this.id).put("number", number)
        .put("volume", volume).put("title", title).put("group", group)
        .put("language", language).put("source", sourceId)

    fun encode(): String = JSONObject().apply {
        put("anime", series.animeId)
        put("primary", series.primary)
        put("auto", series.auto)
        val manga = series.manga
        put("manga", manga.id)
        put("title", manga.title)
        put("cover", manga.cover)
        put("aliases", JSONArray(manga.aliases.take(12)))
        put("al", manga.aniList)
        put("mal", manga.mal)
        put("derivative", manga.derivative)
        put("chapter", chapter.json())
        put("next", next?.json())
        put("page", page)
        put("pages", pages)
        put("updated", updated)
    }.toString()

    companion object {
        private fun JSONObject.chapter() = Chapter(getString("id"), optString("number"), optString("volume"),
            optString("title"), optString("group"), getString("language"), sourceId = getString("source"))

        fun decode(raw: String): ReadingEntry? = runCatching {
            val obj = JSONObject(raw)
            val manga = Manga(obj.getString("manga"), obj.getString("title"), obj.optString("cover"),
                aliases = obj.optJSONArray("aliases")?.let { names -> List(names.length()) { names.getString(it) } }.orEmpty(),
                aniList = obj.optInt("al").takeIf { it > 0 }, mal = obj.optInt("mal").takeIf { it > 0 },
                derivative = obj.optBoolean("derivative"))
            val series = ReadingSeries(obj.getString("anime"), obj.getString("primary"), manga, obj.optBoolean("auto"))
            ReadingEntry(series, obj.getJSONObject("chapter").chapter(), obj.getInt("page"), obj.getInt("pages"),
                obj.optJSONObject("next")?.chapter(), obj.getLong("updated")).takeIf { it.page in 0 until it.pages }
        }.getOrNull()
    }
}

internal class ReadingDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "manga_history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE history (entry TEXT UNIQUE NOT NULL, series TEXT NOT NULL, payload TEXT NOT NULL)")
        db.execSQL("CREATE INDEX history_by_series ON history(series)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun save(entry: ReadingEntry) {
        // A replacement goes to the top of history without duplicating the same release.
        writableDatabase.replaceOrThrow("history", null, ContentValues().apply {
            put("entry", entry.id)
            put("series", entry.series.key)
            put("payload", entry.encode())
        })
    }

    fun entries(recent: Boolean, limit: Int): List<ReadingEntry> {
        val filter = if (recent) "WHERE rowid IN (SELECT MAX(rowid) FROM history GROUP BY series)" else ""
        val sql = "SELECT payload FROM history $filter ORDER BY rowid DESC LIMIT ?"
        return readableDatabase.rawQuery(sql, arrayOf(limit.toString())).use { rows ->
            buildList {
                while (rows.moveToNext()) ReadingEntry.decode(rows.getString(0))?.let { add(it) }
            }
        }
    }

    fun remove(id: String) = writableDatabase.delete("history", "entry = ?", arrayOf(id))

    /** Every readable row, oldest first. */
    fun all(): List<ReadingEntry> = readableDatabase.rawQuery("SELECT payload FROM history ORDER BY rowid", null)
        .use { rows ->
            buildList {
                while (rows.moveToNext()) ReadingEntry.decode(rows.getString(0))?.let { add(it) }
            }
        }

    /**
     * Rewrites the table in one transaction, because row order is history order. Merge keeps rows
     * this version cannot decode; Replace drops them with everything else.
     */
    fun apply(entries: List<ReadingEntry>, mode: RestoreMode) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val unreadable = mutableListOf<ContentValues>()
            val existing = mutableListOf<ReadingEntry>()
            if (mode == RestoreMode.MERGE) {
                db.rawQuery("SELECT entry,series,payload FROM history ORDER BY rowid", null).use { rows ->
                    while (rows.moveToNext()) {
                        val entry = ReadingEntry.decode(rows.getString(2))
                        if (entry != null) existing += entry else unreadable += ContentValues().apply {
                            put("entry", rows.getString(0))
                            put("series", rows.getString(1))
                            put("payload", rows.getString(2))
                        }
                    }
                }
            }
            db.delete("history", null, null)
            unreadable.forEach { db.replaceOrThrow("history", null, it) }
            BackupCodec.mergeReadingHistory(existing, entries).forEach { save(it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun forSeries(keys: Set<String>): List<ReadingEntry> = readableDatabase.rawQuery(
        "SELECT payload FROM history WHERE series IN (${keys.joinToString { "?" }}) ORDER BY rowid DESC",
        keys.toTypedArray()
    ).use { rows ->
        buildList {
            while (rows.moveToNext()) ReadingEntry.decode(rows.getString(0))?.let { add(it) }
        }
    }
}

// Serialize database reads with pending writes, including a quick Back → Home.
internal object ReadingHistory {
    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + worker)
    private var db: ReadingDatabase? = null
    private fun database(context: Context) = db ?: ReadingDatabase(context).also { db = it }

    fun save(context: Context, entry: ReadingEntry) {
        val app = context.applicationContext
        scope.launch {
            runCatching { database(app).save(entry) }.onFailure { Log.w("ReadingHistory", "Could not save progress", it) }
        }
    }

    suspend fun entries(context: Context, recent: Boolean, limit: Int) = withContext(worker) {
        runCatching { database(context).entries(recent, limit) }
            .onFailure { Log.w("ReadingHistory", "Could not load history", it) }.getOrDefault(emptyList())
    }

    suspend fun forSeries(context: Context, series: ReadingSeries, mapping: Continuation) = withContext(worker) {
        val keys = setOf(series.key, "al:${mapping.manga}", "mal:${mapping.mangaMal}", "${series.primary}:${series.manga.id}")
        runCatching {
            database(context).forSeries(keys).filterNot { mapping.conflicts(it.series.manga) }
        }.onFailure { Log.w("ReadingHistory", "Could not load series", it) }.getOrNull()
    }

    // These throw on failure, so a backup is never silently written or restored empty.
    suspend fun exportAll(context: Context): List<ReadingEntry> = withContext(worker) { database(context).all() }

    suspend fun applyEntries(context: Context, entries: List<ReadingEntry>, mode: RestoreMode): Int =
        withContext(worker) {
            database(context).apply(entries, mode)
            entries.size
        }

    suspend fun remove(context: Context, id: String) = withContext(worker) {
        runCatching { database(context).remove(id) }.getOrDefault(0) > 0
    }
}
