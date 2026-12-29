package com.kanime.app.data.manga

import android.content.Context
import com.kanime.app.data.backup.BackupCodec
import com.kanime.app.data.backup.MangaPrefsPayload
import com.kanime.app.data.backup.RestoreMode
import com.kanime.app.data.model.Anime
import com.kanime.app.data.plugin.AnimeSourcePlugin
import org.json.JSONObject
import java.io.IOException
import java.text.Normalizer

internal data class MangaRelation(val aniList: Int, val mal: Int?, val titles: List<String>)
internal data class Manga(
    val id: String, val title: String, val cover: String = "", val status: String = "",
    val aliases: List<String> = emptyList(), val aniList: Int? = null, val mal: Int? = null,
    val lastChapter: String = "", val derivative: Boolean = false
)
internal data class Chapter(
    val id: String, val number: String, val volume: String, val title: String, val group: String,
    val language: String = "en", val available: Boolean = true,
    val sourceId: String = ""
) {
    val label: String get() = listOfNotNull(
        volume.takeIf { it.isNotBlank() }?.let { "Vol. $it" },
        number.takeIf { it.isNotBlank() }?.let { "Ch. $it" },
        title.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifEmpty { "One-shot" }
}

internal data class ReadingProgress(
    val chapterId: String, val label: String, val page: Int, val offset: Int, val descending: Boolean
) {
    fun encode(): String = JSONObject().put("chapter", chapterId).put("label", label)
        .put("page", page).put("offset", offset).put("descending", descending).toString()

    companion object {
        fun decode(value: String?): ReadingProgress? = runCatching {
            val obj = JSONObject(value ?: return null)
            ReadingProgress(obj.getString("chapter"), obj.getString("label"), obj.getInt("page"),
                obj.getInt("offset"), obj.getBoolean("descending"))
                .takeIf { it.chapterId.isNotBlank() && it.page >= 0 && it.offset >= 0 }
        }.getOrNull()
    }
}

internal fun List<AnimeSourcePlugin>.mangaSource(preferred: String?): AnimeSourcePlugin? {
    val ready = filter { it.isMangaPlugin && it.id != KEI_HOST && it.isInstalled && it.isEnabled }
    return ready.firstOrNull { it.id == preferred } ?: ready.firstOrNull()
}

internal class MangaStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("manga", Context.MODE_PRIVATE)
    var source: String?
        get() = prefs.getString("source", null)
        set(value) { prefs.edit().putString("source", value).apply() }
    var language: String
        get() = prefs.getString("language", null) ?: "en"
        set(value) { prefs.edit().putString("language", value).apply() }

    // Empty means off. Existing installations keep the standalone English fallback.
    var englishBackup: String
        get() = prefs.getString("englishBackup", MANGA_PILL) ?: MANGA_PILL
        set(value) { prefs.edit().putString("englishBackup", value).apply() }

    var colorize: Boolean
        get() = prefs.getBoolean("colorize", false)
        set(value) { prefs.edit().putBoolean("colorize", value).apply() }

    var colorModel: ColorModel
        get() = ColorModel.from(prefs.getString("colorModel", null))
        set(value) { prefs.edit().putString("colorModel", value.name).apply() }

    var readingMode: ReadingMode
        get() = ReadingMode.from(prefs.getString("readingMode", null))
        set(value) { prefs.edit().putString("readingMode", value.name).apply() }

    fun pinnedSource(anime: String) = prefs.getString("pinnedSource:$anime", null)
    fun pinSource(anime: String, plugin: String?) {
        prefs.edit().putString("pinnedSource:$anime", plugin).apply()
    }

    fun bookmarks(anime: String) = PageBookmark.decode(prefs.getString("bookmarks:$anime", null))
    fun saveBookmarks(anime: String, marks: List<PageBookmark>) {
        prefs.edit().putString("bookmarks:$anime", PageBookmark.encode(marks)).apply()
    }

    fun match(plugin: String, anime: String) = prefs.getString("match:$plugin:$anime", null)
    fun matchTitle(plugin: String, anime: String) = prefs.getString("matchTitle:$plugin:$anime", null)
    fun select(plugin: String, anime: String, id: String, title: String? = null) {
        prefs.edit().putString("match:$plugin:$anime", id).putString("matchTitle:$plugin:$anime", title).apply()
    }
    fun clearMatch(plugin: String, anime: String) {
        prefs.edit().remove("match:$plugin:$anime").remove("matchTitle:$plugin:$anime").apply()
    }

    fun translation(plugin: String, manga: String, preferred: String) =
        prefs.getString("translation:$plugin:$manga:$preferred", null)

    fun setTranslation(plugin: String, manga: String, preferred: String, code: String) {
        prefs.edit().putString("translation:$plugin:$manga:$preferred", code).apply()
    }

    fun readChapters(series: ReadingSeries): Set<String> =
        prefs.getStringSet("read:${series.key}", emptySet()).orEmpty()

    fun setRead(series: ReadingSeries, slot: String, read: Boolean): Set<String> {
        val old = readChapters(series)
        if ((slot in old) == read) return old
        val updated = if (read) old + slot else old - slot
        prefs.edit().putStringSet("read:${series.key}", updated).apply()
        return updated
    }

    fun progress(plugin: String, manga: String, lang: String) =
        ReadingProgress.decode(prefs.getString("progress:$plugin:$manga:$lang", null))
    fun save(plugin: String, manga: String, lang: String, progress: ReadingProgress) {
        prefs.edit().putString("progress:$plugin:$manga:$lang", progress.encode()).apply()
    }

    fun exportPrefs(): MangaPrefsPayload {
        val all = prefs.all
        fun strings(prefix: String) = all.entries.mapNotNull { (key, value) ->
            if (key.startsWith(prefix) && value is String) key.removePrefix(prefix) to value else null
        }.toMap()
        val globals = buildMap<String, Any> {
            BackupCodec.MANGA_GLOBAL_STRINGS.forEach { key -> (all[key] as? String)?.let { put(key, it) } }
            (all[BackupCodec.MANGA_GLOBAL_COLORIZE] as? Boolean)?.let { put(BackupCodec.MANGA_GLOBAL_COLORIZE, it) }
        }
        return MangaPrefsPayload(
            globals = globals,
            pinnedSources = strings("pinnedSource:"),
            bookmarks = strings("bookmarks:").mapValues { PageBookmark.decode(it.value) },
            matches = strings("match:"),
            matchTitles = strings("matchTitle:"),
            translations = strings("translation:"),
            readChapters = all.entries.filter { it.key.startsWith("read:") }.associate { (key, value) ->
                key.removePrefix("read:") to (value as? Set<*>).orEmpty().filterIsInstance<String>().toSet()
            },
        )
    }

    /** Only touches the backed-up keys; anything else in this file stays as it is. */
    fun applyPrefs(payload: MangaPrefsPayload, mode: RestoreMode) {
        val target = if (mode == RestoreMode.REPLACE) payload
        else BackupCodec.mergeMangaPrefs(exportPrefs(), payload)
        val prefixes = listOf("pinnedSource:", "bookmarks:", "match:", "matchTitle:", "translation:", "read:")
        val globals = BackupCodec.MANGA_GLOBAL_STRINGS + BackupCodec.MANGA_GLOBAL_COLORIZE
        val editor = prefs.edit()
        prefs.all.keys.filter { key -> key in globals || prefixes.any(key::startsWith) }.forEach { editor.remove(it) }
        target.globals.forEach { (key, value) ->
            if (value is Boolean) editor.putBoolean(key, value) else editor.putString(key, value as String)
        }
        target.pinnedSources.forEach { (k, v) -> editor.putString("pinnedSource:$k", v) }
        target.bookmarks.forEach { (k, v) -> editor.putString("bookmarks:$k", PageBookmark.encode(v)) }
        target.matches.forEach { (k, v) -> editor.putString("match:$k", v) }
        target.matchTitles.forEach { (k, v) -> editor.putString("matchTitle:$k", v) }
        target.translations.forEach { (k, v) -> editor.putString("translation:$k", v) }
        target.readChapters.forEach { (k, v) -> editor.putStringSet("read:$k", v) }
        check(editor.commit()) { "Could not save manga preferences" }
    }
}

