package com.kanime.app.data.extension

import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Only used for playback. Do not serialize session headers in download metadata or logs. */
class ExtensionPlaybackHeaders internal constructor(stream: String, data: JSONObject?) {
    private val media = stream.toHttpUrl()
    private val values = listOf("User-Agent", "Accept", "Accept-Language", "Origin", "Referer",
        "Cookie", "Authorization").mapNotNull { key ->
        val value = data?.optString(key)?.takeIf { it.isNotBlank() && it.all { c -> c in ' '..'~' } }
        value?.let { key to it }
    }

    private fun HttpUrl.sameOrigin() = scheme == media.scheme && host == media.host && port == media.port

    internal fun applyTo(request: Request): Request {
        val same = request.url.sameOrigin()
        val builder = request.newBuilder()
        for ((name, value) in values) {
            if (name == "Authorization" || name == "Cookie") {
                if (same && media.isHttps) builder.header(name, value) else builder.removeHeader(name)
            } else if (same || (media.isHttps && request.url.isHttps)) {
                builder.header(name, value)
            }
        }
        return builder.build()
    }

    // Network interceptors see each redirect and each HLS segment separately.
    internal fun factory(): OkHttpDataSource.Factory {
        val client = shared.newBuilder().addNetworkInterceptor { chain ->
            chain.proceed(applyTo(chain.request()))
        }.build()
        return OkHttpDataSource.Factory(client)
    }

    private companion object {
        val shared = OkHttpClient.Builder().followSslRedirects(false)
            .connectTimeout(20, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).build()
    }
}
