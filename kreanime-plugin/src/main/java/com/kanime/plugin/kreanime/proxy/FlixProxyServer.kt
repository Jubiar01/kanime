package com.kanime.plugin.kreanime.proxy

import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors

object FlixProxyServer {

    private const val TAG = "FlixProxyServer"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var isRunning = false

    private val threadPool = Executors.newCachedThreadPool()

    @Synchronized
    fun ensureStarted(): Int {
        val existing = serverSocket
        if (existing != null && !existing.isClosed && isRunning) {
            return existing.localPort
        }

        try {
            val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            isRunning = true
            val assignedPort = ss.localPort

            threadPool.execute {
                acceptLoop(ss)
            }

            Log.i(TAG, "FlixProxyServer started on 127.0.0.1:$assignedPort")
            return assignedPort
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start FlixProxyServer", e)
            return 8888
        }
    }

    fun getProxiedUrl(masterUrl: String, playlistKey: String): String {
        val port = ensureStarted()
        val encUrl = URLEncoder.encode(masterUrl, "UTF-8")
        val encKey = URLEncoder.encode(playlistKey, "UTF-8")
        return "http://127.0.0.1:$port/master.m3u8?url=$encUrl&key=$encKey"
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (isRunning && !ss.isClosed) {
            try {
                val client = ss.accept()
                threadPool.execute {
                    handleClient(client)
                }
            } catch (e: Exception) {
                if (!isRunning || ss.isClosed) break
                Log.w(TAG, "Accept error: ${e.message}")
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 45_000
            val input = client.getInputStream()
            val output = client.getOutputStream()

            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return

            val pathAndQuery = parts[1]
            val qIdx = pathAndQuery.indexOf('?')
            val path = if (qIdx != -1) pathAndQuery.substring(0, qIdx) else pathAndQuery
            val queryStr = if (qIdx != -1) pathAndQuery.substring(qIdx + 1) else ""

            val params = parseQueryParams(queryStr)
            val targetUrl = params["url"] ?: ""
            val key = params["key"] ?: ""

            when (path) {
                "/master.m3u8" -> handleMasterPlaylist(output, targetUrl, key)
                "/child.m3u8" -> handleChildPlaylist(output, targetUrl, key)
                "/key" -> handleKeyBinary(output, targetUrl)
                else -> sendNotFound(output)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Client handle error: ${e.message}")
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun handleMasterPlaylist(output: OutputStream, targetUrl: String, keyB64: String) {
        if (targetUrl.isBlank()) {
            sendNotFound(output)
            return
        }

        try {
            val raw = fetchBytes(targetUrl, referer = "https://flixcloud.cc/")
            val rawText = String(raw, Charsets.UTF_8)
            val decrypted = decryptFlixManifest(rawText, keyB64)

            val port = serverSocket?.localPort ?: 8888
            val rewritten = rewriteMasterManifest(decrypted, targetUrl, keyB64, port)

            val body = rewritten.toByteArray(Charsets.UTF_8)
            sendResponse(output, "application/vnd.apple.mpegurl", body)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling master playlist: ${e.message}", e)
            sendError(output, 502, e.message ?: "Proxy fetch failed")
        }
    }

    private fun handleChildPlaylist(output: OutputStream, targetUrl: String, keyB64: String) {
        if (targetUrl.isBlank()) {
            sendNotFound(output)
            return
        }

        try {
            val raw = fetchBytes(targetUrl, referer = "https://flixcloud.cc/")
            val rawText = String(raw, Charsets.UTF_8)
            val decrypted = decryptFlixManifest(rawText, keyB64)

            val port = serverSocket?.localPort ?: 8888
            val rewritten = rewriteChildManifest(decrypted, targetUrl, port)

            val body = rewritten.toByteArray(Charsets.UTF_8)
            sendResponse(output, "application/vnd.apple.mpegurl", body)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling child playlist: ${e.message}", e)
            sendError(output, 502, e.message ?: "Proxy fetch failed")
        }
    }

    private fun handleKeyBinary(output: OutputStream, targetUrl: String) {
        if (targetUrl.isBlank()) {
            sendNotFound(output)
            return
        }

        try {
            val keyBytes = fetchBytes(targetUrl, referer = "https://flixcloud.cc/")
            sendResponse(output, "application/octet-stream", keyBytes)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling key: ${e.message}", e)
            sendError(output, 502, e.message ?: "Key fetch failed")
        }
    }

    private fun decodeBase64(str: String): ByteArray {
        val clean = str.trim()
        if (clean.isEmpty()) return ByteArray(0)
        return try {
            val androidDecoded: ByteArray? = Base64.decode(clean, Base64.DEFAULT)
            if (androidDecoded != null && androidDecoded.isNotEmpty()) {
                androidDecoded
            } else {
                java.util.Base64.getDecoder().decode(clean)
            }
        } catch (_: Throwable) {
            java.util.Base64.getDecoder().decode(clean)
        }
    }

    internal fun decryptFlixManifest(rawText: String, keyB64: String): String {
        val trimmed = rawText.trim()
        if (trimmed.startsWith("#EXTM3U")) return trimmed
        if (keyB64.isBlank()) return rawText

        try {
            val key = decodeBase64(keyB64)
            val payload = decodeBase64(trimmed)
            val out = ByteArray(payload.size)
            for (i in payload.indices) {
                out[i] = (payload[i].toInt() xor (key[i % key.size].toInt() and 0xFF)).toByte()
            }
            val text = String(out, Charsets.UTF_8).trim()
            if (text.startsWith("#EXTM3U")) {
                return text
            }
        } catch (e: Exception) {
            Log.w(TAG, "Manifest XOR decrypt failed: ${e.message}")
        }
        return rawText
    }

    internal fun rewriteMasterManifest(
        manifest: String,
        baseUrl: String,
        keyB64: String,
        proxyPort: Int
    ): String {
        val sb = StringBuilder()
        for (line in manifest.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                sb.append("\n")
                continue
            }

            if (trimmed.startsWith("#EXT-X-MEDIA") && trimmed.contains("URI=\"")) {
                val rewrittenLine = Regex("""URI="([^"]+)"""").replace(trimmed) { match ->
                    val relUri = match.groupValues[1]
                    val absUri = URI(baseUrl).resolve(relUri).toString()
                    val proxied = "http://127.0.0.1:$proxyPort/child.m3u8?url=" +
                        URLEncoder.encode(absUri, "UTF-8") +
                        "&key=" + URLEncoder.encode(keyB64, "UTF-8")
                    """URI="$proxied""""
                }
                sb.append(rewrittenLine).append("\n")
            } else if (!trimmed.startsWith("#")) {
                // Child playlist URL line
                val absUri = URI(baseUrl).resolve(trimmed).toString()
                val proxied = "http://127.0.0.1:$proxyPort/child.m3u8?url=" +
                    URLEncoder.encode(absUri, "UTF-8") +
                    "&key=" + URLEncoder.encode(keyB64, "UTF-8")
                sb.append(proxied).append("\n")
            } else {
                sb.append(line).append("\n")
            }
        }
        return sb.toString()
    }

    internal fun rewriteChildManifest(
        manifest: String,
        baseUrl: String,
        proxyPort: Int
    ): String {
        val sb = StringBuilder()
        for (line in manifest.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                sb.append("\n")
                continue
            }

            if (trimmed.startsWith("#EXT-X-KEY") && trimmed.contains("URI=\"")) {
                val rewrittenLine = Regex("""URI="([^"]+)"""").replace(trimmed) { match ->
                    val relUri = match.groupValues[1]
                    val absUri = URI(baseUrl).resolve(relUri).toString()
                    val proxiedKey = "http://127.0.0.1:$proxyPort/key?url=" +
                        URLEncoder.encode(absUri, "UTF-8")
                    """URI="$proxiedKey""""
                }
                sb.append(rewrittenLine).append("\n")
            } else if (trimmed.startsWith("#EXT-X-MAP") && trimmed.contains("URI=\"")) {
                val rewrittenLine = Regex("""URI="([^"]+)"""").replace(trimmed) { match ->
                    val relUri = match.groupValues[1]
                    val absUri = URI(baseUrl).resolve(relUri).toString()
                    """URI="$absUri""""
                }
                sb.append(rewrittenLine).append("\n")
            } else if (!trimmed.startsWith("#")) {
                // Segment URL line: resolve to absolute URL so ExoPlayer fetches directly with referer
                val absUri = URI(baseUrl).resolve(trimmed).toString()
                sb.append(absUri).append('\n')
            } else {
                sb.append(line).append('\n')
            }
        }
        return sb.toString()
    }

    private fun fetchBytes(urlStr: String, referer: String? = null): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 45_000
            useCaches = false
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "*/*")
            if (!referer.isNullOrBlank()) {
                setRequestProperty("Referer", referer)
                setRequestProperty("Origin", referer.trimEnd('/'))
            }
        }
        return try {
            if (conn.responseCode !in 200..299) {
                throw Exception("HTTP ${conn.responseCode} from $urlStr")
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (query.isBlank()) return map
        for (pair in query.split("&")) {
            val idx = pair.indexOf('=')
            if (idx != -1) {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }

    private fun readLine(inputStream: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var c = inputStream.read()
        while (c != -1) {
            if (c == '\n'.code) break
            if (c != '\r'.code) baos.write(c)
            c = inputStream.read()
        }
        if (baos.size() == 0 && c == -1) return null
        return baos.toString("UTF-8")
    }

    private fun sendResponse(output: OutputStream, contentType: String, body: ByteArray) {
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.UTF_8))
        output.write(body)
        output.flush()
    }

    private fun sendNotFound(output: OutputStream) {
        val msg = "404 Not Found"
        val header = "HTTP/1.1 404 Not Found\r\n" +
            "Content-Length: ${msg.length}\r\n" +
            "Connection: close\r\n\r\n" + msg
        output.write(header.toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun sendError(output: OutputStream, code: Int, message: String) {
        val header = "HTTP/1.1 $code Error\r\n" +
            "Content-Length: ${message.length}\r\n" +
            "Connection: close\r\n\r\n" + message
        output.write(header.toByteArray(Charsets.UTF_8))
        output.flush()
    }
}
