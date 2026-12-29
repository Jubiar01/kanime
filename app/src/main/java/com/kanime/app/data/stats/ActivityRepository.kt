package com.kanime.app.data.stats

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanime.app.BuildConfig
import com.kanime.app.data.backup.AliasRow
import com.kanime.app.data.backup.BackupCodec
import com.kanime.app.data.backup.CompletedRow
import com.kanime.app.data.backup.DailyRow
import com.kanime.app.data.backup.RestoreMode
import com.kanime.app.data.backup.TagRow
import com.kanime.app.data.backup.WrappedStatsPayload
import com.kanime.app.data.manga.ReadingSeries
import com.kanime.app.data.model.Anime
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import java.util.*
import java.util.concurrent.Executors

internal data class ActivityDay(val ms: Long = 0, val episodes: Int = 0, val chapters: Int = 0)
internal data class YearStats(
    val year: Int, val since: String?, val days: Map<String, ActivityDay>,
    val genres: List<String>, val studios: List<String>, val current: Int, val longest: Int
) {
    val ms = days.values.sumOf { it.ms }
    val episodes = days.values.sumOf { it.episodes }
    val chapters = days.values.sumOf { it.chapters }
}

internal fun streak(end: String, qualified: Set<String>, year: Int? = null): Int {
    val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"))
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
    formatter.timeZone = calendar.timeZone
    calendar.clear()
    calendar.set(end.take(4).toInt(), end.substring(5,7).toInt()-1, end.takeLast(2).toInt())
    var count = 0
    var best = 0
    // Current may end yesterday. Longest considers only the requested year.
    repeat(if (year == null) qualified.size + 1 else 366) { offset ->
        if (year != null && calendar.get(Calendar.YEAR) != year) return best
        if (formatter.format(calendar.time) in qualified) {
            count++
            best = maxOf(best, count)
        } else {
            if (year == null && offset > 0) return best
            count = 0
        }
        calendar.add(Calendar.DATE, -1)
    }
    return best
}

internal object ActivityRepository {
    private val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(io + SupervisorJob())
    private lateinit var app: Context
    private val database by lazy { ActivityDatabase(app) }
    private val preferences get() = app.getSharedPreferences("wrapped", Context.MODE_PRIVATE)
    private val deleting = MutableStateFlow(false)
    val resetting = deleting.asStateFlow()
    private val tracking = MutableStateFlow(false)
    val enabled = tracking.asStateFlow()
    val revision = MutableStateFlow(0L)
    val failure = MutableStateFlow<String?>(null)
    // Accessed only on the playback thread (main).
    val trackers = mutableSetOf<PlaybackTracker>()

    fun init(context: Context) {
        if (!BuildConfig.WRAPPED || ::app.isInitialized) return
        app = context.applicationContext
        if (preferences.getBoolean("pendingDelete", false)) {
            delete()
            return
        }
        tracking.value = preferences.getBoolean("enabled", true)
        write {
            // Session tokens cannot be retried after process death.
            execSQL("DELETE FROM checkpoint")
            if (enabled.value) ensureTrackingStart(dayAt())
        }
        scope.launch { runCatching { expireRecaps(app) } }
    }

    private fun SQLiteDatabase.ensureTrackingStart(day: String) {
        execSQL("INSERT OR IGNORE INTO tracking VALUES(1,?)", arrayOf(day))
    }

    private fun write(block: SQLiteDatabase.() -> Unit) {
        scope.launch {
            try {
                database.writableDatabase.atomic(block)
                revision.update { it + 1 }
            } catch (e: Exception) {
                Log.w("Wrapped", "Activity write failed", e)
                failure.value = "Could not save statistics. Check device storage and try again."
            }
        }
    }

    fun enable(value: Boolean) {
        if (tracking.value == value || deleting.value || !::app.isInitialized) return
        if (value && preferences.getBoolean("pendingDelete", false)) {
            failure.value = "Finish deleting statistics before enabling tracking."
            return
        }
        if (!value) trackers.forEach { it.stop() }
        tracking.value = value
        preferences.edit().putBoolean("enabled", value).apply()
        if (value) {
            write { ensureTrackingStart(dayAt()) }
            trackers.forEach { it.restart() }
        }
    }

