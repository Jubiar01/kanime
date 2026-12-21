package com.kanime.app.data.manga

import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Locale

internal data class Continuation(
    val anime: Int, val mal: Int, val finalEpisode: Int, val manga: Int, val mangaMal: Int,
    val chapter: String, val revision: Int, val type: String = "direct", val volume: String = "",
    val earlier: String = "", val note: String = "", val mangaTitle: String = ""
) {
    val label get() = when (type) {
        "restart" -> "Start again at Chapter $chapter"
        "overlap" -> if (earlier.isEmpty()) "Start at Chapter $chapter · Some material overlaps"
            else "Continue from Chapter $chapter"
        else -> "Continue from Chapter $chapter"
    }
    fun conflicts(item: Manga) = item.derivative || (item.aniList != null && item.aniList != manga) ||
        (item.mal != null && item.mal != mangaMal)
    fun exact(item: Manga) = !conflicts(item) && (item.aniList == manga || item.mal == mangaMal)
    fun slot(index: ChapterCatalog): ChapterSlot? {
        val number = chapter.toBigDecimalOrNull() ?: return null
        val slots = index.slots.filter { it.numeric?.compareTo(number) == 0 }
        if (volume.isBlank()) return slots.singleOrNull()?.takeIf { slot ->
            slot.releases.map { it.volume }.filter { it.isNotBlank() }.distinct().size <= 1
        }
        return slots.mapNotNull { slot ->
            val releases = slot.releases.filter { it.volume == volume }
            if (releases.isEmpty()) null else slot.copy(releases = releases)
        }.singleOrNull()
    }

    // A provider's "next" pointer can skip an unpublished chapter. Only a page
    // the reader actually opened is evidence of progress beyond the boundary.
    fun isAhead(item: Chapter): Boolean {
        if (volume.isNotBlank()) {
            val order = item.volume.toBigDecimalOrNull()?.compareTo(volume.toBigDecimal()) ?: return false
            if (order != 0) return order > 0
        }
        return item.number.toBigDecimalOrNull()?.compareTo(chapter.toBigDecimal()) == 1
    }
}

internal object ContinuationResolver {
    fun eligible(anime: Anime, episodes: List<Episode>, watched: Set<String>): Boolean {
        val regular = episodes.filterNot { it.isSpecial }
        if (anime.status != "Completed" || anime.episodes <= 0 || anime.episodes != regular.size) return false
        val numbers = regular.map { it.episodeNumber }.toSet()
        // Legacy watched keys are integers. A fractional special sharing a key is ambiguous.
        if (episodes.any { it.isSpecial && it.episodeNumber in numbers }) return false
        return (1..anime.episodes).all { it in numbers && "${anime.id}:$it" in watched }
    }

    fun resolve(anime: Anime, records: List<Continuation>): Continuation? {
        if (anime.status != "Completed") return null
        val row = records.singleOrNull { it.anime == anime.anilistId || it.mal == anime.malId } ?: return null
        if (anime.anilistId != null && anime.anilistId != row.anime ||
            anime.malId != null && anime.malId != row.mal || row.finalEpisode != anime.episodes) return null
        return row.takeUnless { it.type == "none" }
    }

    fun parse(json: String): List<Continuation> {
        val rows = JSONArray(json)
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        fun valid(value: String) = Regex("[0-9]{1,8}(\\.[0-9]{1,8})?").matches(value) && value.toBigDecimal().signum() > 0
        return List(rows.length()) { i ->
            val r = rows.getJSONObject(i)
            require(r.getString("numbering") == "season" && r.get("reviewer") is String && r.getString("reviewer").isNotBlank())
            require(listOf("anime","mal","finalEpisode","manga","mangaMal","revision").all { r.get(it) is Int })
            val reviewed = r.getString("reviewDate")
            require(date.format(requireNotNull(date.parse(reviewed))) == reviewed)
            val evidence = r.getJSONArray("evidence")
            require(evidence.length() > 0 && (0 until evidence.length()).all {
                evidence.getString(it).matches(Regex("https://[^/ ]+/.+"))
            })
            val record = Continuation(r.getInt("anime"),r.getInt("mal"),r.getInt("finalEpisode"),
                r.getInt("manga"),r.getInt("mangaMal"),r.optString("chapter"),r.getInt("revision"),
                r.getString("type"),r.optString("volume"),r.optString("earlier"),r.optString("note"),r.optString("mangaTitle"))
            with(record) {
                require(minOf(anime,mal,finalEpisode,manga,mangaMal,revision) > 0)
                require(type in setOf("direct","overlap","restart","none"))
                require(if (type == "none") chapter.isEmpty() else r.get("chapter") is String && valid(chapter))
                require(volume.isEmpty() || type != "none" && valid(volume))
                require(earlier.isEmpty() || type == "overlap" && r.get("earlier") is String &&
                    valid(earlier) && earlier.toBigDecimal() < chapter.toBigDecimal())
            }
            record
        }.also { list ->
            require(list.distinctBy { it.anime }.size == list.size && list.distinctBy { it.mal }.size == list.size)
            val targets = list.map { it.manga to it.mangaMal }.distinct()
            require(targets.distinctBy { it.first }.size == targets.size && targets.distinctBy { it.second }.size == targets.size)
        }
    }
}
