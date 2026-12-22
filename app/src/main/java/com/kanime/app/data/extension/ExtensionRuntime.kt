package com.kanime.app.data.extension

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.preference.PreferenceScreen
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

// Process separation limits the effect of a broken extension. It is NOT a permissions sandbox.
class ExtensionRuntime : ContentProvider() {
    override fun onCreate(): Boolean {
        Injekt.addSingleton<Application>(requireNotNull(context).applicationContext as Application)
        Injekt.addSingleton<Json>(Json { ignoreUnknownKeys = true })
        Injekt.addSingleton<NetworkHelper>(NetworkHelper())
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (method == "reserveAniList") return Bundle().apply {
            putBoolean("ready", ExtensionSessions.reserveAniList(requireNotNull(context), arg.orEmpty()))
        }
        if (method == "ping") return Bundle().apply { putBoolean("active", true) }
        if (method == "discard") {
            ExtensionSessions.discard(requireNotNull(arg))
            return Bundle.EMPTY
        }
        val params = requireNotNull(extras)
        val pkg = requireNotNull(params.getString("pkg"))
        val medium = Medium.valueOf(requireNotNull(params.getString("medium")))
        val app = requireNotNull(context)
        return try {
            val item = app.installed(pkg, medium)
            require(item.token == params.getString("token"))
            val entries = ExtensionSessions.sources(app, item, medium)
            val result = if (method == "list") {
                val list = JSONArray(entries.map {
                    JSONObject().put("id", it.id.toString()).put("name", it.name.take(100)).put("lang", it.lang.take(20))
                        .put("settings", it.setupPreferences != null)
                })
                Bundle().apply { putString("data", list.toString()) }
            } else {
                val adapter = entries.single { it.id.toString() == params.getString("source") }.adapter
                runBlocking(Dispatchers.IO) {
                    withTimeout(45000) { adapter.call(method, requireNotNull(arg), params) }
                }
            }
            require(item == app.installed(pkg, medium))
            result.packLargeResponse()
            result.apply { putBoolean("success", true) }
        } catch (e: Throwable) {
            if (e is VirtualMachineError || e is ThreadDeath) throw e
            val failure = extensionFailure(method, e)
            val page = if (method == "getMangaPage") " page ${params.getInt("index") + 1}" else ""
            Log.w("KAnimeExtensions", "$pkg $method$page failed: ${failure.diagnostic}")
            Bundle().apply { putString("error", failure.message) }
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}

internal data class ExtensionFailure(val message: String, val diagnostic: String)

// Constructors and class initializers can wrap a missing API several levels deep.
// Never print raw exception messages, which may contain URLs, headers or response bodies.
internal fun extensionFailure(method: String, error: Throwable): ExtensionFailure {
    val causes = generateSequence(error) { it.cause }.take(10).toList()
    val root = causes.last()
    val missing = causes.firstNotNullOfOrNull {
        if (it is NoClassDefFoundError || it is ClassNotFoundException) {
            Regex("""(?:^|Failed resolution of: |Didn't find class ")L?((?:[\w$]+[./])+[\w$]+)(?:[;"]|$)""")
                .find(it.message.orEmpty().take(300))?.groupValues?.get(1)?.replace('/', '.')
        } else null
    }
    val api = causes.lastOrNull { it is LinkageError || it is ClassNotFoundException ||
        it is NoSuchMethodException || it is NoSuchFieldException }
    val http = causes.filterIsInstance<eu.kanade.tachiyomi.network.HttpException>().firstOrNull()
    val message = when {
        error is SourceFailure -> requireNotNull(error.message)
        missing != null -> "Extension requires a missing class: ${missing.take(120)}."
        api != null -> "Unsupported extension API during $method (${api.javaClass.simpleName})."
        causes.any { it is kotlinx.coroutines.TimeoutCancellationException } -> "Extension timed out."
        causes.any { it is eu.kanade.tachiyomi.network.SourceRestricted } -> "Source denied or rate-limited the request."
        http != null -> "Source returned HTTP ${http.code}."
        method == "list" -> "Could not initialize this extension (${root.javaClass.simpleName})."
        error is java.io.IOException -> "The extension could not reach its source."
        else -> "Incompatible extension or response. Try a different source."
    }
    val types = causes.joinToString(" → ") { it.javaClass.simpleName }
    val location = (api ?: root).stackTrace.firstOrNull()
    val detail = when {
        missing != null -> " (missing $missing)"
        http != null -> " (HTTP ${http.code})"
        method == "getMangaPage" && error is SourceFailure -> " ($message)"
        else -> ""
    }
    return ExtensionFailure(message, "$types at $location$detail")
}

internal interface Adapter {
    suspend fun call(method: String, arg: String, extras: Bundle): Bundle
}

// Long episode lists often exceed Binder's shared transaction buffer, especially when
// each entry includes a URL. Compress only large results and bound both representations.
internal fun Bundle.packLargeResponse() {
    val key = if (containsKey("result")) "result" else if (containsKey("data")) "data" else "slug"
    val value = getString(key) ?: return
    if (value.length <= 160_000) return
    if (value.length > MAX_RESPONSE) throw SourceFailure("The source returned too much data.")
    val bytes = value.toByteArray()
    if (bytes.size > MAX_RESPONSE) throw SourceFailure("The source returned too much data.")
    val output = java.io.ByteArrayOutputStream()
    java.util.zip.GZIPOutputStream(output).use { it.write(bytes) }
    if (output.size() > 300_000) throw SourceFailure("The source returned too much data.")
    remove(key)
    putString("packedKey", key)
    putByteArray("packed", output.toByteArray())
}

internal fun Bundle.unpackLargeResponse() {
    val key = getString("packedKey") ?: return
    require(key in setOf("result", "data", "slug"))
    val input = requireNotNull(getByteArray("packed")).inputStream()
    val bytes = java.util.zip.GZIPInputStream(input).use { it.limitedBytes(MAX_RESPONSE) }
    putString(key, bytes.toString(Charsets.UTF_8))
    remove("packed")
    remove("packedKey")
}

private const val MAX_RESPONSE = 3 * 1024 * 1024

internal object ExtensionSessions {
    // Discarding a source does not unload its code. Serialize sign-in with class loading
    // and retain this flag for the lifetime of the extension process.
    private var loadedGuestCode = false

    @Synchronized fun reserveAniList(app: android.content.Context, id: String): Boolean {
        val login = com.kanime.app.data.anilist.AniListLogin
        if (loadedGuestCode || id != com.kanime.app.BuildConfig.ANILIST_CLIENT_ID) return false
        if (id.isNotEmpty() && !login.validId(id)) return false
        login.runtimeClient(app).writeText(id.ifEmpty { "token" })
        return true
    }
    data class Source(val id: Long, val name: String, val lang: String, val adapter: Adapter,
                      val setupPreferences: ((PreferenceScreen) -> Unit)? = null)
    private val sessions = LinkedHashMap<String, Pair<Installed, List<Source>>>(8, 0.75f, true)

    @Synchronized fun discard(pkg: String) { sessions.remove(pkg) }

    @Synchronized
    fun sources(app: android.content.Context, item: Installed, medium: Medium): List<Source> {
        val restricted = com.kanime.app.data.anilist.accountsEnabled ||
            com.kanime.app.data.anilist.AniListLogin.runtimeClient(app).exists() ||
            com.kanime.app.data.anilist.AccountStore.retainedSession(app)
        if (!item.trustedForAccounts(app, restricted)) throw SourceFailure("This extension is unavailable while using AniList.")
        sessions[item.pkg]?.takeIf { it.first == item }?.let { return it.second }
        require(item.path.isNotBlank())
        if (!item.trustedForAccounts(app, true)) loadedGuestCode = true
        val loader = PathClassLoader(item.path, app.classLoader)
        val entries = item.classes.map { loader.loadClass(it).also { type -> require(type.classLoader === loader) } }
        require(app.installed(item.pkg, medium) == item)
        val sources = entries.flatMap { type ->
            describe(type.getDeclaredConstructor().newInstance(), medium, item.version)
        }.distinctBy { it.id }
        if (sources.isEmpty()) throw SourceFailure("No supported ${medium.label.lowercase()} sources in this APK.")
        if (sources.size > 256) throw SourceFailure("This APK provides too many sources.")
        sessions[item.pkg] = item to sources
        if (sessions.size > 8) sessions.remove(sessions.keys.first())
        return sources
    }

    internal fun describe(entry: Any, medium: Medium, version: String): List<Source> = when (medium) {
        Medium.ANIME -> {
            val entries = if (entry is AnimeSourceFactory) entry.createSources() else listOf(entry)
            val preferHosters = (version.substringBefore('.').toIntOrNull() ?: 16) >= 16
            entries.filterIsInstance<AnimeSource>().map { source ->
                Source(source.id, source.name, source.lang, AnimeAdapter(source, preferHosters),
                    (source as? ConfigurableAnimeSource)?.let { it::setupPreferenceScreen })
            }
        }
        Medium.MANGA -> {
            val entries = if (entry is SourceFactory) entry.createSources() else listOf(entry)
            entries.filterIsInstance<HttpSource>().map { source ->
                Source(source.id, source.name, source.lang, MangaAdapter(source),
                    (source as? ConfigurableSource)?.let { it::setupPreferenceScreen })
            }
        }
    }
}
