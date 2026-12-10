package com.kanime.app.data.download

import androidx.media3.exoplayer.scheduler.Requirements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the pure building blocks of the offline download pipeline: stable ids, the metadata
 * blob stored inside DownloadRequest.data, stream mime detection and requirement flags.
 */
class DownloadModelsTest {

    @Test
    fun downloadIdsRoundTrip() {
        val id = DownloadIds.forEpisode("kanikoto", "anime-123", 7)
        val parsed = DownloadIds.parse(id)!!

        assertEquals("kanikoto", parsed.pluginId)
        assertEquals("anime-123", parsed.animeId)
        assertEquals(7, parsed.episodeNumber)
    }

    @Test
    fun malformedIdsParseToNull() {
        assertNull(DownloadIds.parse("not-a-download"))
        assertNull(DownloadIds.parse("dl|plugin|anime|notanumber"))
        assertNull(DownloadIds.parse("dl||anime|1"))
        assertNull(DownloadIds.parse("dl|plugin||1"))
    }

    @Test
    fun metadataRoundTripsThroughJson() {
        val meta = DownloadedEpisodeMeta(
            pluginId = "kanikoto",
            animeId = "anime-123",
            animeTitle = "Re:Zero â€” Starting Life",
            episodeNumber = 12,
            episodeTitle = "The Sound of Chains",
            thumbnail = "https://img/example.jpg",
            referer = "https://embed.example/watch",
            subtitles = listOf(
                DownloadedSubtitleFile("English [CC]", "en", "/data/offline_subs/a/track0.ass"),
                DownloadedSubtitleFile("EspaÃ±ol", "es", "/data/offline_subs/a/track1.vtt"),
            ),
        )

        val decoded = DownloadedEpisodeMeta.decode(meta.encode())!!

        assertEquals(meta.pluginId, decoded.pluginId)
        assertEquals(meta.animeId, decoded.animeId)
        assertEquals(meta.animeTitle, decoded.animeTitle)
        assertEquals(meta.episodeNumber, decoded.episodeNumber)
        assertEquals(meta.episodeTitle, decoded.episodeTitle)
        assertEquals(meta.referer, decoded.referer)
        assertEquals(meta.subtitles, decoded.subtitles)
    }

    @Test
    fun metadataWithoutOptionalsDecodes() {
        val meta = DownloadedEpisodeMeta(
            pluginId = "p",
            animeId = "a",
            animeTitle = "T",
            episodeNumber = 1,
            episodeTitle = "",
            thumbnail = "",
            referer = null,
            subtitles = emptyList(),
        )

        val decoded = DownloadedEpisodeMeta.decode(meta.encode())!!

        assertNull(decoded.referer)
        assertTrue(decoded.subtitles.isEmpty())
    }

    @Test
    fun malformedMetadataDecodesToNull() {
        assertNull(DownloadedEpisodeMeta.decode(null))
        assertNull(DownloadedEpisodeMeta.decode(""))
        assertNull(DownloadedEpisodeMeta.decode("not json"))
    }

    @Test
    fun streamMimeDetectionMatchesThePlayer() {
        assertEquals("application/x-mpegURL", inferStreamMimeType("https://cdn/hls/master.m3u8", "hls"))
        assertEquals("video/mp4", inferStreamMimeType("https://cdn/file.mp4", null))
        assertEquals("application/x-mpegURL", inferStreamMimeType("https://cdn/manifest?type=m3u8", "hls"))
        assertNull(inferStreamMimeType("https://cdn/unknown", null))
    }

    @Test
    fun requirementFlagsRespectWifiOnly() {
        assertEquals(Requirements.NETWORK, downloadRequirementFlags(wifiOnly = false))
        val wifiOnly = downloadRequirementFlags(wifiOnly = true)
        assertEquals(Requirements.NETWORK or Requirements.NETWORK_UNMETERED, wifiOnly)
        assertTrue(wifiOnly and Requirements.NETWORK_UNMETERED != 0)
        assertFalse(wifiOnly and Requirements.DEVICE_CHARGING != 0)
    }

    @Test
    fun sanitizedIdsKeepFilesystemSafety() {
        assertEquals("dl_plugin_anime-1_3", sanitizeDownloadId("dl|plugin|anime-1|3"))
    }

    @Test
    fun metadataRoundTripsWithOptionalSourceContext() {
        val meta = DownloadedEpisodeMeta(
            pluginId = "kanikoto",
            animeId = "anime-99",
            animeTitle = "Test Anime",
            episodeNumber = 4,
            episodeTitle = "Ep 4",
            thumbnail = "",
            referer = "https://embed.test/",
            subtitles = emptyList(),
            pluginAuthority = "com.kanime.plugin.kanikoto.provider",
            episodeId = "ep::slug::4",
            serverSourceId = "srv::megacloud",
        )
        val decoded = DownloadedEpisodeMeta.decode(meta.encode())!!
        assertEquals("com.kanime.plugin.kanikoto.provider", decoded.pluginAuthority)
        assertEquals("ep::slug::4", decoded.episodeId)
        assertEquals("srv::megacloud", decoded.serverSourceId)
    }

