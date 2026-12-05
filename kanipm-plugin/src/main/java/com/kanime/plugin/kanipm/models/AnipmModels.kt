package com.kanime.plugin.kanipm.models

data class AnipmSearchResult(
    val id: String,
    val source: String,
    val slug: String,
    val title: String,
    val nativeTitle: String? = null,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val episodeCount: Int = 0,
    val subCount: Int = 0,
    val dubCount: Int = 0,
    val type: String? = null,
    val year: Int? = null,
    val providerTitles: List<String> = emptyList()
) {
    /** Compound identifier passed between findSlug/search and getEpisodes. */
    val compoundSlug: String
        get() = "$source|$id|${anilistId ?: 0}"

    val hasAnyEpisodes: Boolean
        get() = episodeCount > 0 || subCount > 0 || dubCount > 0
}

data class AnipmEpisode(
    val num: Double,
    val id: String,
    val title: String
)

data class AnipmServer(
    val name: String,
    val sourceId: String,
    val type: String = "sub" // "sub" or "dub"
)

data class AnipmSubtitle(
    val lang: String,
    val url: String,
    val isDefault: Boolean = false,
    val langCode: String? = null
)

data class AnipmStream(
    val embedUrl: String,
    val streamUrl: String,
    val referer: String? = null,
    val subtitles: List<AnipmSubtitle> = emptyList(),
    val serverName: String = "Ani.pm",
    val type: String = "hls" // "hls" or "mp4"
)

internal data class AnipmEpisodePackage(
    val sub: Boolean = false,
    val dub: Boolean = false,
    val subHard: Boolean = false,
    val subHardFirst: Boolean = false,
    val dubHard: Boolean = false,
    val dubHardFirst: Boolean = false
)

internal data class AnipmBootstrapEpisode(
    val number: Double,
    val title: String,
    val sub: Boolean = false,
    val dub: Boolean = false
)

internal data class AnipmBootstrapResult(
    val source: String,
    val id: String,
    val anilistId: Int,
    val malId: Int?,
    val title: String,
    val settlarSelection: String?,
    val episodes: List<AnipmBootstrapEpisode>,
    val packages: Map<String, AnipmEpisodePackage>
)

internal data class AnipmBetaRecord(
    val serverName: String,
    val origin: String,
    val path: String,
    val masterUrlTemplate: String?,
    val subAvailable: Boolean,
    val dubAvailable: Boolean,
    val episodes: Set<Int>? // null means check doesn't restrict by array
)

internal data class SettlarVariant(
    val url: String,
    val server: String,
    val type: String,
    val referer: String,
    val embedUrl: String,
    val audioLang: String?,
    val subtitles: List<AnipmSubtitle>,
    val qualityScore: Int = 0
)
