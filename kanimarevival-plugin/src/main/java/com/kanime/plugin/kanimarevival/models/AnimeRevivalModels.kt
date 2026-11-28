package com.kanime.plugin.kanimarevival.models

data class AnimeRevivalSearchResult(
    val slug: String,
    val title: String,
    val type: String = "tvshows", // "tvshows" or "movies"
    val thumbnail: String? = null,
    val japaneseTitle: String? = null
)

data class AnimeRevivalEpisode(
    val num: Double,
    val id: String,
    val title: String,
    val thumbnail: String? = null
)

data class AnimeRevivalServer(
    val name: String,
    val sourceId: String,
    val type: String = "dub" // "dub" (Tagalog Dubbed) or "sub"
)

data class AnimeRevivalSubtitle(
    val lang: String,
    val url: String,
    val isDefault: Boolean = false
)

data class AnimeRevivalStream(
    val embedUrl: String,
    val streamUrl: String,
    val referer: String? = null,
    val subtitles: List<AnimeRevivalSubtitle> = emptyList(),
    val serverName: String,
    val type: String = "mp4" // "mp4", "hls", "iframe"
)