    fun delete() {
        if (!::app.isInitialized || deleting.value) return
        enable(false)
        deleting.value = true
        failure.value = null
        preferences.edit().putBoolean("enabled", false).putBoolean("pendingDelete", true).apply()
        // A crash after queuing the reset must not restore old statistics at next startup.
        scope.launch {
            try {
                // Persist the reset request before touching the database. A failed
                // transaction will then be retried at startup with tracking off.
                check(preferences.edit().putBoolean("enabled", false).putBoolean("pendingDelete", true).commit())
                database.writableDatabase.atomic {
                    for (table in listOf("daily","tags","aliases","completed","checkpoint","tracking"))
                        execSQL("DELETE FROM $table")
                }
                expireRecaps(app, all = true)
                check(preferences.edit().remove("pendingDelete").commit())
                failure.value = null
            } catch (e: Exception) {
                Log.w("Wrapped", "Statistics reset failed", e)
                failure.value = "Statistics deletion did not finish. Retry in Settings."
            } finally {
                deleting.value = false
                revision.update { it + 1 }
            }
        }
    }

    fun chapter(series: ReadingSeries, slot: String) {
        if (!enabled.value) return
        val day = dayAt()
        write {
            ensureTrackingStart(day)
            complete(day, "chapter", identifyReading(series), slot)
        }
    }

    fun record(session: String, seq: Long, anime: Anime, episode: Int, start: Long,
               ms: Long, zone: TimeZone, completion: String?) {
        if (!enabled.value) return
        write {
            if (!acceptCheckpoint(session, seq)) return@write
            val key = identify(anime)
            splitDays(start, ms, zone) { day, duration ->
                ensureTrackingStart(day)
                addTime(day, key, duration)
            }
            if (completion != null) complete(completion, "episode", key, episode.toString())
        }
    }

    private val backupAvailable
        get() = ::app.isInitialized && !deleting.value && !preferences.getBoolean("pendingDelete", false)

    private fun <T> SQLiteDatabase.rows(sql: String, read: (android.database.Cursor) -> T): List<T> =
        rawQuery(sql, null).use { cursor -> buildList { while (cursor.moveToNext()) add(read(cursor)) } }

    private fun jsonList(raw: String?): List<String> {
        val array = runCatching { JSONArray(raw.orEmpty()) }.getOrNull() ?: return emptyList()
        return List(array.length()) { array.optString(it) }
    }

    /** Null when statistics cannot be read right now. Session checkpoints are never exported. */
    suspend fun exportBackupPayload(): WrappedStatsPayload? = withContext(io) {
        if (!backupAvailable) return@withContext null
        val db = database.readableDatabase
        WrappedStatsPayload(
            enabled = tracking.value,
            trackingStartDay = db.rows("SELECT day FROM tracking") { it.getString(0) }.firstOrNull(),
            daily = db.rows("SELECT day,series,ms FROM daily") { DailyRow(it.getString(0), it.getString(1), it.getLong(2)) },
            tags = db.rows("SELECT series,genres,studios FROM tags") {
                TagRow(it.getString(0), jsonList(it.getString(1)), jsonList(it.getString(2)))
            },
            aliases = db.rows("SELECT id,series FROM aliases") { AliasRow(it.getString(0), it.getString(1)) },
            completed = db.rows("SELECT kind,series,slot,day FROM completed") {
                CompletedRow(it.getString(0), it.getString(1), it.getString(2), it.getString(3))
            },
        )
    }

    /** Returns false if skipped. Merge takes the larger watch time per day, never the sum. */
    suspend fun importBackupPayload(payload: WrappedStatsPayload, mode: RestoreMode): Boolean {
        val applied = withContext(io) {
            if (!backupAvailable) return@withContext false
            database.writableDatabase.atomic {
                if (mode == RestoreMode.REPLACE) {
                    for (table in listOf("daily", "tags", "aliases", "completed", "tracking")) execSQL("DELETE FROM $table")
                }
                val known = rows("SELECT id,series FROM aliases") { it.getString(0) to it.getString(1) }.toMap()
                val data = BackupCodec.remapStats(payload, known)
                for (row in data.daily) {
                    execSQL("INSERT OR IGNORE INTO daily VALUES(?,?,0)", arrayOf(row.day, row.series))
                    execSQL("UPDATE daily SET ms=max(ms,?) WHERE day=? AND series=?", arrayOf<Any>(row.ms, row.day, row.series))
                }
                for (row in data.tags) {
                    execSQL("INSERT OR IGNORE INTO tags VALUES(?,'[]','[]')", arrayOf(row.series))
                    if (row.genres.isNotEmpty()) execSQL("UPDATE tags SET genres=? WHERE series=? AND genres='[]'",
                        arrayOf(JSONArray(row.genres).toString(), row.series))
                    if (row.studios.isNotEmpty()) execSQL("UPDATE tags SET studios=? WHERE series=? AND studios='[]'",
                        arrayOf(JSONArray(row.studios).toString(), row.series))
                }
                for (row in data.aliases) execSQL("INSERT OR IGNORE INTO aliases VALUES(?,?)", arrayOf(row.id, row.series))
                for (row in data.completed) {
                    complete(row.day, row.kind, row.series, row.slot)
                    execSQL("UPDATE completed SET day=min(day,?) WHERE year=? AND kind=? AND series=? AND slot=?",
                        arrayOf(row.day, row.day.take(4), row.kind, row.series, row.slot))
                }
                data.trackingStartDay?.let {
                    execSQL("INSERT OR IGNORE INTO tracking VALUES(1,?)", arrayOf(it))
                    execSQL("UPDATE tracking SET day=min(day,?)", arrayOf(it))
                }
            }
            revision.update { it + 1 }
            true
        }
        // Merge never switches tracking back on for someone who turned it off.
        if (applied) withContext(Dispatchers.Main) {
            enable(if (mode == RestoreMode.REPLACE) payload.enabled else payload.enabled && tracking.value)
        }
        return applied
    }

