package com.kanime.plugin.kanimarevival.proxy

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/** Where the real media lives and which headers the CDN insists on. */
class Upstream(val url: String, val headers: Map<String, String>)

class UpstreamResponse(
    val code: Int,
    val message: String,
    /** lower-cased header names */
    val headers: Map<String, String>,
    val body: InputStream?,
    private val closer: () -> Unit
) {
    fun close() {
        try { closer() } catch (_: Exception) {}
    }
}

/** One independently fetchable slice of a virtual file. [last] is the last FILE offset this URL holds. */
class Piece(val url: String, val from: Long, val last: Long)

/** Decrypts the first [left] bytes of a body (already positioned with the right keystream offset). */
class HeadCipher(val cipher: javax.crypto.Cipher, val left: Long)

/**
 * A file the CDN only hands out in pieces (Abyss: 2 MiB "sora" chunks, or numbered "parts" with an encrypted
 * head). The proxy stitches the pieces back into one plain seekable MP4 for ExoPlayer.
 */
class PieceFile(
    val size: Long,
    val headers: Map<String, String>,
    val piece: (Long) -> Piece?,
    val head: ((Long) -> HeadCipher?)? = null
)

/** Network layer is injected so the proxy core is plain JDK (and unit-testable). */
fun interface UpstreamFetcher {
    @Throws(IOException::class)
    fun open(url: String, headers: Map<String, String>): UpstreamResponse
}

/**
 * Tiny loopback HTTP server (127.0.0.1) that sits between ExoPlayer and the real CDN.
 *
 * Why: Abyss and Blogger/googlevideo links are signed / IP-bound / header-sensitive. Resolving the
 * link in one network stack and letting ExoPlayer download it through another one gave HTTP 403 or
 * garbage -> black screen with 00:00 / 00:00. Here the *plugin* talks to the CDN (same stack, same IP,
 * exact Referer/Origin/UA, redirects handled, expired links re-resolved) and ExoPlayer only ever sees a
 * plain, seekable `http://127.0.0.1:PORT/s/<id>.mp4`.
 */
object StreamProxy {

    private const val TAG = "KAnimeRevivalProxy"
    private const val MAX_ENTRIES = 24

    @Volatile var fetcher: UpstreamFetcher? = null

