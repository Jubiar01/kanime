package com.kanime.app.ui.player

import android.text.SpannableStringBuilder
import androidx.media3.common.text.Cue

/**
 * Removes ASS "signs & songs" artefacts that ExoPlayer cannot render but happily prints as text:
 *
 *  - vector-drawing cues, e.g. `m -400.01 -193.33 b -398.66 -193.28 ... l -392 -192`
 *    (they arrive without any `\p1` tag when the track is embedded in the container or was
 *    converted from ASS to SRT/VTT, so tag-based detection alone is not enough);
 *  - brace-enclosed overrides and comments, including entire lines.
 *
 * Also filters columns of short, mixed-case fragments across simultaneous cues.
 */
object SubtitleCueSanitizer {

    private val HARD_SPACE_RUN = Regex("""(?:\\h|\u00A0)++""")
    private val ANY_BLOCK_REGEX = Regex("""\{[^}]*\}""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][^>]*>""")
    private val NUMBER_REGEX = Regex("""[-+]?(?:\d+\.?\d*|\.\d+)""")
    private val DRAWING_COMMANDS = setOf("m", "n", "l", "b", "s", "p", "c")
    private const val MIN_DRAWING_TOKENS = 6
    private const val MIN_DRAWING_NUMBERS = 4
    private const val MIN_FRAGMENT_RUN = 5
    private val SHORT_WORD = Regex("""[A-Z][a-z]{3}|[A-Z]{4}|\d{4}|[A-Za-z]+[.!?]+""")

    private val TIMING_LINE_REGEX = Regex(
        """^\s*(?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}\s*-->\s*(?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}.*$"""
    )

    /**
     * True when [text] (after removing `{...}` blocks and markup) is nothing but ASS drawing
     * commands and coordinates: `m 0 0 l 10 10`, `m -2 -2 l 1922 -2 1922 1082`, ...
     */
    fun isVectorDrawing(text: String): Boolean {
        if (text.isBlank()) return false
        val plain = ANY_BLOCK_REGEX.replace(HTML_TAG_REGEX.replace(text, " "), " ")
            .replace("\\N", " ")
            .replace("\\n", " ")
            .replace("\\h", " ")
        val tokens = plain.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (tokens.size < MIN_DRAWING_TOKENS) return false
        var numbers = 0
        var commands = 0
        for (token in tokens) {
            when {
                NUMBER_REGEX.matches(token) -> numbers++
                token.lowercase() in DRAWING_COMMANDS -> commands++
                else -> return false
            }
        }
        return commands >= 1 && numbers >= MIN_DRAWING_NUMBERS
    }

    fun stripStrayBlocks(text: String): String {
        if ('{' !in text) return text
        val builder = StringBuilder(text)
        removeBlocks(builder) { start, end -> builder.delete(start, end) }
        return builder.toString()
    }

    // Walk backwards so deleting a complete block leaves earlier indices and styling intact.
    private inline fun removeBlocks(text: CharSequence, delete: (Int, Int) -> Unit) {
        var cursor = text.length
        var depth = 0
        var blockEnd = 0
        while (cursor > 0) {
            cursor--
            when (text[cursor]) {
                '}' -> {
                    if (depth == 0) blockEnd = cursor + 1
                    depth++
                    continue
                }
                '{' -> {
                    if (depth == 0) continue
                    depth--
                    if (depth > 0) continue
                }
                else -> continue
            }
            var start = cursor
            var end = blockEnd
            while (start > 0 && text[start - 1] in " \t\u00A0") start--
            while (end < text.length && text[end] in " \t\u00A0") end++
            val startsLine = start == 0 || text[start - 1] == '\n'
            val endsLine = end == text.length || text[end] in "\r\n"
            if (startsLine && endsLine) {
                // Remove exactly one line break with a comment-only line.
                if (end < text.length) {
                    if (text[end] == '\r') end++
                    if (text.getOrNull(end) == '\n') end++
                } else if (start > 0) {
                    start--
                    if (text.getOrNull(start - 1) == '\r') start--
                }
            } else if (!startsLine && !endsLine && (start < cursor || end > blockEnd)) {
                // Keep one existing space between words.
                if (start < cursor) start++ else end--
            }
            delete(start, end)
            cursor = start
        }
    }

    // Converted tracks can contain literal ASS \h escapes. Native tracks may already
    // have decoded them to nonbreaking spaces. Drop edge padding without joining words.
    private fun hardSpaceReplacement(text: CharSequence, range: IntRange): String {
        val before = text.getOrNull(range.first - 1)
        val after = text.getOrNull(range.last + 1)
        return if (before == null || after == null || before.isWhitespace() || after.isWhitespace()) {
            ""
        } else {
            "\u00A0"
        }
    }

    internal fun normalizeHardSpaces(text: String): String {
        if ("\\h" !in text && '\u00A0' !in text) return text
        return HARD_SPACE_RUN.replace(text) { hardSpaceReplacement(text, it.range) }
    }

