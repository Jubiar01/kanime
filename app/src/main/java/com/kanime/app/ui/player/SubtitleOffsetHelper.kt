package com.kanime.app.ui.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

enum class SubtitleFormat(val ext: String, val mimeType: String) {
    SRT("srt", MimeTypes.APPLICATION_SUBRIP),
    VTT("vtt", MimeTypes.TEXT_VTT),
    ASS("ass", MimeTypes.TEXT_SSA)
}

data class PreparedSubtitle(
    val uri: Uri,
    val mimeType: String
)

/**
 * Downloads, caches, sanitizes, sniffs format/charset, and time-shifts SRT / WebVTT / ASS
 * subtitle files locally so ExoPlayer renders captions cleanly and applies sync offsets reliably.
 */
object SubtitleOffsetHelper {

    private const val TAG = "SubtitleOffsetHelper"
    private const val MAX_CACHE_ENTRIES = 24
    private val WINDOWS_1252: Charset = Charset.forName("windows-1252")

    private val THIRD_PARTY_SUB_HOSTS = listOf(
        "opensubtitles.org",
        "strem.io",
        "subdl",
        "subtites4you.com"
    )

    private val rawTextCache = ConcurrentHashMap<String, String>()

    // Matches:
    //  SRT: 00:01:23,456 --> 00:01:25,789
    //  VTT: 00:01:23.456 --> 00:01:25.789  OR  01:23.456 --> 01:25.789
    private val CUE_TIMING_REGEX = Regex(
        """((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})(\s*-->\s*)((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})"""
    )

    private val ASS_DIALOGUE_LINE_REGEX = Regex(
        """^(Dialogue:\s*[^,]+,\s*)(\d+:\d{1,2}:\d{2}\.\d{1,2})(\s*,\s*)(\d+:\d{1,2}:\d{2}\.\d{1,2})(\s*,.*)$""",
        RegexOption.IGNORE_CASE
    )
    // Same as CUE_TIMING_REGEX but anchored per line and keeps trailing WebVTT cue settings.
    private val TIMED_CUE_LINE_REGEX = Regex(
        """^\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})(.*)$"""
    )
    // {\an8} / {\a6} in SRT text, or line:/position:/region: in WebVTT cue settings = deliberately placed cue.
    private val POSITIONED_TEXT_REGEX = Regex("""\{\\an?\d""")
    private val VTT_POSITION_SETTING_REGEX = Regex("""\b(?:line|position|region)\s*:""")
    private const val SMALL_OVERLAP_TRIM_MS = 250L

    private val ASS_DRAWING_TAG_REGEX = Regex("""\{[^}]*\\p[1-9][^}]*\}""")
    private val ASS_DRAWING_SPAN_REGEX = Regex("""\{[^}]*\\p[1-9][^}]*\}.*?(?:\{[^}]*\\p0[^}]*\}|$)""")
    private val ASS_OVERRIDE_BLOCK_REGEX = Regex("""\{[^}]*\}""")
    private val ASS_COMMENT_BLOCK_REGEX = Regex("""\{(?!\\)[^}]*\}""")

    internal fun stripBom(text: String): String = text.removePrefix("\uFEFF")

