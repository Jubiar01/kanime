package com.kanime.plugin.kkeiyoushi

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import eu.kanade.tachiyomi.network.SourceRestricted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class ExtensionProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context).applicationContext
        if (callingPackage != HOST ||
            app.packageManager.checkSignatures(HOST, app.packageName) != PackageManager.SIGNATURE_MATCH) {
            throw SecurityException("KAnime signature required")
        }
        if (method == "ping") return Bundle().apply { putBoolean("active", true) }
        val registry = Registry(app)
        return try {
            if (method == "listSources") {
                val choices = JSONArray()
                Pilot.entries.forEach { p ->
                    registry.find(p)?.takeIf { it.enabled }?.let {
                        choices.put(JSONObject().put("id", p.key).put("name", p.title)
                            .put("language", "en").put("version", it.version))
                    }
                }
                return ok(JSONObject().put("items", choices))
            }
            if (method == "testConnection") {
                val count = Store.load(force = true).size
                return Bundle().apply {
                    putBoolean("success", true)
                    putString("message", "Keiyoushi connected · $count supported extensions")
                }
            }
            val pilot = Pilot.entries.singleOrNull { it.key == extras?.getString("source") }
                ?: throw PilotFailure("Select an enabled Keiyoushi source in Manga settings.")
            val adapter = ExtensionSessions.get(app, pilot)
            val value = requireNotNull(arg)
            val data = runBlocking(Dispatchers.IO) {
                withTimeout(25000L) {
                    when (method) {
                        "searchManga" -> adapter.search(value)
                        "getMangaDetails" -> adapter.details(value, extras?.getString("title").orEmpty())
                        "getChapters" -> adapter.chapters(value, extras?.getInt("offset") ?: 0,
                            extras?.getBoolean("descending") == true,
                            if (extras?.getBoolean("allLanguages") == true) null else extras?.getString("language"),
                            force = extras?.getBoolean("refresh") == true)
                        "getChapterPages" -> adapter.pages(value)
                        else -> throw PilotFailure("Unknown manga operation.")
                    }
                }
            }
            registry.requireEnabled(pilot)
            ok(data)
        } catch (e: LinkageError) {
            android.util.Log.w("KKeiyoushi", "Extension host API mismatch", e)
            fail("Incompatible extension. Check KKeiyoushi and extension updates.")
        } catch (e: Exception) {
            fail(when (e) {
                is PilotFailure -> e.message.orEmpty()
                is SourceRestricted -> "The source restricted this request. Wait or switch sources."
                is TimeoutCancellationException, is IOException -> "Could not reach the source. Retry or choose another source."
                is ReflectiveOperationException -> "This extension cannot start. Check for updates."
                else -> "Unsupported extension response. Try another source."
            })
        }
    }

    private fun ok(json: JSONObject): Bundle {
        val data = json.toString()
        if (data.length > 200000) return fail("This release is too large for the reader bridge.")
        return Bundle().apply { putBoolean("success", true); putString("data", data) }
    }
    private fun fail(message: String) = Bundle().apply { putBoolean("success", false); putString("message", message) }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
