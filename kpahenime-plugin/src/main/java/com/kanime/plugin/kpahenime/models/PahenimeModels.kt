package com.kanime.plugin.kpahenime.models

data class PahenimeSearchResult(
    val id: String,
    val title: String,
    val englishTitle: String? = null,
    val nativeTitle: String? = null,
    val romajiTitle: String? = null,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val episodeCount: Int = 0,
    val year: Int? = null
) {
    val allTitles: List<String>
        get() = listOfNotNull(englishTitle, title, nativeTitle, romajiTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
}

data class PahenimeEpisodeRow(
    val id: String,
    val number: Double,
    val title: String,
    val isDualAudio: Boolean = false,
    val thumbnail: String? = null
)

data class PahenimeSeriesRecord(
    val uuid: String,
    val title: String,
    val anilistId: Int? = null,
    val malId: Int? = null,
    val episodes: List<PahenimeEpisodeRow>
)

data class PahenimeEpisode(
    val num: Double,
    val id: String,
    val title: String
)

data class PahenimeAudioTrack(
    val index: Int,
    val language: String
)

data class PahenimeServerEntry(
    val name: String,
    val url: String
)

data class PahenimeStreamMetadata(
    val audioTracks: List<PahenimeAudioTrack>,
    val resolutions: List<String>,
    val servers: List<PahenimeServerEntry>,
    val subtitles: List<PahenimeSubtitle> = emptyList()
)

data class PahenimeServer(
    val name: String,
    val sourceId: String,
    val type: String = "sub"
)

data class PahenimeSubtitle(
    val lang: String,
    val url: String,
    val isDefault: Boolean = false,
    val langCode: String? = null
)

data class PahenimeStream(
    val embedUrl: String,
    val streamUrl: String,
    val referer: String? = null,
    val subtitles: List<PahenimeSubtitle> = emptyList(),
    val serverName: String = "Pahenime",
    val type: String = "hls"
)
