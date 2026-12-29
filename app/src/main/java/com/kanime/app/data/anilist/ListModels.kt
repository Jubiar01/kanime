package com.kanime.app.data.anilist

import com.kanime.app.data.model.Anime
import com.kanime.app.data.manga.ReadingSeries
import org.json.JSONArray
import org.json.JSONObject

internal fun JSONObject.str(key: String) = if (isNull(key)) "" else optString(key)
internal fun JSONArray?.objects() = List(this?.length() ?: 0) { this!!.getJSONObject(it) }
internal fun JSONArray?.strings() = List(this?.length() ?: 0) { this!!.getString(it) }

@androidx.annotation.Keep
internal enum class Tracking { Off, Ask, Automatic }

@androidx.annotation.Keep
internal data class Media(
    val id: Int, val manga: Boolean, val mal: Int?, val title: String, val image: String,
    val format: String, val year: Int, val season: String, val count: Int, val release: String,
    val next: Int, val airing: Long, val original: String, val english: String
) {
    val key get() = (if (manga) "m:" else "a:") + id
    fun anime() = Anime(
        id = if (manga) "manga_al_$id" else mal?.let { "mal_$it" } ?: "al_$id",
        title = title, japaneseTitle = original, synopsis = "", score = 0.0, episodes = count,
        duration = "", status = when (release) {
            "FINISHED" -> "Completed"
            "RELEASING" -> "Airing"
            else -> "Upcoming"
        }, season = season, year = year, genres = emptyList(), studio = "", coverUrl = image,
        bannerUrl = image, anilistId = id.takeUnless { manga }, malId = mal.takeUnless { manga },
        englishTitle = english, type = format, nextAiringEpisode = next.takeIf { it > 0 },
        nextAiringAtSec = airing.takeIf { it > 0 }
    )

    companion object {
        fun parse(o: JSONObject): Media {
            val manga = o.getString("type") == "MANGA"
            val name = o.getJSONObject("title")
            val next = o.optJSONObject("nextAiringEpisode")
            return Media(o.getInt("id"), manga, o.optInt("idMal").takeIf { it > 0 },
                name.str("userPreferred").ifBlank { name.str("romaji") },
                o.optJSONObject("coverImage")?.str("large").orEmpty(), o.str("format"),
                o.optJSONObject("startDate")?.optInt("year") ?: 0, o.str("season"),
                o.optInt(if (manga) "chapters" else "episodes"), o.str("status"),
                next?.optInt("episode") ?: 0, next?.optLong("airingAt") ?: 0,
                name.str("native"), name.str("english"))
        }
    }
}

internal data class Target(val local: String, val manga: Boolean, val id: Int?, val mal: Int?, val title: String)
internal fun Anime.target(): Target {
    // Enrichment can attach title-search results to provider-only IDs. Require a manual link for those.
    val directMal = malId?.takeIf { it > 0 && id == "mal_$it" }
    val directList = anilistId?.takeIf { it > 0 && (id == "al_$it" || directMal != null) }
    return Target("anime:$id", false, directList, directMal, title)
}
internal fun ReadingSeries.target() = Target("manga:$primary:${manga.id}", true, manga.aniList, manga.mal, manga.title)

@androidx.annotation.Keep
internal data class Entry(val media: Media, val entryId: Int = 0, val updated: Long = 0,
                          val fields: Map<String, String> = emptyMap()) {
    val progress get() = fields["progress"]?.toIntOrNull() ?: 0
    val status get() = fields["status"].orEmpty()
    val custom get() = fields["customLists"]?.let { JSONArray(it).strings() }.orEmpty()
    val score get() = fields["score"]?.toDoubleOrNull() ?: 0.0
}

@androidx.annotation.Keep
internal data class Pending(val base: Entry, val changes: Map<String, String>, val delete: Boolean = false,
                           val issue: String = "", val automatic: Boolean = false, val scale: String = "") {
    val proposed get() = base.copy(fields = base.fields + changes)
}

@androidx.annotation.Keep
internal data class Account(
    val viewer: Int = 0, val name: String = "", val avatar: String = "", val scale: String = "",
    val animeLists: List<String> = emptyList(), val mangaLists: List<String> = emptyList(),
    val stats: String = "", val entries: Map<String, Entry> = emptyMap(),
    val queue: Map<String, Pending> = emptyMap(), val matches: Map<String, Media> = emptyMap(),
    val modes: Map<String, Tracking> = emptyMap(), val home: Boolean = true,
    val refreshed: Long = 0, val busy: Boolean = false, val expired: Boolean = false,
    val error: String = ""
) {
    fun visible(key: String) = queue[key]?.takeIf { it.issue.isEmpty() }?.proposed ?: entries[key]
    fun match(t: Target): Media? {
        matches[t.local]?.let { return it }
        val id = t.id
        if (id != null) return visible((if (t.manga) "m:" else "a:") + id)?.media
        return t.mal?.let { mal -> entries.values.singleOrNull { it.media.manga == t.manga && it.media.mal == mal }?.media }
    }
    fun mode(m: Media) = modes[m.key] ?: modes[if (m.manga) "manga" else "anime"] ?: Tracking.Automatic
}

// Compare only the fields the user changed. A removed and re-created entry is a different edit target.
internal fun Pending.conflicts(remote: Entry?): Boolean {
    if (delete) return remote != null && (remote.entryId != base.entryId || remote.updated != base.updated || remote.fields != base.fields)
    if (remote == null) return base.entryId != 0
    if (remote.entryId != base.entryId) return true
    if (automatic && (remote.status != base.status || remote.fields["repeat"] != base.fields["repeat"])) return true
    return changes.any { (k, v) -> remote.fields[k] != v && remote.fields[k] != base.fields[k] }
}

internal fun progressEdit(entry: Entry, number: Int, mode: Tracking): Pending? {
    if (mode == Tracking.Off || number <= entry.progress || entry.entryId == 0) return null
    val m = entry.media
    if (m.count > 0 && number > m.count) return null
    val finish = m.count == number && m.release == "FINISHED"
    val ask = mode == Tracking.Ask || number != entry.progress + 1 ||
        entry.status !in setOf("CURRENT", "PLANNING") || finish
    val patch = mutableMapOf("progress" to number.toString())
    if (finish) patch["status"] = "COMPLETED"
    else if (entry.status == "PLANNING") patch["status"] = "CURRENT"
    return Pending(entry, patch, issue = if (ask) "Confirm progress" else "", automatic = true)
}
