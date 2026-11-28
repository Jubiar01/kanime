package com.kanime.plugin.kreanime.models

data class ReanimeSearchResult(
    val animeId: String,
    val title: String,
    val romajiTitle: String? = null,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val coverImage: String? = null,
    val episodesCount: Int? = null,
    val subbedCount: Int? = null,
    val dubbedCount: Int? = null
)

data class ReanimeEpisode(
    val num: Double,
    val id: String,
    val title: String,
    val thumbnail: String? = null
)

data class ReanimeServer(
    val name: String,
    val sourceId: String,
    val type: String = "sub" // "sub" or "dub"
)

data class ReanimeSubtitle(
    val lang: String,
    val url: String,
    val isDefault: Boolean = false
)

data class ReanimeStream(
    val embedUrl: String,
    val streamUrl: String,
    val referer: String? = null,
    val subtitles: List<ReanimeSubtitle> = emptyList(),
    val serverName: String = "ReAnime",
    val type: String = "hls"
)
