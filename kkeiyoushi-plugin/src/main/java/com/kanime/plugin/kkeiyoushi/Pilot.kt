package com.kanime.plugin.kkeiyoushi

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dalvik.system.PathClassLoader
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.security.MessageDigest

class HostApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Injekt.addSingleton<Application>(this)
        Injekt.addSingleton<Json>(Json { ignoreUnknownKeys = true })
    }
}

// Pinned independently of the downloaded index. A signer change needs a host update.
internal const val STORE_CERT = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"
internal const val ENTRY = "keiyoushi.source.Generated"
internal const val HOST = "com.kanime.app"

internal enum class Pilot(val slug: String, val title: String, val sourceId: Long, val mixed: Boolean) {
    TCB("tcbscans", "TCB Scans", 1435116756378369709L, false),
    PILL("mangapill", "MangaPill", 8448310129093543312L, true);

    val pkg get() = "eu.kanade.tachiyomi.extension.en.$slug"
    val key get() = "kkeiyoushi:$pkg:$sourceId:en"
}

internal fun compatibleVersion(code: Int, version: String) =
    code in 106001..106999 && version == "1.6.${code - 106000}"

internal data class Installation(
    val pilot: Pilot, val version: String, val code: Int, val path: String, val token: String,
    val problem: String?, val enabled: Boolean
)

internal class PilotFailure(message: String) : Exception(message)

@Suppress("DEPRECATION")
internal class Registry(private val context: Context) {
    private val pm = context.packageManager
    private val prefs = context.getSharedPreferences("approved", Context.MODE_PRIVATE)
    val flags = PackageManager.GET_META_DATA or PackageManager.GET_CONFIGURATIONS or
        (if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)

    fun find(pilot: Pilot): Installation? = try {
        inspect(pilot, pm.getPackageInfo(pilot.pkg, flags))
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun inspect(pilot: Pilot, info: PackageInfo): Installation {
        val app = info.applicationInfo
        val signers = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        val fingerprint = signers?.singleOrNull()?.let { cert ->
            MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
        }
        val version = info.versionName.orEmpty()
        val problem = when {
            info.packageName != pilot.pkg || fingerprint != STORE_CERT -> "Unrecognized package or signing certificate"
            !compatibleVersion(info.versionCode, version) -> "Unsupported release. Requires extension API 1.6."
            app?.metaData?.getString("tachiyomi.extension.class") != ENTRY ||
                info.reqFeatures.orEmpty().none { it.name == "tachiyomi.extension" } -> "Unrecognized extension entry point"
            app?.enabled != true -> "Enable this extension in Android settings."
            else -> null
        }
        val token = "$fingerprint:${info.versionCode}:${info.lastUpdateTime}:${info.firstInstallTime}"
        return Installation(pilot, version, info.versionCode, app?.sourceDir.orEmpty(), token, problem,
            problem == null && token == prefs.getString(pilot.pkg, null))
    }

    fun approve(item: Installation) {
        require(item.problem == null && find(item.pilot)?.token == item.token)
        prefs.edit().putString(item.pilot.pkg, item.token).apply()
    }

    fun disable(pilot: Pilot) {
        prefs.edit().remove(pilot.pkg).apply()
        ExtensionSessions.revoke(pilot)
    }

    fun requireEnabled(pilot: Pilot): Installation = find(pilot)?.takeIf { it.enabled }
        ?: throw PilotFailure("Open Manage extensions and enable this signed release.")
}

// Never load a downloaded file. Only Android-installed, individually approved releases are eligible.
internal object ExtensionSessions {
    private val sessions = mutableMapOf<Pilot, Pair<Installation, ReaderAdapter>>()

    @Synchronized fun revoke(pilot: Pilot) { sessions.remove(pilot) }

    @Synchronized fun get(context: Context, pilot: Pilot): ReaderAdapter {
        val registry = Registry(context)
        val item = registry.requireEnabled(pilot)
        sessions[pilot]?.takeIf { it.first == item }?.let { return it.second }
        if (item.path.isBlank()) throw PilotFailure("Reinstall the extension.")
        val loader = PathClassLoader(item.path, context.classLoader)
        val type = loader.loadClass(ENTRY)
        require(type.classLoader === loader)
        require(registry.requireEnabled(pilot) == item)
        val entry = type.getDeclaredConstructor().newInstance()
        val sources = if (entry is SourceFactory) entry.createSources() else listOf(entry)
        val source = sources.filterIsInstance<HttpSource>().singleOrNull {
            it.id == pilot.sourceId && it.lang == "en"
        } ?: throw PilotFailure("Source identity changed. Check for a KKeiyoushi update.")
        return ReaderAdapter(pilot, source).also { sessions[pilot] = item to it }
    }
}
