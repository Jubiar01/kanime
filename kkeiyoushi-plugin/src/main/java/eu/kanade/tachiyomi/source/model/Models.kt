// Adapted by KAnime from Keiyoushi extensions-source/stub (Apache-2.0).
// See assets/keiyoushi-NOTICE.txt. Host implementations replace the original stubs.
package eu.kanade.tachiyomi.source.model

import android.net.Uri
import kotlinx.serialization.json.JsonObject

@Suppress("Unused")
class Page(
    val index: Int,
    val url: String = "",
    var imageUrl: String? = null,
    var uri: Uri? = null,
)

@Suppress("Unused")
class MangasPage(val mangas: List<SManga>, val hasNextPage: Boolean)

@Suppress("Unused")
enum class UpdateStrategy {
    ALWAYS_UPDATE,
    ONLY_FETCH_ONCE,
}

@Suppress("UNUSED", "PropertyName")
interface SManga {

    var url: String

    var title: String

    var thumbnail_url: String?

    var banner: String?

    var artist: String?

    var author: String?

    var status: Int

    var contentRating: ContentRating?

    var description: String?

    @Deprecated("Provide SManga.genres instead")
    var genre: String?

    var genres: List<String>

    var trackers: Map<Tracker, String>

    var readingMode: ReadingMode?

    var update_strategy: UpdateStrategy

    var memo: JsonObject

    var initialized: Boolean

    // Current Keiyoushi APKs reference these nested types even on the 1.6 update API.
    enum class ContentRating { Everyone, Teen, Mature, Adults }
    enum class ReadingMode { RightToLeft, LeftToRight, LongStrip }
    enum class Tracker {
        AniList, Bangumi, Comick, Hikka, Kitsu, MangaBaka, MangaUpdates, MyAnimeList,
        Shikimori, AnimePlanet, NovelUpdates,
    }

    companion object {
        const val UNKNOWN = 0
        const val ONGOING = 1
        const val COMPLETED = 2
        const val LICENSED = 3
        const val PUBLISHING_FINISHED = 4
        const val CANCELLED = 5
        const val ON_HIATUS = 6

        fun create(): SManga = SMangaRecord()
    }
}

private class SMangaRecord : SManga {
    override var url: String = ""
    override var title: String = ""
    override var thumbnail_url: String? = null
    override var banner: String? = null
    override var artist: String? = null
    override var author: String? = null
    override var status: Int = 0
    override var contentRating: SManga.ContentRating? = null
    override var description: String? = null
    override var genre: String? = null
    override var genres: List<String> = emptyList()
    override var trackers: Map<SManga.Tracker, String> = emptyMap()
    override var readingMode: SManga.ReadingMode? = null
    override var update_strategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE
    override var memo: JsonObject = JsonObject(emptyMap())
    override var initialized: Boolean = false
}

@Suppress("UNUSED", "PropertyName")
interface SChapter {

    var url: String

    var name: String

    var thumbnail: Thumbnail?

    var chapter_number: Float

    @Deprecated("Provide SChapter.scanlators instead")
    var scanlator: String?

    var scanlators: List<String>

    var date_upload: Long

    var memo: JsonObject

    class Thumbnail(
        val url: String,
        val aspectRatio: Double = 1.0,
    )

    companion object {
        fun create(): SChapter = SChapterRecord()
    }
}

private class SChapterRecord : SChapter {
    override var url: String = ""
    override var name: String = ""
    override var thumbnail: SChapter.Thumbnail? = null
    override var chapter_number: Float = -1f
    override var scanlator: String? = null
    override var scanlators: List<String> = emptyList()
    override var date_upload: Long = 0L
    override var memo: JsonObject = JsonObject(emptyMap())
}

@Suppress("Unused")
class SMangaUpdate(
    val manga: suspend () -> SManga,
    val chapters: suspend () -> List<SChapter>,
    
    val related: (suspend () -> List<SManga>)? = null,
) {
    constructor(
        manga: SManga,
        chapters: List<SChapter>,
        related: List<SManga>? = null,
    ) : this({ manga }, { chapters }, related?.let { list -> suspend { list } })

    constructor(
        manga: SManga,
        chapters: suspend () -> List<SChapter>,
        related: (suspend () -> List<SManga>)? = null,
    ) : this({ manga }, chapters, related)

    constructor(manga: SManga, chapters: List<SChapter>) : this({ manga }, { chapters })
}