    internal fun parseTimestampMs(raw: String): Long? {
        val normalized = raw.trim().replace(',', '.')
        val parts = normalized.split(':')
        return try {
            val (hours, minutes, secMillis) = when (parts.size) {
                3 -> Triple(parts[0].toLong(), parts[1].toLong(), parts[2])
                2 -> Triple(0L, parts[0].toLong(), parts[1])
                else -> return null
            }
            val secParts = secMillis.split('.')
            val seconds = secParts[0].toLong()
            val millis = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
            ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseAssTimestampMs(raw: String): Long? {
        val parts = raw.trim().split(':')
        if (parts.size != 3) return null
        return try {
            val hours = parts[0].toLong()
            val minutes = parts[1].toLong()
            val secParts = parts[2].split('.')
            val seconds = secParts[0].toLong()
            val centis = secParts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLong() ?: 0L
            ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + (centis * 10L)
        } catch (_: Exception) {
            null
        }
    }

    internal fun formatTimestampMs(ms: Long, useComma: Boolean, includeHours: Boolean): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1000L
        val millis = clamped % 1000L
        val sep = if (useComma) ',' else '.'
        return if (includeHours || hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d%c%03d", hours, minutes, seconds, sep, millis)
        } else {
            String.format(Locale.US, "%02d:%02d%c%03d", minutes, seconds, sep, millis)
        }
    }

    internal fun formatAssTimestampMs(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1000L
        val centis = (clamped % 1000L) / 10L
        return String.format(Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
    }

    internal fun detectSubtitleFormat(content: String, url: String = ""): SubtitleFormat {
        val cleanHead = stripBom(content).trimStart()
        return when {
            cleanHead.startsWith("WEBVTT", ignoreCase = true) -> SubtitleFormat.VTT
            cleanHead.contains("[Script Info]", ignoreCase = true) ||
                cleanHead.contains("[V4+ Styles]", ignoreCase = true) ||
                cleanHead.contains("[V4 Styles]", ignoreCase = true) ||
                ASS_DIALOGUE_LINE_REGEX.containsMatchIn(cleanHead) -> SubtitleFormat.ASS
            CUE_TIMING_REGEX.containsMatchIn(cleanHead) -> {
                val urlPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
                if (urlPath.endsWith(".vtt")) SubtitleFormat.VTT else SubtitleFormat.SRT
            }
            else -> {
                val urlPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
                when {
                    urlPath.endsWith(".vtt") -> SubtitleFormat.VTT
                    urlPath.endsWith(".ass") || urlPath.endsWith(".ssa") -> SubtitleFormat.ASS
                    else -> SubtitleFormat.SRT
                }
            }
        }
    }

    fun inferMimeType(content: String, url: String = ""): String =
        detectSubtitleFormat(content, url).mimeType

    internal fun decodeSubtitleBytes(bytes: ByteArray, contentType: String? = null): String {
        if (bytes.isEmpty()) return ""
        val charset: Charset = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> Charsets.UTF_8
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
            else -> {
                val headerCharset = contentType
                    ?.let { Regex("""charset=([^;\s]+)""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
                    ?.trim('"', '\'')
                    ?.let { name -> runCatching { Charset.forName(name) }.getOrNull() }
                if (headerCharset != null && !headerCharset.name().equals("UTF-8", ignoreCase = true)) {
                    headerCharset
                } else {
                    try {
                        val decoder = Charsets.UTF_8.newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                        return stripBom(decoder.decode(ByteBuffer.wrap(bytes)).toString())
                    } catch (_: Exception) {
                        WINDOWS_1252
                    }
                }
            }
        }
        return stripBom(String(bytes, charset))
    }

    /**
     * Strips ASS vector-drawing cues (`{\p1}m -2 -2 l ...`), bloated >2 KB animation override blocks,
     * and collapses 40ms frame-by-frame motion-tracked duplicates so ExoPlayer renders clean text
     * without drawing coordinate strings or stacking hundreds of identical cues.
     */
    internal fun sanitizeAssText(content: String): String {
        if (content.isBlank()) return content
        val clean = stripBom(content)
        val lines = clean.lines()
        val output = ArrayList<String>(lines.size)

        data class PendingCue(
            val fields: MutableList<String>,
            val startMs: Long,
            var endMs: Long,
            val styleKey: String,
            val cleanText: String,
            var isFrameRun: Boolean
        )

        var pending: PendingCue? = null

        fun flushPending() {
            val p = pending ?: return
            p.fields[1] = formatAssTimestampMs(p.startMs)
            p.fields[2] = formatAssTimestampMs(p.endMs)
            output.add(p.fields.joinToString(","))
            pending = null
        }

        for (rawLine in lines) {
            if (!rawLine.startsWith("Dialogue:", ignoreCase = true)) {
                flushPending()
                output.add(rawLine)
                continue
            }

            val parts = rawLine.split(',', limit = 10)
            if (parts.size < 10) {
                flushPending()
                output.add(rawLine)
                continue
            }

            var dialogueText = parts[9]
            if (ASS_DRAWING_TAG_REGEX.containsMatchIn(dialogueText)) {
                dialogueText = ASS_DRAWING_SPAN_REGEX.replace(dialogueText, "")
            }
            // Drawing cues that lost their \p1 tag (or whose tag sits in a style) are still coordinate soup.
            if (SubtitleCueSanitizer.isVectorDrawing(dialogueText)) {
                continue
            }
            // `{=63}` style comment blocks are invisible in libass but Media3 prints them as text.
            dialogueText = ASS_COMMENT_BLOCK_REGEX.replace(dialogueText, "")
            // Strip oversized inline animation/blur/grain override blocks (> 250 chars) while preserving readable text
            dialogueText = ASS_OVERRIDE_BLOCK_REGEX.replace(dialogueText) { m ->
                if (m.value.length > 250) "" else m.value
            }

            val visibleText = ASS_OVERRIDE_BLOCK_REGEX.replace(dialogueText, "").trim()
            if (visibleText.isEmpty()) {
                continue
            }

            val startMs = parseAssTimestampMs(parts[1])
            val endMs = parseAssTimestampMs(parts[2])
            if (startMs == null || endMs == null) {
                flushPending()
                val updated = parts.toMutableList()
                updated[9] = dialogueText
                output.add(updated.joinToString(","))
                continue
            }

            val styleKey = parts[3].trim()
            val curDuration = (endMs - startMs).coerceAtLeast(0L)
            val prev = pending
            if (prev != null &&
                prev.isFrameRun &&
                prev.styleKey == styleKey &&
                prev.cleanText == visibleText &&
                curDuration <= 250L &&
                startMs in (prev.endMs - 20L)..(prev.endMs + 100L)
            ) {
                prev.endMs = maxOf(prev.endMs, endMs)
                continue
            }

            flushPending()
            val mutableFields = parts.toMutableList()
            mutableFields[9] = dialogueText
            pending = PendingCue(
                fields = mutableFields,
                startMs = startMs,
                endMs = maxOf(endMs, startMs + 10L),
                styleKey = styleKey,
                cleanText = visibleText,
                isFrameRun = curDuration <= 250L
            )
        }
        flushPending()
        return output.joinToString("\n")
    }

    private class NormCue(
        var startMs: Long,
        var endMs: Long,
        val settings: String,
        val text: String,
        val positioned: Boolean
    )

    /**
     * ExoPlayer/Media3 draws every active cue of a plain SRT/WebVTT track at the same default
     * spot, so two cues whose times overlap (very common in OpenSubtitles files, e.g. a short
     * "Mr. Shinpei!" cue starting before the previous sentence has ended) are painted on top of
     * each other and become unreadable.
     *
     * This rewrites the track so no two un-positioned cues are ever active together:
     *  - a tiny overlap (<= [SMALL_OVERLAP_TRIM_MS]) just ends the earlier cue where the next starts
     *  - a real overlap becomes a separate cue for the overlapping span containing both texts
     *    stacked on separate lines (earlier line first)
     * Cues that carry explicit positioning ({\an8}, WebVTT line:/position:) are left untouched.
     * Files without any overlap are returned unchanged.
     */
    fun normalizeOverlappingCues(content: String, format: SubtitleFormat): String {
        if (format == SubtitleFormat.ASS || content.isBlank()) return content
        val clean = stripBom(content).replace("\r\n", "\n").replace('\r', '\n')

        // 1) Split into blank-line separated blocks, parse cue blocks.
        val extraBlocks = ArrayList<String>()
        val positionedCues = ArrayList<NormCue>()
        val flowCues = ArrayList<NormCue>()

        fun handleBlock(block: List<String>) {
            if (block.isEmpty()) return
            val timingIdx = block.indexOfFirst { TIMED_CUE_LINE_REGEX.matches(it) }
            if (timingIdx < 0) {
                extraBlocks.add(block.joinToString("\n"))
                return
            }
            val m = TIMED_CUE_LINE_REGEX.matchEntire(block[timingIdx]) ?: return
            val startMs = parseTimestampMs(m.groupValues[1]) ?: return
            val endMs = parseTimestampMs(m.groupValues[2]) ?: return
            val settings = m.groupValues[3]
            val text = block.drop(timingIdx + 1).joinToString("\n").trim()
            if (text.isEmpty() || endMs <= startMs) return
            val positioned = POSITIONED_TEXT_REGEX.containsMatchIn(text) ||
                (format == SubtitleFormat.VTT && VTT_POSITION_SETTING_REGEX.containsMatchIn(settings))
            val cue = NormCue(startMs, endMs, settings, text, positioned)
            if (positioned) positionedCues.add(cue) else flowCues.add(cue)
        }

        val current = ArrayList<String>()
        for (line in clean.split('\n')) {
            if (line.isBlank()) {
                handleBlock(current.toList())
                current.clear()
            } else {
                current.add(line)
            }
        }
        handleBlock(current.toList())
        if (flowCues.isEmpty()) return content

        // 2) Trim tiny overlaps.
        val sorted = flowCues.sortedBy { it.startMs }
        var trimmed = false
        for (a in sorted.indices) {
            val cueA = sorted[a]
            var b = a + 1
            while (b < sorted.size && sorted[b].startMs < cueA.endMs) {
                val cueB = sorted[b]
                if (cueB.startMs > cueA.startMs &&
                    cueB.endMs >= cueA.endMs &&
                    cueA.endMs - cueB.startMs <= SMALL_OVERLAP_TRIM_MS
                ) {
                    cueA.endMs = cueB.startMs
                    trimmed = true
                    break
                }
                b++
            }
        }

        // 3) Is there still a real overlap?
        var maxEnd = Long.MIN_VALUE
        var hasOverlap = false
        for (cue in sorted) {
            if (cue.startMs < maxEnd) {
                hasOverlap = true
                break
            }
            maxEnd = maxOf(maxEnd, cue.endMs)
        }
        if (!hasOverlap && !trimmed) return content

        // 4) Sweep over time boundaries; each span shows every cue active in it, stacked.
        val boundaries = java.util.TreeSet<Long>()
        sorted.forEach {
            boundaries.add(it.startMs)
            boundaries.add(it.endMs)
        }
        val points = boundaries.toList()
        val active = ArrayList<NormCue>()
        val spans = ArrayList<NormCue>()
        var nextIdx = 0
        for (k in 0 until points.size - 1) {
            val t0 = points[k]
            val t1 = points[k + 1]
            while (nextIdx < sorted.size && sorted[nextIdx].startMs <= t0) {
                active.add(sorted[nextIdx])
                nextIdx++
            }
            active.removeAll { it.endMs <= t0 }
            if (active.isEmpty()) continue
            val text = active.map { it.text }.distinct().joinToString("\n")
            val last = spans.lastOrNull()
            if (last != null && last.endMs == t0 && last.text == text) {
                last.endMs = t1
            } else {
                spans.add(NormCue(t0, t1, "", text, false))
            }
        }

        // 5) Write the track back out in the same format.
        val all = (spans + positionedCues).sortedBy { it.startMs }
        val useComma = format != SubtitleFormat.VTT
        val sb = StringBuilder()
        if (format == SubtitleFormat.VTT) {
            val headerBlocks = if (extraBlocks.any { it.trimStart().startsWith("WEBVTT", ignoreCase = true) }) {
                extraBlocks
            } else {
                listOf("WEBVTT") + extraBlocks
            }
            sb.append(headerBlocks.joinToString("\n\n")).append("\n\n")
        }
        all.forEachIndexed { index, cue ->
            if (format != SubtitleFormat.VTT) sb.append(index + 1).append('\n')
            sb.append(formatTimestampMs(cue.startMs, useComma, includeHours = true))
                .append(" --> ")
                .append(formatTimestampMs(cue.endMs, useComma, includeHours = true))
                .append(cue.settings)
                .append('\n')
                .append(cue.text)
                .append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    /**
     * Shifts every SRT, WebVTT, or ASS cue timing by [offsetMs] and [scale].
     * Positive [offsetMs] delays captions (appear later); negative [offsetMs] advances them (appear earlier).
     */
    fun shiftSubtitleText(content: String, offsetMs: Long, scale: Double = 1.0): String {
        if ((offsetMs == 0L && scale == 1.0) || content.isBlank()) return stripBom(content)
        val clean = stripBom(content)
        if (detectSubtitleFormat(clean) == SubtitleFormat.ASS) {
            return clean.lines().joinToString("\n") { line ->
                val match = ASS_DIALOGUE_LINE_REGEX.matchEntire(line) ?: return@joinToString line
                val startMs = parseAssTimestampMs(match.groupValues[2]) ?: return@joinToString line
                val endMs = parseAssTimestampMs(match.groupValues[4]) ?: return@joinToString line
                val newStart = ((startMs * scale).toLong() + offsetMs).coerceAtLeast(0L)
                val newEnd = ((endMs * scale).toLong() + offsetMs).coerceAtLeast(newStart + 100L)
                match.groupValues[1] +
                    formatAssTimestampMs(newStart) +
                    match.groupValues[3] +
                    formatAssTimestampMs(newEnd) +
                    match.groupValues[5]
            }
        }
        return CUE_TIMING_REGEX.replace(clean) { match ->
            val startRaw = match.groupValues[1]
            val arrow = match.groupValues[2]
            val endRaw = match.groupValues[3]

            val startMs = parseTimestampMs(startRaw) ?: return@replace match.value
            val endMs = parseTimestampMs(endRaw) ?: return@replace match.value

            val useComma = startRaw.contains(',')
            val includeHours = startRaw.count { it == ':' } >= 2 || endRaw.count { it == ':' } >= 2
            // new = old * scale + offset  (scale corrects 25fps <-> 23.976fps drift)
            val newStart = ((startMs * scale).toLong() + offsetMs).coerceAtLeast(0L)
            val newEnd = ((endMs * scale).toLong() + offsetMs).coerceAtLeast(newStart + 100L)

            formatTimestampMs(newStart, useComma, includeHours) +
                arrow +
                formatTimestampMs(newEnd, useComma, includeHours)
        }
    }

    internal fun shouldAttachStreamReferer(url: String): Boolean {
        val host = runCatching { URI(url).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        return THIRD_PARTY_SUB_HOSTS.none { host.contains(it) }
    }

    internal fun fetchRawSubtitleText(url: String, referer: String?): String? =
        downloadSubtitleText(url, referer)

    private fun downloadSubtitleText(url: String, referer: String?): String? {
        rawTextCache[url]?.let { return it }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36"
                )
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Encoding", "gzip")
                if (!referer.isNullOrBlank() && shouldAttachStreamReferer(url)) {
                    setRequestProperty("Referer", referer)
                }
            }
            if (conn.responseCode !in 200..299) return null
            val rawBytes = conn.inputStream.use { it.readBytes() }
            val isGzipped = "gzip".equals(conn.contentEncoding, ignoreCase = true) ||
                (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte())
            val plainBytes = if (isGzipped) {
                GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
            } else {
                rawBytes
            }
            val text = decodeSubtitleBytes(plainBytes, conn.contentType)
            val head = text.trimStart().take(64).lowercase(Locale.ROOT)
            if (text.isBlank() || head.startsWith("<!doctype") || head.startsWith("<html") || head.startsWith("<head")) {
                return null
            }
            if (rawTextCache.size >= MAX_CACHE_ENTRIES) {
                rawTextCache.clear()
            }
            rawTextCache[url] = text
            text
        } catch (e: Exception) {
            Log.w(TAG, "Failed downloading subtitle: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Start time (ms) of every cue in the subtitle file (SRT, WebVTT, or ASS), sorted.
     * Used by "Sync to line": the player matches the line the viewer just heard against these.
     */
    suspend fun loadCueStarts(url: String, referer: String?): List<Long> = withContext(Dispatchers.IO) {
        val raw = downloadSubtitleText(url, referer) ?: return@withContext emptyList()
        if (detectSubtitleFormat(raw, url) == SubtitleFormat.ASS) {
            val cleaned = sanitizeAssText(raw)
            return@withContext cleaned.lines().mapNotNull { line ->
                val m = ASS_DIALOGUE_LINE_REGEX.matchEntire(line) ?: return@mapNotNull null
                parseAssTimestampMs(m.groupValues[2])
            }.sorted()
        }
        CUE_TIMING_REGEX.findAll(SubtitleCueSanitizer.cleanTimedText(raw))
            .mapNotNull { parseTimestampMs(it.groupValues[1]) }
            .sorted()
            .toList()
    }

    /**
     * Downloads, sanitizes, sniffs true format/MIME type, applies optional timing offset/scale,
     * and writes a clean UTF-8 local subtitle file ready for ExoPlayer.
     */
    suspend fun preparePlaybackSubtitle(
        context: Context,
        url: String,
        referer: String?,
        offsetMs: Long = 0L,
        scale: Double = 1.0
    ): PreparedSubtitle? = withContext(Dispatchers.IO) {
        if (url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) {
            return@withContext null
        }
        val raw = downloadSubtitleText(url, referer) ?: return@withContext null
        val format = detectSubtitleFormat(raw, url)
        val processed = if (format == SubtitleFormat.ASS) {
            shiftSubtitleText(sanitizeAssText(raw), offsetMs, scale)
        } else {
            val cleanedRaw = SubtitleCueSanitizer.cleanTimedText(raw)
            shiftSubtitleText(normalizeOverlappingCues(cleanedRaw, format), offsetMs, scale)
        }
        val dir = File(context.cacheDir, "subtitles_shifted").apply { mkdirs() }
        val file = File(dir, "sub_${url.hashCode().toUInt()}_${offsetMs}_${(scale * 10000).toLong()}.${format.ext}")
        try {
            file.writeText(processed, Charsets.UTF_8)
            PreparedSubtitle(Uri.fromFile(file), format.mimeType)
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing prepared subtitle file: ${e.message}")
            null
        }
    }

    suspend fun resolveOffsetSubtitleUri(
        context: Context,
        url: String,
        referer: String?,
        offsetMs: Long,
        scale: Double = 1.0
    ): Uri {
        val urlPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (urlPath.endsWith(".m3u8")) {
            return Uri.parse(url)
        }
        return preparePlaybackSubtitle(context, url, referer, offsetMs, scale)?.uri ?: Uri.parse(url)
    }
}
