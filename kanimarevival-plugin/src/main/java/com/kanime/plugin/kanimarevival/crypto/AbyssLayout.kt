package com.kanime.plugin.kanimarevival.crypto

import com.kanime.plugin.kanimarevival.proxy.HeadCipher
import com.kanime.plugin.kanimarevival.proxy.Piece
import com.kanime.plugin.kanimarevival.proxy.PieceFile

/**
 * Where every byte of an Abyss video lives. Abyss never serves one plain MP4: its web player rebuilds the
 * file from pieces in a service worker. Two layouts exist (both handled here):
 *
 *  - "sora" (source has no `path`): 2 MiB chunks in clear. Chunk n is
 *      https://<host>/sora/<size>/<token>, token = encrypted "/mp4/<md5_id>/<res_id>/<size>/2097152/<n>".
 *    (v1.0.1-1.0.3 requested a single token without the chunk size / chunk number -> HTTP 404.)
 *  - "parts" (source has `path` + `url`): part 0 is <url>/<path>, part n is that URL + n; only the first
 *    64 KiB are AES-CTR encrypted, keyed on the file name.
 */
object AbyssLayout {

    const val SORA_CHUNK = 2L * 1024 * 1024
    private const val ENCRYPTED_HEAD = 64L * 1024

    fun candidates(
        src: AbyssCrypto.QualitySource,
        domains: List<String>,
        md5Id: Long,
        headers: Map<String, String>
    ): List<PieceFile> {
        if (src.size <= 0L) return emptyList()
        val sora = soraHosts(src, domains).map { soraFile(it, src, md5Id, headers) }
        return if (src.path.isBlank()) {
            sora
        } else {
            // "parts" first; if its fields are unusable or the CDN doesn't answer, the same source is also tried
            // through the chunked "sora" endpoint (needs only the domains list).
            listOfNotNull(partsFile(src, headers)) + sora
        }
    }

    /** Domains whose name contains the source's `sub` (last match first), else the first domain. */
    private fun soraHosts(src: AbyssCrypto.QualitySource, domains: List<String>): List<String> {
        if (domains.isEmpty()) return emptyList()
        val matching = if (src.sub.isNotBlank()) domains.filter { it.contains(src.sub) }.reversed() else emptyList()
        return if (matching.isNotEmpty()) matching.distinct() else listOf(domains.first())
    }

    private fun soraFile(host: String, src: AbyssCrypto.QualitySource, md5Id: Long, headers: Map<String, String>): PieceFile {
        val size = src.size
        val base = "/mp4/$md5Id/${src.resId}/$size/$SORA_CHUNK"
        return PieceFile(
            size = size,
            headers = headers,
            piece = fun(off: Long): Piece? {
                val n = off / SORA_CHUNK
                val from = off - n * SORA_CHUNK
                val last = minOf(size, (n + 1) * SORA_CHUNK) - 1
                val token = AbyssCrypto.soraChunkToken(size, "$base/$n") ?: return null
                return Piece("https://$host/sora/$size/$token", from, last)
            }
        )
    }

    private fun partsFile(src: AbyssCrypto.QualitySource, headers: Map<String, String>): PieceFile? {
        val part = src.partSize
        if (part <= 0L || src.url.isBlank()) return null
        val full = src.url.trimEnd('/') + "/" + src.path
        val fileName = full.substringBefore('?').substringAfterLast('/')
        val size = src.size
        return PieceFile(
            size = size,
            headers = headers,
            piece = fun(off: Long): Piece? {
                val n = off / part
                val from = off - n * part
                val last = minOf(size, (n + 1) * part) - 1
                return Piece(if (n > 0) full + n else full, from, last)
            },
            head = fun(off: Long): HeadCipher? {
                if (off >= ENCRYPTED_HEAD) return null
                return HeadCipher(AbyssCrypto.ctrCipher(fileName.toByteArray(Charsets.UTF_8), off), ENCRYPTED_HEAD - off)
            }
        )
    }
}
