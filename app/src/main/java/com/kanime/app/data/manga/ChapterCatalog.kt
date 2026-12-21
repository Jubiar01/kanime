package com.kanime.app.data.manga

import java.io.IOException

internal data class ChapterBatch(val items: List<Chapter>, val total: Int, val limit: Int)

internal data class ChapterSlot(val key: String, val number: String, val releases: List<Chapter>) {
    val readable = releases.filter { it.available }
    val languages = readable.map { it.language }.distinct()
    val numeric = chapterNumber(number)
    val label get() = if (number.isBlank()) releases.first().label else "Ch. $number"
}

internal data class ChapterCatalog(
    val slots: List<ChapterSlot>, val counts: Map<String, Int>, val truncated: Boolean
) {
    val readableCount = slots.count { it.readable.isNotEmpty() }
    val latestNumber = slots.lastOrNull { it.numeric != null }?.number
    val languages = counts.keys.sortedWith(compareByDescending<String> { counts[it] }.thenBy { it })

    fun chooseLanguage(preferred: String, saved: String?): String =
        listOfNotNull(saved, preferred, "en").firstOrNull { it in counts }
            ?: languages.firstOrNull() ?: preferred

    private val byRelease by lazy {
        buildMap {
            slots.forEach { slot -> slot.readable.forEach { put(it.sourceId to it.id, slot) } }
        }
    }
    fun slotOf(chapter: Chapter) = byRelease[chapter.sourceId to chapter.id]
    fun release(sourceId: String, chapterId: String, language: String) =
        byRelease[sourceId to chapterId]?.readable?.firstOrNull {
            it.sourceId == sourceId && it.id == chapterId && it.language == language
        }

    // Build the index for the final merged catalog on the loader's dispatcher.
    fun prepareForReading() {
        byRelease
    }

    private var cachedOrder: Pair<String, List<Chapter>>? = null

    @Synchronized
    fun readingOrder(selected: Chapter): List<Chapter> {
        val base = cachedOrder?.takeIf { it.first == selected.language }?.second ?: slots.mapNotNull { slot ->
            slot.readable.firstOrNull { it.language == selected.language }
        }.also { cachedOrder = selected.language to it }
        val slot = slotOf(selected) ?: return base
        if (slot.readable.firstOrNull { it.language == selected.language } == selected) return base
        val position = base.indexOfFirst { it in slot.readable }
        return if (position == -1) base else base.toMutableList().apply { set(position, selected) }
    }
}

private val decimalChapter = Regex("""[0-9]{1,8}(?:\.[0-9]{1,8})?""")
private fun chapterNumber(text: String) = text.takeIf { decimalChapter.matches(it) }?.toBigDecimalOrNull()

internal sealed interface ChapterRow {
    val id: String
    data class Entry(val slot: ChapterSlot) : ChapterRow {
        override val id = "entry-${slot.key}"
    }
    data class Gap(val first: Int, val last: Int) : ChapterRow {
        override val id = "gap-$first"
    }
}

// Do not count missing numbers as uploaded chapters or allocate a placeholder for every gap.
internal fun ChapterCatalog.rows(lastChapter: String, search: String, onlyLanguage: String?): List<ChapterRow> {
    val text = search.trim()
    val number = chapterNumber(text)
    val rows = mutableListOf<ChapterRow>()
    var expected = 1
    fun gapBefore(value: Int) {
        if (onlyLanguage == null && !truncated && value > expected &&
            (text.isEmpty() || text.toIntOrNull()?.let { it in expected until value } == true)) {
            rows.add(ChapterRow.Gap(expected, value - 1))
        }
    }
    for (slot in slots) {
        val numeric = slot.numeric
        if (numeric != null && numeric.toInt() >= expected) {
            val whole = numeric.toInt()
            // A listing for 10.5 alone doesn't establish that chapter 10 exists here.
            gapBefore(if (numeric.stripTrailingZeros().scale() > 0) whole + 1 else whole)
            expected = whole + 1
        }
        if (onlyLanguage != null && onlyLanguage !in slot.languages) continue
        if (text.isNotEmpty() && (if (number != null) slot.numeric?.compareTo(number) != 0
            else slot.releases.none { it.label.contains(text, ignoreCase = true) })) continue
        rows.add(ChapterRow.Entry(slot))
    }
    chapterNumber(lastChapter)?.let { gapBefore(it.toInt() + 1) }
    return rows
}

// Chapter numbers are series-wide for most titles. Separate volume restarts when a language
// has the same chapter number in multiple volumes. Keep unnumbered specials individually.
internal fun chapterCatalog(rows: List<Chapter>, truncated: Boolean = false): ChapterCatalog {
    val slots = rows.distinctBy { it.sourceId to it.id }.groupBy { row ->
        row.number.takeIf { it.isNotBlank() }?.let { chapterNumber(it)?.stripTrailingZeros()?.toPlainString() ?: it }
            ?: "special-${row.id}"
    }.flatMap { (key, editions) ->
        val restart = editions.groupBy { it.language }.values.any { group ->
            group.map { it.volume }.filter { it.isNotBlank() }.distinct().size > 1
        }
        if (restart) editions.groupBy { it.volume }.map { (volume, group) ->
            ChapterSlot("$key-v$volume", group.first().number, group)
        } else listOf(ChapterSlot(key, editions.first().number, editions))
    }.sortedWith(compareBy<ChapterSlot> { it.numeric == null }.thenBy { it.numeric }
        .thenBy { it.releases.first().volume.toIntOrNull() })
    return ChapterCatalog(slots, slots.flatMap { it.languages }.groupingBy { it }.eachCount(), truncated)
}

internal suspend fun loadChapterCatalog(
    onBatch: (Int, Int) -> Unit, fetch: suspend (Int) -> ChapterBatch
): ChapterCatalog {
    val rows = mutableListOf<Chapter>()
    var offset = 0
    var total: Int
    do {
        val batch = fetch(offset)
        if (batch.limit !in 1..10000 || batch.total < 0) throw IOException("Invalid chapter pagination.")
        total = batch.total
        rows.addAll(batch.items)
        // Advance by the server window, even if every release on this page was filtered out.
        offset += batch.limit
        onBatch(minOf(offset, total), total)
    } while (offset < total && offset < 10000)
    return chapterCatalog(rows, truncated = offset < total)
}
