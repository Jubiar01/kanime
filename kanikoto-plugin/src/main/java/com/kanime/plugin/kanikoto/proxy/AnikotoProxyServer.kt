package com.kanime.plugin.kanikoto.proxy

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

internal data class AnikotoUpstreamResponse(
    val code: Int,
    val headers: Map<String, String>,
    val body: InputStream?,
    private val closer: () -> Unit = {}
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

internal fun interface AnikotoProxyFetcher {
    @Throws(IOException::class)
    fun open(url: String, headers: Map<String, String>): AnikotoUpstreamResponse
}

/**
 * Localhost HTTP/1.1 HLS proxy (127.0.0.1) for KAnikoto streams.
 *
 * Why: MegaPlay / VidTube CDNs frequently disguise MPEG-TS segments under image/script URL
 * extensions (.jpg, .html, .js, .css, .txt, .png, .webp, .ico), prepend 252-byte fake PNG headers
 * before the first 0x47 sync byte on tiktokcdn/ibyteimg/yoot hosts, encrypt /segment/<token>
 * segment URIs, or require strict Referer/Origin headers. Unwrapping prefixes and normalizing
 * container URLs + Content-Type prevents Media3 ERROR_CODE_PARSING_CONTAINER_MALFORMED.
 */
object AnikotoProxyServer {

    private const val TAG = "AnikotoProxyServer"
    private const val MAX_MANIFEST_ENTRIES = 500
    private const val MAX_SUBTITLE_ENTRIES = 500
    private const val MAX_SEGMENT_ENTRIES = 50_000
    private const val MAX_PREFIX_SCAN_BYTES = 4096
    private const val MAX_PRIMARY_ATTEMPTS = 4
    private const val MAX_ADAPTIVE_COMBOS = 16
    private const val DEAD_FALLBACK_TTL_MS = 5 * 60_000L
    private const val TS_SYNC_BYTE = 0x47.toByte()
    private const val TS_PACKET_SIZE = 188
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private enum class TargetKind {
        MANIFEST,
        SUBTITLE,
        SEGMENT
    }

    private data class Target(
        val kind: TargetKind,
        val url: String,
        val referer: String,
        val encKey: String? = null,
        val encIv: String? = null,
        val fallbackHost: String? = null,
        val ext: String = "ts",
        val mirror: VidstreamMirror? = null
    )

    internal data class ContainerProbeResult(
        val startOffset: Int,
        val contentType: String,
        val isHtmlError: Boolean = false
    )

    @Volatile
    internal var fetcher: AnikotoProxyFetcher? = null

    @Volatile
    internal var retryBackoffMs: Long = 250L

    @Volatile
    private var serverSocket: ServerSocket? = null

    private val targets = ConcurrentHashMap<String, Target>()
    private val targetKeyToId = ConcurrentHashMap<String, String>()
    private val deadFallbackHosts = ConcurrentHashMap<String, Long>()
    private val refererAlternatives = ConcurrentHashMap<String, List<String>>()
    private val winningVariant = ConcurrentHashMap<String, Int>()
    private val cdnSecrets = ConcurrentHashMap<String, List<String>>()
    private val manifestOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val subtitleOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val segmentOrder = ConcurrentLinkedQueue<Pair<String, String>>()
    private val random = SecureRandom()
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "kanikoto-proxy").apply { isDaemon = true }
    }

    private val URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
    private val ENCRYPTED_SEG_URL_REGEX = Regex("""https?://[^\s\r\n"]+/segment/([A-Za-z0-9_-]+)""")
    private val ENCRYPTED_SEG_REL_REGEX = Regex("""^(/segment/([A-Za-z0-9_-]+))\s*$""", RegexOption.MULTILINE)
    private val MP4_BOX_TYPES = setOf("ftyp", "moof", "styp", "sidx", "moov", "free", "mdat")

    @Synchronized
    fun ensureStarted(): Int {
        val existing = serverSocket
        if (existing != null && !existing.isClosed) return existing.localPort
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        if (fetcher == null) {
            fetcher = defaultFetcher()
        }
        pool.execute { acceptLoop(ss) }
        return ss.localPort
    }

    private fun defaultFetcher(): AnikotoProxyFetcher = AnikotoProxyFetcher { targetUrl, headers ->
        var currentUrl = targetUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 45_000
                instanceFollowRedirects = false
                useCaches = false
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    if (!loc.isNullOrBlank()) {
                        conn.disconnect()
                        currentUrl = URI(currentUrl).resolve(loc).toString()
                        return@repeat
                    }
                }
                val headerMap = LinkedHashMap<String, String>()
                for ((k, values) in conn.headerFields) {
                    if (k != null && !values.isNullOrEmpty()) {
                        headerMap[k.lowercase()] = values.first()
                    }
                }
                val rawStream = if (code in 200..299) conn.inputStream else conn.errorStream
                val stream = if (rawStream != null && "gzip".equals(conn.contentEncoding, ignoreCase = true)) {
                    val pb = PushbackInputStream(rawStream, 2)
                    val magic = ByteArray(2)
                    val n = pb.read(magic)
                    if (n > 0) pb.unread(magic, 0, n)
                    if (n == 2 && magic[0] == 0x1F.toByte() && magic[1] == 0x8B.toByte()) {
                        GZIPInputStream(pb)
                    } else {
                        pb
                    }
                } else {
                    rawStream
                }
                return@AnikotoProxyFetcher AnikotoUpstreamResponse(
                    code = code,
                    headers = headerMap,
                    body = stream,
                    closer = { conn.disconnect() }
                )
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
        }
        throw IOException("Too many redirects for $targetUrl")
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (!ss.isClosed) {
            try {
                val socket = ss.accept()
                pool.execute { handleClient(socket) }
            } catch (_: Exception) {
                if (ss.isClosed) break
            }
        }
    }

    internal fun registerMasterPlaylist(
        masterUrl: String,
        referer: String,
        encKey: String? = null,
        encIv: String? = null,
        fallbackHost: String? = null,
        altReferers: List<String> = emptyList(),
        cdnTokenSecrets: List<String> = emptyList(),
        mirror: VidstreamMirror? = null
    ): String {
        val port = ensureStarted()
        if (referer.isNotBlank() && cdnTokenSecrets.isNotEmpty()) {
            cdnSecrets[referer] = cdnTokenSecrets.filter { it.isNotBlank() }.distinct()
        }
        if (referer.isNotBlank() && altReferers.isNotEmpty()) {
            refererAlternatives[referer] = altReferers.filter { it.isNotBlank() && it != referer }.distinct()
        }
        val id = registerTarget(
            Target(
                kind = TargetKind.MANIFEST,
                url = masterUrl,
                referer = referer,
                encKey = encKey,
                encIv = encIv,
                fallbackHost = fallbackHost,
                ext = "m3u8",
                mirror = mirror
            )
        )
        return "http://127.0.0.1:$port/m/$id.m3u8"
    }

    private fun registerTarget(target: Target): String {
        val compositeKey = "${target.kind}|${target.url}|${target.referer}|${target.ext}|${target.mirror}"
        targetKeyToId[compositeKey]?.let { existingId ->
            if (targets.containsKey(existingId)) {
                return existingId
            }
        }
        val bytes = ByteArray(12)
        random.nextBytes(bytes)
        val id = bytes.joinToString("") { "%02x".format(it) }
        targets[id] = target
        targetKeyToId[compositeKey] = id

        val (queue, maxSize) = when (target.kind) {
            TargetKind.MANIFEST -> manifestOrder to MAX_MANIFEST_ENTRIES
            TargetKind.SUBTITLE -> subtitleOrder to MAX_SUBTITLE_ENTRIES
            TargetKind.SEGMENT -> segmentOrder to MAX_SEGMENT_ENTRIES
        }
        queue.add(id to compositeKey)
        while (queue.size > maxSize) {
            val evicted = queue.poll() ?: break
            targetKeyToId.remove(evicted.second, evicted.first)
            targets.remove(evicted.first)
        }
        return id
    }

    internal fun clearRegistryForTest() {
        targets.clear()
        refererAlternatives.clear()
        winningVariant.clear()
        cdnSecrets.clear()
        targetKeyToId.clear()
        deadFallbackHosts.clear()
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

    private fun stripHeaders(headers: Map<String, String>, vararg names: String): Map<String, String> {
        val drop = names.map { it.lowercase() }.toSet()
        return headers.filterKeys { it.lowercase() !in drop }
    }

    private fun headerVariants(
        url: String,
        referer: String,
        accept: String,
        rangeHeader: String?
    ): List<Map<String, String>> {
        val out = LinkedHashSet<Map<String, String>>()
        out.add(buildUpstreamHeaders(referer, accept, rangeHeader))
        out.add(stripHeaders(buildUpstreamHeaders(referer, accept, rangeHeader), "Origin"))
        for (alt in refererAlternatives[referer].orEmpty()) {
            out.add(buildUpstreamHeaders(alt, accept, rangeHeader))
            out.add(stripHeaders(buildUpstreamHeaders(alt, accept, rangeHeader), "Origin"))
        }
        val selfOrigin = runCatching {
            val u = URI(url)
            "${u.scheme}://${u.host}/"
        }.getOrNull()
        if (!selfOrigin.isNullOrBlank()) {
            out.add(buildUpstreamHeaders(selfOrigin, accept, rangeHeader))
        }
        out.add(stripHeaders(buildUpstreamHeaders(referer, accept, rangeHeader), "Referer", "Origin"))
        return out.toList()
    }

    private fun openAdaptive(
        activeFetcher: AnikotoProxyFetcher,
        target: Target,
        accept: String,
        rangeHeader: String?,
        fresh: Boolean
    ): AnikotoUpstreamResponse {
        if (target.kind == TargetKind.SEGMENT && target.mirror != null) {
            val headers = buildUpstreamHeaders(target.referer, accept, rangeHeader)
            fun openSegment(url: String): AnikotoUpstreamResponse? {
                val response = try {
                    activeFetcher.open(url, if (fresh) withFreshConnectionHeader(headers) else headers)
                } catch (_: IOException) {
                    return null
                }
                if (response.code in 200..299) return response
                response.close()
                return null
            }

            // Keep the original query intact. A different CDN may need a different
            // filename, so consult its playlist before the generic host retries.
            val mirror = target.mirror
            val cached = runCatching { mirror.find(target.url, cachedOnly = true) }.getOrNull()
            if (cached != null) openSegment(cached)?.let { return it }
            openSegment(target.url)?.let { return it }
            if (cached == null) {
                val alternate = runCatching { mirror.find(target.url, cachedOnly = false) }.getOrNull()
                if (alternate != null) openSegment(alternate)?.let {
                    Log.i(TAG, "Recovered Vidstream segment from the alternate playlist")
                    return it
                }
            }
        }
        val variants = headerVariants(target.url, target.referer, accept, rangeHeader)
            .map { if (fresh) withFreshConnectionHeader(it) else it }
        val signedUrls = cdnSecrets[target.referer].orEmpty()
            .map { AnikotoStreamCrypto.refreshMegaPlayToken(target.url, it) }
            .filter { it != target.url }
            .distinct()
        val urls = signedUrls + target.url
        val combos = ArrayList<Pair<String, Map<String, String>>>()
        for (u in urls) for (h in variants) combos.add(u to h)
        val host = runCatching { URI(target.url).host.orEmpty() }.getOrDefault("")
        val key = "$host|${target.referer}|${signedUrls.size}"
        val start = (winningVariant[key] ?: 0).coerceIn(0, combos.lastIndex)
        val order = listOf(start) + combos.indices.filter { it != start }.take(MAX_ADAPTIVE_COMBOS - 1)
        var firstDenied: AnikotoUpstreamResponse? = null
        for (idx in order) {
            val (url, headers) = combos[idx]
            val resp = openWithFallback(activeFetcher, url, headers, target.fallbackHost)
            if (resp.code != 403 && resp.code != 401) {
                if (resp.code in 200..299 && winningVariant.put(key, idx) != idx && idx != 0) {
                    Log.w(TAG, "host $host accepted combo #$idx (signed=${url != target.url}) headers=${headers.keys}")
                }
                firstDenied?.close()
                return resp
            }
            if (firstDenied == null) firstDenied = resp else resp.close()
        }
        Log.w(TAG, "denied (${firstDenied?.code}) ${target.url.substringBefore('?')} secrets=${signedUrls.size} combos=${order.size}")
        return firstDenied!!
    }

    private fun isUnresolvableHost(error: Throwable?): Boolean {
        var cur: Throwable? = error
        while (cur != null) {
            if (cur is UnknownHostException) return true
            cur = cur.cause
        }
        return false
    }

    private fun cleanHostName(rawHost: String): String {
        return rawHost.lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .trimEnd('.')
    }

    private fun isFallbackHostDead(cleanHost: String): Boolean {
        val expiresAt = deadFallbackHosts[cleanHost] ?: return false
        if (System.currentTimeMillis() < expiresAt) return true
        deadFallbackHosts.remove(cleanHost, expiresAt)
        return false
    }

    private fun withFreshConnectionHeader(headers: Map<String, String>): Map<String, String> {
        if (headers["Connection"] == "close") return headers
        return LinkedHashMap(headers).apply { put("Connection", "close") }
    }

    private fun openWithFallback(
        activeFetcher: AnikotoProxyFetcher,
        url: String,
        headers: Map<String, String>,
        fallbackHost: String?
    ): AnikotoUpstreamResponse {
        var lastError: IOException? = null
        var lastNon2xxCode: Int? = null
        var lastNon2xxHeaders: Map<String, String> = emptyMap()

        for (attempt in 0 until MAX_PRIMARY_ATTEMPTS) {
            if (attempt > 0 && retryBackoffMs > 0L) {
                try {
                    Thread.sleep(retryBackoffMs * attempt)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
            val attemptHeaders = if (attempt == 0) headers else withFreshConnectionHeader(headers)
            try {
                val resp = activeFetcher.open(url, attemptHeaders)
                if (resp.code in 200..299) {
                    return resp
                }
                lastNon2xxCode = resp.code
                lastNon2xxHeaders = resp.headers
                val retryableStatus = resp.code == 429 || resp.code >= 500
                if (!retryableStatus) {
                    resp.close()
                    break
                }
                resp.close()
            } catch (e: IOException) {
                lastError = e
                if (isUnresolvableHost(e)) {
                    break
                }
            }
        }

        val cleanFallback = fallbackHost?.takeIf { it.isNotBlank() }?.let(::cleanHostName)
        val rewritten = cleanFallback
            ?.takeIf { !isFallbackHostDead(it) }
            ?.let { rewriteHost(url, it) }
            ?.takeIf { it != url }

        if (rewritten != null) {
            try {
                return activeFetcher.open(rewritten, withFreshConnectionHeader(headers))
            } catch (e: IOException) {
                if (isUnresolvableHost(e)) {
                    deadFallbackHosts[cleanFallback] = System.currentTimeMillis() + DEAD_FALLBACK_TTL_MS
                }
                throw IOException(
                    "Upstream failed (${lastError?.message ?: "HTTP $lastNon2xxCode"}) and fallback $cleanFallback failed (${e.message}) for $url",
                    lastError ?: e
                )
            }
        }

        if (lastError != null) {
            throw lastError
        }
        return AnikotoUpstreamResponse(
            code = lastNon2xxCode ?: 502,
            headers = lastNon2xxHeaders,
            body = null
        )
    }

    private fun rewriteHost(url: String, fallbackHost: String): String? {
        return try {
            val u = URI(url)
            val cleanHost = cleanHostName(fallbackHost)
            if (cleanHost.isBlank() || u.host.equals(cleanHost, ignoreCase = true)) return null
            val pathPart = u.rawPath ?: ""
            val queryPart = u.rawQuery?.let { "?$it" } ?: ""
            "https://$cleanHost$pathPart$queryPart"
        } catch (_: Exception) {
            null
        }
    }

    private fun serveManifest(output: OutputStream, target: Target, headOnly: Boolean) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: AnikotoUpstreamResponse? = null
        try {
            var rawBytes: ByteArray? = null
            var lastReadErr: IOException? = null
            for (readAttempt in 0..1) {
                val opened = openAdaptive(
                    activeFetcher, target, "application/vnd.apple.mpegurl,application/x-mpegURL,*/*", null, fresh = readAttempt > 0
                )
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
            val manifestBytes = rawBytes ?: throw (lastReadErr ?: IOException("Empty manifest stream"))
            val rawManifest = String(manifestBytes, Charsets.UTF_8).removePrefix("\uFEFF")
            val trimmedManifest = rawManifest.trimStart()
            if (!trimmedManifest.startsWith("#EXTM3U")) {
                if (trimmedManifest.startsWith("WEBVTT", ignoreCase = true)) {
                    val header = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: text/vtt; charset=utf-8\r\n" +
                        "Content-Length: ${manifestBytes.size}\r\n" +
                        "Access-Control-Allow-Origin: *\r\n" +
                        "Connection: close\r\n\r\n"
                    output.write(header.toByteArray(Charsets.ISO_8859_1))
                    if (!headOnly) output.write(manifestBytes)
                    output.flush()
                    return
                }
                Log.w(TAG, "Non-M3U8 manifest payload rejected from ${target.url}")
                sendSimple(output, 502, "Invalid M3U8 Manifest")
                return
            }

            val decryptedManifest = decryptSegmentTokensInManifest(rawManifest, target.encKey, target.encIv)
            val port = serverSocket?.localPort ?: ensureStarted()
            val rewritten = rewriteManifest(
                manifest = decryptedManifest,
                baseUrl = target.url,
                referer = target.referer,
                encKey = target.encKey,
                encIv = target.encIv,
                fallbackHost = target.fallbackHost,
                proxyPort = port,
                mirror = target.mirror
            )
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

    internal fun decryptSegmentTokensInManifest(
        manifest: String,
        encKey: String?,
        encIv: String?
    ): String {
        if (encKey.isNullOrBlank() || encIv.isNullOrBlank()) return manifest
        if (!manifest.contains("/segment/")) return manifest
        var out = ENCRYPTED_SEG_URL_REGEX.replace(manifest) { m ->
            AnikotoStreamCrypto.decryptAesCbcString(m.groupValues[1], encKey, encIv)
                ?.trim()?.takeIf { it.startsWith("http") } ?: m.value
        }
        out = ENCRYPTED_SEG_REL_REGEX.replace(out) { m ->
            AnikotoStreamCrypto.decryptAesCbcString(m.groupValues[2], encKey, encIv)
                ?.trim()?.takeIf { it.startsWith("http") } ?: m.value
        }
        return out
    }

    internal fun rewriteManifest(
        manifest: String,
        baseUrl: String,
        referer: String,
        encKey: String?,
        encIv: String?,
        fallbackHost: String?,
        proxyPort: Int,
        mirror: VidstreamMirror? = null
    ): String {
        val lines = manifest.lines()
        val hasInitMap = lines.any { it.trim().startsWith("#EXT-X-MAP:") }
        val segExt = if (hasInitMap) "m4s" else "ts"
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
                            val childId = registerTarget(
                                Target(TargetKind.MANIFEST, resolved, referer, encKey, encIv, fallbackHost, "m3u8")
                            )
                            "http://127.0.0.1:$proxyPort/m/$childId.m3u8"
                        } else {
                            val attrExt = if (isInitMap) "mp4" else "bin"
                            val segId = registerTarget(
                                Target(TargetKind.SEGMENT, resolved, referer, fallbackHost = fallbackHost, ext = attrExt)
                            )
                            "http://127.0.0.1:$proxyPort/seg/$segId.$attrExt"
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
                    val childId = registerTarget(
                        Target(TargetKind.MANIFEST, resolved, referer, encKey, encIv, fallbackHost, "m3u8", mirror)
                    )
                    "http://127.0.0.1:$proxyPort/m/$childId.m3u8"
                } else {
                    val segId = registerTarget(
                        Target(TargetKind.SEGMENT, resolved, referer, fallbackHost = fallbackHost, ext = segExt, mirror = mirror)
                    )
                    "http://127.0.0.1:$proxyPort/seg/$segId.$segExt"
                }
                expectVariantUri = false
                sb.append(proxiedUrl).append('\n')
            }
        }
        return sb.toString()
    }

    private fun resolveUri(baseUrl: String, ref: String): String {
        val cleaned = ref.trim()
        return if (cleaned.startsWith("http://", ignoreCase = true) ||
            cleaned.startsWith("https://", ignoreCase = true)
        ) {
            cleaned
        } else {
            URI(baseUrl).resolve(cleaned).toString()
        }
    }

    private fun serveSubtitle(output: OutputStream, target: Target, headOnly: Boolean) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: AnikotoUpstreamResponse? = null
        try {
            val headers = buildUpstreamHeaders(referer = target.referer, accept = "text/vtt,text/plain,*/*")
            resp = openWithFallback(activeFetcher, target.url, headers, target.fallbackHost)
            if (resp.code !in 200..299) {
                sendSimple(output, 502, "Upstream HTTP ${resp.code}")
                return
            }
            val bodyBytes = resp.body?.use { it.readBytes() } ?: ByteArray(0)
            val ct = if (target.ext == "srt") "application/x-subrip; charset=utf-8" else "text/vtt; charset=utf-8"
            val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: $ct\r\n" +
                "Content-Length: ${bodyBytes.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n\r\n"
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            if (!headOnly) output.write(bodyBytes)
            output.flush()
        } catch (_: Exception) {
            sendSimple(output, 502, "Bad Gateway")
        } finally {
            resp?.close()
        }
    }

    private fun serveSegment(
        output: OutputStream,
        target: Target,
        headOnly: Boolean,
        rangeHeader: String?
    ) {
        val activeFetcher = fetcher ?: run {
            sendSimple(output, 503, "No Fetcher")
            return
        }
        var resp: AnikotoUpstreamResponse? = null
        var headersSent = false
        try {
            if (!rangeHeader.isNullOrBlank() || headOnly) {
                resp = openAdaptive(activeFetcher, target, "*/*", rangeHeader, fresh = false)
                if (resp.code !in 200..299) {
                    sendSimple(output, resp.code.coerceAtLeast(400), "Upstream HTTP ${resp.code}")
                    return
                }
                val upstreamStream = resp.body
                val isGzipped = "gzip".equals(resp.headers["content-encoding"], ignoreCase = true)
                val upstreamLen = if (isGzipped) null else resp.headers["content-length"]?.toLongOrNull()

                if (!rangeHeader.isNullOrBlank()) {
                    val statusLine = if (resp.code == 206) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                    val ct = normalizeFallbackMime(target.ext, resp.headers["content-type"])
                    val sb = StringBuilder().apply {
                        append(statusLine).append("\r\n")
                        append("Content-Type: ").append(ct).append("\r\n")
                        if (upstreamLen != null && upstreamLen >= 0) {
                            append("Content-Length: ").append(upstreamLen).append("\r\n")
                        }
                        resp.headers["content-range"]?.let { append("Content-Range: ").append(it).append("\r\n") }
                        append("Accept-Ranges: bytes\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    headersSent = true
                    output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                    if (!headOnly && upstreamStream != null) {
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = upstreamStream.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                        }
                    }
                    output.flush()
                    return
                }

                val ct = normalizeFallbackMime(target.ext, resp.headers["content-type"])
                val sb = StringBuilder().apply {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: ").append(ct).append("\r\n")
                    if (upstreamLen != null && upstreamLen >= 0) {
                        append("Content-Length: ").append(upstreamLen).append("\r\n")
                    }
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                headersSent = true
                output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                output.flush()
                return
            }

            // Open segment and read initial container prefix, retrying once if socket resets before headers are written
            val headBuf = ByteArray(MAX_PREFIX_SCAN_BYTES)
            var headLen = 0
            var openedResp: AnikotoUpstreamResponse? = null
            var prefixErr: IOException? = null
            for (readAttempt in 0..1) {
                val candidate = openAdaptive(activeFetcher, target, "*/*", rangeHeader, fresh = readAttempt > 0)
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
            val finalResp = openedResp ?: throw (prefixErr ?: IOException("Failed to read segment prefix"))
            val upstreamStream = finalResp.body
            val isGzipped = "gzip".equals(finalResp.headers["content-encoding"], ignoreCase = true)
            val upstreamLen = if (isGzipped) null else finalResp.headers["content-length"]?.toLongOrNull()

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
                Log.w(TAG, "Rejected HTML/error page masquerading as segment from ${target.url}")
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
        // 1. Direct TS at offset 0
        if (head[0] == TS_SYNC_BYTE && (headLen <= TS_PACKET_SIZE || head[TS_PACKET_SIZE] == TS_SYNC_BYTE)) {
            return ContainerProbeResult(0, "video/mp2t")
        }
        // 2. Direct MP4 / fMP4 box at offset 0
        if (headLen >= 8 && isMp4BoxHeaderAt(head, 4)) {
            return ContainerProbeResult(0, "video/mp4")
        }
        // 3. Direct ID3 tag / ADTS AAC / WebVTT at offset 0
        if (headLen >= 3 && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
            return ContainerProbeResult(0, "video/mp2t")
        }
        if (headLen >= 2 && head[0] == 0xFF.toByte() && (head[1].toInt() and 0xF0) == 0xF0) {
            return ContainerProbeResult(0, "audio/aac")
        }
        if (headLen >= 6 && String(head, 0, 6, Charsets.US_ASCII) == "WEBVTT") {
            return ContainerProbeResult(0, "text/vtt; charset=utf-8")
        }

        // 4. Scan for prepended fake-PNG / image / header offset before real MPEG-TS sync byte (e.g. offset 252)
        val maxTsScan = minOf(headLen - TS_PACKET_SIZE - 1, 2048)
        for (i in 1..maxTsScan) {
            if (head[i] == TS_SYNC_BYTE && head[i + TS_PACKET_SIZE] == TS_SYNC_BYTE) {
                val thirdOk = (i + TS_PACKET_SIZE * 2 >= headLen) || (head[i + TS_PACKET_SIZE * 2] == TS_SYNC_BYTE)
                if (thirdOk) {
                    return ContainerProbeResult(i, "video/mp2t")
                }
            }
        }

        // 5. Scan for disguised fMP4 box offset (ftyp / moof / styp)
        val maxMp4Scan = minOf(headLen - 4, 2048)
        for (i in 4..maxMp4Scan) {
            if (isMp4BoxHeaderAt(head, i)) {
                return ContainerProbeResult(i - 4, "video/mp4")
            }
        }

        // 6. Reject HTML/XML challenge pages returned with HTTP 200
        val asciiPrefix = String(head, 0, minOf(headLen, 64), Charsets.UTF_8).trimStart().lowercase()
        if (asciiPrefix.startsWith("<!doctype") || asciiPrefix.startsWith("<html") ||
            asciiPrefix.startsWith("<head") || asciiPrefix.startsWith("<?xml")
        ) {
            return ContainerProbeResult(0, "text/html", isHtmlError = true)
        }

        return ContainerProbeResult(0, normalizeFallbackMime(fallbackExt, upstreamContentType))
    }

    private fun isMp4BoxHeaderAt(buf: ByteArray, typeOffset: Int): Boolean {
        if (typeOffset < 4 || typeOffset + 4 > buf.size) return false
        val boxType = String(buf, typeOffset, 4, Charsets.US_ASCII)
        return boxType in MP4_BOX_TYPES
    }

    private fun normalizeFallbackMime(ext: String, upstreamCt: String?): String {
        val cleanExt = ext.lowercase()
        return when (cleanExt) {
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

    private fun sendSimple(output: OutputStream, code: Int, reason: String) {
        try {
            val msg = reason.toByteArray(Charsets.UTF_8)
            val header = "HTTP/1.1 $code $reason\r\n" +
                "Content-Type: text/plain\r\n" +
                "Content-Length: ${msg.size}\r\n" +
                "Connection: close\r\n\r\n"
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            output.write(msg)
            output.flush()
        } catch (_: Exception) {
        }
    }
}
