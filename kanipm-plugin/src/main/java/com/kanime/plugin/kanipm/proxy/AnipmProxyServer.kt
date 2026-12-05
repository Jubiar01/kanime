package com.kanime.plugin.kanipm.proxy

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors

internal class ProxyUpstreamResponse(
    val code: Int,
    val message: String,
    val headers: Map<String, String>,
    val body: InputStream?,
    private val closer: () -> Unit
) {
    fun close() {
        try {
            closer()
        } catch (_: Exception) {
        }
    }
}

internal fun interface ProxyFetcher {
    @Throws(IOException::class)
    fun open(url: String, headers: Map<String, String>): ProxyUpstreamResponse
}

/**
 * Local loopback HTTP/1.1 proxy (127.0.0.1) backed by OkHttp (HTTP/2).
 *
 * Why: embed.settlar.io and media.settlar.io enforce HTTP/2 + Cloudflare checks that reject
 * KAnime's HttpURLConnection-based DefaultHttpDataSource and SubtitleOffsetHelper with HTTP 403.
 * Registering opaque IDs inside a bounded registry keeps ExoPlayer/subtitle traffic on localhost
 * while avoiding open-proxy SSRF exposure.
 */
object AnipmProxyServer {

    private const val TAG = "AnipmProxyServer"
    private const val MAX_MANIFEST_ENTRIES = 500
    private const val MAX_SUBTITLE_ENTRIES = 500
    private const val MAX_SEGMENT_ENTRIES = 50_000
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36"

    private enum class TargetKind {
        MANIFEST,
        SUBTITLE,
        SEGMENT
    }

    private data class Target(
        val kind: TargetKind,
        val url: String,
        val referer: String,
        val betaAudio: String? = null,
        val ext: String = "vtt"
    )

    @Volatile
    internal var fetcher: ProxyFetcher? = null

    @Volatile
    private var serverSocket: ServerSocket? = null

