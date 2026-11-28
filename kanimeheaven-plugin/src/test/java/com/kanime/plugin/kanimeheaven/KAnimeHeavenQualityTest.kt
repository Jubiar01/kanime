package com.kanime.plugin.kanimeheaven

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Test

class KAnimeHeavenQualityTest {

    @Test
    fun selectsHighestResolutionSoftsubMp4() {
        val html = """
            <html><body>
              <video>
                <source src="https://cdn.example/ep1-480p.mp4" label="480p" type="video/mp4" />
                <source src="https://cdn.example/ep1-1080p-hardsub.mp4" label="1080p" type="video/mp4" />
                <source src="https://cdn.example/ep1-720p.mp4" label="720p" type="video/mp4" />
                <source src="https://cdn.example/ep1-1080p.mp4" label="1080p" type="video/mp4" />
              </video>
            </body></html>
        """.trimIndent()
        val doc = Jsoup.parse(html)
        assertEquals("https://cdn.example/ep1-1080p.mp4", KAnimeHeaven.selectBestVideoSource(doc))
    }
}
