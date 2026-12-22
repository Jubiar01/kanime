@file:Suppress("PropertyName", "unused")

package eu.kanade.tachiyomi.animesource.model

import android.net.Uri
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers

// Binary interfaces used by Android-installed Aniyomi sources.
enum class AnimeUpdateStrategy { ALWAYS_UPDATE, ONLY_FETCH_ONCE }
enum class FetchType { Seasons, Episodes }

interface SAnime : java.io.Serializable {
    var url: String
    var title: String
    var author: String?
    var artist: String?
    var description: String?
    var genre: String?
    var thumbnail_url: String?
    var background_url: String?
    var status: Int
    var initialized: Boolean
    var update_strategy: AnimeUpdateStrategy
    var fetch_type: FetchType
    var season_number: Double
    var memo: JsonObject

    companion object {
        fun create(): SAnime = Record()
    }

    private class Record : SAnime {
        override var url: String = ""
        override var title: String = ""
        override var author: String? = null
        override var artist: String? = null
        override var description: String? = null
        override var genre: String? = null
        override var thumbnail_url: String? = null
        override var background_url: String? = null
        override var status: Int = 0
        override var initialized: Boolean = false
        override var update_strategy: AnimeUpdateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE
        override var fetch_type: FetchType = FetchType.Episodes
        override var season_number: Double = -1.0
        override var memo: JsonObject = JsonObject(emptyMap())
    }
}

interface SEpisode : java.io.Serializable {
    var url: String
    var name: String
    var date_upload: Long
    var episode_number: Float
    var scanlator: String?
    var summary: String?
    var preview_url: String?
    var fillermark: Boolean
    var memo: JsonObject

    companion object {
        fun create(): SEpisode = Record()
    }

    private class Record : SEpisode {
        override var url: String = ""
        override var name: String = ""
        override var date_upload: Long = 0
        override var episode_number: Float = -1f
        override var scanlator: String? = null
        override var summary: String? = null
        override var preview_url: String? = null
        override var fillermark: Boolean = false
        override var memo: JsonObject = JsonObject(emptyMap())
    }
}

data class AnimesPage(val animes: List<SAnime>, val hasNextPage: Boolean)
data class Track(val url: String, val lang: String)
enum class ChapterType { Opening, Ending, Recap, MixedOp, Other }
data class TimeStamp(val start: Double, val end: Double, val name: String, val type: ChapterType = ChapterType.Other)

open class Hoster(
    val hosterUrl: String = "",
    val hosterName: String = "",
    val videoList: List<Video>? = null,
    val internalData: String = "",
    val lazy: Boolean = false,
    val memo: JsonObject = JsonObject(emptyMap())
) {
    // Older releases predate the memo argument.
    @Deprecated("Binary compatibility", level = DeprecationLevel.HIDDEN)
    constructor(
        hosterUrl: String = "",
        hosterName: String = "",
        videoList: List<Video>? = null,
        internalData: String = "",
        lazy: Boolean = false
    ) : this(hosterUrl, hosterName, videoList, internalData, lazy, JsonObject(emptyMap()))

    companion object {
        const val NO_HOSTER_LIST = "no_hoster_list"
        fun List<Video>.toHosterList() = listOf(Hoster(hosterName = NO_HOSTER_LIST, videoList = this))
    }
}