    private val targets = ConcurrentHashMap<String, Target>()
    private val targetKeyToId = ConcurrentHashMap<String, String>()
    private val manifestOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val subtitleOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val segmentOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val random = SecureRandom()
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "kanipm-proxy").apply { isDaemon = true }
    }

    private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
    private val DEFAULT_ATTR_REGEX = Regex("""DEFAULT=(YES|NO)""")
    private val AUTOSELECT_ATTR_REGEX = Regex("""AUTOSELECT=(YES|NO)""")
    private val LANGUAGE_ATTR_REGEX = Regex("""LANGUAGE="([^"]+)"""")

    @Synchronized
    fun ensureStarted(): Int {
        val existing = serverSocket
        if (existing != null && !existing.isClosed) return existing.localPort
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        val acceptThread = Thread({
            while (!ss.isClosed) {
                try {
                    val client = ss.accept()
                    pool.execute { handleClient(client) }
                } catch (e: IOException) {
                    if (ss.isClosed) break
                    Log.w(TAG, "accept error: ${e.message}")
                }
            }
        }, "kanipm-proxy-accept")
        acceptThread.isDaemon = true
        acceptThread.start()
        return ss.localPort
    }

    fun registerManifest(url: String, referer: String, betaAudio: String? = null): String {
        val port = ensureStarted()
        val id = registerTarget(Target(TargetKind.MANIFEST, url, referer, betaAudio = betaAudio))
        return "http://127.0.0.1:$port/m/$id.m3u8"
    }

    fun registerSubtitle(url: String, referer: String, ext: String = "vtt"): String {
        val port = ensureStarted()
        val cleanExt = if (ext.equals("ass", ignoreCase = true) || ext.equals("ssa", ignoreCase = true)) "ass" else "vtt"
        val id = registerTarget(Target(TargetKind.SUBTITLE, url, referer, ext = cleanExt))
        return "http://127.0.0.1:$port/sub/$id.$cleanExt"
    }

    private fun registerSegment(url: String, referer: String): String {
        val port = ensureStarted()
        val id = registerTarget(Target(TargetKind.SEGMENT, url, referer))
        return "http://127.0.0.1:$port/seg/$id"
    }

    private fun registerTarget(target: Target): String {
        val dedupKey = "${target.kind}|${target.url}|${target.referer}|${target.betaAudio.orEmpty()}|${target.ext}"
        targetKeyToId[dedupKey]?.let { existingId ->
            if (targets.containsKey(existingId)) return existingId
        }
        val bytes = ByteArray(12)
        random.nextBytes(bytes)
        val id = bytes.joinToString("") { String.format("%02x", it.toInt() and 0xFF) }
        targets[id] = target
        targetKeyToId[dedupKey] = id

        val (queue, limit) = when (target.kind) {
            TargetKind.MANIFEST -> manifestOrder to MAX_MANIFEST_ENTRIES
            TargetKind.SUBTITLE -> subtitleOrder to MAX_SUBTITLE_ENTRIES
            TargetKind.SEGMENT -> segmentOrder to MAX_SEGMENT_ENTRIES
        }
        queue.add(id to dedupKey)
        while (queue.size > limit) {
            val evicted = queue.poll() ?: break
            if (targetKeyToId[evicted.second] == evicted.first) {
                targetKeyToId.remove(evicted.second)
            }
            targets.remove(evicted.first)
        }
        return id
    }

    internal fun clearForTests() {
        targets.clear()
        targetKeyToId.clear()
        manifestOrder.clear()
        subtitleOrder.clear()
        segmentOrder.clear()
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = input.read()
            if (c == -1) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) break
            if (c != '\r'.code) sb.append(c.toChar())
            if (sb.length > 16 * 1024) return null
        }
        return sb.toString()
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 60_000
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawPath = parts[1].substringBefore('?')

            var rangeHeader: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colonIdx = line.indexOf(':')
                if (colonIdx > 0 && line.substring(0, colonIdx).trim().equals("range", ignoreCase = true)) {
                    rangeHeader = line.substring(colonIdx + 1).trim()
                }
            }

            if (method != "GET" && method != "HEAD") {
                sendSimple(output, 405, "Method Not Allowed")
                return
            }

            val id = when {
                rawPath.startsWith("/m/") -> rawPath.removePrefix("/m/").substringBefore('.')
                rawPath.startsWith("/sub/") -> rawPath.removePrefix("/sub/").substringBefore('.')
                rawPath.startsWith("/seg/") -> rawPath.removePrefix("/seg/").substringBefore('.')
                else -> ""
            }
            val target = targets[id]
            if (target == null) {
                sendSimple(output, 404, "Not Found")
                return
            }

            when (target.kind) {
                TargetKind.MANIFEST -> serveManifest(output, target, method == "HEAD")
                TargetKind.SUBTITLE -> serveSubtitle(output, target, method == "HEAD")
                TargetKind.SEGMENT -> serveSegment(output, target, method == "HEAD", rangeHeader)
            }
        } catch (_: IOException) {
            // Player closed socket early on seek/cancel - normal
        } catch (e: Exception) {
            Log.w(TAG, "proxy request error: ${e.message}")
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun buildUpstreamHeaders(referer: String, accept: String, rangeHeader: String? = null): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        headers["User-Agent"] = DEFAULT_UA
        headers["Accept"] = accept
        if (referer.isNotBlank()) {
            headers["Referer"] = referer
            runCatching {
                val u = URI(referer)
                if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) {
                    val portSuffix = if (u.port > 0) ":${u.port}" else ""
                    headers["Origin"] = "${u.scheme}://${u.host}$portSuffix"
                }
            }
        }
        if (!rangeHeader.isNullOrBlank()) {
            headers["Range"] = rangeHeader
        }
        return headers
    }

    private fun serveManifest(output: OutputStream, target: Target, headOnly: Boolean) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: ProxyUpstreamResponse? = null
        try {
            val headers = buildUpstreamHeaders(
                referer = target.referer,
                accept = "application/vnd.apple.mpegurl,application/x-mpegURL,*/*"
            )
            resp = activeFetcher.open(target.url, headers)
            if (resp.code !in 200..299) {
                sendSimple(output, 502, "Upstream HTTP ${resp.code}")
                return
            }
            val rawBytes = resp.body?.use { it.readBytes() } ?: ByteArray(0)
            val rawManifest = String(rawBytes, Charsets.UTF_8).removePrefix("\uFEFF")
            val trimmedManifest = rawManifest.trimStart()
            if (!trimmedManifest.startsWith("#EXTM3U")) {
                val fallbackCt = resp.headers["content-type"]
                    ?: if (trimmedManifest.startsWith("WEBVTT", ignoreCase = true)) "text/vtt; charset=utf-8" else "text/plain; charset=utf-8"
                val header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: $fallbackCt\r\n" +
                    "Content-Length: ${rawBytes.size}\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Connection: close\r\n\r\n"
                output.write(header.toByteArray(Charsets.ISO_8859_1))
                if (!headOnly) output.write(rawBytes)
                output.flush()
                return
            }
            val port = serverSocket?.localPort ?: ensureStarted()
            val rewritten = rewriteManifest(rawManifest, target.url, target.referer, target.betaAudio, port)
            val bodyBytes = rewritten.toByteArray(Charsets.UTF_8)
            val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/vnd.apple.mpegurl; charset=utf-8\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            if (!headOnly) output.write(bodyBytes)
            output.flush()
        } catch (e: Exception) {
            Log.w(TAG, "serveManifest failed for ${target.url}: ${e.message}")
            sendSimple(output, 502, "Bad Gateway")
        } finally {
            resp?.close()
        }
    }

    internal fun rewriteManifest(
        manifest: String,
        baseUrl: String,
        referer: String,
        betaAudio: String?,
        proxyPort: Int
    ): String {
        val lines = manifest.lines()
        val sb = StringBuilder(manifest.length + 512)
        var expectVariantUri = false

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                sb.append('\n')
                continue
            }

            if (trimmed.startsWith("#")) {
                var lineOut = trimmed

                if (betaAudio != null && trimmed.startsWith("#EXT-X-MEDIA:") && trimmed.contains("TYPE=AUDIO")) {
                    lineOut = rewriteBetaAudioLine(lineOut, betaAudio)
                }

                if ((trimmed.startsWith("#EXT-X-MEDIA:") ||
                        trimmed.startsWith("#EXT-X-KEY:") ||
                        trimmed.startsWith("#EXT-X-MAP:") ||
                        trimmed.startsWith("#EXT-X-I-FRAME-STREAM-INF:")) &&
                    trimmed.contains("URI=\"")
                ) {
                    val isPlaylistUri = trimmed.startsWith("#EXT-X-MEDIA:") || trimmed.startsWith("#EXT-X-I-FRAME-STREAM-INF:")
                    lineOut = URI_ATTR_REGEX.replace(lineOut) { match ->
                        val resolved = resolveUri(baseUrl, match.groupValues[1])
                        val proxied = if (isPlaylistUri) {
                            val childId = registerTarget(Target(TargetKind.MANIFEST, resolved, referer))
                            "http://127.0.0.1:$proxyPort/m/$childId.m3u8"
                        } else {
                            val segId = registerTarget(Target(TargetKind.SEGMENT, resolved, referer))
                            "http://127.0.0.1:$proxyPort/seg/$segId"
                        }
                        """URI="$proxied""""
                    }
                }

                expectVariantUri = trimmed.startsWith("#EXT-X-STREAM-INF:")
                sb.append(lineOut).append('\n')
            } else {
                val resolved = resolveUri(baseUrl, trimmed)
                val cleanPath = resolved.substringBefore('?').substringBefore('#').lowercase()
                val proxiedUrl = if (expectVariantUri || cleanPath.endsWith(".m3u8")) {
                    val childId = registerTarget(Target(TargetKind.MANIFEST, resolved, referer))
                    "http://127.0.0.1:$proxyPort/m/$childId.m3u8"
                } else {
                    val segId = registerTarget(Target(TargetKind.SEGMENT, resolved, referer))
                    "http://127.0.0.1:$proxyPort/seg/$segId"
                }
                expectVariantUri = false
                sb.append(proxiedUrl).append('\n')
            }
        }
        return sb.toString()
    }

    private fun rewriteBetaAudioLine(line: String, audioMode: String): String {
        val lang = LANGUAGE_ATTR_REGEX.find(line)?.groupValues?.get(1)?.lowercase() ?: return line
        val wantJapanese = audioMode.equals("sub", ignoreCase = true)
        val isTargetLang = if (wantJapanese) {
            lang == "ja" || lang == "jpn"
        } else {
            lang == "en" || lang == "eng"
        }
        val defaultVal = if (isTargetLang) "YES" else "NO"
        var updated = if (DEFAULT_ATTR_REGEX.containsMatchIn(line)) {
            DEFAULT_ATTR_REGEX.replace(line, "DEFAULT=$defaultVal")
        } else {
            "$line,DEFAULT=$defaultVal"
        }
        if (isTargetLang) {
            updated = if (AUTOSELECT_ATTR_REGEX.containsMatchIn(updated)) {
                AUTOSELECT_ATTR_REGEX.replace(updated, "AUTOSELECT=YES")
            } else {
                "$updated,AUTOSELECT=YES"
            }
        }
        return updated
    }

    private fun serveSubtitle(output: OutputStream, target: Target, headOnly: Boolean) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: ProxyUpstreamResponse? = null
        try {
            val headers = buildUpstreamHeaders(referer = target.referer, accept = "*/*")
            resp = activeFetcher.open(target.url, headers)
            if (resp.code !in 200..299) {
                sendSimple(output, 502, "Upstream HTTP ${resp.code}")
                return
            }
            val rawBytes = resp.body?.use { it.readBytes() } ?: ByteArray(0)
            val contentType = if (target.ext == "ass") "text/plain; charset=utf-8" else "text/vtt; charset=utf-8"
            val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${rawBytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Cache-Control: private, max-age=300\r\n" +
                "Connection: close\r\n\r\n"
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            if (!headOnly) output.write(rawBytes)
            output.flush()
        } catch (e: Exception) {
            Log.w(TAG, "serveSubtitle failed for ${target.url}: ${e.message}")
            sendSimple(output, 502, "Bad Gateway")
        } finally {
            resp?.close()
        }
    }

    private fun serveSegment(output: OutputStream, target: Target, headOnly: Boolean, rangeHeader: String?) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: ProxyUpstreamResponse? = null
        try {
            val headers = buildUpstreamHeaders(
                referer = target.referer,
                accept = "*/*",
                rangeHeader = rangeHeader
            )
            resp = activeFetcher.open(target.url, headers)
            if (resp.code !in 200..299) {
                sendSimple(output, 502, "Upstream HTTP ${resp.code}")
                return
            }

            val ct = resp.headers["content-type"] ?: "application/octet-stream"
            val sb = StringBuilder()
            sb.append("HTTP/1.1 ${resp.code} ${resp.message.ifBlank { "OK" }}\r\n")
            sb.append("Content-Type: $ct\r\n")
            resp.headers["content-length"]?.let { sb.append("Content-Length: $it\r\n") }
            resp.headers["content-range"]?.let { sb.append("Content-Range: $it\r\n") }
            sb.append("Accept-Ranges: bytes\r\n")
            sb.append("Access-Control-Allow-Origin: *\r\n")
            sb.append("Connection: close\r\n\r\n")
            output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))

            if (headOnly) {
                output.flush()
                return
            }

            val body = resp.body
            if (body != null) {
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = body.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                }
            }
            output.flush()
        } catch (_: IOException) {
            // Client closed early (seek/abort)
        } catch (e: Exception) {
            Log.w(TAG, "serveSegment failed for ${target.url}: ${e.message}")
        } finally {
            resp?.close()
        }
    }

    private fun resolveUri(baseUrl: String, ref: String): String {
        val trimmed = ref.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return try {
            URI(baseUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun sendSimple(output: OutputStream, code: Int, message: String) {
        try {
            val header = "HTTP/1.1 $code $message\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            output.flush()
        } catch (_: IOException) {
        }
    }
}
