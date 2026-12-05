package com.kanime.plugin.kpahenime

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

class KPahenimeContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val bundle = Bundle()
        when (method) {
            "ping" -> {
                val appVersion = try {
                    context?.let { ctx ->
                        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                    }
                } catch (_: Exception) {
                    null
                } ?: "1.0.0"
                bundle.putBoolean("active", true)
                bundle.putString("id", "kpahenime")
                bundle.putString("name", "KPahenime Extractor")
                bundle.putString("version", appVersion)
                bundle.putString("lang", "EN")
                bundle.putString("author", "KAnime Official")
            }

            "testConnection" -> {
                val (ok, msg) = KPahenime.testConnection()
                bundle.putBoolean("success", ok)
                bundle.putString("message", msg)
            }

            "search" -> {
                val query = arg ?: ""
                val list = KPahenime.search(query)
                val ja = JSONArray()
                for (item in list) {
                    val jo = JSONObject()
                    jo.put("slug", item.id)
                    jo.put("title", item.englishTitle ?: item.title)
                    item.nativeTitle?.let { jo.put("japaneseTitle", it) }
                    ja.put(jo)
                }
                bundle.putString("result", ja.toString())
            }

            "findSlug" -> {
                val title = arg ?: ""
                val slug = KPahenime.findSlug(title)
                bundle.putString("slug", slug)
            }

            "getEpisodes" -> {
                val slug = arg ?: ""
                val list = KPahenime.getEpisodes(slug)
                val ja = JSONArray()
                for (ep in list) {
                    val jo = JSONObject()
                    jo.put("num", ep.num)
                    jo.put("id", ep.id)
                    jo.put("title", ep.title)
                    ja.put(jo)
                }
                bundle.putString("result", ja.toString())
            }

            "getServers" -> {
                val episodeId = arg ?: ""
                val list = KPahenime.getServers(episodeId)
                val ja = JSONArray()
                for (srv in list) {
                    val jo = JSONObject()
                    jo.put("name", srv.name)
                    jo.put("sourceId", srv.sourceId)
                    jo.put("type", srv.type)
                    ja.put(jo)
                }
                bundle.putString("result", ja.toString())
            }

            "getStream" -> {
                val sourceId = arg ?: ""
                val stream = KPahenime.getStream(sourceId)
                if (stream != null) {
                    val jo = JSONObject()
                    jo.put("embedUrl", stream.embedUrl)
                    jo.put("m3u8", stream.streamUrl)
                    stream.referer?.let { jo.put("referer", it) }
                    jo.put("serverName", stream.serverName)
                    jo.put("type", stream.type)

                    val subsArray = JSONArray()
                    for (sub in stream.subtitles) {
                        val so = JSONObject()
                        so.put("lang", sub.lang)
                        so.put("url", sub.url)
                        so.put("default", sub.isDefault)
                        sub.langCode?.let { so.put("langCode", it) }
                        subsArray.put(so)
                    }
                    jo.put("subtitles", subsArray)
                    bundle.putString("result", jo.toString())
                }
            }
        }
        return bundle
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.com.kanime.plugin"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
