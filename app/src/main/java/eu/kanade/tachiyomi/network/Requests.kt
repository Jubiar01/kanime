@file:Suppress("FunctionName", "unused")

package eu.kanade.tachiyomi.network

import okhttp3.*

private val defaults = Headers.Builder().build()
private val cachePolicy = CacheControl.Builder().build()

fun GET(url: String, headers: Headers = defaults, cache: CacheControl = cachePolicy): Request =
    Request.Builder().url(url).headers(headers).cacheControl(cache).build()

fun GET(url: HttpUrl, headers: Headers = defaults, cache: CacheControl = cachePolicy) =
    GET(url.toString(), headers, cache)

fun POST(url: String, headers: Headers = defaults, body: RequestBody = FormBody.Builder().build(),
         cache: CacheControl = cachePolicy): Request =
    Request.Builder().url(url).headers(headers).post(body).cacheControl(cache).build()

suspend fun OkHttpClient.get(url: String, headers: Headers = defaults, cache: CacheControl = cachePolicy) =
    newCall(GET(url, headers, cache)).awaitSuccess()

suspend fun OkHttpClient.get(url: HttpUrl, headers: Headers = defaults, cache: CacheControl = cachePolicy) =
    newCall(GET(url, headers, cache)).awaitSuccess()

suspend fun OkHttpClient.post(url: String, headers: Headers = defaults, body: RequestBody = FormBody.Builder().build(),
                             cache: CacheControl = cachePolicy) =
    newCall(POST(url, headers, body, cache)).awaitSuccess()
