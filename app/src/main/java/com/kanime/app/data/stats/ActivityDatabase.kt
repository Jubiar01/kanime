package com.kanime.app.data.stats

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.kanime.app.data.model.Anime
import com.kanime.app.data.manga.ReadingSeries
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

internal fun dayAt(ms: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()) =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(Date(ms))

internal fun splitDays(start: Long, elapsed: Long, zone: TimeZone, add: (String, Long) -> Unit) {
    var cursor = start
    val end = start + elapsed
    val midnight = GregorianCalendar(zone)
    while (cursor < end) {
        midnight.timeInMillis = cursor
        midnight.set(Calendar.HOUR_OF_DAY, 12)
        midnight.add(Calendar.DAY_OF_MONTH, 1)
        midnight.set(Calendar.HOUR_OF_DAY, 0)
        midnight.set(Calendar.MINUTE, 0)
        midnight.set(Calendar.SECOND, 0)
        midnight.set(Calendar.MILLISECOND, 0)
        val next = minOf(end, midnight.timeInMillis.coerceAtLeast(cursor + 1))
        add(dayAt(cursor, zone), next - cursor)
        cursor = next
    }
}

internal class ActivityDatabase(context: Context) : SQLiteOpenHelper(
    context, File(context.noBackupFilesDir, "activity.db").absolutePath, null, 1
) {
    override fun onCreate(db: SQLiteDatabase) = onUpgrade(db, 0, 1)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 1) {
            db.execSQL("CREATE TABLE daily(day TEXT, series TEXT, ms INTEGER, PRIMARY KEY(day,series))")
            db.execSQL("CREATE TABLE tags(series TEXT PRIMARY KEY, genres TEXT, studios TEXT)")
            db.execSQL("CREATE TABLE aliases(id TEXT PRIMARY KEY, series TEXT)")
            db.execSQL("CREATE TABLE completed(year TEXT, kind TEXT, series TEXT, slot TEXT, day TEXT, PRIMARY KEY(year,kind,series,slot))")
            db.execSQL("CREATE TABLE checkpoint(session TEXT PRIMARY KEY, seq INTEGER)")
            db.execSQL("CREATE TABLE tracking(id INTEGER PRIMARY KEY, day TEXT)")
        }
    }
}

internal inline fun SQLiteDatabase.atomic(block: SQLiteDatabase.() -> Unit) {
    beginTransaction()
    try {
        block()
        setTransactionSuccessful()
    } finally {
        endTransaction()
    }
}

internal fun SQLiteDatabase.complete(day: String, kind: String, series: String, slot: String) {
    execSQL("INSERT OR IGNORE INTO completed VALUES(?,?,?,?,?)", arrayOf(day.take(4),kind,series,slot,day))
}

// Called in the same transaction as the daily increments and yearly completion.
internal fun SQLiteDatabase.acceptCheckpoint(session: String, seq: Long): Boolean {
    val previous = rawQuery("SELECT seq FROM checkpoint WHERE session=?", arrayOf(session))
        .use { if (it.moveToFirst()) it.getLong(0) else -1L }
    if (previous >= seq) return false
    execSQL("INSERT OR REPLACE INTO checkpoint VALUES(?,?)", arrayOf<Any>(session, seq))
    return true
}

private fun List<String>.tags() = map { it.trim() }.filter {
    it.isNotEmpty() && it.lowercase() !in setOf("unknown","unknown studio","n/a","-","?","none","—","null")
}.distinctBy { it.lowercase() }

private fun SQLiteDatabase.mergeCompletions(kind: String, old: String, key: String) {
    execSQL("""INSERT OR REPLACE INTO completed
        SELECT a.year,a.kind,?,a.slot,min(a.day,coalesce(b.day,a.day)) FROM completed a
        LEFT JOIN completed b ON b.series=? AND b.kind=a.kind AND b.year=a.year AND b.slot=a.slot
        WHERE a.series=? AND a.kind=?""", arrayOf(key,key,old,kind))
    execSQL("DELETE FROM completed WHERE series=? AND kind=?", arrayOf(old,kind))
}

// Manga and anime IDs occupy independent namespaces, even when their numeric IDs coincide.
internal fun SQLiteDatabase.identifyReading(series: ReadingSeries): String {
    val ids = listOfNotNull(series.manga.aniList?.let { "al:$it" }, series.manga.mal?.let { "mal:$it" },
        "${series.primary}:${series.manga.id}").distinct()
    val known = ids.mapNotNull { id ->
        rawQuery("SELECT series FROM aliases WHERE id=?", arrayOf("reading:$id")).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }
    val keys = (known + ids + series.key).distinct()
    val key = keys.firstOrNull { it.startsWith("al:") } ?: keys.firstOrNull { it.startsWith("mal:") } ?: series.key
    for (old in keys - key) {
        mergeCompletions("chapter", old, key)
        execSQL("UPDATE aliases SET series=? WHERE id LIKE 'reading:%' AND series=?", arrayOf(key,old))
    }
    ids.forEach { execSQL("INSERT OR REPLACE INTO aliases VALUES(?,?)", arrayOf("reading:$it",key)) }
    return key
}

// Link catalog IDs even when they arrive on different refreshes of the same app ID.
internal fun SQLiteDatabase.identify(anime: Anime): String {
    val ids = listOfNotNull(anime.anilistId?.takeIf { it > 0 }?.let { "al:$it" },
        anime.malId?.takeIf { it > 0 }?.let { "mal:$it" }, "app:${anime.id}")
    val existing = ids.mapNotNull { id ->
        rawQuery("SELECT series FROM aliases WHERE id=?", arrayOf(id)).use { if (it.moveToFirst()) it.getString(0) else null }
    }.distinct()
    val key = (existing + ids).minBy { when (it.substringBefore(':')) { "al" -> 0; "mal" -> 1; else -> 2 } }
    for (old in existing - key) {
        rawQuery("SELECT day,ms FROM daily WHERE series=?", arrayOf(old)).use {
            while (it.moveToNext()) addTime(it.getString(0), key, it.getLong(1))
        }
        execSQL("DELETE FROM daily WHERE series=?", arrayOf(old))
        mergeCompletions("episode", old, key)
        execSQL("UPDATE aliases SET series=? WHERE id NOT LIKE 'reading:%' AND series=?", arrayOf(key,old))
        execSQL("UPDATE OR IGNORE tags SET series=? WHERE series=?", arrayOf(key,old))
        execSQL("DELETE FROM tags WHERE series=?", arrayOf(old))
    }
    ids.forEach { execSQL("INSERT OR REPLACE INTO aliases VALUES(?,?)", arrayOf(it,key)) }
    execSQL("INSERT OR IGNORE INTO tags VALUES(?,'[]','[]')", arrayOf(key))
    val genres = anime.genres.tags()
    val studios = anime.studios.tags().ifEmpty { listOf(anime.studio).tags() }
    if (genres.isNotEmpty()) execSQL("UPDATE tags SET genres=? WHERE series=?", arrayOf(JSONArray(genres).toString(),key))
    if (studios.isNotEmpty()) execSQL("UPDATE tags SET studios=? WHERE series=?", arrayOf(JSONArray(studios).toString(),key))
    return key
}

internal fun SQLiteDatabase.addTime(day: String, series: String, ms: Long) {
    execSQL("INSERT OR IGNORE INTO daily VALUES(?,?,0)", arrayOf(day,series))
    execSQL("UPDATE daily SET ms=ms+? WHERE day=? AND series=?", arrayOf<Any>(ms, day, series))
}
