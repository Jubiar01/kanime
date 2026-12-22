package com.kanime.app.data.anilist

import android.content.Context
import com.kanime.app.data.plugin.PluginManager
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One ordered writer for UI edits, playback, reader, refresh pages and WorkManager. */
internal object AniListAccount {
    private val lane = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + lane)
    private val events = MutableStateFlow(Account())
    val state = events.asStateFlow()
    private val restored = MutableStateFlow(false)
    val ready = restored.asStateFlow()
    private var current: Account
        get() = events.value
        set(value) { events.value = value }
    private lateinit var store: AccountStore
    private lateinit var app: Context
    private const val WORK = "anilist-edits"
    private var token = ""
    private var generation = 0
    private var refreshJob: Job? = null
    private var initialized = false
    private val api = AniListNetwork

    @Synchronized fun init(context: Context) {
        if (initialized) return
        app = context.applicationContext
        store = AccountStore(app)
        initialized = true
        scope.launch {
            try {
                val saved = if (java.io.File(app.noBackupFilesDir, "anilist.db").exists()) store.load() else null
                if (saved == null) {
                    if (!bundledClient) AniListLogin.runtimeClient(app).delete()
                    return@launch
                }
                val (account, credential) = saved
                token = credential
                current = account
                if (!bundledClient) runCatching { PluginManager.refreshExtensions(app) }
                if (!account.expired) {
                    if (account.queue.values.any { it.issue.isEmpty() }) schedule()
                    if (System.currentTimeMillis() - account.refreshed > 900_000) refresh()
                }
            } catch (_: Exception) {
                current = Account(error = "Could not unlock AniList. Reset account data to reconnect.")
            } finally {
                restored.value = true
            }
        }
    }

    private fun commit(a: Account, credential: String? = null) {
        store.save(current, a, credential)
        if (credential != null) token = credential
        current = a
    }

    private fun failure(e: Exception) {
        val auth = e is ListFailure && e.code == 401
        val message = when {
            auth && current.viewer == 0 -> "AniList didn't accept this token. Sign in again or copy a fresh access token."
            e is ListFailure -> e.message.orEmpty()
            e is IOException -> "Offline or unable to reach AniList. Retry when connected."
            else -> "AniList could not save or read this change. Retry."
        }
        current = current.copy(error = message, busy = false, expired = current.expired || (auth && current.viewer != 0))
        if (auth && current.viewer != 0) runCatching { commit(current) }
    }

    private fun submit(viewer: Int = current.viewer, block: () -> Unit) {
        scope.launch {
            if (viewer != current.viewer) return@launch
            try { block() } catch (e: Exception) { failure(e) }
        }
    }

    fun loginMessage(message: String) = submit {
        if (!current.error.contains("unlock")) current = current.copy(error = message)
    }

    fun connect(credential: String): Job {
        return scope.launch {
            try {
                if (current.error.contains("unlock") ||
                    (current.viewer != 0 && !current.expired)) return@launch
                current = current.copy(busy = true, error = "")
                val viewer = api.viewer(credential, current)
                commit(viewer, credential)
                generation++
                refreshJob?.cancel()
                refreshJob = null
                if (current.queue.isNotEmpty()) schedule()
                refresh()
            } catch (e: Exception) {
                if (current.viewer == 0) AniListLogin.runtimeClient(app).delete()
                failure(e)
            }
        }
    }

    fun disconnect() = submit {
        generation++
        refreshJob?.cancel()
        WorkManager.getInstance(app).cancelUniqueWork(WORK)
        AniListLogin.cancel(app)
        store.clear()
        AniListLogin.runtimeClient(app).delete()
        token = ""
        current = Account()
        if (!bundledClient) runCatching { PluginManager.refreshExtensions(app) }
    }

    fun refresh() = submit {
        if (current.viewer == 0 || current.expired || refreshJob?.isActive == true) return@submit
        refreshJob = scope.launch {
            try {
                current = current.copy(busy = true, error = "")
                commit(api.viewer(token, current))
                val collected = mutableMapOf<String, Entry>()
                val initial = current.entries
                for (type in listOf("ANIME", "MANGA")) {
                    var page = 1
                    do {
                        ensureActive()
                        val (rows, more) = try { api.page(token, current.viewer, type, page) }
                        catch (e: ListFailure) {
                            if (e.code != 429) throw e
                            current = current.copy(error = "Rate limited · resuming automatically")
                            delay(60_000)
                            continue
                        }
                        rows.forEach { collected[it.media.key] = it }
                        if (initial.isEmpty()) {
                            commit(current.copy(entries = collected.toMap() + current.entries))
                        }
                        if (!more || rows.isEmpty()) break
                        if (page == 250) throw ListFailure(0, "Library limit reached. Displaying cached entries.")
                        page++
                        yield()
                    } while (page <= 250)
                }
                // Preserve edits committed by the worker while later pages were loading.
                for (key in initial.keys + current.entries.keys) {
                    val now = current.entries[key]
                    if (initial[key] != now && now != collected[key]) {
                        if (now == null) collected.remove(key) else collected[key] = now
                    }
                }
                commit(current.copy(entries = collected.toMap(), busy = false, error = "",
                    refreshed = System.currentTimeMillis()))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { failure(e) }
        }
    }

    fun settings(modeKey: String, mode: Tracking?) = submit {
        commit(current.copy(modes = if (mode == null) current.modes - modeKey else current.modes + (modeKey to mode)))
    }
    fun toggleHome() = submit { commit(current.copy(home = !current.home)) }
    fun link(target: Target, media: Media) = submit {
        require(target.manga == media.manga)
        commit(current.copy(matches = current.matches + (target.local to media)))
    }

    private fun schedule(immediate: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<AniListWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf("viewer" to current.viewer)).build()
        val policy = if (immediate) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE
        WorkManager.getInstance(app).enqueueUniqueWork(WORK, policy, request)
    }

    private fun enqueue(p: Pending) {
        commit(current.copy(queue = current.queue + (p.base.media.key to p)))
        if (p.issue.isEmpty() && !current.expired) schedule()
    }

    fun edit(viewer: Int, p: Pending) = submit(viewer) {
        val key = p.base.media.key
        if (p.changes.isEmpty() && !p.delete) discardInternal(key) else enqueue(p)
    }

    private fun discardInternal(key: String) = commit(current.copy(queue = current.queue - key))
    fun discard(key: String) = submit { discardInternal(key) }
    fun retry() = submit {
        if (!current.expired) {
            if (current.queue.values.any { it.issue.isEmpty() }) schedule(immediate = true)
            refresh()
        }
    }

    fun completed(target: Target, number: Int) {
        if (!accountsEnabled || number <= 0 || current.viewer == 0) return
        submit {
            val media = current.match(target) ?: return@submit
            val key = media.key
            val old = current.queue[key]
            if (old != null && (!old.automatic || old.issue !in listOf("", "Confirm progress"))) return@submit
            val entry = old?.proposed ?: current.entries[key] ?: return@submit
            val edit = progressEdit(entry, number, current.mode(media)) ?: return@submit
            enqueue(if (old == null) edit else edit.copy(base = old.base, changes = old.changes + edit.changes,
                issue = old.issue.ifEmpty { edit.issue }))
        }
    }

    suspend fun sync(viewer: Int) = withContext(lane) {
        if (viewer != current.viewer || viewer == 0 || current.expired) return@withContext true
        try {
            if (current.queue.values.none { it.issue.isEmpty() }) return@withContext true
            val profile = api.viewer(token, current)
            val session = generation
            for ((key, edit) in current.queue) {
                yield()
                if (session != generation || viewer != current.viewer || current.expired) break
                if (edit.issue.isNotEmpty() || current.queue[key] != edit) continue
                if ("score" in edit.changes && profile.scale != edit.scale) {
                    enqueue(edit.copy(issue = "Score scale changed · refresh and review"))
                    continue
                }
                val remote = api.single(token, viewer, edit.base.media)
                ensureActive()
                val applied = if (edit.delete) remote == null else remote != null &&
                    edit.changes.all { (k, v) -> remote.fields[k] == v }
                val fresh = if (remote == null) current.entries - key else current.entries + (key to remote)
                if (!applied && edit.conflicts(remote)) {
                    commit(current.copy(entries = fresh, queue = current.queue +
                        (key to edit.copy(issue = "Changed on AniList · review both versions"))))
                    continue
                }
                val result = try {
                    if (applied) remote else api.write(token, edit, remote)
                } catch (e: ListFailure) {
                    if (e.code !in listOf(400, 422)) throw e
                    enqueue(edit.copy(issue = "Rejected · review changes"))
                    continue
                }
                commit(current.copy(entries = if (result == null) fresh - key else fresh + (key to result),
                    queue = current.queue - key, error = ""))
            }
            true
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failure(e); current.expired }
    }

    suspend fun <T> read(viewer: Int, block: (String) -> T): T = withContext(lane) {
        check(viewer != 0 && viewer == current.viewer && !current.expired)
        try { block(token) } catch (e: ListFailure) {
            if (e.code == 401) failure(e)
            throw e
        }
    }
}

class AniListWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AniListAccount.init(applicationContext)
        AniListAccount.ready.first { it }
        return if (AniListAccount.sync(inputData.getInt("viewer", 0))) Result.success() else Result.retry()
    }
}