    private class Entry(@Volatile var upstream: Upstream?, val refresh: (() -> Upstream?)?, val file: PieceFile? = null)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val order = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val random = SecureRandom()
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "kanimerevival-proxy").apply { isDaemon = true }
    }

    @Volatile private var server: ServerSocket? = null

    @Synchronized
    fun ensureStarted(): Int {
        val existing = server
        if (existing != null && !existing.isClosed) return existing.localPort
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        server = ss
        val t = Thread({
            while (!ss.isClosed) {
                try {
                    val s = ss.accept()
                    pool.execute { handle(s) }
                } catch (e: IOException) {
                    if (ss.isClosed) break
                    Log.w(TAG, "accept failed: ${e.message}")
                }
            }
        }, "kanimerevival-proxy-accept")
        t.isDaemon = true
        t.start()
        Log.w(TAG, "listening on 127.0.0.1:${ss.localPort}")
        return ss.localPort
    }

    /** Returns the local URL ExoPlayer should play, or null if the proxy could not start. */
    fun register(upstream: Upstream, refresh: (() -> Upstream?)? = null): String? =
        addEntry(Entry(upstream, refresh))

    /** Registers a virtual file stitched from pieces (Abyss). */
    fun registerFile(file: PieceFile): String? = addEntry(Entry(null, null, file))

    private fun addEntry(entry: Entry): String? {
        return try {
            val port = ensureStarted()
            val bytes = ByteArray(12)
            random.nextBytes(bytes)
            val id = bytes.joinToString("") { String.format("%02x", it.toInt() and 0xFF) }
            entries[id] = entry
            order.add(id)
            while (order.size > MAX_ENTRIES) {
                order.poll()?.let { entries.remove(it) }
            }
            "http://127.0.0.1:$port/s/$id.mp4"
        } catch (e: Exception) {
            Log.e(TAG, "proxy start failed: ${e.message}", e)
            null
        }
    }

    /** Checks the first bytes of a virtual file really are a video container (decrypting the head if needed). */
    fun probeFile(file: PieceFile): ProbeResult {
        val f = fetcher ?: return ProbeResult(false, "no fetcher")
        val piece = file.piece(0) ?: return ProbeResult(false, "no piece 0")
        var resp: UpstreamResponse? = null
        return try {
            val want = minOf(31L, piece.last - piece.from)
            resp = f.open(piece.url, file.headers + ("Range" to "bytes=${piece.from}-${piece.from + want}"))
            val head = ByteArray(32)
            var n = 0
            val body = resp.body
            if (body != null) {
                while (n < head.size) {
                    val r = body.read(head, n, head.size - n)
                    if (r <= 0) break
                    n += r
                }
            }
            val hc = file.head?.invoke(0)
            if (hc != null && n > 0) {
                val k = minOf(n.toLong(), hc.left).toInt()
                val dec = hc.cipher.update(head, 0, k)
                System.arraycopy(dec, 0, head, 0, k)
            }
            val ct = resp.headers["content-type"] ?: ""
            val sig = looksLikeVideo(head, n)
            val summary = "HTTP ${resp.code} ct=$ct bytes=${hex(head, minOf(n, 16))} videoSig=$sig host=${java.net.URI(piece.url).host}"
            Log.w(TAG, "probeFile: $summary")
            ProbeResult((resp.code == 200 || resp.code == 206) && sig, summary, resp.code == 200 || resp.code == 206)
        } catch (e: Exception) {
            Log.w(TAG, "probeFile failed: ${e.message}")
            ProbeResult(false, "exception ${e.message}")
        } finally {
            resp?.close()
        }
    }

    /**
     * Asks the CDN for the first bytes and checks they really are a video container.
     * Returns a short human-readable verdict; `ok` is true only for a playable-looking answer.
     */
    class ProbeResult(val ok: Boolean, val summary: String, val reachable: Boolean = false)

    fun probe(upstream: Upstream): ProbeResult {
        val f = fetcher ?: return ProbeResult(false, "no fetcher")
        var resp: UpstreamResponse? = null
        return try {
            resp = f.open(upstream.url, upstream.headers + ("Range" to "bytes=0-31"))
            val head = ByteArray(32)
            var n = 0
            val body = resp.body
            if (body != null) {
                while (n < head.size) {
                    val r = body.read(head, n, head.size - n)
                    if (r <= 0) break
                    n += r
                }
            }
            val ct = resp.headers["content-type"] ?: ""
            val sig = looksLikeVideo(head, n)
            val summary = "HTTP ${resp.code} ct=$ct bytes=${hex(head, minOf(n, 16))} videoSig=$sig"
            Log.w(TAG, "probe: $summary")
            ProbeResult((resp.code == 200 || resp.code == 206) && sig, summary, resp.code == 200 || resp.code == 206)
        } catch (e: Exception) {
            Log.w(TAG, "probe failed: ${e.message}")
            ProbeResult(false, "exception ${e.message}")
        } finally {
            resp?.close()
        }
    }

    private fun looksLikeVideo(b: ByteArray, n: Int): Boolean {
        if (n >= 8 && b[4] == 'f'.code.toByte() && b[5] == 't'.code.toByte() &&
            b[6] == 'y'.code.toByte() && b[7] == 'p'.code.toByte()
        ) return true // MP4 / 3GP / MOV
        if (n >= 4 && b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() &&
            b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()
        ) return true // WebM / MKV
        if (n >= 8 && (String(b, 4, 4, Charsets.ISO_8859_1) in setOf("moov", "mdat", "free", "skip", "wide"))) return true
        return false
    }

    private fun hex(b: ByteArray, n: Int): String =
        (0 until n).joinToString("") { String.format("%02x", b[it].toInt() and 0xFF) }

    // ── request handling ───────────────────────────────────────────────────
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

    private fun handle(sock: Socket) {
        try {
            sock.soTimeout = 120_000
            val input = BufferedInputStream(sock.getInputStream())
            val out = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val path = parts[1]

            var range: String? = null
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0 && line.substring(0, idx).trim().equals("range", ignoreCase = true)) {
                    range = line.substring(idx + 1).trim()
                }
            }

            val id = path.removePrefix("/s/").substringBefore('.').substringBefore('?')
            val entry = entries[id]
            if (entry == null || (method != "GET" && method != "HEAD")) {
                writeSimple(out, if (entry == null) 404 else 405, "Not Found")
                return
            }
            if (entry.file != null) serveFile(entry.file, method == "HEAD", range, out)
            else serve(entry, method == "HEAD", range, out)
        } catch (e: IOException) {
            // player closed the connection (seek / stop) – normal
        } catch (e: Exception) {
            Log.w(TAG, "handle error: ${e.message}")
        } finally {
            try { sock.close() } catch (_: Exception) {}
        }
    }

    private fun writeSimple(out: OutputStream, code: Int, msg: String) {
        out.write("HTTP/1.1 $code $msg\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        out.flush()
    }

    /** The player's socket failed (seek / stop) – never retried against the CDN. */
    private class ClientClosed(cause: IOException) : IOException(cause)

    private fun serve(entry: Entry, headOnly: Boolean, range: String?, out: OutputStream) {
        val f = fetcher
        if (f == null) {
            writeSimple(out, 503, "No Fetcher")
            return
        }

        // Where the client wants to start, so an interrupted transfer can be resumed at the exact byte.
        var reqStart = 0L
        var reqEnd = -1L
        val rm = if (range.isNullOrBlank()) null else Regex("""bytes=(\d*)-(\d*)""").find(range)
        if (rm != null) {
            rm.groupValues[1].toLongOrNull()?.let { reqStart = it }
            rm.groupValues[2].toLongOrNull()?.let { reqEnd = it }
        }

        fun send(b: ByteArray, o: Int, n: Int) {
            try { out.write(b, o, n) } catch (e: IOException) { throw ClientClosed(e) }
        }

        var refreshed = false
        var headersSent = false
        var sent = 0L
        var expected = -1L
        var failures = 0

        while (true) {
            val up = entry.upstream ?: run {
                if (!headersSent) writeSimple(out, 500, "No Upstream")
                return
            }
            val resuming = sent > 0
            val hdrs = HashMap(up.headers)
            if (resuming) hdrs["Range"] = "bytes=${reqStart + sent}-${if (reqEnd >= 0) reqEnd.toString() else ""}"
            else if (!range.isNullOrBlank()) hdrs["Range"] = range

            var resp: UpstreamResponse? = null
            try {
                resp = f.open(up.url, hdrs)
                val ct0 = (resp.headers["content-type"] ?: "").lowercase()
                val badStatus = resp.code == 401 || resp.code == 403 || resp.code == 404 || resp.code == 410 ||
                    (resp.code in 200..299 && ct0.startsWith("text/html"))
                if (badStatus) {
                    // The link itself is dead (expired / blocked): ask for a fresh one – once. Connection errors
                    // (DNS, timeouts) are NOT a reason to re-resolve; they are retried below.
                    if (!refreshed && entry.refresh != null) {
                        Log.w(TAG, "upstream HTTP ${resp.code} ct=$ct0 – re-resolving link once")
                        refreshed = true
                        val fresh = try { entry.refresh.invoke() } catch (_: Exception) { null }
                        if (fresh != null) {
                            entry.upstream = fresh
                            continue
                        }
                    }
                    if (!headersSent) writeSimple(out, 502, "Bad Gateway")
                    return
                }
                if (resuming && resp.code != 206) {
                    Log.w(TAG, "cannot resume: upstream answered HTTP ${resp.code}")
                    return
                }

                if (!headersSent) {
                    val ct = if (ct0.isBlank() || ct0.startsWith("application/octet-stream") ||
                        ct0.startsWith("binary/") || ct0.startsWith("text/plain")
                    ) "video/mp4" else resp.headers["content-type"]!!
                    val sb = StringBuilder()
                    sb.append("HTTP/1.1 ${resp.code} ${resp.message.ifBlank { "OK" }}\r\n")
                    sb.append("Content-Type: $ct\r\n")
                    resp.headers["content-length"]?.let { sb.append("Content-Length: $it\r\n") }
                    resp.headers["content-range"]?.let { sb.append("Content-Range: $it\r\n") }
                    sb.append("Accept-Ranges: bytes\r\n")
                    sb.append("Connection: close\r\n\r\n")
                    try { out.write(sb.toString().toByteArray(Charsets.ISO_8859_1)) } catch (e: IOException) { throw ClientClosed(e) }
                    headersSent = true
                    expected = resp.headers["content-length"]?.toLongOrNull() ?: -1L
                    if (headOnly) {
                        out.flush()
                        return
                    }
                    if (resp.code !in 200..299) Log.w(TAG, "forwarding upstream HTTP ${resp.code}")
                }

                val body = resp.body
                if (body != null) {
                    val buf = ByteArray(32 * 1024)
                    var first = !resuming && sent == 0L
                    while (true) {
                        val n = body.read(buf)
                        if (n < 0) break
                        if (first) {
                            first = false
                            Log.w(TAG, "first bytes: ${hex(buf, minOf(n, 16))} (HTTP ${resp.code}, ct=$ct0)")
                        }
                        send(buf, 0, n)
                        sent += n
                        failures = 0
                    }
                }
                if (expected >= 0 && sent < expected && resp.code in 200..299) {
                    throw IOException("connection closed with ${expected - sent} bytes missing")
                }
                try { out.flush() } catch (e: IOException) { throw ClientClosed(e) }
                return
            } catch (e: ClientClosed) {
                throw e
            } catch (e: IOException) {
                failures++
                Log.w(TAG, "upstream failed after $sent bytes (try $failures/6): ${e.message}")
                if (failures >= 6) {
                    if (!headersSent) writeSimple(out, 502, "Bad Gateway")
                    return
                }
                try { Thread.sleep(minOf(3000L, 250L * failures * failures)) } catch (_: InterruptedException) { return }
            } finally {
                resp?.close()
            }
        }
    }

    // ── virtual (piece-wise) files ─────────────────────────────────────────
    /** "bytes=a-b", "bytes=a-" or "bytes=-n"; null = unsatisfiable. No header = whole file. */
    private fun parseRange(h: String?, size: Long): LongArray? {
        if (h.isNullOrBlank()) return longArrayOf(0, size - 1)
        if (!h.startsWith("bytes=") || h.contains(",")) return null
        val spec = h.removePrefix("bytes=")
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val a = spec.substring(0, dash)
        val b = spec.substring(dash + 1)
        return try {
            if (a.isEmpty()) {
                val n = b.toLong()
                if (n <= 0) return null
                longArrayOf(maxOf(0L, size - n), size - 1)
            } else {
                val start = a.toLong()
                if (start >= size) return null
                var end = size - 1
                if (b.isNotEmpty()) {
                    end = b.toLong()
                    if (end < start) return null
                    end = minOf(end, size - 1)
                }
                longArrayOf(start, end)
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    private fun serveFile(file: PieceFile, headOnly: Boolean, range: String?, out: OutputStream) {
        val f = fetcher
        if (f == null) {
            writeSimple(out, 503, "No Fetcher")
            return
        }
        val r = parseRange(range, file.size)
        if (r == null) {
            out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */${file.size}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush()
            return
        }
        val start = r[0]
        val end = r[1]
        val hasRange = !range.isNullOrBlank()

        val sb = StringBuilder()
        sb.append(if (hasRange) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
        sb.append("Content-Type: video/mp4\r\n")
        sb.append("Accept-Ranges: bytes\r\n")
        sb.append("Content-Length: ${end - start + 1}\r\n")
        if (hasRange) sb.append("Content-Range: bytes $start-$end/${file.size}\r\n")
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        if (headOnly) {
            out.flush()
            return
        }

        fun send(b: ByteArray, o: Int, n: Int) {
            try { out.write(b, o, n) } catch (e: IOException) { throw ClientClosed(e) }
        }

        // The CDN (or the phone's DNS / mobile network) drops requests now and then. Because the file is rebuilt
        // from pieces, a failed transfer is simply resumed at the exact byte where it stopped.
        var off = start
        var failures = 0
        var loggedFirst = false
        while (off <= end) {
            val piece = file.piece(off) ?: return
            val last = minOf(piece.last, end)
            var resp: UpstreamResponse? = null
            try {
                val hdrs = HashMap(file.headers)
                hdrs["Range"] = "bytes=${piece.from}-${piece.from + (last - off)}"
                resp = f.open(piece.url, hdrs)
                val whole200 = resp.code == 200 && piece.from == 0L
                if (resp.code != 206 && !whole200) throw IOException("HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("no body")

                val hc = file.head?.invoke(off)
                var left = hc?.left ?: 0L
                val buf = ByteArray(32 * 1024)
                var remaining = last - off + 1
                while (remaining > 0) {
                    val n = body.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                    if (n < 0) throw IOException("connection closed with $remaining bytes missing")
                    if (!loggedFirst) {
                        loggedFirst = true
                        Log.w(TAG, "piece first bytes: ${hex(buf, minOf(n, 16))} (HTTP ${resp.code})")
                    }
                    if (hc != null && left > 0) {
                        val k = minOf(n.toLong(), left).toInt()
                        val dec = hc.cipher.update(buf, 0, k)
                        System.arraycopy(dec, 0, buf, 0, k)
                        left -= k
                    }
                    send(buf, 0, n)
                    remaining -= n
                    off += n
                    failures = 0 // progress made
                }
                try { out.flush() } catch (e: IOException) { throw ClientClosed(e) }
            } catch (e: ClientClosed) {
                throw e
            } catch (e: IOException) {
                failures++
                Log.w(TAG, "piece failed at $off (try $failures/6): ${e.message}")
                if (failures >= 6) throw e
                try { Thread.sleep(minOf(3000L, 250L * failures * failures)) } catch (_: InterruptedException) { throw e }
            } finally {
                resp?.close()
            }
        }
    }
}
