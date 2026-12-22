package com.kanime.app.data.manga

import com.kanime.app.data.plugin.AnimeSourcePlugin
import java.io.IOException

internal const val MANGA_DEX = "kmangadex"
internal const val MANGA_PILL = "kmangapill"
internal const val MANGA_FIRE = "kmangafire"

internal fun String.isEnglishBackup() = this == MANGA_PILL || this == MANGA_FIRE || this in keiLabels

internal fun List<AnimeSourcePlugin>.englishFallback(
    primaryId: String, preferred: String = MANGA_PILL
): AnimeSourcePlugin? {
    if (primaryId != MANGA_DEX || !preferred.isEnglishBackup()) return null
    return firstOrNull { it.id == preferred && it.isMangaPlugin && it.isInstalled && it.isEnabled }
}

internal fun Chapter.sourceLabel(defaultName: String): String = when (sourceId) {
    MANGA_PILL -> "MangaPill"
    MANGA_FIRE -> "MangaFire"
    MANGA_DEX -> "MangaDex"
    else -> keiLabels[sourceId]?.let { "$it · Keiyoushi" } ?: defaultName
}

// Require a shared series ID or a unique exact main title. Never merge spin-offs by substring.
internal fun fallbackMatch(primary: Manga, results: List<Manga>): Manga? {
    if (primary.derivative) return null
    val eligible = results.distinctBy { it.id }.filterNot { item ->
        item.derivative ||
            (item.aniList != null && primary.aniList != null && item.aniList != primary.aniList) ||
            (item.mal != null && primary.mal != null && item.mal != primary.mal)
    }
    val linked = eligible.filter { item ->
        (primary.aniList != null && item.aniList == primary.aniList) ||
            (primary.mal != null && item.mal == primary.mal)
    }
    if (linked.isNotEmpty()) return linked.singleOrNull()
    val names = (primary.aliases + primary.title).map { it.normalized() }.filter { it.isNotEmpty() }.toSet()
    return eligible.singleOrNull {
        it.title.normalized() in names || (it.aniList != null && primary.aniList == null &&
            it.aliases.any { alias -> alias.normalized() in names })
    }
}

internal suspend fun MangaBridge.findEnglishCatalog(primary: Manga, force: Boolean = false): ChapterCatalog? {
    if (primary.derivative) return null
    val queries = (listOf(primary.title) + primary.aliases.filter { it.any { c -> c in 'a'..'z' || c in 'A'..'Z' } })
        .filter { it.isNotBlank() && it.length <= 300 }.distinctBy { it.normalized() }.take(3)
    for (title in queries) {
        val match = fallbackMatch(primary, search(title, force)) ?: continue
        return catalog(match.id, "en", force) { _, _ -> }
    }
    return null
}

internal fun combinedCatalog(primary: ChapterCatalog?, fallback: ChapterCatalog?): ChapterCatalog {
    if (fallback == null) return primary ?: throw IOException("No chapter source available.")
    // Where a series restarts numbering by volume, a volume-less fallback is ambiguous.
    val main = primary?.slots.orEmpty()
    val repeated = main.mapNotNull { it.numeric?.stripTrailingZeros() }
        .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    val extra = fallback.slots.filter { it.numeric != null && it.numeric.stripTrailingZeros() !in repeated }
        .flatMap { it.readable }.filter { it.language == "en" && it.sourceId.isEnglishBackup() }
    return chapterCatalog(main.flatMap { it.releases } + extra, primary?.truncated == true || fallback.truncated)
}

// Called after a provider reports that a listed chapter has no pages, or refreshed images fail.
internal fun ChapterCatalog.alternateFor(chapter: Chapter): Chapter? {
    if (chapter.sourceId != MANGA_DEX || chapter.language != "en") return null
    val slot = slotOf(chapter) ?: return null
    return slot.readable.firstOrNull {
        it.language == chapter.language && it.sourceId.isEnglishBackup() &&
            (chapter.volume.isBlank() || it.volume.isBlank() || it.volume == chapter.volume)
    }
}

internal data class ResolvedChapter(val chapter: Chapter, val pages: ChapterPages)

internal suspend fun resolveChapter(
    primary: Chapter, alternate: Chapter?, load: suspend (Chapter) -> ChapterPages
): ResolvedChapter {
    return try {
        ResolvedChapter(primary, load(primary))
    } catch (e: IOException) {
        if (alternate == null) throw e
        ResolvedChapter(alternate, load(alternate))
    }
}
