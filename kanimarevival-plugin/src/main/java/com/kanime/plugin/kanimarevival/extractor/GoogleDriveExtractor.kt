package com.kanime.plugin.kanimarevival.extractor

import android.util.Log
import com.kanime.plugin.kanimarevival.proxy.Upstream
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup

/**
 * Resolves Google Drive preview/file URLs into direct downloadable media [Upstream]s,
 * submitting the `drive.usercontent.google.com` virus-scan confirmation form when needed
 * and rejecting HTML quota/permission error pages.
 */
object GoogleDriveExtractor {
    private const val TAG = "GoogleDriveExtractor"
    private const val MAX_HTML_CHARS = 512 * 1024

    private val FILE_ID_PATH_REGEX = Regex("""/file/d/([a-zA-Z0-9_-]+)""")
    private val FILE_ID_QUERY_REGEX = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")
    private val LEGACY_CONFIRM_REGEX = Regex("""confirm=([0-9A-Za-z_-]+)""")

    fun extractFileId(url: String): String? {
        return FILE_ID_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: FILE_ID_QUERY_REGEX.find(url)?.groupValues?.getOrNull(1)
    }

    fun resolveUpstream(
        url: String,
        client: OkHttpClient,
        userAgent: String
    ): Upstream? {
        val fileId = extractFileId(url) ?: return null
        val initialUrl = "https://drive.usercontent.google.com/download?id=$fileId&export=download"
        val cookies = LinkedHashMap<String, String>()

        return try {
            val req = Request.Builder()
                .url(initialUrl)
                .header("User-Agent", userAgent)
                .header("Accept", "*/*")
                .build()

            client.newCall(req).execute().use { resp ->
                collectCookies(resp, cookies)
                if (!resp.isSuccessful) {
                    Log.w(TAG, "GDrive initial HTTP ${resp.code} for $fileId")
                    return null
                }

                val ct = resp.header("Content-Type")?.lowercase() ?: ""
                val resolvedUrl = resp.request.url.toString()
                if (!ct.contains("text/html") && !ct.contains("application/xhtml")) {
                    // Direct binary/video response (<100MB or bypass): do NOT drain body
                    return Upstream(resolvedUrl, buildHeaders(userAgent, cookies))
                }

                val html = readCapped(resp)
                val confirmedUrl = parseConfirmUrl(html, resolvedUrl, fileId) ?: run {
                    Log.w(TAG, "GDrive returned HTML without download confirmation for $fileId")
                    return null
                }

                // Verify confirmed URL actually serves non-HTML media before handing to StreamProxy
                verifyMediaUpstream(confirmedUrl, client, userAgent, cookies)
            }
        } catch (e: Exception) {
            Log.w(TAG, "GDrive resolution failed for $fileId: ${e.message}")
            null
        }
    }

    internal fun parseConfirmUrl(html: String, baseUrl: String, fileId: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, baseUrl)
        val form = doc.selectFirst(
            "form#download-form, form[action*='usercontent.google.com/download'], form[action*='/uc']"
        )
        if (form != null) {
            val actionUrl = form.absUrl("action").ifBlank {
                "https://drive.usercontent.google.com/download"
            }
            val parsed = actionUrl.toHttpUrlOrNull() ?: return null
            val builder = parsed.newBuilder().query(null)
            var hasConfirm = false
            for (input in form.select("input[name]")) {
                val name = input.attr("name").trim()
                if (name.isBlank()) continue
                val value = input.attr("value")
                if (name == "confirm") hasConfirm = true
                builder.addQueryParameter(name, value)
            }
            if (!hasConfirm) {
                builder.addQueryParameter("confirm", "t")
            }
            return builder.build().toString()
        }

        val confirmMatch = LEGACY_CONFIRM_REGEX.find(html)?.groupValues?.getOrNull(1)
        if (!confirmMatch.isNullOrBlank()) {
            return "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=$confirmMatch"
        }
        return null
    }

    private fun verifyMediaUpstream(
        confirmedUrl: String,
        client: OkHttpClient,
        userAgent: String,
        cookies: LinkedHashMap<String, String>
    ): Upstream? {
        val cookieHeader = formatCookies(cookies)
        val reqBuilder = Request.Builder()
            .url(confirmedUrl)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .header("Range", "bytes=0-1")
        if (cookieHeader != null) reqBuilder.header("Cookie", cookieHeader)

        return client.newCall(reqBuilder.build()).execute().use { resp ->
            collectCookies(resp, cookies)
            if (resp.code !in 200..299) {
                Log.w(TAG, "GDrive confirmed URL HTTP ${resp.code}")
                return null
            }
            val ct = resp.header("Content-Type")?.lowercase() ?: ""
            if (ct.contains("text/html") || ct.contains("application/xhtml")) {
                Log.w(TAG, "GDrive confirmed URL still returned HTML (likely quota exceeded)")
                return null
            }
            Upstream(resp.request.url.toString(), buildHeaders(userAgent, cookies))
        }
    }

    private fun collectCookies(resp: Response, out: LinkedHashMap<String, String>) {
        val prior = resp.priorResponse
        if (prior != null) collectCookies(prior, out)
        for (raw in resp.headers("Set-Cookie")) {
            val pair = raw.substringBefore(";").trim()
            val eq = pair.indexOf('=')
            if (eq > 0) {
                out[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
            }
        }
    }

    private fun formatCookies(cookies: Map<String, String>): String? {
        if (cookies.isEmpty()) return null
        return cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun buildHeaders(userAgent: String, cookies: Map<String, String>): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        headers["User-Agent"] = userAgent
        val cookieHeader = formatCookies(cookies)
        if (cookieHeader != null) headers["Cookie"] = cookieHeader
        return headers
    }

    private fun readCapped(resp: Response): String {
        val reader = resp.body.charStream()
        val buf = CharArray(8192)
        val sb = StringBuilder()
        while (sb.length < MAX_HTML_CHARS) {
            val n = reader.read(buf, 0, minOf(buf.size, MAX_HTML_CHARS - sb.length))
            if (n <= 0) break
            sb.append(buf, 0, n)
        }
        return sb.toString()
    }
}
