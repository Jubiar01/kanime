package com.kanime.app.ui.player

import androidx.media3.common.MimeTypes
import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.ui.screens.detectStreamMimeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoQualitySelectorTest {

    @Test
    fun defaultModeTargets1080pAndAutoMaxUnlocks2160p() {
        val defaultBounds = VideoQualitySelector.resolveMaxVideoConstraints(VideoQualityMode.DEFAULT_1080P)
        assertEquals(2048 to 1088, defaultBounds)
        assertTrue(VideoQualitySelector.DEFAULT_INITIAL_BITRATE_ESTIMATE_BPS >= 10_000_000L)
        assertEquals(Int.MAX_VALUE, VideoQualitySelector.DEFAULT_MAX_VIDEO_BITRATE)

        val autoMaxBounds = VideoQualitySelector.resolveMaxVideoConstraints(VideoQualityMode.AUTO_MAX)
        assertEquals(4096 to 2160, autoMaxBounds)

        val manual4kBounds = VideoQualitySelector.resolveMaxVideoConstraints(
            mode = VideoQualityMode.MANUAL,
            manualWidth = 3840,
            manualHeight = 2160
        )
        assertEquals(4096 to 2160, manual4kBounds)
    }

    @Test
    fun formatsStandardAndUltrawideResolutionsIncluding1440pAnd2160p() {
        assertEquals("2160p", VideoQualitySelector.formatResolutionShortLabel(3840, 2160))
        assertEquals("2160p", VideoQualitySelector.formatResolutionShortLabel(3840, 1600))
        assertEquals("1440p", VideoQualitySelector.formatResolutionShortLabel(2560, 1440))
        assertEquals("1440p", VideoQualitySelector.formatResolutionShortLabel(2560, 1080))
        assertEquals("1080p", VideoQualitySelector.formatResolutionShortLabel(1920, 1080))
        assertEquals("1080p", VideoQualitySelector.formatResolutionShortLabel(1920, 800))
        assertEquals("720p", VideoQualitySelector.formatResolutionShortLabel(1280, 720))
        assertEquals("480p", VideoQualitySelector.formatResolutionShortLabel(854, 480))
    }

    @Test
    fun ranks1080pAndAdaptiveSettlarFirstWith1440pAnd2160pAbove720p() {
        val settlarSoft = PluginServer("Settlar Softsub", "settlar|anilist|145|ep1|sub|sub", "sub")
        val server1080 = PluginServer("Abyss • 1080p", "abyss::abc::1080", "sub")
        val server1440 = PluginServer("Abyss • 1440p", "abyss::abc::1440", "sub")
        val server2160 = PluginServer("Abyss • 2160p", "abyss::abc::2160", "sub")
        val server720 = PluginServer("Abyss • 720p", "abyss::abc::720", "sub")
        val beta = PluginServer("Vidstream (Beta)", "beta|sub|Vidstream|url|player|origin", "sub")

        assertTrue(VideoQualitySelector.serverQualityRank(settlarSoft) > VideoQualitySelector.serverQualityRank(beta))
        assertTrue(VideoQualitySelector.serverQualityRank(server1080) > VideoQualitySelector.serverQualityRank(server1440))
        assertTrue(VideoQualitySelector.serverQualityRank(server1440) > VideoQualitySelector.serverQualityRank(server2160))
        assertTrue(VideoQualitySelector.serverQualityRank(server2160) > VideoQualitySelector.serverQualityRank(server720))
    }

    @Test
    fun qualityChipShowsActiveResolution() {
        assertEquals("2160p", VideoQualitySelector.resolveQualityChipLabel("2160p", "Settlar Softsub"))
        assertEquals("1440p", VideoQualitySelector.resolveQualityChipLabel("1440p", "Settlar Softsub"))
        assertEquals("1080p", VideoQualitySelector.resolveQualityChipLabel("1080p", "Settlar Softsub"))
        assertEquals("Settlar Softsub", VideoQualitySelector.resolveQualityChipLabel(null, "Settlar Softsub"))
    }

    @Test
    fun streamMimeDetectionAvoidsMislabelingMp4OrIframeAsHls() {
        assertEquals(
            MimeTypes.VIDEO_MP4,
            detectStreamMimeType("https://cdn.example.com/episode-1080p.mp4?token=1", "hls")
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            detectStreamMimeType("http://127.0.0.1:4555/m/abc123.m3u8", "hls")
        )
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            detectStreamMimeType("https://cdn.example.com/master.m3u8", null)
        )
        assertNull(detectStreamMimeType("https://megaplay.buzz/stream/s-2/114721/sub", "iframe"))
    }
}
