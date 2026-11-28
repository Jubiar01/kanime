package com.kanime.plugin.kopensubtitle

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Result of [SubtitleSync.analyze]. [confidence] is "high", "medium" or "low". */
data class SyncResult(
    val ok: Boolean,
    val offsetMs: Long,
    val scale: Double,
    val confidence: String,
    val reason: String,
    /** Width of the interval the true offset must lie in (smaller = more certain). 0 when unknown. */
    val uncertaintyMs: Long = 0L
)

/**
 * Detects how far a subtitle file is early/late for the exact video the user is watching.
 *
 * Idea: the opening (OP) and ending (ED) songs are long stretches without dialogue. AniSkip tells us
 * where they are in the real video; the subtitle file shows them as long gaps between cues. If a gap
 * must contain the OP, the shift that lines them up is confined to a (usually narrow) interval:
 *
 *     [opEnd - gapEnd, opStart - gapStart]
 *
 * An interval containing 0 means "already in sync". Using both OP and ED also reveals frame-rate drift
 * (25fps vs 23.976fps releases), which a constant offset can never fix.
 */
internal object SubtitleSync {

    private val TIMING = Regex(
        """((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})\s*-->\s*((?:\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3})"""
    )
    private val ASS_DIALOGUE_TIMING = Regex(
        """^Dialogue:\s*[^,]+,\s*(\d+:\d{1,2}:\d{2}\.\d{1,2})\s*,\s*(\d+:\d{1,2}:\d{2}\.\d{1,2})\s*,""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )

    private const val ANCHOR_TOLERANCE_MS = 1_500L   // AniSkip is community-made: allow ±1.5s
    private const val MAX_SHIFT_MS = 60_000L
    private const val MIN_SEGMENT_MS = 30_000L
    private const val DRIFT_MIN_SPAN_MS = 8 * 60_000L
    private val KNOWN_FPS_RATIOS = doubleArrayOf(
        25.0 / 23.976, 23.976 / 25.0,   // PAL <-> NTSC film
        25.0 / 24.0, 24.0 / 25.0        // PAL <-> true 24fps
    )
    private const val OPEN_BOUND_MS = 120_000L

    private data class Cue(val start: Long, val end: Long)
    /** [openStart]/[openEnd]: the gap runs to the start/end of the file (before first / after last cue). */
    private data class Gap(
        val start: Long,
        val end: Long,
        val openStart: Boolean = false,
        val openEnd: Boolean = false
    )
    private data class Fit(val lo: Long, val hi: Long, val gap: Gap) {
        /** One-sided fit (leading/trailing gap): only bounds the shift on one side, never pins it down. */
        val open: Boolean get() = gap.openStart || gap.openEnd
        val width: Long get() = hi - lo
        val mid: Long get() = (lo + hi) / 2
        fun contains(v: Long) = v in lo..hi
        fun nearestToZero(): Long = 0L.coerceIn(lo, hi)
    }

    private val cueCache = ConcurrentHashMap<String, List<Pair<Long, Long>>>()

    internal fun parseTs(raw: String): Long? {
        val parts = raw.trim().replace(',', '.').split(':')
        return try {
            val (h, m, sm) = when (parts.size) {
                3 -> Triple(parts[0].toLong(), parts[1].toLong(), parts[2])
                2 -> Triple(0L, parts[0].toLong(), parts[1])
                else -> return null
            }
            val sp = sm.split('.')
            val s = sp[0].toLong()
            val ms = sp.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
            ((h * 60 + m) * 60 + s) * 1000 + ms
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseAssTs(raw: String): Long? {
        val parts = raw.trim().split(':')
        if (parts.size != 3) return null
        return try {
            val h = parts[0].toLong()
            val m = parts[1].toLong()
            val sp = parts[2].split('.')
            val s = sp[0].toLong()
            val cs = sp.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLong() ?: 0L
            ((h * 60 + m) * 60 + s) * 1000 + cs * 10L
        } catch (_: Exception) {
            null
        }
    }

    private fun loadCues(url: String): List<Cue> {
        cueCache[url]?.let { cached -> return cached.map { Cue(it.first, it.second) } }
        val text = KOpenSubtitle.httpGet(url, mapOf("Accept" to "*/*")).removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()
        val srtVttCues = TIMING.findAll(text).mapNotNull { m ->
            val s = parseTs(m.groupValues[1]) ?: return@mapNotNull null
            val e = parseTs(m.groupValues[2]) ?: return@mapNotNull null
            if (e < s) null else Cue(s, e)
        }.sortedBy { it.start }.toList()
        val cues = if (srtVttCues.isNotEmpty()) {
            srtVttCues
        } else {
            ASS_DIALOGUE_TIMING.findAll(text).mapNotNull { m ->
                val s = parseAssTs(m.groupValues[1]) ?: return@mapNotNull null
                val e = parseAssTs(m.groupValues[2]) ?: return@mapNotNull null
                if (e < s) null else Cue(s, e)
            }.sortedBy { it.start }.toList()
        }
        if (cues.isNotEmpty()) {
            if (cueCache.size > 16) cueCache.clear()
            cueCache[url] = cues.map { it.start to it.end }
        }
        return cues
    }

    private fun gapsOf(cues: List<Cue>, durationMs: Long): List<Gap> {
        val gaps = ArrayList<Gap>()
        // Episodes without a cold open start with the OP: the long quiet stretch BEFORE the first line.
        val first = cues.first()
        if (first.start >= MIN_SEGMENT_MS) gaps += Gap(-OPEN_BOUND_MS, first.start, openStart = true)
        var maxEnd = first.end
        for (i in 1 until cues.size) {
            val c = cues[i]
            if (c.start - maxEnd >= MIN_SEGMENT_MS) gaps += Gap(maxEnd, c.start)
            maxEnd = max(maxEnd, c.end)
        }
        // Ending song after the last line.
        val tailEnd = if (durationMs > 0L) durationMs else maxEnd + 30 * 60_000L
        if (tailEnd - maxEnd >= MIN_SEGMENT_MS) gaps += Gap(maxEnd, tailEnd, openEnd = true)
        return gaps
    }

    private fun fitsFor(gaps: List<Gap>, segStart: Long, segEnd: Long): List<Fit> {
        if (segEnd - segStart < MIN_SEGMENT_MS) return emptyList()
        return gaps.mapNotNull { g ->
            // An open gap only constrains one side: nothing exists before the first / after the last cue.
            val lo = if (g.openEnd) -MAX_SHIFT_MS else segEnd - g.end - ANCHOR_TOLERANCE_MS
            val hi = if (g.openStart) MAX_SHIFT_MS else segStart - g.start + ANCHOR_TOLERANCE_MS
            if (lo > hi) return@mapNotNull null                 // gap too short to hold the segment
            if (hi < -MAX_SHIFT_MS || lo > MAX_SHIFT_MS) null   // would need an unrealistic shift
            else Fit(lo.coerceAtLeast(-MAX_SHIFT_MS), hi.coerceAtMost(MAX_SHIFT_MS), g)
        }
    }

    /**
     * Closed gaps pin the shift down, open ones don't, so closed ones win. Among them the tightest gap wins,
     * with a mild penalty for large shifts (real-world subtitle offsets are usually a few seconds).
     */
    private fun best(fits: List<Fit>): Fit? =
        fits.minWithOrNull(
            compareBy<Fit>(
                { if (it.open) 1 else 0 },
                { it.width + abs(it.nearestToZero()) / 4 }
            )
        )

    private fun round100(v: Long) = (v / 100.0).roundToLong() * 100L

    fun analyze(
        url: String,
        opStartMs: Long, opEndMs: Long,
        edStartMs: Long, edEndMs: Long,
        durationMs: Long = 0L
    ): SyncResult {
        val cues = loadCues(url)
        if (cues.size < 20) return SyncResult(false, 0, 1.0, "low", "Subtitle file could not be read")
        val gaps = gapsOf(cues, durationMs)
        if (gaps.isEmpty()) return SyncResult(false, 0, 1.0, "low", "No intro/outro gap found in subtitles")

        val op = if (opEndMs > opStartMs) best(fitsFor(gaps, opStartMs, opEndMs)) else null
        val ed = if (edEndMs > edStartMs) best(fitsFor(gaps, edStartMs, edEndMs)) else null
        if (op == null && ed == null) {
            return SyncResult(false, 0, 1.0, "low", "Subtitle gaps don't line up with intro/outro")
        }

        // ── Two anchors ────────────────────────────────────────────────
        if (op != null && ed != null) {
            val lo = max(op.lo, ed.lo)
            val hi = min(op.hi, ed.hi)
            if (lo <= hi) {
                val width = hi - lo
                val offset = when {
                    0L in lo..hi && width > 10_000L -> 0L
                    width <= 10_000L -> (lo + hi) / 2
                    else -> 0L.coerceIn(lo, hi)
                }
                val conf = when {
                    width <= 8_000L -> "high"
                    width <= 16_000L -> "medium"
                    else -> "low"
                }
                val usable = conf != "low"
                return SyncResult(usable, round100(offset), 1.0, conf, "Matched intro and outro", width)
            }
            // Offsets disagree → frame-rate drift? (needs two closed, narrow anchors)
            val t1 = opStartMs - op.mid
            val t2 = edStartMs - ed.mid
            if (!op.open && !ed.open && op.width <= 10_000L && ed.width <= 10_000L && t2 - t1 >= DRIFT_MIN_SPAN_MS) {
                val slope = (ed.mid - op.mid).toDouble() / (t2 - t1).toDouble()
                val scale = 1.0 + slope
                if (KNOWN_FPS_RATIOS.any { abs(it - scale) < 0.008 }) {
                    val known = KNOWN_FPS_RATIOS.minByOrNull { abs(it - scale) }!!
                    val offset = op.mid - (known - 1.0) * t1
                    return SyncResult(true, round100(offset.roundToLong()), known, "high", "Frame-rate drift corrected", op.width)
                }
            }
            // Start and end disagree for another reason (different cut): trust the beginning.
            if (op.open) return SyncResult(false, 0, 1.0, "low", "Intro and outro disagree", 0L)
            val off = if (op.width <= 10_000L) op.mid else op.nearestToZero()
            return SyncResult(true, round100(off), 1.0, "medium", "Start synced; end of episode may differ", op.width)
        }

        // ── Single anchor ──────────────────────────────────────────────
        val f = op ?: ed!!
        val label = if (op != null) "intro" else "outro"
        if (f.open) {
            // A one-sided bound cannot tell early from late on its own.
            return SyncResult(false, 0, 1.0, "low", "Not enough data to sync reliably", 0L)
        }
        // If 0 lies inside the interval we cannot prove the file is off, so never touch a possibly-fine file.
        return when {
            f.width <= 8_000L -> SyncResult(true, round100(if (f.contains(0L)) 0L else f.mid), 1.0, "high", "Matched $label", f.width)
            f.width <= 16_000L -> SyncResult(true, round100(if (f.contains(0L)) 0L else f.mid), 1.0, "medium", "Matched $label", f.width)
            f.contains(0L) -> SyncResult(true, 0L, 1.0, "medium", "Looks in sync", f.width)
            else -> SyncResult(false, 0, 1.0, "low", "Not enough data to sync reliably", f.width)
        }
    }
}
