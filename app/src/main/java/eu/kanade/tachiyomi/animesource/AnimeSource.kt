package eu.kanade.tachiyomi.animesource

import eu.kanade.tachiyomi.animesource.model.*

interface AnimeSourceFactory {
    fun createSources(): List<AnimeSource>
}

interface AnimeSource {
    val id: Long
    val name: String
    val lang: String
    fun getFilterList(): AnimeFilterList
    suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage
    suspend fun getEpisodeList(anime: SAnime): List<SEpisode>
    suspend fun getHosterList(episode: SEpisode): List<Hoster> = emptyList()
    suspend fun getVideoList(hoster: Hoster): List<Video> = hoster.videoList.orEmpty()
    suspend fun getVideoList(episode: SEpisode): List<Video>
}

interface AnimeCatalogueSource : AnimeSource
interface UnmeteredSource
