package com.kanime.plugin.kmangafire

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import org.json.JSONException
import java.io.IOException

class KMangaFireContentProvider : ContentProvider() {
    private val api by lazy { MangaFireApi(MangaFireBrowser(requireNotNull(context))) }
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val result = Bundle()
        return try {
            val data = when (method) {
                "ping" -> return result.apply { putBoolean("active", true) }
                "testConnection" -> {
                    api.ping()
                    return result.apply {
                        putBoolean("success", true)
                        putString("message", "Connected to MangaFire")
                    }
                }
                "searchManga" -> api.search(requireNotNull(arg))
                "getMangaDetails" -> api.details(requireNotNull(arg))
                "getChapters" -> api.chapters(
                    requireNotNull(arg),
                    if (extras?.getBoolean("allLanguages") == true) null else extras?.getString("language") ?: "en",
                    extras?.getInt("offset") ?: 0, extras?.getBoolean("descending") ?: false,
                    extras?.getBoolean("refresh") ?: false
                )
                "getChapterPages" -> api.pages(requireNotNull(arg))
                else -> throw IllegalArgumentException()
            }
            result.apply {
                putBoolean("success", true)
                putString("data", data.toString())
            }
        } catch (e: Exception) {
            result.apply {
                putBoolean("success", false)
                putString("message", when (e) {
                    is MangaFireFailure -> e.message
                    is IOException -> "Could not reach MangaFire. Check your connection and retry."
                    is JSONException -> "Unexpected MangaFire response. Check for a plugin update."
                    else -> "Unsupported MangaFire request."
                })
            }
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
