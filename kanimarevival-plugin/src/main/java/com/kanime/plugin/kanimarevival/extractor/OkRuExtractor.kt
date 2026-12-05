package com.kanime.plugin.kanimarevival.extractor

import android.util.Log
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

/**
 * Extracts direct MP4 / HLS playback candidates from ok.ru / odnoklassniki.ru
 * video embed URLs via `videoPlayerMetadata` (with embed HTML fallback).
 */
object OkRuExtractor {
    private const val TAG = "OkRuExtractor"
    private const val MAX_BODY_CHARS = 2 * 1024 * 1024

    private val VIDEO_ID_REGEX = Regex(
        """(?:ok\.ru|odnoklassniki\.ru)/(?:videoembed|video)/(\d+)""",
        RegexOption.IGNORE_CASE
    )

    private val QUALITY_RANK = mapOf(
        "ultra" to 8,   // 2160p / 4K
        "2160p" to 8,
        "4k" to 8,
        "quad" to 7,    // 1440p
        "1440p" to 7,
        "full" to 6,    // 1080p
        "1080p" to 6,
        "hd" to 5,      // 720p
        "sd" to 4,      // 480p
        "low" to 3,     // 360p
        "lowest" to 2,  // 240p
        "mobile" to 1   // 144p
    )

    data class Candidate(val quality: String, val url: String)
    data class ExtractionResult(
        val mp4Candidates: List<Candidate>,
        val hlsUrl: String?
    )

    fun extractVideoId(url: String): String? {
        val normalized = if (url.startsWith("//")) "https:$url" else url
        return VIDEO_ID_REGEX.find(normalized)?.groupValues?.getOrNull(1)
    }

    fun playbackHeaders(userAgent: String): Map<String, String> = mapOf(
        "User-Agent" to userAgent,
        "Referer" to "https://ok.ru/",
        "Origin" to "https://ok.ru"
    )

    fun extract(
        embedUrl: String,
        client: OkHttpClient,
        userAgent: String
    ): ExtractionResult? {
        val videoId = extractVideoId(embedUrl) ?: return null

        // Primary path: ok.ru metadata endpoint returns direct CDN MP4 URLs + HLS
        try {
            val formBody = FormBody.Builder()
                .add("cmd", "videoPlayerMetadata")
                .add("mid", videoId)
                .build()
            val req = Request.Builder()
                .url("https://ok.ru/dk?cmd=videoPlayerMetadata")
                .post(formBody)
                .header("User-Agent", userAgent)
                .header("Referer", "https://ok.ru/videoembed/$videoId")
                .header("Origin", "https://ok.ru")
                .header("Accept", "application/json, text/plain, */*")
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = readCapped(resp)
                    if (raw.isNotBlank()) {
                        val parsed = parseMetadataJson(raw)
                        if (parsed != null) return parsed
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Metadata POST failed for $videoId: ${e.message}")
        }

        // Fallback: parse embedded data-options flashvars from embed page HTML
        return try {
            val req = Request.Builder()
                .url("https://ok.ru/videoembed/$videoId")
                .header("User-Agent", userAgent)
                .header("Referer", "https://ok.ru/")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = readCapped(resp)
                if (html.isBlank()) return null
                val optionsJson = Jsoup.parse(html)
                    .selectFirst("[data-options]")
                    ?.attr("data-options")
                    ?.takeIf { it.isNotBlank() }
                    ?: return null
                val metaRaw = JSONObject(optionsJson)
                    .optJSONObject("flashvars")
                    ?.optString("metadata")
                    ?.takeIf { it.isNotBlank() }
                    ?: return null
                parseMetadataJson(metaRaw)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Embed fallback failed for $videoId: ${e.message}")
            null
        }
    }

    internal fun parseMetadataJson(rawJson: String): ExtractionResult? {
        val json = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return null
        }

        val err = json.optString("error", "")
        if (err.isNotBlank()) {
            Log.w(TAG, "ok.ru metadata error: $err")
            return null
        }

        val candidates = mutableListOf<Candidate>()
        val videos: JSONArray? = json.optJSONArray("videos")
        if (videos != null) {
            for (i in 0 until videos.length()) {
                val item = videos.optJSONObject(i) ?: continue
                if (item.optBoolean("disallowed", false)) continue
                val name = item.optString("name", "").trim().lowercase()
                val rawUrl = item.optString("url", "").trim()
                val fixedUrl = normalizeUrl(rawUrl) ?: continue
                candidates.add(Candidate(name.ifBlank { "unknown" }, fixedUrl))
            }
        }

        val sortedMp4 = candidates
            .distinctBy { it.url }
            .sortedByDescending { QUALITY_RANK[it.quality] ?: 0 }

        val hlsUrl = normalizeUrl(json.optString("hlsManifestUrl", ""))
            ?: normalizeUrl(json.optString("ondemandHls", ""))

        if (sortedMp4.isEmpty() && hlsUrl == null) return null
        return ExtractionResult(sortedMp4, hlsUrl)
    }

    private fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return when {
            trimmed.startsWith("https://") || trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> null
        }
    }

    private fun readCapped(resp: okhttp3.Response): String {
        val reader = resp.body.charStream()
        val buf = CharArray(8192)
        val sb = StringBuilder()
        while (sb.length < MAX_BODY_CHARS) {
            val n = reader.read(buf, 0, minOf(buf.size, MAX_BODY_CHARS - sb.length))
            if (n <= 0) break
            sb.append(buf, 0, n)
        }
        return sb.toString()
    }
}