private val punctuation = Regex("[^\\p{L}\\p{N}]")
internal fun String.normalized() = Normalizer.normalize(this, Normalizer.Form.NFKC)
    .lowercase().replace(punctuation, "")

private val seasonSuffix = Regex(
    "(?i)[\\s:\\-–(]+((the )?final season|\\d+(st|nd|rd|th) season|season \\d+|part \\d+|cour \\d+|II|III|IV)\\)?\\s*$"
)

internal fun String.withoutSeason(): String {
    var result = trim()
    while (true) {
        val next = result.replace(seasonSuffix, "").trim()
        if (next == result || next.isBlank()) return result
        result = next
    }
}

internal fun searchTitles(anime: Anime, relations: List<MangaRelation>): List<String> {
    val own = listOfNotNull(anime.englishTitle, anime.romajiTitle, anime.title).map { it.withoutSeason() }
    val main = own.map { it.substringBefore(':').trim() }.filter { it.length >= 4 }
    return (relations.flatMap { it.titles.take(2) } + own + relations.flatMap { it.titles.drop(2) } +
        listOfNotNull(anime.japaneseTitle) + main).map { it.trim() }
        .filter { it.isNotBlank() && it != "null" && it.length <= 300 }.distinctBy { it.lowercase() }
}

internal fun Manga.matchesRelation(relations: List<MangaRelation>) = !derivative && relations.any { relation ->
    val sameAniList = aniList != null && aniList == relation.aniList
    val sameMal = mal != null && mal == relation.mal
    (sameAniList || sameMal) && (aniList == null || sameAniList) &&
        (mal == null || relation.mal == null || sameMal)
}

