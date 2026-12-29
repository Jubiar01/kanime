package com.kanime.app

import com.kanime.app.data.api.YouTubePreviewApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubePreviewTest {
    private fun page(title: String, age: String) =
        """<script>var ytInitialData = {"contents":[{"videoRenderer":{"videoId":"abc",
        "title":{"runs":[{"text":"$title"}]},"publishedTimeText":{"simpleText":"$age"},
        "ownerBadges":[{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_VERIFIED"}}]}}]};</script>"""

    private val names = listOf("Frieren")

    @Test fun acceptsRecentOfficialPreview() {
        assertEquals("abc", YouTubePreviewApi.pickVideo(page("Frieren Episode 5 Preview", "2 days ago"), names, 5))
    }

    @Test fun rejectsWrongEpisodeAndOldUploads() {
        assertNull(YouTubePreviewApi.pickVideo(page("Frieren Episode 15 Preview", "2 days ago"), names, 5))
        assertNull(YouTubePreviewApi.pickVideo(page("Frieren Episode 5 Preview", "2 years ago"), names, 5))
    }
}
