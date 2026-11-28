package com.kanime.plugin.kopensubtitle

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

class KOpenSubtitleContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val bundle = Bundle()
        when (method) {
            "ping" -> {
                bundle.putBoolean("active", true)
                bundle.putString("id", "kopensubtitle")
                bundle.putString("name", "KOpenSubtitle")
                bundle.putString("pluginType", "subtitle")
                bundle.putString("version", "1.0.5")
                bundle.putString("lang", "MULTI")
                bundle.putString("author", "KAnime Official")
            }

            "testConnection" -> {
                val (ok, msg) = KOpenSubtitle.testConnection()
                bundle.putBoolean("success", ok)
                bundle.putString("message", msg)
            }

            "analyzeSync" -> {
                val payload = try {
                    JSONObject(arg ?: "{}")
                } catch (_: Exception) {
                    JSONObject()
                }
                val result = try {
                    SubtitleSync.analyze(
                        url = payload.optString("url", ""),
                        opStartMs = payload.optLong("opStartMs", 0L),
                        opEndMs = payload.optLong("opEndMs", 0L),
                        edStartMs = payload.optLong("edStartMs", 0L),
                        edEndMs = payload.optLong("edEndMs", 0L),
                        durationMs = payload.optLong("durationMs", 0L)
                    )
                } catch (e: Exception) {
                    SyncResult(false, 0L, 1.0, "low", "Sync failed")
                }
                bundle.putBoolean("ok", result.ok)
                bundle.putLong("offsetMs", result.offsetMs)
                bundle.putDouble("scale", result.scale)
                bundle.putString("confidence", result.confidence)
                bundle.putString("reason", result.reason)
                bundle.putLong("uncertaintyMs", result.uncertaintyMs)
            }

            "getSubtitles" -> {
                val payload = try {
                    JSONObject(arg ?: "{}")
                } catch (_: Exception) {
                    JSONObject()
                }
                val title = payload.optString("title", "").trim()
                val englishTitle = payload.optString("englishTitle", "").trim().takeIf { it.isNotEmpty() }
                val romajiTitle = payload.optString("romajiTitle", "").trim().takeIf { it.isNotEmpty() }
                val episode = payload.optInt("episode", 1).coerceAtLeast(1)
                val season = payload.optInt("season", 1).coerceAtLeast(1)
                val year = payload.optInt("year", 0)
                val malId = payload.optInt("malId", 0).takeIf { it > 0 }
                val anilistId = payload.optInt("anilistId", 0).takeIf { it > 0 }
                val kitsuId = payload.optInt("kitsuId", 0).takeIf { it > 0 }
                val mediaType = payload.optString("mediaType", "").trim().takeIf { it.isNotEmpty() }
                val episodeTitle = payload.optString("episodeTitle", "").trim().takeIf { it.isNotEmpty() }
                val episodeAired = payload.optString("episodeAired", "").trim().takeIf { it.isNotEmpty() }
                val runtimeMin = payload.optInt("runtimeMin", 0)

                val tracks = KOpenSubtitle.getSubtitles(
                    title = title,
                    episode = episode,
                    season = season,
                    englishTitle = englishTitle,
                    romajiTitle = romajiTitle,
                    year = year,
                    malId = malId,
                    anilistId = anilistId,
                    kitsuId = kitsuId,
                    mediaType = mediaType,
                    episodeTitle = episodeTitle,
                    episodeAired = episodeAired,
                    runtimeMin = runtimeMin
                )

                val ja = JSONArray()
                for (sub in tracks) {
                    val jo = JSONObject()
                    jo.put("lang", sub.lang)
                    jo.put("langCode", sub.langCode)
                    jo.put("url", sub.url)
                    jo.put("default", sub.isDefault)
                    ja.put(jo)
                }
                bundle.putString("result", ja.toString())
            }
        }
        return bundle
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.com.kanime.plugin"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