data class Video(
    var videoUrl: String = "",
    val videoTitle: String = "",
    val resolution: Int? = null,
    val bitrate: Int? = null,
    val headers: Headers? = null,
    val preferred: Boolean = false,
    val subtitleTracks: List<Track> = emptyList(),
    val audioTracks: List<Track> = emptyList(),
    val timestamps: List<TimeStamp> = emptyList(),
    val mpvArgs: List<Pair<String, String>> = emptyList(),
    val ffmpegStreamArgs: List<Pair<String, String>> = emptyList(),
    val ffmpegVideoArgs: List<Pair<String, String>> = emptyList(),
    val internalData: String = "",
    val initialized: Boolean = false,
    val memo: JsonObject = JsonObject(emptyMap())
) {
    // Older releases predate the memo argument.
    @Deprecated("Binary compatibility", level = DeprecationLevel.HIDDEN)
    constructor(
        videoUrl: String = "",
        videoTitle: String = "",
        resolution: Int? = null,
        bitrate: Int? = null,
        headers: Headers? = null,
        preferred: Boolean = false,
        subtitleTracks: List<Track> = emptyList(),
        audioTracks: List<Track> = emptyList(),
        timestamps: List<TimeStamp> = emptyList(),
        mpvArgs: List<Pair<String, String>> = emptyList(),
        ffmpegStreamArgs: List<Pair<String, String>> = emptyList(),
        ffmpegVideoArgs: List<Pair<String, String>> = emptyList(),
        internalData: String = "",
        initialized: Boolean = false
    ) : this(videoUrl, videoTitle, resolution, bitrate, headers, preferred, subtitleTracks, audioTracks, timestamps, mpvArgs, ffmpegStreamArgs, ffmpegVideoArgs, internalData, initialized, JsonObject(emptyMap()))

    var url: String = ""
        private set
    val quality get() = videoTitle

    // v16 APKs link to both copy and copy$default without the later memo parameter.
    @Deprecated("Binary compatibility", level = DeprecationLevel.HIDDEN)
    fun copy(
        videoUrl: String = this.videoUrl,
        videoTitle: String = this.videoTitle,
        resolution: Int? = this.resolution,
        bitrate: Int? = this.bitrate,
        headers: Headers? = this.headers,
        preferred: Boolean = this.preferred,
        subtitleTracks: List<Track> = this.subtitleTracks,
        audioTracks: List<Track> = this.audioTracks,
        timestamps: List<TimeStamp> = this.timestamps,
        mpvArgs: List<Pair<String, String>> = this.mpvArgs,
        ffmpegStreamArgs: List<Pair<String, String>> = this.ffmpegStreamArgs,
        ffmpegVideoArgs: List<Pair<String, String>> = this.ffmpegVideoArgs,
        internalData: String = this.internalData,
        initialized: Boolean = this.initialized
    ): Video = Video(videoUrl, videoTitle, resolution, bitrate, headers, preferred, subtitleTracks,
        audioTracks, timestamps, mpvArgs, ffmpegStreamArgs, ffmpegVideoArgs, internalData, initialized, memo)
        .also { it.url = url }

    constructor(url: String, quality: String, videoUrl: String?, headers: Headers? = null,
                subtitleTracks: List<Track> = emptyList(), audioTracks: List<Track> = emptyList()) :
        this(videoUrl = videoUrl.orEmpty(), videoTitle = quality, headers = headers,
            subtitleTracks = subtitleTracks, audioTracks = audioTracks) {
        this.url = url
    }

    @Suppress("UNUSED_PARAMETER")
    constructor(url: String, quality: String, videoUrl: String?, uri: Uri? = null, headers: Headers? = null) :
        this(url, quality, videoUrl, headers)
}

open class AnimeFilter<T>(val name: String, var state: T) {
    open class Header(name: String) : AnimeFilter<Any>(name, 0)
    open class Separator(name: String = "") : AnimeFilter<Any>(name, 0)
    abstract class Select<T>(name: String, val values: Array<T>, state: Int = 0) : AnimeFilter<Int>(name, state)
    abstract class Text(name: String, state: String = "") : AnimeFilter<String>(name, state)
    abstract class CheckBox(name: String, state: Boolean = false) : AnimeFilter<Boolean>(name, state)
    abstract class Group<T>(name: String, state: List<T>) : AnimeFilter<List<T>>(name, state)
    abstract class TriState(name: String, state: Int = 0) : AnimeFilter<Int>(name, state) {
        fun isIgnored() = state == 0
        fun isIncluded() = state == 1
        fun isExcluded() = state == 2
    }
    abstract class Sort(name: String, val values: Array<String>, state: Selection? = null) :
        AnimeFilter<Sort.Selection?>(name, state) {
        data class Selection(val index: Int, val ascending: Boolean)
    }
}

data class AnimeFilterList(val list: List<AnimeFilter<*>>) : List<AnimeFilter<*>> by list {
    constructor(vararg filters: AnimeFilter<*>) : this(filters.asList())
}