internal fun rankManga(candidates: List<Manga>, relations: List<MangaRelation>, titles: List<String>): List<Manga> {
    val keys = titles.map { it.normalized() }.filter { it.isNotEmpty() }.toSet()
    return candidates.distinctBy { it.id }.sortedBy { item ->
        when {
            item.matchesRelation(relations) -> 0
            item.derivative -> 4
            item.title.normalized() in keys -> 1
            item.aliases.any { it.normalized() in keys } -> 2
            else -> 3
        }
    }
}

internal fun exactMatch(candidates: List<Manga>, relations: List<MangaRelation>, titles: List<String>): Manga? {
    val unique = candidates.distinctBy { it.id }.filterNot { it.derivative }
    // A title coincidence must never override a known adaptation ID.
    if (relations.isNotEmpty()) return unique.singleOrNull { it.matchesRelation(relations) }
    val keys = titles.map { it.normalized() }.filter { it.isNotEmpty() }.toSet()
    val only = unique.singleOrNull { item ->
        (item.aliases + item.title).any { it.normalized() in keys }
    }
    return only?.takeIf { it.title.normalized() in keys }
}

internal data class MangaLookup(val candidates: List<Manga>, val selected: Manga?)

internal suspend fun lookupManga(
    sourceId: String, titles: List<String>, relations: List<MangaRelation>,
    search: suspend (String) -> List<Manga>
): MangaLookup {
    val results = linkedMapOf<String, Manga>()
    var failure: IOException? = null
    val keys = titles.map { it.normalized() }.filter { it.isNotEmpty() }.toSet()
    fun Manga.knownAlias() = sourceId in keiLabels && aniList != null && !derivative &&
        aliases.any { it.normalized() in keys }
    for (title in titles.take(8)) {
        try {
            search(title).forEach { results[it.id] = it }
        } catch (e: IOException) {
            // A translated query may fail even when an earlier one returned the right work.
            failure = e
            continue
        }
        if (relations.size == 1 && results.values.any { it.matchesRelation(relations) }) break
        if (relations.isEmpty() && results.values.any { it.knownAlias() }) break
    }
    if (results.isEmpty()) failure?.let { throw it }
    val ranked = rankManga(results.values.toList(), relations, titles)
    val selected = exactMatch(ranked, relations, titles) ?: when {
        relations.isEmpty() -> ranked.filterNot { it.derivative }.singleOrNull {
            it.title.normalized() in keys || it.aliases.any { alias -> alias.normalized() in keys }
        }?.takeIf { it.knownAlias() }
        else -> ranked.filter { it.matchesRelation(relations) }.singleOrNull { it.title.normalized() in keys }
            ?: exactMatch(
                ranked.filter { it.aniList == null && it.mal == null }, emptyList(),
                relations.flatMap { it.titles } + titles
            )
    }
    return MangaLookup(ranked, selected)
}
