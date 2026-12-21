package com.kanime.app.ui.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SecondarySubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

/**
 * Loads, parses, and queries a secondary subtitle track (SRT / WebVTT / ASS) for Dual Subtitles mode.
 * Reuses [SubtitleOffsetHelper] network fetching, charset decoding, and timestamp parsing.
 */
object SecondarySubtitleHelper {

    private val CUE_LINE_REGEX = Regex(
        """^\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}).*$"""
    )
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val ASS_TAG_REGEX = Regex("""\{[^}]*\}""")
    private val ASS_LINE_BREAK_REGEX = Regex("""\\[Nn]""")

    suspend fun loadCues(url: String, referer: String?, offsetMs: Long = 0L, scale: Double = 1.0): List<SecondarySubtitleCue> =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) return@withContext emptyList()
            val raw = SubtitleOffsetHelper.fetchRawSubtitleText(url, referer) ?: return@withContext emptyList()
            val shifted = if (offsetMs != 0L || scale != 1.0) {
                SubtitleOffsetHelper.shiftSubtitleText(raw, offsetMs, scale)
            } else {
                raw
            }
            parseSubtitleCues(shifted)
        }

    internal fun parseSubtitleCues(content: String): List<SecondarySubtitleCue> {
        val clean = SubtitleOffsetHelper.stripBom(content)
        if (clean.isBlank()) return emptyList()
        val format = SubtitleOffsetHelper.detectSubtitleFormat(clean)
        val cues = if (format == SubtitleFormat.ASS) parseAssCues(clean) else parseTimedTextCues(clean)
        return cues.sortedBy { it.startMs }
    }

    private fun parseTimedTextCues(clean: String): List<SecondarySubtitleCue> {
        val result = ArrayList<SecondarySubtitleCue>()
        val lines = clean.lines()
        var i = 0
        while (i < lines.size) {
            val match = CUE_LINE_REGEX.matchEntire(lines[i])
            if (match == null) {
                i++
                continue
            }
            val startMs = SubtitleOffsetHelper.parseTimestampMs(match.groupValues[1])
            val endMs = SubtitleOffsetHelper.parseTimestampMs(match.groupValues[2])
            i++
            val textLines = ArrayList<String>()
            while (i < lines.size && lines[i].isNotBlank()) {
                val cleanedLine = cleanCueText(lines[i])
                if (cleanedLine.isNotEmpty()) textLines.add(cleanedLine)
                i++
            }
            if (textLines.isNotEmpty() && SubtitleCueSanitizer.isVectorDrawing(textLines.joinToString(" "))) {
                continue
            }
            if (startMs != null && endMs != null && endMs > startMs && textLines.isNotEmpty()) {
                result.add(
                    SecondarySubtitleCue(
                        startMs = startMs,
                        endMs = endMs,
                        text = textLines.joinToString("\n")
                    )
                )
            }
        }
        return result
    }

    private fun parseAssCues(clean: String): List<SecondarySubtitleCue> {
        val result = ArrayList<SecondarySubtitleCue>()
        for (line in clean.lines()) {
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val parts = line.substringAfter(':').split(',', limit = 10)
            if (parts.size < 10) continue
            val startMs = SubtitleOffsetHelper.parseAssTimestampMs(parts[1]) ?: continue
            val endMs = SubtitleOffsetHelper.parseAssTimestampMs(parts[2]) ?: continue
            if (endMs <= startMs) continue
            val rawText = parts[9]
            if (rawText.contains("\\p1", ignoreCase = true) || rawText.contains("\\p2", ignoreCase = true)) continue
            if (SubtitleCueSanitizer.isVectorDrawing(rawText)) continue
            val cleaned = cleanCueText(rawText)
            if (cleaned.isNotEmpty()) {
                result.add(SecondarySubtitleCue(startMs = startMs, endMs = endMs, text = cleaned))
            }
        }
        return result
    }

    private fun cleanCueText(raw: String): String {
        return raw
            .replace(ASS_LINE_BREAK_REGEX, "\n")
            .replace(ASS_TAG_REGEX, "")
            .replace(HTML_TAG_REGEX, "")
            .let(SubtitleCueSanitizer::normalizeHardSpaces)
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    /**
     * Returns all active cues at [positionMs] (sorted by startMs input).
     * Uses binary search upper-bound scan so UI ticks stay O(log N).
     */
    internal fun findActiveCueText(cues: List<SecondarySubtitleCue>, positionMs: Long): String? {
        if (cues.isEmpty() || positionMs < 0L) return null
        var low = 0
        var high = cues.lastIndex
        var upperIdx = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= positionMs) {
                upperIdx = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (upperIdx < 0) return null

        val active = ArrayList<String>(2)
        // Scan backward across any overlapping cues while keeping a bounded window for malformed huge spans
        var idx = upperIdx
        var checked = 0
        while (idx >= 0 && checked < 24) {
            val cue = cues[idx]
            if (cue.startMs <= positionMs && positionMs < cue.endMs) {
                active.add(cue.text)
            } else if (positionMs - cue.startMs > 30_000L) {
                break
            }
            idx--
            checked++
        }
        if (active.isEmpty()) return null
        val text = active.asReversed().distinct().joinToString("\n")
        if ('\n' !in text) return text
        val lines = text.lines()
        val hidden = SubtitleCueSanitizer.fragmentLineIndices(lines)
        if (hidden.isEmpty()) return text
        return lines.filterIndexed { index, _ -> index !in hidden }
            .joinToString("\n").takeIf { it.isNotBlank() }
    }
}
