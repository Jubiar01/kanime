package com.kanime.app.data.manga

import com.kanime.app.data.plugin.AnimeSourcePlugin
import org.json.JSONArray
import org.json.JSONObject

internal enum class ReadingMode(val label: String) {
    SCROLL("Vertical scroll"), LEFT_TO_RIGHT("Left to right"), RIGHT_TO_LEFT("Right to left");

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: SCROLL
    }
}

internal data class SourceSelection(
    val primary: AnimeSourcePlugin,
    val backup: AnimeSourcePlugin?,
    val pinned: Boolean
)

internal fun List<AnimeSourcePlugin>.seriesSource(
    defaultId: String?, selectedId: String?, backupId: String = MANGA_PILL
): SourceSelection? {
    val pinned = firstOrNull { it.id == selectedId && it.id != KEI_HOST && it.isMangaPlugin && it.isEnabled && it.isInstalled }
    val primary = pinned ?: mangaSource(defaultId) ?: return null
    return SourceSelection(primary, if (pinned == null) englishFallback(primary.id, backupId) else null, pinned != null)
}

internal data class PageBookmark(
    val sourceId: String, val chapterId: String, val language: String, val page: Int, val label: String
) {
    fun matches(chapter: Chapter) = chapter.sourceId == sourceId && chapter.id == chapterId &&
        chapter.language == language

    fun resolve(catalog: ChapterCatalog): Chapter? =
        catalog.release(sourceId, chapterId, language)

    companion object {
        fun at(chapter: Chapter, page: Int) =
            PageBookmark(chapter.sourceId, chapter.id, chapter.language, page, chapter.label)

        fun encode(items: List<PageBookmark>): String {
            val array = JSONArray()
            for (item in items) {
                array.put(JSONObject().put("source", item.sourceId).put("chapter", item.chapterId)
                    .put("language", item.language).put("page", item.page).put("label", item.label))
            }
            return array.toString()
        }

        fun decode(value: String?): List<PageBookmark> {
            val array = runCatching { JSONArray(value ?: return emptyList()) }.getOrNull() ?: return emptyList()
            return (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                PageBookmark(obj.optString("source"), obj.optString("chapter"), obj.optString("language"),
                    obj.optInt("page", -1), obj.optString("label")).takeIf {
                    it.sourceId.isNotBlank() && it.chapterId.isNotBlank() && it.language.isNotBlank() && it.page >= 0
                }
            }
        }
    }
}

internal fun List<PageBookmark>.toggle(mark: PageBookmark): List<PageBookmark> {
    val remaining = filterNot { it.sourceId == mark.sourceId && it.chapterId == mark.chapterId &&
        it.language == mark.language && it.page == mark.page }
    return if (remaining.size == size) listOf(mark) + this else remaining
}