    @Test
    fun selectBestHlsStreamKeyIndicesPicksSinglePreferredVariantAndMatchingAudio() {
        val variants = listOf(
            HlsVariantDescriptor(index = 0, width = 3840, height = 2160, bitrate = 12_000_000, audioGroupId = "aac-hi"),
            HlsVariantDescriptor(index = 1, width = 1920, height = 1080, bitrate = 5_500_000, audioGroupId = "aac-hi"),
            HlsVariantDescriptor(index = 2, width = 1280, height = 720, bitrate = 2_800_000, audioGroupId = "aac-lo"),
            HlsVariantDescriptor(index = 3, width = 640, height = 360, bitrate = 800_000, audioGroupId = "aac-lo"),
        )
        val audios = listOf(
            HlsAudioRenditionDescriptor(index = 0, groupId = "aac-lo", isDefault = true),
            HlsAudioRenditionDescriptor(index = 1, groupId = "aac-hi", isDefault = false),
            HlsAudioRenditionDescriptor(index = 2, groupId = "aac-hi", isDefault = true),
        )

        val keys = selectBestHlsStreamKeyIndices(variants, audios, preferredMaxHeight = 1080)
        assertEquals(listOf(0 to 1, 1 to 2), keys)

        val onlyAboveCap = listOf(
            HlsVariantDescriptor(index = 0, width = 3840, height = 2160, bitrate = 12_000_000),
            HlsVariantDescriptor(index = 1, width = 2560, height = 1440, bitrate = 8_000_000),
        )
        assertEquals(listOf(0 to 1), selectBestHlsStreamKeyIndices(onlyAboveCap, emptyList(), preferredMaxHeight = 1080))

        assertTrue(selectBestHlsStreamKeyIndices(variants.take(1)).isEmpty())
    }

    @Test
    fun formatDownloadBytesFormatsReadableUnits() {
        assertEquals("0 MB", formatDownloadBytes(0L))
        assertEquals("512 B", formatDownloadBytes(512L))
        assertEquals("256 KB", formatDownloadBytes(256L * 1024L))
        assertEquals("450 MB", formatDownloadBytes(450L * 1024L * 1024L))
        assertEquals("1.50 GB", formatDownloadBytes((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun sortDownloadEntriesOrdersActiveBeforeFailedBeforeCompleted() {
        fun entry(ep: Int, title: String, state: Int?, preparing: Boolean = false) = DownloadLibraryEntry(
            id = "dl|k|a|$ep",
            pluginId = "k",
            animeId = "a",
            animeTitle = title,
            episodeNumber = ep,
            episodeTitle = "Ep $ep",
            thumbnail = "",
            episodeId = null,
            state = state,
            isPreparing = preparing,
            bytesDownloaded = 0L,
            contentLength = -1L,
            percentDownloaded = -1f,
            updateTimeMs = 0L,
            subtitleCount = 0,
        )

        val sorted = sortDownloadEntries(
            listOf(
                entry(2, "Black Clover", androidx.media3.exoplayer.offline.Download.STATE_COMPLETED),
                entry(4, "Black Clover", androidx.media3.exoplayer.offline.Download.STATE_FAILED),
                entry(1, "Attack on Titan", androidx.media3.exoplayer.offline.Download.STATE_COMPLETED),
                entry(3, "Black Clover", androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING),
                entry(5, "Black Clover", null, preparing = true),
            )
        )

        assertEquals(listOf(3, 5, 4, 1, 2), sorted.map { it.episodeNumber })
    }

    @Test
    fun computeDownloadFractionPrefersPercentThenBytesFallback() {
        assertEquals(0.42f, computeDownloadFraction(42f, 0L, -1L)!!, 0.0001f)
        assertEquals(0.5f, computeDownloadFraction(-1f, 500L, 1000L)!!, 0.0001f)
        assertNull(computeDownloadFraction(-1f, 200L, -1L))
        assertNull(computeDownloadFraction(Float.NaN, 0L, 0L))
    }

    @Test
    fun computeDownloadBadgeStatePrioritizesActiveOverFailed() {
        fun entry(ep: Int, state: Int?, preparing: Boolean = false) = DownloadLibraryEntry(
            id = "dl|kanikoto|a|$ep",
            pluginId = "kanikoto",
            animeId = "a",
            animeTitle = "Anime",
            episodeNumber = ep,
            episodeTitle = "Ep $ep",
            thumbnail = "",
            episodeId = null,
            state = state,
            isPreparing = preparing,
            bytesDownloaded = 0L,
            contentLength = -1L,
            percentDownloaded = -1f,
            updateTimeMs = 0L,
            subtitleCount = 0,
        )

        val completedOnly = computeDownloadBadgeState(
            listOf(entry(1, androidx.media3.exoplayer.offline.Download.STATE_COMPLETED))
        )
        assertEquals(0, completedOnly.badgeCount)
        assertFalse(completedOnly.isError)

        val failedOnly = computeDownloadBadgeState(
            listOf(
                entry(1, androidx.media3.exoplayer.offline.Download.STATE_COMPLETED),
                entry(2, androidx.media3.exoplayer.offline.Download.STATE_FAILED),
            )
        )
        assertEquals(1, failedOnly.badgeCount)
        assertTrue(failedOnly.isError)

        val activeAndFailed = computeDownloadBadgeState(
            listOf(
                entry(1, androidx.media3.exoplayer.offline.Download.STATE_DOWNLOADING),
                entry(2, null, preparing = true),
                entry(3, androidx.media3.exoplayer.offline.Download.STATE_FAILED),
            )
        )
        assertEquals(2, activeAndFailed.badgeCount)
        assertFalse(activeAndFailed.isError)
    }
}