    /**
     * Cleans an SRT / WebVTT file: drops cues that only contain drawing commands and removes
     * stray override blocks from the rest. Returns [content] untouched when nothing changed.
     */
    fun cleanTimedText(content: String): String {
        if (content.isBlank()) return content
        val normalized = SubtitleOffsetHelper.stripBom(content)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val blocks = normalized.split(Regex("""\n{2,}"""))
        var changed = false
        val kept = ArrayList<String>(blocks.size)
        for (block in blocks) {
            val lines = block.split('\n')
            val timingIdx = lines.indexOfFirst { TIMING_LINE_REGEX.matches(it) }
            if (timingIdx < 0) {
                kept.add(block)
                continue
            }
            val textLines = lines.drop(timingIdx + 1)
            val joined = textLines.joinToString("\n")
            if (isVectorDrawing(joined)) {
                changed = true
                continue
            }
            // A translator note may wrap across lines within the same cue.
            val stripped = stripStrayBlocks(joined)
            val visibleLines = if (stripped == joined) textLines else stripped.split('\n')
            val cleanedLines = visibleLines.mapNotNull { line ->
                val cleaned = normalizeHardSpaces(line)
                // An empty line inside a timed cue would terminate it before the next line.
                if (cleaned != line && cleaned.isBlank()) null else cleaned
            }
            if (cleanedLines != textLines) {
                changed = true
                if (cleanedLines.all { it.isBlank() }) continue
            }
            kept.add((lines.take(timingIdx + 1) + cleanedLines).joinToString("\n"))
        }
        return if (changed) kept.joinToString("\n\n").trimEnd() + "\n" else content
    }

    // Some sign effects show up as a column of four-character fragments. Only look at
    // simultaneously visible lines. A single short name or code isn't evidence of an effect.
    internal fun fragmentLineIndices(lines: List<String>): Set<Int> {
        if (lines.size < MIN_FRAGMENT_RUN) return emptySet()
        val hidden = mutableSetOf<Int>()
        var start = 0
        val mixed = mutableSetOf<String>()
        for (i in 0..lines.size) {
            val token = lines.getOrNull(i)?.trim().orEmpty()
            if (token.length == 4 && token.all { it in '!'..'~' }) {
                if (token.any { it.isLowerCase() } &&
                    (token.drop(1).any { it.isUpperCase() } || token.any { it.isDigit() })
                ) {
                    mixed.add(token)
                }
                continue
            }
            val count = i - start
            // Require varied capitalization too, so lists of numbers like a101..a105 survive.
            if (count >= MIN_FRAGMENT_RUN && mixed.size * 2 >= count &&
                mixed.count { it.drop(1).any(Char::isUpperCase) } >= 2
            ) {
                for (index in start until i) {
                    if (!SHORT_WORD.matches(lines[index].trim())) hidden.add(index)
                }
            }
            start = i + 1
            mixed.clear()
        }
        return hidden
    }

    /**
     * Runtime safety net for every subtitle source (side-loaded, embedded, HLS, converted):
     * returns the cues that should actually be drawn, or `null` if [cues] is already clean.
     */
    fun filterCues(cues: List<Cue>): List<Cue>? {
        var changed = false
        val out = ArrayList<Cue>(cues.size)
        for (cue in cues) {
            val text = cue.text
            if (text == null) {
                out.add(cue)
                continue
            }
            val raw = text.toString()
            if (isVectorDrawing(raw)) {
                changed = true
                continue
            }
            var builder: SpannableStringBuilder? = null
            if ('{' in raw) {
                val styled = SpannableStringBuilder(text)
                removeBlocks(styled) { start, end -> styled.delete(start, end) }
                if (styled.length != text.length) builder = styled
            }
            // Edit in reverse so existing styling and cue positioning survive cleanup.
            val visible = builder?.toString() ?: raw
            if ("\\h" in visible || '\u00A0' in visible) {
                for (match in HARD_SPACE_RUN.findAll(visible).toList().asReversed()) {
                    val replacement = hardSpaceReplacement(visible, match.range)
                    if (replacement == match.value) continue
                    if (builder == null) builder = SpannableStringBuilder(text)
                    builder.replace(match.range.first, match.range.last + 1, replacement)
                }
            }
            if (builder == null) {
                out.add(cue)
                continue
            }
            changed = true
            if (builder.isBlank()) continue
            out.add(cue.buildUpon().setText(builder).build())
        }
        return filterFragments(out) ?: if (changed) out else null
    }

    private fun filterFragments(cues: List<Cue>): List<Cue>? {
        if (cues.size < MIN_FRAGMENT_RUN && cues.none { it.text?.contains('\n') == true }) return null

        // Overlap normalization may have already combined several cues into one.
        val lines = cues.map { it.text?.toString()?.split('\n').orEmpty() }
        val hidden = fragmentLineIndices(lines.flatten())
        if (hidden.isEmpty()) return null

        var offset = 0
        return cues.mapIndexedNotNull { index, cue ->
            val first = offset
            val parts = lines[index]
            offset += parts.size
            val text = cue.text ?: return@mapIndexedNotNull cue
            if (parts.indices.none { first + it in hidden }) return@mapIndexedNotNull cue
            if (parts.size == 1) return@mapIndexedNotNull null

            // Delete backwards to retain styling spans and the original line offsets.
            val builder = SpannableStringBuilder(text)
            var end = text.length
            for (line in parts.indices.reversed()) {
                val start = end - parts[line].length
                if (first + line in hidden) {
                    if (end < builder.length) builder.delete(start, end + 1)
                    else builder.delete((start - 1).coerceAtLeast(0), end)
                }
                end = start - 1
            }
            if (builder.isBlank()) null else cue.buildUpon().setText(builder).build()
        }
    }
}
