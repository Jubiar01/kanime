package com.kanime.plugin.kanimarevival.crypto

import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object AbyssCrypto {

    data class QualitySource(
        val label: String,
        val resId: Int,
        val size: Long,
        val codec: String,
        val status: Boolean,
        val sub: String,
        /** "parts" layout only: file path appended to [url]; blank for the "sora" (2 MiB chunk) layout. */
        val path: String = "",
        val url: String = "",
        val partSize: Long = 0L,
        /** the source object exactly as the site sent it (diagnostics) */
        val raw: String = ""
    )

    data class AbyssDecryptedMedia(
        val sources: List<QualitySource>,
        val domains: List<String>
    )

    /**
     * Compute MD5 hash and return lowercase 32-character hex string.
     */
    fun md5Hex(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    /**
     * Compute MD5 hash of raw digit bytes matching the web player JS `md5(size)` behavior
     * where numeric size values are hashed by their numeric digit values 0..9 rather than ASCII chars.
     */
    fun md5RawDigits(num: Long): String {
        val s = num.toString()
        val bytes = ByteArray(s.length) { i ->
            (s[i] - '0').toByte()
        }
        val md = MessageDigest.getInstance("MD5")
        val digest = md.digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    /**
     * Decode Base64 string into raw ISO-8859-1 (Latin1) bytes, matching browser atob().
     */
    fun decodeBase64Latin1(base64Str: String): ByteArray {
        val clean = base64Str.trim().replace("\n", "").replace("\r", "")
        return try {
            java.util.Base64.getDecoder().decode(clean)
        } catch (_: Exception) {
            // Android runtime fallback if java.util.Base64 is unavailable on old API levels
            android.util.Base64.decode(clean, android.util.Base64.DEFAULT)
        }
    }

    /**
     * Encode bytes to Base64 without '=' padding.
     */
    fun encodeBase64NoPadding(bytes: ByteArray): String {
        return try {
            java.util.Base64.getEncoder().withoutPadding().encodeToString(bytes)
        } catch (_: Exception) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING).trim()
        }
    }

    /**
     * Decrypt the 'media' string from AbyssCDN 'datas' JSON.
     * Uses AES-CTR with 256-bit key from MD5 hex string and 16-byte counter.
     */
    fun decryptMedia(userId: Long, slug: String, md5Id: Long, rawMediaStr: String): AbyssDecryptedMedia? {
        return try {
            val keyStr = "$userId:$slug:$md5Id"
            val md5HexStr = md5Hex(keyStr)

            val keyBytes = md5HexStr.toByteArray(Charsets.UTF_8) // 32 bytes (AES-256)
            val counterBytes = keyBytes.copyOfRange(0, 16)       // 16 bytes counter

            // Ciphertext bytes from raw character codes (matching c.charCodeAt(0))
            val cipherBytes = ByteArray(rawMediaStr.length) { i ->
                rawMediaStr[i].code.toByte()
            }

            val secretKey = SecretKeySpec(keyBytes, "AES")
            val ivSpec = IvParameterSpec(counterBytes)

            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
            val decryptedBytes = cipher.doFinal(cipherBytes)
            val jsonText = String(decryptedBytes, Charsets.UTF_8)

            val jo = JSONObject(jsonText)
            val mp4Obj = jo.optJSONObject("mp4") ?: jo

            val sourcesArray = mp4Obj.optJSONArray("sources")
            val domainsArray = mp4Obj.optJSONArray("domains")

            val sourcesList = mutableListOf<QualitySource>()
            if (sourcesArray != null) {
                for (i in 0 until sourcesArray.length()) {
                    val s = sourcesArray.getJSONObject(i)
                    fun str(vararg keys: String): String {
                        for (k in keys) {
                            if (s.has(k) && !s.isNull(k)) {
                                val v = s.optString(k, "")
                                if (v.isNotBlank()) return v
                            }
                        }
                        return ""
                    }
                    fun num(vararg keys: String): Long {
                        for (k in keys) {
                            if (s.has(k) && !s.isNull(k)) {
                                val v = s.optLong(k, 0L)
                                if (v > 0L) return v
                            }
                        }
                        return 0L
                    }
                    sourcesList.add(
                        QualitySource(
                            label = s.optString("label", "720p"),
                            resId = s.optInt("res_id", 0),
                            size = s.optLong("size", 0L),
                            codec = s.optString("codec", "h264"),
                            status = s.optBoolean("status", true),
                            sub = s.optString("sub", ""),
                            path = str("path", "file", "name"),
                            url = str("url", "base_url", "baseUrl", "host", "u"),
                            partSize = num("partSize", "part_size", "partsize", "chunkSize", "chunk_size", "part"),
                            raw = s.toString()
                        )
                    )
                }
            }

            val domainsList = mutableListOf<String>()
            if (domainsArray != null) {
                for (i in 0 until domainsArray.length()) {
                    domainsList.add(domainsArray.getString(i))
                }
            }

            AbyssDecryptedMedia(sources = sourcesList, domains = domainsList)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Generates the direct streaming link token for a given quality source:
     * path = "/mp4/$md5Id/$resId/$size?v=$slug"
     * key = md5RawDigits(size) hex bytes
     * encrypt path with AES-CTR
     * return double-base64 encoded token without '='
     */
    fun createStreamToken(md5Id: Long, resId: Int, size: Long, slug: String): String? {
        return try {
            val path = "/mp4/$md5Id/$resId/$size?v=$slug"
            val sizeKeyHex = md5RawDigits(size)
            val keyBytes = sizeKeyHex.toByteArray(Charsets.UTF_8)
            val counterBytes = keyBytes.copyOfRange(0, 16)

            val secretKey = SecretKeySpec(keyBytes, "AES")
            val ivSpec = IvParameterSpec(counterBytes)

            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivSpec)

            val encBytes = cipher.doFinal(path.toByteArray(Charsets.UTF_8))

            // First btoa
            val btoa1 = encodeBase64NoPadding(encBytes)
            // Second btoa
            val btoa2 = encodeBase64NoPadding(btoa1.toByteArray(Charsets.ISO_8859_1))
            btoa2
        } catch (_: Exception) {
            null
        }
    }

    /**
     * The player's AES-256-CTR: key = lowercase hex md5(seed) used as 32 ASCII bytes, counter starts at the
     * first 16 key bytes (big-endian) + offset/16. [offset] positions the keystream (CTR: same op both ways).
     */
    fun ctrCipher(seed: ByteArray, offset: Long): Cipher {
        val md = MessageDigest.getInstance("MD5").digest(seed)
        val sb = StringBuilder()
        for (b in md) sb.append(String.format("%02x", b.toInt() and 0xFF))
        val key = sb.toString().toByteArray(Charsets.UTF_8)

        val ctr = java.math.BigInteger(1, key.copyOfRange(0, 16)).add(java.math.BigInteger.valueOf(offset / 16))
        val raw = ctr.toByteArray()
        val iv = ByteArray(16)
        // right-align into 16 bytes (drop a possible leading sign byte)
        val n = minOf(raw.size, 16)
        System.arraycopy(raw, raw.size - n, iv, 16 - n, n)

        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val skip = (offset % 16).toInt()
        if (skip > 0) cipher.update(ByteArray(skip))
        return cipher
    }

    /** Seed used by the player's md5(number): each digit's VALUE (0..9), not its ASCII character. */
    fun digitSeedBytes(num: Long): ByteArray {
        val s = num.toString()
        return ByteArray(s.length) { i -> (s[i] - '0').toByte() }
    }

    /**
     * Token for one 2 MiB chunk of the "sora" layout:
     * encrypt("/mp4/<md5_id>/<res_id>/<size>/<chunkSize>/<n>") keyed on the size, then base64 (no padding) twice.
     */
    fun soraChunkToken(size: Long, tokenPath: String): String? {
        return try {
            val enc = ctrCipher(digitSeedBytes(size), 0).doFinal(tokenPath.toByteArray(Charsets.UTF_8))
            val b1 = encodeBase64NoPadding(enc)
            encodeBase64NoPadding(b1.toByteArray(Charsets.ISO_8859_1))
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Resolves the direct MP4 streaming URL from an AbyssCDN embed HTML.
     */
    fun extractStreamUrl(embedHtml: String): String? {
        val datasRegex = Regex("""const\s+datas\s*=\s*"([^"]+)"""")
        val match = datasRegex.find(embedHtml) ?: return null
        val b64 = match.groupValues[1]

        val latin1Bytes = decodeBase64Latin1(b64)
        val jsonStr = String(latin1Bytes, Charsets.ISO_8859_1)

        val jo = JSONObject(jsonStr)
        val slug = jo.optString("slug")
        val md5Id = jo.optLong("md5_id", 0L)
        val userId = jo.optLong("user_id", 0L)
        val rawMedia = jo.optString("media")

        if (slug.isBlank() || md5Id == 0L || rawMedia.isBlank()) return null

        val media = decryptMedia(userId, slug, md5Id, rawMedia) ?: return null
        if (media.sources.isEmpty() || media.domains.isEmpty()) return null

        // Select highest active quality (prefer 720p or 1080p, fallback to first)
        val sortedSources = media.sources.filter { it.status }.sortedByDescending { it.resId }
        val selectedSource = sortedSources.firstOrNull() ?: media.sources.first()

        val matchingDomain = media.domains.firstOrNull { it.contains(selectedSource.sub) }
            ?: media.domains.first()

        val token = createStreamToken(md5Id, selectedSource.resId, selectedSource.size, slug) ?: return null

        return "https://$matchingDomain/sora/${selectedSource.size}/$token"
    }
}