    suspend fun summary(year: Int): YearStats = withContext(io) {
        val db = database.readableDatabase
        val since = db.rawQuery("SELECT day FROM tracking", null).use { if (it.moveToFirst()) it.getString(0) else null }
        val days = mutableMapOf<String, ActivityDay>()
        val qualified = mutableSetOf<String>()
        db.rawQuery("SELECT day,sum(ms) FROM daily GROUP BY day", null).use {
            while (it.moveToNext()) {
                val day = it.getString(0)
                val ms = it.getLong(1)
                if (ms >= 300000) qualified += day
                if (day.startsWith("$year-")) days[day] = ActivityDay(ms)
            }
        }
        db.rawQuery("SELECT day,kind,count(*) FROM completed WHERE year=? GROUP BY day,kind", arrayOf("$year")).use {
            while (it.moveToNext()) {
                val day = it.getString(0)
                val value = days[day] ?: ActivityDay()
                days[day] = if (it.getString(1) == "episode") value.copy(episodes = it.getInt(2))
                    else value.copy(chapters = it.getInt(2))
            }
        }
        val genres = mutableMapOf<String,Long>()
        val studios = mutableMapOf<String,Long>()
        fun credit(json: String, ms: Long, ranks: MutableMap<String,Long>) {
            val tags = JSONArray(json)
            repeat(tags.length()) {
                val tag = tags.getString(it)
                ranks[tag] = (ranks[tag] ?: 0L) + ms
            }
        }
        db.rawQuery("""SELECT genres,studios,sum(ms) FROM daily JOIN tags USING(series)
            WHERE day BETWEEN ? AND ? GROUP BY series""", arrayOf("$year-01-01","$year-12-31")).use {
            while (it.moveToNext()) {
                credit(it.getString(0), it.getLong(2), genres)
                credit(it.getString(1), it.getLong(2), studios)
            }
        }
        fun rank(values: Map<String,Long>) = values.keys.sortedWith(compareByDescending<String> { values[it] }.thenBy { it })
        YearStats(year, since?.takeIf { it > "$year-01-01" && it.startsWith("$year-") }, days.toMap(),
            rank(genres), rank(studios), streak(dayAt(), qualified), streak("$year-12-31", qualified, year))
    }
}

internal class StatsViewModel : ViewModel() {
    private var currentYear = dayAt().take(4).toInt()
    val year = MutableStateFlow(currentYear)
    val loadFailed = MutableStateFlow(false)
    private val refresh = MutableStateFlow(0)
    fun retry() { refresh.update { it + 1 } }

    // Re-evaluate the streak when midnight passes with the dashboard still open.
    private val today = flow {
        while (currentCoroutineContext().isActive) {
            val date = dayAt()
            val newYear = date.take(4).toInt()
            if (year.value == currentYear || year.value > newYear) year.value = newYear
            currentYear = newYear
            emit(date)
            delay(60_000)
        }
    }.distinctUntilChanged()
    val summary = combine(year, ActivityRepository.revision, refresh, today) { selected, _, _, _ ->
        try {
            ActivityRepository.summary(selected).also { loadFailed.value = false }
        }
        catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("Wrapped", "Could not load statistics", e)
            loadFailed.value = true
            null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, replayExpirationMillis = 0), null)
}
