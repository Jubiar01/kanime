package com.kanime.plugin.kpahenime.proxy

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
            body?.close()
        } catch (_: Exception) {
        }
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
 * Localhost HTTP/1.1 loopback proxy (127.0.0.1) backed by OkHttp for Pahenime streams.
 *
 * Why: `pahenime.js` uses `wrappedFormat: "image-wrapped-hls"`, where manifests have leading
 * wrapper bytes before `#EXTM3U` and init/media fMP4 (`ftyp`/`styp`/`moof`/`moov`/`sidx`) or
 * MPEG-TS segments have leading PNG/image header bytes. Stripping wrapper prefixes on localhost
 * while forwarding player `Referer`/`Origin` prevents ExoPlayer container/manifest parsing failures.
 */
object PahenimeProxyServer {

    private const val TAG = "PahenimeProxyServer"
    private const val MAX_MANIFEST_ENTRIES = 500
    private const val MAX_SUBTITLE_ENTRIES = 500
    private const val MAX_SEGMENT_ENTRIES = 50_000
    private const val MAX_PREFIX_SCAN_BYTES = 8192
    private const val MAX_PRIMARY_ATTEMPTS = 3
    private const val TS_SYNC_BYTE = 0x47.toByte()
    private const val TS_PACKET_SIZE = 188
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
        val ext: String = "m4s"
    )

    internal data class ContainerProbeResult(
        val startOffset: Int,
        val contentType: String,
        val isHtmlError: Boolean = false
    )

    @Volatile
    internal var fetcher: ProxyFetcher? = null

    @Volatile
    internal var retryBackoffMs: Long = 150L

    @Volatile
    private var serverSocket: ServerSocket? = null

    private val targets = ConcurrentHashMap<String, Target>()
    private val targetKeyToId = ConcurrentHashMap<String, String>()
    private val manifestOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val subtitleOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val segmentOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val random = SecureRandom()
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "kpahenime-proxy").apply { isDaemon = true }
    }

    private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
    private val M3U8_MARKER = "#EXTM3U".toByteArray(Charsets.US_ASCII)
    private val MP4_DIRECT_TYPES = setOf("ftyp", "styp", "moof", "moov", "sidx", "free", "mdat")
    private val MP4_WRAPPED_TYPES = setOf("ftyp", "styp", "moof", "moov", "sidx")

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
        }, "kpahenime-proxy-accept")
        acceptThread.isDaemon = true
        acceptThread.start()
        return ss.localPort
    }

    fun registerManifest(url: String, referer: String): String {
        val port = ensureStarted()
        val id = registerTarget(Target(TargetKind.MANIFEST, url, referer, ext = "m3u8"))
        return "http://127.0.0.1:$port/m/$id.m3u8"
    }

    fun registerSubtitle(url: String, referer: String, ext: String = "vtt"): String {
        val port = ensureStarted()
        val cleanExt = when {
            ext.equals("ass", ignoreCase = true) || ext.equals("ssa", ignoreCase = true) -> "ass"
            ext.equals("srt", ignoreCase = true) -> "srt"
            else -> "vtt"
        }
        val id = registerTarget(Target(TargetKind.SUBTITLE, url, referer, ext = cleanExt))
        return "http://127.0.0.1:$port/sub/$id.$cleanExt"
    }

    private fun registerTarget(target: Target): String {
        val dedupKey = "${target.kind}|${target.url}|${target.referer}|${target.ext}"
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

    private fun openWithRetry(
        activeFetcher: ProxyFetcher,
        url: String,
        baseHeaders: Map<String, String>
    ): ProxyUpstreamResponse {
        var lastErr: IOException? = null
        for (attempt in 0 until MAX_PRIMARY_ATTEMPTS) {
            if (attempt > 0 && retryBackoffMs > 0L) {
                try {
                    Thread.sleep(retryBackoffMs * attempt)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
            val headers = if (attempt == 0) {
                baseHeaders
            } else {
                LinkedHashMap(baseHeaders).apply { put("Connection", "close") }
            }
            try {
                val resp = activeFetcher.open(url, headers)
                val retryableCode = resp.code == 429 || resp.code >= 500
                if (!retryableCode || attempt == MAX_PRIMARY_ATTEMPTS - 1) {
                    return resp
                }
                resp.close()
            } catch (e: IOException) {
                lastErr = e
            }
        }
        throw (lastErr ?: IOException("Upstream failed for $url"))
    }

    internal fun findManifestOffset(rawBytes: ByteArray): Int {
        if (rawBytes.size < M3U8_MARKER.size) return -1
        outer@ for (i in 0..(rawBytes.size - M3U8_MARKER.size)) {
            for (j in M3U8_MARKER.indices) {
                if (rawBytes[i + j] != M3U8_MARKER[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun serveManifest(output: OutputStream, target: Target, headOnly: Boolean) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: ProxyUpstreamResponse? = null
        try {
            val baseHeaders = buildUpstreamHeaders(
                referer = target.referer,
                accept = "application/vnd.apple.mpegurl,application/x-mpegURL,*/*"
            )
            var rawBytes: ByteArray? = null
            var lastReadErr: IOException? = null
            for (readAttempt in 0..1) {
                val hdrs = if (readAttempt == 0) {
                    baseHeaders
                } else {
                    LinkedHashMap(baseHeaders).apply { put("Connection", "close") }
                }
                val opened = openWithRetry(activeFetcher, target.url, hdrs)
                if (opened.code !in 200..299) {
                    resp = opened
                    sendSimple(output, 502, "Upstream HTTP ${opened.code}")
                    return
                }
                try {
                    rawBytes = opened.body?.use { it.readBytes() } ?: ByteArray(0)
                    opened.close()
                    break
                } catch (e: IOException) {
                    opened.close()
                    lastReadErr = e
                }
            }
            val manifestRaw = rawBytes ?: throw (lastReadErr ?: IOException("Empty manifest response"))
            val manifestOffset = findManifestOffset(manifestRaw)
            if (manifestOffset < 0) {
                Log.w(TAG, "No #EXTM3U marker found in manifest from ${target.url}")
                sendSimple(output, 502, "Invalid M3U8 Manifest")
                return
            }

            val rawManifest = String(manifestRaw, manifestOffset, manifestRaw.size - manifestOffset, Charsets.UTF_8)
                .removePrefix("\uFEFF")
            val port = serverSocket?.localPort ?: ensureStarted()
            val rewritten = rewriteManifest(rawManifest, target.url, target.referer, port)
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
        proxyPort: Int
    ): String {
        val lines = manifest.lines()
        val hasInitMap = lines.any { it.trim().startsWith("#EXT-X-MAP:") }
        val defaultSegExt = if (hasInitMap) "m4s" else "ts"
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
                if ((trimmed.startsWith("#EXT-X-MEDIA:") ||
                        trimmed.startsWith("#EXT-X-KEY:") ||
                        trimmed.startsWith("#EXT-X-MAP:") ||
                        trimmed.startsWith("#EXT-X-I-FRAME-STREAM-INF:")) &&
                    trimmed.contains("URI=\"")
                ) {
                    val isPlaylistUri = trimmed.startsWith("#EXT-X-MEDIA:") ||
                        trimmed.startsWith("#EXT-X-I-FRAME-STREAM-INF:")
                    val isInitMap = trimmed.startsWith("#EXT-X-MAP:")
                    lineOut = URI_ATTR_REGEX.replace(lineOut) { match ->
                        val resolved = resolveUri(baseUrl, match.groupValues[1])
                        val proxied = if (isPlaylistUri) {
                            val childId = registerTarget(Target(TargetKind.MANIFEST, resolved, referer, "m3u8"))
                            "http://127.0.0.1:$proxyPort/m/$childId.m3u8"
                        } else {
                            val ext = if (isInitMap) "mp4" else "bin"
                            val segId = registerTarget(Target(TargetKind.SEGMENT, resolved, referer, ext))
                            "http://127.0.0.1:$proxyPort/seg/$segId.$ext"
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
                    val childId = registerTarget(Target(TargetKind.MANIFEST, resolved, referer, "m3u8"))
                    "http://127.0.0.1:$proxyPort/m/$childId.m3u8"
                } else {
                    val segId = registerTarget(Target(TargetKind.SEGMENT, resolved, referer, defaultSegExt))
                    "http://127.0.0.1:$proxyPort/seg/$segId.$defaultSegExt"
                }
                expectVariantUri = false
                sb.append(proxiedUrl).append('\n')
            }
        }
        return sb.toString()
    }

    private fun serveSubtitle(output: OutputStream, target: Target, headOnly: Boolean) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: ProxyUpstreamResponse? = null
        try {
            val headers = buildUpstreamHeaders(referer = target.referer, accept = "*/*")
            resp = openWithRetry(activeFetcher, target.url, headers)
            if (resp.code !in 200..299) {
                sendSimple(output, 502, "Upstream HTTP ${resp.code}")
                return
            }
            val rawBytes = resp.body?.use { it.readBytes() } ?: ByteArray(0)
            val contentType = when (target.ext) {
                "ass" -> "text/plain; charset=utf-8"
                "srt" -> "application/x-subrip; charset=utf-8"
                else -> "text/vtt; charset=utf-8"
            }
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
        var headersSent = false
        try {
            val baseHeaders = buildUpstreamHeaders(referer = target.referer, accept = "*/*", rangeHeader = rangeHeader)
            if (!rangeHeader.isNullOrBlank() || headOnly) {
                resp = openWithRetry(activeFetcher, target.url, baseHeaders)
                if (resp.code !in 200..299) {
                    sendSimple(output, resp.code.coerceAtLeast(400), "Upstream HTTP ${resp.code}")
                    return
                }
                val ct = normalizeFallbackMime(target.ext, resp.headers["content-type"])
                val len = resp.headers["content-length"]
                val statusLine = if (resp.code == 206) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val sb = StringBuilder().apply {
                    append(statusLine).append("\r\n")
                    append("Content-Type: ").append(ct).append("\r\n")
                    if (!len.isNullOrBlank()) append("Content-Length: ").append(len).append("\r\n")
                    resp.headers["content-range"]?.let { append("Content-Range: ").append(it).append("\r\n") }
                    append("Accept-Ranges: bytes\r\n")
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                headersSent = true
                output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                if (!headOnly && resp.body != null) {
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = resp.body.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                    }
                }
                output.flush()
                return
            }

            val headBuf = ByteArray(MAX_PREFIX_SCAN_BYTES)
            var headLen = 0
            var openedResp: ProxyUpstreamResponse? = null
            var prefixErr: IOException? = null
            for (readAttempt in 0..1) {
                val hdrs = if (readAttempt == 0) {
                    baseHeaders
                } else {
                    LinkedHashMap(baseHeaders).apply { put("Connection", "close") }
                }
                val candidate = openWithRetry(activeFetcher, target.url, hdrs)
                if (candidate.code !in 200..299) {
                    resp = candidate
                    sendSimple(output, candidate.code.coerceAtLeast(400), "Upstream HTTP ${candidate.code}")
                    return
                }
                val stream = candidate.body
                if (stream == null) {
                    resp = candidate
                    openedResp = candidate
                    headLen = 0
                    break
                }
                try {
                    headLen = 0
                    while (headLen < MAX_PREFIX_SCAN_BYTES) {
                        val n = stream.read(headBuf, headLen, MAX_PREFIX_SCAN_BYTES - headLen)
                        if (n <= 0) break
                        headLen += n
                    }
                    resp = candidate
                    openedResp = candidate
                    break
                } catch (e: IOException) {
                    candidate.close()
                    prefixErr = e
                }
            }

            val finalResp = openedResp ?: throw (prefixErr ?: IOException("Failed reading segment header"))
            val upstreamStream = finalResp.body
            val upstreamLen = finalResp.headers["content-length"]?.toLongOrNull()

            if (upstreamStream == null) {
                val ct = normalizeFallbackMime(target.ext, finalResp.headers["content-type"])
                val sb = StringBuilder().apply {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: ").append(ct).append("\r\n")
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                headersSent = true
                output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                output.flush()
                return
            }

            val probe = inspectSegmentHead(headBuf, headLen, target.ext, finalResp.headers["content-type"])
            if (probe.isHtmlError) {
                Log.w(TAG, "Rejected HTML payload masquerading as segment from ${target.url}")
                sendSimple(output, 502, "Upstream Returned HTML")
                return
            }

            val adjustedLen = if (upstreamLen != null && upstreamLen >= probe.startOffset) {
                upstreamLen - probe.startOffset
            } else {
                null
            }
            val sb = StringBuilder().apply {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: ").append(probe.contentType).append("\r\n")
                if (adjustedLen != null && adjustedLen >= 0) {
                    append("Content-Length: ").append(adjustedLen).append("\r\n")
                }
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: close\r\n\r\n")
            }
            headersSent = true
            output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
            if (headLen > probe.startOffset) {
                output.write(headBuf, probe.startOffset, headLen - probe.startOffset)
            }
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = upstreamStream.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
            }
            output.flush()
        } catch (e: Exception) {
            Log.w(TAG, "serveSegment failed for ${target.url}: ${e.message}")
            if (!headersSent) {
                sendSimple(output, 502, "Bad Gateway")
            }
        } finally {
            resp?.close()
        }
    }

    internal fun inspectSegmentHead(
        head: ByteArray,
        headLen: Int,
        fallbackExt: String,
        upstreamContentType: String?
    ): ContainerProbeResult {
        if (headLen <= 0) {
            return ContainerProbeResult(0, normalizeFallbackMime(fallbackExt, upstreamContentType), isHtmlError = true)
        }
        // 1. Direct MPEG-TS at offset 0
        if (head[0] == TS_SYNC_BYTE && (headLen <= TS_PACKET_SIZE || head[TS_PACKET_SIZE] == TS_SYNC_BYTE)) {
            return ContainerProbeResult(0, "video/mp2t")
        }
        // 2. Direct MP4 / fMP4 box at offset 0
        if (headLen >= 8 && isPlausibleMp4BoxAt(head, headLen, 4, MP4_DIRECT_TYPES)) {
            return ContainerProbeResult(0, "video/mp4")
        }
        // 3. Direct ID3 / ADTS / WebVTT at offset 0
        if (headLen >= 3 && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
            return ContainerProbeResult(0, "video/mp2t")
        }
        if (headLen >= 2 && head[0] == 0xFF.toByte() && (head[1].toInt() and 0xF0) == 0xF0) {
            return ContainerProbeResult(0, "audio/aac")
        }
        if (headLen >= 6 && String(head, 0, 6, Charsets.US_ASCII) == "WEBVTT") {
            return ContainerProbeResult(0, "text/vtt; charset=utf-8")
        }

        // 4. Image-wrapped fMP4 scan matching pahenime.js (`ftyp|styp|moof|moov|sidx` + valid uint32 box size)
        val maxMp4Scan = headLen - 4
        for (i in 4..maxMp4Scan) {
            if (isPlausibleMp4BoxAt(head, headLen, i, MP4_WRAPPED_TYPES)) {
                return ContainerProbeResult(i - 4, "video/mp4")
            }
        }

        // 5. Image-wrapped MPEG-TS scan
        val maxTsScan = headLen - TS_PACKET_SIZE - 1
        for (i in 1..maxTsScan) {
            if (head[i] == TS_SYNC_BYTE && head[i + TS_PACKET_SIZE] == TS_SYNC_BYTE) {
                val thirdOk = (i + TS_PACKET_SIZE * 2 >= headLen) || (head[i + TS_PACKET_SIZE * 2] == TS_SYNC_BYTE)
                if (thirdOk) {
                    return ContainerProbeResult(i, "video/mp2t")
                }
            }
        }

        // 6. Reject HTML error/challenge pages returned with HTTP 200
        val asciiPrefix = String(head, 0, minOf(headLen, 64), Charsets.UTF_8).trimStart().lowercase()
        if (asciiPrefix.startsWith("<!doctype") || asciiPrefix.startsWith("<html") ||
            asciiPrefix.startsWith("<head") || asciiPrefix.startsWith("<?xml")
        ) {
            return ContainerProbeResult(0, "text/html", isHtmlError = true)
        }

        return ContainerProbeResult(0, normalizeFallbackMime(fallbackExt, upstreamContentType))
    }

    private fun isPlausibleMp4BoxAt(buf: ByteArray, len: Int, typeOffset: Int, allowed: Set<String>): Boolean {
        if (typeOffset < 4 || typeOffset + 4 > len) return false
        val boxType = String(buf, typeOffset, 4, Charsets.US_ASCII)
        if (boxType !in allowed) return false
        val size = ((buf[typeOffset - 4].toLong() and 0xFFL) shl 24) or
            ((buf[typeOffset - 3].toLong() and 0xFFL) shl 16) or
            ((buf[typeOffset - 2].toLong() and 0xFFL) shl 8) or
            (buf[typeOffset - 1].toLong() and 0xFFL)
        return size in 8L..67_108_864L
    }

    private fun normalizeFallbackMime(ext: String, upstreamCt: String?): String {
        return when (ext.lowercase()) {
            "ts" -> "video/mp2t"
            "mp4", "m4s" -> "video/mp4"
            "m3u8" -> "application/vnd.apple.mpegurl; charset=utf-8"
            else -> upstreamCt?.takeIf {
                it.startsWith("video/", ignoreCase = true) ||
                    it.startsWith("audio/", ignoreCase = true) ||
                    it.equals("application/octet-stream", ignoreCase = true)
            } ?: "application/octet-stream"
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
