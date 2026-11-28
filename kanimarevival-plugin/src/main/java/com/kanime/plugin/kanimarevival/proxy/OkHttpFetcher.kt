package com.kanime.plugin.kanimarevival.proxy

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** OkHttp-backed upstream fetcher. One client = one network path/IP for page, probe and media. */
class OkHttpFetcher(private val client: OkHttpClient) : UpstreamFetcher {
    @Throws(IOException::class)
    override fun open(url: String, headers: Map<String, String>): UpstreamResponse {
        val rb = Request.Builder().url(url).get()
        for ((k, v) in headers) rb.header(k, v)
        val resp = client.newCall(rb.build()).execute()
        val h = HashMap<String, String>()
        for (name in resp.headers.names()) {
            resp.header(name)?.let { h[name.lowercase()] = it }
        }
        return UpstreamResponse(
            code = resp.code,
            message = resp.message,
            headers = h,
            body = resp.body.byteStream(),
            closer = { resp.close() }
        )
    }
}
