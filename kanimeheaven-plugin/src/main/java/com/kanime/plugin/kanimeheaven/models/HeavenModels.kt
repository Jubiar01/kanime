package com.kanime.plugin.kanimeheaven.models

data class HeavenSearchResult(
    val id: String,
    val title: String,
    val url: String,
    val image: String? = null
)

data class HeavenEpisode(
    val num: Double,
    val id: String,
    val title: String
)

data class HeavenServer(
    val name: String,
    val sourceId: String,
    val type: String = "sub"
)

data class HeavenSubtitle(
    val lang: String,
    val url: String,
    val isDefault: Boolean = false
)

data class HeavenStream(
    val embedUrl: String,
    val streamUrl: String,
    val referer: String? = null,
    val subtitles: List<HeavenSubtitle> = emptyList(),
    val serverName: String = "AnimeHeaven",
    val type: String = "mp4"
)
