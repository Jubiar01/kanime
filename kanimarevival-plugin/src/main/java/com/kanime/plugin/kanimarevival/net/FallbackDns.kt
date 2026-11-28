package com.kanime.plugin.kanimarevival.net

import android.util.Log
import okhttp3.Dns
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/**
 * System DNS first. Phones on mobile data / flaky Wi-Fi regularly answer "Unable to resolve host" for a few
 * seconds even though the network is up (seen for animerevival.xyz, blogger.com, googlevideo.com and the Abyss
 * CDN). When that happens we fall back to:
 *   1. the last address that worked for the same host (CDN hosts are stable for hours), then
 *   2. DNS-over-HTTPS to an IP-literal endpoint (1.1.1.1 / 8.8.8.8) – reaching it needs no DNS at all.
 * If everything fails the original UnknownHostException is rethrown, so behavior is never worse than before.
 */
class FallbackDns(
    private val endpoints: List<String> = listOf(
        "https://1.1.1.1/dns-query?name=%s&type=A",
        "https://8.8.8.8/resolve?name=%s&type=A"
    ),
    private val system: Dns = Dns.SYSTEM,
    private val timeoutMs: Int = 3000
) : Dns {

    private class Entry(val at: Long, val addrs: List<InetAddress>)

    private val lastGood = ConcurrentHashMap<String, Entry>()
    private val dohCache = ConcurrentHashMap<String, Entry>()

    override fun lookup(hostname: String): List<InetAddress> {
        try {
            val addrs = system.lookup(hostname)
            if (addrs.isNotEmpty()) lastGood[hostname] = Entry(System.currentTimeMillis(), addrs)
            return addrs
        } catch (e: UnknownHostException) {
            val now = System.currentTimeMillis()
            lastGood[hostname]?.let {
                if (now - it.at < LAST_GOOD_TTL) {
                    Log.w(TAG, "system DNS failed for $hostname – using last known address")
                    return it.addrs
                }
            }
            dohCache[hostname]?.let { if (now - it.at < DOH_TTL) return it.addrs }
            val ips = resolveOverHttps(hostname)
            if (ips.isNotEmpty()) {
                dohCache[hostname] = Entry(now, ips)
                Log.w(TAG, "system DNS failed for $hostname – resolved over HTTPS: ${ips.joinToString { it.hostAddress ?: "?" }}")
                return ips
            }
            throw e
        }
    }

    private fun resolveOverHttps(hostname: String): List<InetAddress> {
        for (ep in endpoints) {
            try {
                val url = String.format(ep, java.net.URLEncoder.encode(hostname, "UTF-8"))
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                c.setRequestProperty("Accept", "application/dns-json")
                if (c.responseCode != 200) { c.disconnect(); continue }
                val body = c.inputStream.bufferedReader().use { it.readText() }
                c.disconnect()
                val out = ArrayList<InetAddress>()
                for (m in A_RECORD.findAll(body)) {
                    val parts = m.groupValues[1].split(".").mapNotNull { it.toIntOrNull() }
                    if (parts.size == 4 && parts.all { it in 0..255 }) {
                        out.add(InetAddress.getByAddress(hostname, ByteArray(4) { parts[it].toByte() }))
                    }
                }
                if (out.isNotEmpty()) return out
            } catch (e: Exception) {
                Log.w(TAG, "DoH $ep failed: ${e.message}")
            }
        }
        return emptyList()
    }

    companion object {
        private const val TAG = "KAnimeRevivalDns"
        private const val LAST_GOOD_TTL = 60L * 60_000L
        private const val DOH_TTL = 5L * 60_000L
        // {"name":"x","type":1,"TTL":300,"data":"1.2.3.4"}  (Cloudflare and Google JSON formats)
        private val A_RECORD = Regex(""""type"\s*:\s*1\s*,[^}]*?"data"\s*:\s*"(\d{1,3}(?:\.\d{1,3}){3})"""")
    }
}
