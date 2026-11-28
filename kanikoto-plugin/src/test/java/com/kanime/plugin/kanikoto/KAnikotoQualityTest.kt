package com.kanime.plugin.kanikoto

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KAnikotoQualityTest {

    @Test
    fun selectsHighestResolutionSourceOrMasterHls() {
        val sources = JSONArray().apply {
            put(JSONObject().put("file", "https://cdn.example/video-360p.mp4").put("label", "360p"))
            put(JSONObject().put("file", "https://cdn.example/video-1080p.mp4").put("label", "1080p"))
            put(JSONObject().put("file", "https://cdn.example/video-720p.mp4").put("label", "720p"))
        }
        assertEquals("https://cdn.example/video-1080p.mp4", KAnikoto.selectBestSourceFile(sources))

        val withMaster = JSONArray().apply {
            put(JSONObject().put("file", "https://cdn.example/360p.m3u8").put("label", "360p"))
            put(JSONObject().put("file", "https://cdn.example/master.m3u8").put("label", "Auto"))
        }
        assertEquals("https://cdn.example/master.m3u8", KAnikoto.selectBestSourceFile(withMaster))
    }

    @Test
    fun ranksMasterHlsServersAheadOfKiwiFallback() {
        assertTrue(
            KAnikoto.serverQualityPriority("Vidstream", "slug::1::reg::a::1::Vidstream") >
                KAnikoto.serverQualityPriority("Kiwi Stream", "kiwi::1::1::1::sub")
        )
        assertTrue(
            KAnikoto.serverQualityPriority("MegaCloud", "slug::1::reg::b::2::MegaCloud") >
                KAnikoto.serverQualityPriority("HD-1", "slug::1::reg::c::3::HD-1")
        )
    }

    @Test
    fun extractSubtitlesFromTracks_filtersThumbnailsChaptersAndHlsPlaylists() {
        val tracks = JSONArray().apply {
            put(JSONObject().put("kind", "thumbnails").put("file", "https://cdn.example/thumbnails.vtt").put("label", "Thumbnails"))
            put(JSONObject().put("kind", "chapters").put("file", "https://cdn.example/chapters.vtt").put("label", "Chapters"))
            put(JSONObject().put("kind", "captions").put("file", "https://cdn.example/subs.m3u8").put("label", "English HLS"))
            put(JSONObject().put("kind", "captions").put("file", "https://cdn.example/eng.vtt").put("label", "English").put("default", true))
            put(JSONObject().put("kind", "captions").put("file", "https://cdn.example/spa.vtt").put("label", ""))
        }
        val subs = KAnikoto.extractSubtitlesFromTracks(tracks)
        assertEquals(2, subs.size)
        assertEquals("English", subs[0].lang)
        assertEquals("https://cdn.example/eng.vtt", subs[0].url)
        assertTrue(subs[0].isDefault)
        assertEquals("English", subs[1].lang) // fallback when label blank on captions track
        assertEquals("https://cdn.example/spa.vtt", subs[1].url)
    }
}
