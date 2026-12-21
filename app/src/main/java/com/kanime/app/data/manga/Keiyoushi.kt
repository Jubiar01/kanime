package com.kanime.app.data.manga

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import com.kanime.app.data.plugin.AnimeSourcePlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

internal const val KEI_HOST = "kkeiyoushi"
internal const val KEI_PACKAGE = "com.kanime.plugin.kkeiyoushi"
internal const val KEI_PILL = "kkeiyoushi:eu.kanade.tachiyomi.extension.en.mangapill:8448310129093543312:en"
internal const val KEI_TCB = "kkeiyoushi:eu.kanade.tachiyomi.extension.en.tcbscans:1435116756378369709:en"
internal val keiLabels = mapOf(KEI_TCB to "TCB Scans", KEI_PILL to "MangaPill")
internal val AnimeSourcePlugin.isKeiHost get() = id == KEI_HOST && packageName == KEI_PACKAGE &&
    providerAuthority == "$KEI_PACKAGE.provider" && isMangaPlugin

internal fun Context.hasKeiProvider(): Boolean =
    packageManager.resolveContentProvider("$KEI_PACKAGE.provider", 0)?.packageName == KEI_PACKAGE &&
        packageManager.checkSignatures(packageName, KEI_PACKAGE) == PackageManager.SIGNATURE_MATCH

// Derived sources never enter the saved APK catalog or the video/subtitle plugin lists.
internal fun extensionSources(host: AnimeSourcePlugin, data: JSONObject): List<AnimeSourcePlugin> {
    if (!host.isKeiHost || !host.isInstalled || !host.isEnabled) return emptyList()
    val items = data.getJSONArray("items")
    return (0 until items.length()).mapNotNull { position ->
        val item = items.getJSONObject(position)
        val id = item.getString("id")
        val label = keiLabels[id] ?: return@mapNotNull null
        if (item.optString("language") != "en") return@mapNotNull null
        host.copy(id = id, name = "$label · Keiyoushi", description = "$label · English",
            installedVersion = item.getString("version"), hasUpdate = false, isDefault = false)
    }.distinctBy { it.id }
}

internal suspend fun loadExtensions(context: Context, host: AnimeSourcePlugin) = withContext(Dispatchers.IO) {
    if (!host.isKeiHost || !context.hasKeiProvider()) throw IOException("Install KKeiyoushi from the same KAnime build.")
    val uri = Uri.parse("content://$KEI_PACKAGE.provider")
    val result = context.contentResolver.acquireUnstableContentProviderClient(uri)?.use {
        it.call("listSources", null, null)
    }
    val json = result?.getString("data") ?: throw IOException("Could not list extensions.")
    extensionSources(host, JSONObject(json))
}
