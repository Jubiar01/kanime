package com.kanime.app

import com.kanime.app.data.api.TmdbApi
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodePreviewTest {
    @Test fun prefersNamedPreviewOverOtherVideos() {
        val videos = JSONArray(
            """[{"site":"YouTube","key":"a","type":"Teaser","name":"Teaser"},
                {"site":"YouTube","key":"b","type":"Clip","name":"Episode 5 Preview"}]"""
        )
        assertEquals("b", TmdbApi.pickPreview(videos)?.youtubeId)
    }

    @Test fun ignoresUnusableVideos() {
        val videos = JSONArray(
            """[{"site":"Vimeo","key":"a","type":"Teaser","name":"Preview"},
                {"site":"YouTube","key":"b","type":"Featurette","name":"Cast talk"}]"""
        )
        assertNull(TmdbApi.pickPreview(videos))
        assertNull(TmdbApi.pickPreview(null))
    }
}
