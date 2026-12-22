package com.kanime.app.data.plugin

import android.content.ContentProviderClient
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.kanime.app.data.extension.EXT_PREFIX
import com.kanime.app.data.extension.ExtensionPlaybackHeaders
import com.kanime.app.data.extension.ExtensionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class PluginEpisode(
    val num: Double,
    val id: String,
    val title: String
)

data class PluginServer(
    val name: String,
    val sourceId: String,
    val type: String // "sub", "dub", "raw"
)

data class PluginSubtitle(
    val lang: String,
    val url: String,
    val isDefault: Boolean = false,
    val langCode: String? = null
)

data class SubtitleSyncResult(
    val ok: Boolean,
    val offsetMs: Long,
    val scale: Double,
    val confidence: String, // "high" | "medium" | "low"
    val reason: String,
    val uncertaintyMs: Long = 0L // width of the interval the real offset lies in (KOpenSubtitle 1.0.4+)
)

data class PluginStream(
    val embedUrl: String,
    val m3u8: String?,
    val referer: String? = null,
    val subtitles: List<PluginSubtitle> = emptyList(),
    val serverName: String,
    val type: String = "hls",
    val extensionHeaders: ExtensionPlaybackHeaders? = null,
    val audioTracks: List<PluginSubtitle> = emptyList()
)

object PluginBridge {

    private const val TAG = "PluginBridge"
    const val KANIKOTO_AUTHORITY = "com.kanime.plugin.kanikoto.provider"
    const val KANIKOTO_PACKAGE = "com.kanime.plugin.kanikoto"
    const val KANIMAREVIVAL_AUTHORITY = "com.kanime.plugin.kanimarevival.provider"
    const val KANIMAREVIVAL_PACKAGE = "com.kanime.plugin.kanimarevival"
    const val KOPENSUBTITLE_AUTHORITY = "com.kanime.plugin.kopensubtitle.provider"
    const val KOPENSUBTITLE_PACKAGE = "com.kanime.plugin.kopensubtitle"

    const val LEASE_OWNER_DOWNLOAD = "download"
    const val LEASE_OWNER_PLAYER = "player"
    private const val PLUGIN_KEEPALIVE_INTERVAL_MS = 4_000L

    private val leaseScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val leaseMutex = Mutex()
    private val ownerAuthorities = ConcurrentHashMap<String, Set<String>>()
    private val activeLeases = ConcurrentHashMap<String, ContentProviderClient>()
    private var leaseKeepaliveJob: Job? = null
    @Volatile
    private var leaseAppContext: Context? = null

