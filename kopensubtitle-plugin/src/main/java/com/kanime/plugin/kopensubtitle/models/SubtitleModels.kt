package com.kanime.plugin.kopensubtitle.models

data class OpenSubtitleTrack(
    val lang: String,
    val langCode: String,
    val url: String,
    val isDefault: Boolean = false,
    val releaseTag: String = "",
    val qualityScore: Int = 0
)

data class ImdbMatch(
    val imdbId: String,
    val type: String, // "series" | "movie"
    val name: String,
    val seasonHint: Int = 0
)

data class CinemetaEpisode(
    val season: Int,
    val episode: Int,
    val name: String,
    val releasedDate: String
)
