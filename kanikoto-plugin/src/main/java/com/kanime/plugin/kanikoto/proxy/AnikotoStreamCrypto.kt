package com.kanime.plugin.kanikoto.proxy

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class MegaPlayScriptKeys(
    val sourceEncKey: String,
    val sourceEncIv: String,
    val cdnTokenSecret: String? = null
)

/**
 * Shared payload decryption, token signing, JS key extraction, and container-type
 * helpers used across both local and public kanikoto-plugin builds.
 */
object AnikotoStreamCrypto {

    private val CDN_PATH_REGEX = Regex("""/([a-f0-9]{32})/([a-f0-9]{32})/""", RegexOption.IGNORE_CASE)

    private fun unescapeJsString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                val next = raw[i + 1]
                when (next) {
                    '\\', '\'', '"' -> {
                        sb.append(next)
                        i += 2
                        continue
                    }
                    'n' -> { sb.append('\n'); i += 2; continue }
                    'r' -> { sb.append('\r'); i += 2; continue }
                    't' -> { sb.append('\t'); i += 2; continue }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun extractJsAssignedLiteral(script: String, name: String): String? {
        val re = Regex("""$name\s*=\s*(["'])((?:\\.|(?!\1)[^\\\r\n])+)\1""")
        return re.find(script)?.let { unescapeJsString(it.groupValues[2]) }
    }

    private fun extractJsPickDefaultLiteral(script: String, constName: String): String? {
        val re = Regex("""$constName["']?\s*\],?\s*(["'])((?:\\.|(?!\1)[^\\\r\n])+)\1""")
        return re.find(script)?.let { unescapeJsString(it.groupValues[2]) }
    }

    fun decodeBase64Flexible(value: String?): ByteArray? {
        if (value.isNullOrBlank()) return null
        val trimmed = value.trim()
        var normalized = trimmed.replace('-', '+').replace('_', '/')
        val rem = normalized.length % 4
        if (rem != 0) normalized += "=".repeat(4 - rem)
        return try {
            val androidRes: ByteArray? = Base64.decode(normalized, Base64.DEFAULT)
            if (androidRes != null && androidRes.isNotEmpty()) {
                androidRes
            } else {
                java.util.Base64.getDecoder().decode(normalized)
            }
        } catch (_: Throwable) {
            try {
                java.util.Base64.getDecoder().decode(normalized)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun encodeBase64UrlNoPad(bytes: ByteArray): String {
        return try {
            val encoded: String? = Base64.encodeToString(
                bytes,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            encoded?.takeIf { it.isNotEmpty() }
                ?: java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        } catch (_: Throwable) {
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
    }

    fun extractKeysFromScriptText(script: String?): MegaPlayScriptKeys? {
        if (script.isNullOrBlank()) return null
        val key = extractJsAssignedLiteral(script, "SOURCE_ENC_KEY")
            ?: extractJsPickDefaultLiteral(script, "TRUST_AES_KEY")
            ?: return null
        val iv = extractJsAssignedLiteral(script, "SOURCE_ENC_IV")
            ?: extractJsPickDefaultLiteral(script, "TRUST_AES_IV")
            ?: return null
        val secret = extractJsAssignedLiteral(script, "CDN_TOKEN_SECRET")
        return MegaPlayScriptKeys(sourceEncKey = key, sourceEncIv = iv, cdnTokenSecret = secret)
    }

    fun decryptAesCbcString(
        b64Value: String?,
        keyStr: String,
        ivStr: String
    ): String? {
        val encrypted = decodeBase64Flexible(b64Value) ?: return null
        if (encrypted.isEmpty() || encrypted.size % 16 != 0) return null
        return try {
            val keyBytes = ByteArray(32)
            val keySrc = keyStr.toByteArray(Charsets.UTF_8)
            System.arraycopy(keySrc, 0, keyBytes, 0, minOf(keySrc.size, 32))

            val ivBytes = ByteArray(16)
            val ivSrc = ivStr.toByteArray(Charsets.UTF_8)
            System.arraycopy(ivSrc, 0, ivBytes, 0, minOf(ivSrc.size, 16))

            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
            val decrypted = cipher.doFinal(encrypted)
            String(decrypted, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun validateHttpUrl(candidate: String?): String? {
        val raw = candidate?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (!raw.startsWith("https://", ignoreCase = true) && !raw.startsWith("http://", ignoreCase = true)) {
            return null
        }
        return try {
            val uri = java.net.URI(raw)
            if (uri.host.isNullOrBlank()) null else raw
        } catch (_: Exception) {
            null
        }
    }

    fun parseDecryptedSourceUrl(
        decryptedText: String?,
        selectBestSourceFile: (JSONArray?) -> String?
    ): String? {
        if (decryptedText.isNullOrBlank()) return null
        val trimmed = decryptedText.trim()
        validateHttpUrl(trimmed)?.let { return it }
        return try {
            val json = JSONObject(trimmed)
            val rawUrl = json.optString("file").takeIf { it.isNotBlank() }
                ?: json.optString("url").takeIf { it.isNotBlank() }
                ?: json.optJSONObject("sources")?.optString("file")?.takeIf { it.isNotBlank() }
                ?: selectBestSourceFile(json.optJSONArray("sources"))
            validateHttpUrl(rawUrl)
        } catch (_: Exception) {
            null
        }
    }

    fun signMegaPlayUrl(
        value: String,
        signingKey: String?,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): String {
        if (signingKey.isNullOrBlank() || value.contains("token=")) return value
        val match = CDN_PATH_REGEX.find(value) ?: return value
        val pathKey = "${match.groupValues[1].lowercase()}/${match.groupValues[2].lowercase()}"
        val exp = nowEpochSec + 90L
        val payload = "$exp|$pathKey"
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(signingKey.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val sig = encodeBase64UrlNoPad(mac.doFinal(payload.toByteArray(Charsets.UTF_8)))
            val payloadB64 = encodeBase64UrlNoPad(payload.toByteArray(Charsets.UTF_8))
            val sep = if (value.contains("?")) "&" else "?"
            "$value${sep}token=$payloadB64.$sig"
        } catch (_: Exception) {
            value
        }
    }

    fun refreshMegaPlayToken(
        value: String,
        signingKey: String?,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): String {
        if (signingKey.isNullOrBlank() || !CDN_PATH_REGEX.containsMatchIn(value)) return value
        val base = value.substringBefore('?')
        val query = if (value.contains('?')) value.substringAfter('?') else ""
        val kept = query.split('&').filter { it.isNotEmpty() && !it.startsWith("token=") }
        val stripped = if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
        return signMegaPlayUrl(stripped, signingKey, nowEpochSec)
    }

    fun inferStreamType(streamUrl: String): String {
        val cleanPath = streamUrl.substringBefore('?').substringBefore('#').lowercase()
        if (cleanPath.endsWith(".m3u8")) return "hls"
        if (cleanPath.endsWith(".mp4") ||
            cleanPath.endsWith(".m4v") ||
            cleanPath.endsWith(".mkv") ||
            cleanPath.endsWith(".webm")
        ) {
            return "mp4"
        }
        return "hls"
    }
}