    fun isPluginInstalled(context: Context, packageName: String = KANIKOTO_PACKAGE): Boolean {
        if (packageName.isBlank()) return false
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: Exception) {
            false
        }
    }

    private val warmedAuthorities = ConcurrentHashMap.newKeySet<String>()

    /**
     * Replaces the set of plugin provider authorities held open by [owner].
     *
     * Holding an unstable [ContentProviderClient] plus periodic `ping` calls keeps the external
     * plugin process bound above `APP_BACKGROUND` on Android 14–16 so the OS firewall does not cut
     * off DNS/sockets for loopback proxies (`127.0.0.1:<port>`) mid-episode or mid-download.
     */
    suspend fun setOwnerLeases(context: Context, owner: String, authorities: Set<String>) {
        val clean = authorities.map { leaseAuthority(context, it) }.filter { it.isNotBlank() }.toSet()
        val appCtx = context.applicationContext
        leaseAppContext = appCtx
        withContext(Dispatchers.IO) {
            leaseMutex.withLock {
                if (clean.isEmpty()) {
                    ownerAuthorities.remove(owner)
                } else {
                    ownerAuthorities[owner] = clean
                }
                reconcileLeasesLocked(appCtx)
            }
        }
    }

    /**
     * Ensures [owner] holds an active lease on [authority] and verifies the plugin proxy is awake.
     */
    suspend fun acquireOwnerLease(context: Context, owner: String, authority: String) {
        val clean = leaseAuthority(context, authority)
        if (clean.isBlank()) return
        val appCtx = context.applicationContext
        leaseAppContext = appCtx
        withContext(Dispatchers.IO) {
            var existingClient: ContentProviderClient? = null
            leaseMutex.withLock {
                val prev = ownerAuthorities[owner].orEmpty()
                if (clean !in prev) {
                    ownerAuthorities[owner] = prev + clean
                }
                val current = activeLeases[clean]
                if (current == null) {
                    acquireLeaseLocked(appCtx, clean)
                } else {
                    existingClient = current
                }
                ensureKeepaliveLoopLocked()
            }
            val client = existingClient ?: return@withContext
            val alive = runCatching {
                client.call("ping", null, null) != null
            }.getOrDefault(false)
            if (!alive) {
                leaseMutex.withLock {
                    if (activeLeases[clean] === client) {
                        closeProviderClient(client)
                        activeLeases.remove(clean)
                    }
                    if (!activeLeases.containsKey(clean) && clean in unionNeededAuthorities()) {
                        acquireLeaseLocked(appCtx, clean)
                    }
                    ensureKeepaliveLoopLocked()
                }
            }
        }
    }

    suspend fun releaseOwnerLeases(owner: String) {
        withContext(Dispatchers.IO) {
            leaseMutex.withLock {
                ownerAuthorities.remove(owner)
                val appCtx = leaseAppContext ?: return@withLock
                reconcileLeasesLocked(appCtx)
            }
        }
    }

    fun releaseOwnerLeasesAsync(owner: String) {
        leaseScope.launch { releaseOwnerLeases(owner) }
    }

    // Extension relays live in KAnime's private provider, shared across all installed sources.
    private fun leaseAuthority(context: Context, id: String): String =
        if (id.startsWith(EXT_PREFIX)) "${context.packageName}.extensions" else id.trim()

    private fun unionNeededAuthorities(): Set<String> {
        val merged = HashSet<String>()
        for (set in ownerAuthorities.values) {
            merged.addAll(set)
        }
        return merged
    }

    private fun reconcileLeasesLocked(appCtx: Context) {
        val needed = unionNeededAuthorities()
        val toRemove = activeLeases.keys.filter { it !in needed }
        for (auth in toRemove) {
            activeLeases.remove(auth)?.let { closeProviderClient(it) }
            Log.d(TAG, "Released plugin lease for $auth")
        }
        for (auth in needed) {
            if (!activeLeases.containsKey(auth)) {
                acquireLeaseLocked(appCtx, auth)
            }
        }
        ensureKeepaliveLoopLocked()
    }

    private fun acquireLeaseLocked(appCtx: Context, authority: String) {
        runCatching {
            val client = appCtx.contentResolver.acquireUnstableContentProviderClient(
                Uri.parse("content://$authority")
            ) ?: return@runCatching
            activeLeases[authority] = client
            // Initial ping wakes the external plugin process and promotes its UID immediately.
            runCatching { client.call("ping", null, null) }
            Log.d(TAG, "Acquired plugin lease for $authority")
        }.onFailure { error ->
            Log.w(TAG, "Failed to acquire plugin lease for $authority", error)
        }
    }

    private fun ensureKeepaliveLoopLocked() {
        if (activeLeases.isNotEmpty() && leaseKeepaliveJob?.isActive != true) {
            leaseKeepaliveJob = leaseScope.launch { runLeaseKeepaliveLoop() }
        } else if (activeLeases.isEmpty()) {
            leaseKeepaliveJob?.cancel()
            leaseKeepaliveJob = null
        }
    }

    private suspend fun runLeaseKeepaliveLoop() {
        while (true) {
            delay(PLUGIN_KEEPALIVE_INTERVAL_MS)
            val snapshot = activeLeases.entries.toList()
            if (snapshot.isEmpty()) break
            for ((authority, client) in snapshot) {
                val alive = runCatching {
                    client.call("ping", null, null) != null
                }.getOrDefault(false)
                if (!alive) {
                    Log.w(TAG, "Plugin lease dropped for $authority; re-acquiring")
                    val appCtx = leaseAppContext ?: continue
                    leaseMutex.withLock {
                        if (activeLeases[authority] === client) {
                            activeLeases.remove(authority)
                            closeProviderClient(client)
                            if (authority in unionNeededAuthorities()) {
                                acquireLeaseLocked(appCtx, authority)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun closeProviderClient(client: ContentProviderClient) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                client.close()
            } else {
                @Suppress("DEPRECATION")
                client.release()
            }
        }
    }

    private fun callProvider(context: Context, authority: String, method: String, arg: String? = null): Bundle? {
        if (authority.isBlank()) return null
        return try {
            if (authority.startsWith(EXT_PREFIX)) {
                if (method == "ping") return Bundle().apply { putBoolean("active", true) }
                return ExtensionStore(context).call(authority, method, arg)
            }
            val uri = Uri.parse("content://$authority")
            context.contentResolver.call(uri, method, arg, null)
        } catch (e: Exception) {
            Log.w(TAG, "callProvider error for method=$method on authority=$authority: ${e.message}")
            null
        }
    }

    private suspend fun ensureProviderWarmed(context: Context, authority: String) {
        if (authority.startsWith(EXT_PREFIX)) return
        if (authority.isBlank() || !warmedAuthorities.add(authority)) return
        val bundle = callProvider(context, authority, "ping")
        if (bundle != null) {
            // Brief settle for newly launched external plugin process initialization
            delay(200L)
        } else {
            warmedAuthorities.remove(authority)
        }
    }

    suspend fun warmUpAuthorities(context: Context, authorities: List<String>) = withContext(Dispatchers.IO) {
        val unique = authorities.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return@withContext
        coroutineScope {
            unique.map { authority ->
                async { ensureProviderWarmed(context, authority) }
            }.awaitAll()
        }
        Unit
    }

    suspend fun ping(context: Context, authority: String = KANIKOTO_AUTHORITY): Boolean = withContext(Dispatchers.IO) {
        val bundle = callProvider(context, authority, "ping")
        val ok = bundle?.getBoolean("active", false) ?: false
        if (bundle != null) warmedAuthorities.add(authority)
        ok
    }

    suspend fun testConnection(context: Context, authority: String = KANIKOTO_AUTHORITY): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val bundle = callProvider(context, authority, "testConnection")
        if (bundle != null) {
            val ok = bundle.getBoolean("success", false)
            val msg = bundle.getString("message", "Unknown status")
            Pair(ok, msg)
        } else {
            Pair(false, "Plugin not installed or unresponsive")
        }
    }

    suspend fun findSlug(context: Context, title: String, authority: String = KANIKOTO_AUTHORITY,
                         reportFailure: ((String) -> Unit)? = null): String? = withContext(Dispatchers.IO) {
        if (authority.startsWith(EXT_PREFIX)) return@withContext extensionCall(
            context, authority, "findSlug", title, reportFailure)?.getString("slug")?.takeIf { it.isNotBlank() }
        ensureProviderWarmed(context, authority)
        val firstBundle = callProvider(context, authority, "findSlug", title)
        val firstSlug = firstBundle?.getString("slug")?.takeIf { it.isNotBlank() }
        if (firstSlug != null) return@withContext firstSlug

        // If external plugin ContentProvider died/restarted or binder returned null, wake & retry once
        if (firstBundle == null) {
            warmedAuthorities.remove(authority)
            ensureProviderWarmed(context, authority)
            callProvider(context, authority, "findSlug", title)?.getString("slug")?.takeIf { it.isNotBlank() }
        } else {
            null
        }
    }

    suspend fun getEpisodes(context: Context, slug: String, authority: String = KANIKOTO_AUTHORITY,
                            reportFailure: ((String) -> Unit)? = null): List<PluginEpisode> = withContext(Dispatchers.IO) {
        ensureProviderWarmed(context, authority)
        val firstBundle = if (authority.startsWith(EXT_PREFIX)) {
            extensionCall(context, authority, "getEpisodes", slug, reportFailure) ?: return@withContext emptyList()
        } else callProvider(context, authority, "getEpisodes", slug)
        val bundle = if (firstBundle == null) {
            warmedAuthorities.remove(authority)
            ensureProviderWarmed(context, authority)
            callProvider(context, authority, "getEpisodes", slug)
        } else {
            firstBundle
        }
        val jsonStr = bundle?.getString("result") ?: return@withContext emptyList()
        val list = mutableListOf<PluginEpisode>()
        try {
            val ja = JSONArray(jsonStr)
            for (i in 0 until ja.length()) {
                val jo = ja.getJSONObject(i)
                list.add(
                    PluginEpisode(
                        num = jo.optDouble("num", 1.0),
                        id = jo.optString("id"),
                        title = jo.optString("title")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "parse episodes error", e)
        }
        list
    }

    /**
     * Resolves non-empty episodes across candidate titles without stopping prematurely on
     * empty-episode slugs, progressively warming & retrying if an external plugin is still initializing.
     */
    internal suspend fun resolvePluginEpisodesWithRetry(
        titleCandidates: List<String>,
        findSlug: suspend (String) -> String?,
        getEpisodes: suspend (String) -> List<PluginEpisode>,
        warmUp: suspend () -> Unit = {},
        retryDelaysMs: List<Long> = listOf(450L, 900L)
    ): List<PluginEpisode> {
        suspend fun scanCandidates(): List<PluginEpisode> {
            val seenSlugs = HashSet<String>(titleCandidates.size)
            for (candidate in titleCandidates) {
                if (candidate.isBlank()) continue
                val slug = findSlug(candidate)?.takeIf { it.isNotBlank() } ?: continue
                if (!seenSlugs.add(slug)) continue
                val eps = getEpisodes(slug)
                if (eps.isNotEmpty()) return eps
            }
            return emptyList()
        }

        val initial = scanCandidates()
        if (initial.isNotEmpty() || titleCandidates.isEmpty()) return initial

        for (waitMs in retryDelaysMs) {
            warmUp()
            if (waitMs > 0L) delay(waitMs)
            val retried = scanCandidates()
            if (retried.isNotEmpty()) return retried
        }
        return emptyList()
    }

    suspend fun getServers(context: Context, episodeId: String, authority: String = KANIKOTO_AUTHORITY,
                           reportFailure: ((String) -> Unit)? = null): List<PluginServer> = withContext(Dispatchers.IO) {
        ensureProviderWarmed(context, authority)
        val firstBundle = if (authority.startsWith(EXT_PREFIX)) {
            extensionCall(context, authority, "getServers", episodeId, reportFailure) ?: return@withContext emptyList()
        } else callProvider(context, authority, "getServers", episodeId)
        val bundle = if (firstBundle == null) {
            warmedAuthorities.remove(authority)
            ensureProviderWarmed(context, authority)
            callProvider(context, authority, "getServers", episodeId)
        } else {
            firstBundle
        }
        val jsonStr = bundle?.getString("result") ?: return@withContext emptyList()
        val list = mutableListOf<PluginServer>()
        try {
            val ja = JSONArray(jsonStr)
            for (i in 0 until ja.length()) {
                val jo = ja.getJSONObject(i)
                list.add(
                    PluginServer(
                        name = jo.optString("name"),
                        sourceId = jo.optString("sourceId"),
                        type = jo.optString("type", "sub")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "parse servers error", e)
        }
        list
    }

    private fun extensionCall(context: Context, authority: String, method: String, arg: String,
                              reportFailure: ((String) -> Unit)?): Bundle? = try {
        ExtensionStore(context).call(authority, method, arg)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("KAnimeExtensions", "$method failed: ${e.javaClass.simpleName}")
        reportFailure?.invoke(if (e is java.io.IOException) e.message ?: "Source unavailable."
            else "Extension stopped. Retry or update the extension.")
        null
    }

    suspend fun getStream(context: Context, sourceId: String, authority: String = KANIKOTO_AUTHORITY,
                          reportFailure: ((String) -> Unit)? = null): PluginStream? = withContext(Dispatchers.IO) {
        val bundle = if (authority.startsWith(EXT_PREFIX)) {
            extensionCall(context, authority, "getStream", sourceId, reportFailure)
        } else callProvider(context, authority, "getStream", sourceId)
        val jsonStr = bundle?.getString("result") ?: return@withContext null
        try {
            val jo = JSONObject(jsonStr)
            val embedUrl = jo.optString("embedUrl")
            val m3u8 = jo.optString("m3u8").takeIf { it.isNotBlank() }
            val referer = jo.optString("referer").takeIf { it.isNotBlank() }
            val serverName = jo.optString("serverName", "Anikoto")
            val type = jo.optString("type", "hls")

            val subs = mutableListOf<PluginSubtitle>()
            val ja = jo.optJSONArray("subtitles")
            if (ja != null) {
                for (i in 0 until ja.length()) {
                    val so = ja.getJSONObject(i)
                    subs.add(
                        PluginSubtitle(
                            lang = so.optString("lang"),
                            url = so.optString("url"),
                            isDefault = so.optBoolean("default", false),
                            langCode = so.optString("langCode", "").trim().takeIf { it.isNotBlank() }
                        )
                    )
                }
            }

            PluginStream(
                embedUrl = embedUrl,
                m3u8 = m3u8,
                referer = referer,
                subtitles = subs,
                serverName = serverName,
                type = type,
                extensionHeaders = if (authority.startsWith(EXT_PREFIX) && m3u8 != null)
                    ExtensionPlaybackHeaders(m3u8, jo.optJSONObject("headers")) else null,
                audioTracks = jo.optJSONArray("audioTracks")?.let { list ->
                    (0 until list.length()).map {
                        val track = list.getJSONObject(it)
                        PluginSubtitle(lang = track.optString("lang"), url = track.optString("url"))
                    }
                }.orEmpty()
            )
        } catch (e: Exception) {
            Log.e(TAG, "parse stream error", e)
            null
        }
    }

    /**
     * Asks the subtitle plugin to work out how early/late [url] is for the video being watched,
     * using the AniSkip intro/outro positions (0 = unknown). Needs KOpenSubtitle 1.0.3+.
     */
    suspend fun analyzeSync(
        context: Context,
        url: String,
        opStartMs: Long,
        opEndMs: Long,
        edStartMs: Long,
        edEndMs: Long,
        authority: String = KOPENSUBTITLE_AUTHORITY,
        durationMs: Long = 0L
    ): SubtitleSyncResult? = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("url", url)
                put("opStartMs", opStartMs)
                put("opEndMs", opEndMs)
                put("edStartMs", edStartMs)
                put("edEndMs", edEndMs)
                put("durationMs", durationMs)
            }
            val bundle = callProvider(context, authority, "analyzeSync", payload.toString()) ?: return@withContext null
            if (!bundle.containsKey("confidence")) return@withContext null // older plugin without sync support
            SubtitleSyncResult(
                ok = bundle.getBoolean("ok", false),
                offsetMs = bundle.getLong("offsetMs", 0L),
                scale = bundle.getDouble("scale", 1.0),
                confidence = bundle.getString("confidence") ?: "low",
                reason = bundle.getString("reason") ?: "",
                uncertaintyMs = bundle.getLong("uncertaintyMs", 0L)
            )
        } catch (e: Exception) {
            Log.w(TAG, "analyzeSync error on authority=$authority: ${e.message}")
            null
        }
    }

    /**
     * Queries an installed subtitle plugin (e.g. KOpenSubtitle) for online subtitle tracks
     * when the active video source plugin does not provide subtitles.
     */
    suspend fun getOnlineSubtitles(
        context: Context,
        title: String,
        episode: Int,
        season: Int = 1,
        englishTitle: String? = null,
        romajiTitle: String? = null,
        year: Int = 0,
        malId: Int? = null,
        anilistId: Int? = null,
        kitsuId: Int? = null,
        mediaType: String? = null,
        episodeTitle: String? = null,
        episodeAired: String? = null,
        runtimeMin: Int = 0,
        authority: String = KOPENSUBTITLE_AUTHORITY
    ): List<PluginSubtitle> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("title", title)
                put("episode", episode)
                put("season", season)
                if (!englishTitle.isNullOrBlank()) put("englishTitle", englishTitle)
                if (!romajiTitle.isNullOrBlank()) put("romajiTitle", romajiTitle)
                if (year > 0) put("year", year)
                if (malId != null && malId > 0) put("malId", malId)
                if (anilistId != null && anilistId > 0) put("anilistId", anilistId)
                if (kitsuId != null && kitsuId > 0) put("kitsuId", kitsuId)
                if (!mediaType.isNullOrBlank()) put("mediaType", mediaType)
                if (!episodeTitle.isNullOrBlank()) put("episodeTitle", episodeTitle)
                if (!episodeAired.isNullOrBlank()) put("episodeAired", episodeAired)
                if (runtimeMin > 0) put("runtimeMin", runtimeMin)
            }
            val bundle = callProvider(context, authority, "getSubtitles", payload.toString())
            val jsonStr = bundle?.getString("result") ?: return@withContext emptyList()
            val ja = JSONArray(jsonStr)
            val list = mutableListOf<PluginSubtitle>()
            for (i in 0 until ja.length()) {
                val so = ja.optJSONObject(i) ?: continue
                val url = so.optString("url").trim()
                if (url.isBlank()) continue
                list.add(
                    PluginSubtitle(
                        lang = so.optString("lang", "English"),
                        url = url,
                        isDefault = so.optBoolean("default", false),
                        langCode = so.optString("langCode", "").trim().takeIf { it.isNotBlank() }
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "getOnlineSubtitles error on authority=$authority: ${e.message}")
            emptyList()
        }
    }
}
