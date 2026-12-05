package com.kanime.plugin.kanimarevival

import com.kanime.plugin.kanimarevival.extractor.GoogleDriveExtractor
import com.kanime.plugin.kanimarevival.extractor.OkRuExtractor
import org.junit.Assert.*
import org.junit.Test

class KAnimeRevivalRegressionTest {

    // ── Title Scoring, Diacritics & Season Hints ───────────────

    @Test
    fun testScoreTitleNormalizationAndSequelDisambiguation() {
        // Macrons, multiplication sign, curly apostrophes
        assertEquals(100, KAnimeRevival.scoreTitle("Naruto Shippūden", "Naruto Shippuden"))
        assertEquals(100, KAnimeRevival.scoreTitle("Hunter × Hunter", "Hunter x Hunter"))
        assertEquals(100, KAnimeRevival.scoreTitle("Frieren: Beyond Journey’s End", "Frieren: Beyond Journey's End (Tagalog)"))

        // Year tolerance (1999 vs 2011)
        assertEquals(85, KAnimeRevival.scoreTitle("Hunter × Hunter (2011)", "Hunter x Hunter (1999)"))
        assertEquals(92, KAnimeRevival.scoreTitle("Hunter × Hunter", "Hunter x Hunter (1999)"))

        // Base title must strongly beat sequel / spin-off so tiedTvGroup never mixes them
        val narutoExact = KAnimeRevival.scoreTitle("Naruto", "Naruto")
        val narutoShip = KAnimeRevival.scoreTitle("Naruto", "Naruto Shippuden")
        assertTrue(narutoExact > narutoShip)
        assertTrue(narutoShip < 75)

        val aotExact = KAnimeRevival.scoreTitle("Attack on Titan", "Attack on Titan")
        val aotJh = KAnimeRevival.scoreTitle("Attack on Titan", "Attack on Titan: Junior High")
        assertTrue(aotExact > aotJh)
        assertTrue(aotJh < 75)
    }

    @Test
    fun testExtractSeasonHints() {
        assertEquals(KAnimeRevival.SeasonHint("My Hero Academia", 2), KAnimeRevival.extractSeasonHint("My Hero Academia Season 2"))
        assertEquals(KAnimeRevival.SeasonHint("Haikyu!!", 2), KAnimeRevival.extractSeasonHint("Haikyu!! 2nd Season"))
        assertEquals(KAnimeRevival.SeasonHint("Sword Art Online", 2), KAnimeRevival.extractSeasonHint("Sword Art Online II"))
        assertEquals(KAnimeRevival.SeasonHint("Code Geass: Lelouch of the Rebellion", 2), KAnimeRevival.extractSeasonHint("Code Geass: Lelouch of the Rebellion R2"))
        assertEquals(KAnimeRevival.SeasonHint("Fairy Tail", 5), KAnimeRevival.extractSeasonHint("Fairy Tail (2014)"))
        assertEquals(KAnimeRevival.SeasonHint("Ippo", 2), KAnimeRevival.extractSeasonHint("Hajime no Ippo: New Challenger"))
        assertEquals(KAnimeRevival.SeasonHint("Ippo", 3), KAnimeRevival.extractSeasonHint("Hajime no Ippo: Rising"))
        assertEquals(KAnimeRevival.SeasonHint("Dr. Stone", 2), KAnimeRevival.extractSeasonHint("Dr. STONE: STONE WARS"))
        assertEquals(KAnimeRevival.SeasonHint("Inazuma Eleven", 3), KAnimeRevival.extractSeasonHint("Inazuma Eleven GO: Chrono Stone"))
        assertEquals(KAnimeRevival.SeasonHint("Mobile Suit Gundam 00", 2), KAnimeRevival.extractSeasonHint("Mobile Suit Gundam 00 Second Season"))
        assertEquals(KAnimeRevival.SeasonHint("Kaiju No. 8", 2), KAnimeRevival.extractSeasonHint("Kaiju No. 8 Season 2"))

        // Non-season digits in title must not be stripped
        assertNull(KAnimeRevival.extractSeasonHint("Kaiju No. 8"))
        assertNull(KAnimeRevival.extractSeasonHint("Mob Psycho 100"))
        assertNull(KAnimeRevival.extractSeasonHint("86"))
    }

    // ── Seasoned Episode Builder Edge Cases (Offline) ──────────

    @Test
    fun testBuildSeasonedEpisodesBakiRaitaiAndStrayOutliers() {
        // Baki Raitai: all slugs end in -13 (`1x13`..`13x13`), button text is 001..013
        val bakiRows = (1..13).map { i ->
            KAnimeRevival.RawEpisodeRow(
                season = 1,
                epSlug = "baki-the-great-raitai-tournament-saga-${i}x13",
                numText = "1 - EP$i",
                visibleText = String.format("%03d", i),
                commentTitle = null,
                order = i - 1
            )
        }
        val bakiEps = KAnimeRevival.buildSeasonedEpisodes("baki-the-great-raitai-tournament-saga", bakiRows, null)

        assertEquals(13, bakiEps.size)
        assertEquals((1..13).toList(), bakiEps.map { it.num.toInt() })

        // Split-season default picks Season 1 (13 eps), NOT Season 2 (25 eps), while #s=2 picks Season 2
        val mhaRows = mutableListOf<KAnimeRevival.RawEpisodeRow>()
        for (i in 1..13) {
            mhaRows.add(KAnimeRevival.RawEpisodeRow(1, "my-hero-academia-1x$i", "1 - EP$i", String.format("%03d", i), null, mhaRows.size))
        }
        for (i in 1..25) {
            mhaRows.add(KAnimeRevival.RawEpisodeRow(2, "my-hero-academia-2x$i", "2 - EP$i", String.format("%03d", i), null, mhaRows.size))
        }
        // Inject foreign outlier + wrong-season paste into S1
        mhaRows.add(KAnimeRevival.RawEpisodeRow(1, "major-4x1", "", "001", null, mhaRows.size))
        mhaRows.add(KAnimeRevival.RawEpisodeRow(1, "my-hero-academia-2x21", "", "021", null, mhaRows.size))

        val s1Eps = KAnimeRevival.buildSeasonedEpisodes("my-hero-academia-tagalog", mhaRows, null)
        assertEquals(13, s1Eps.size)
        assertTrue(s1Eps.none { it.id.contains("major") || it.id.contains("2x21") })

        val s2Eps = KAnimeRevival.buildSeasonedEpisodes("my-hero-academia-tagalog", mhaRows, 2)
        assertEquals(25, s2Eps.size)
        assertTrue(s2Eps.first().id.contains("2x1"))

        // Duplicate slug merging prefers clean canonical slug (-1x1) over suffix duplicate (-1x1-2)
        val hxhRows = listOf(
            KAnimeRevival.RawEpisodeRow(1, "hunter-x-hunter-1999-1x1-2", "1 - EP1", "001", null, 0),
            KAnimeRevival.RawEpisodeRow(1, "hunter-x-hunter-1999-1x1", "1 - EP1", "001", null, 1),
            KAnimeRevival.RawEpisodeRow(1, "hunter-x-hunter-1999-1x2", "1 - EP2", "002", null, 2)
        )
        val hxhEps = KAnimeRevival.buildSeasonedEpisodes("hunter-x-hunter-1999-tagalog", hxhRows, null)
        assertEquals(2, hxhEps.size)
        assertEquals("ep::hunter-x-hunter-1999-1x1|hunter-x-hunter-1999-1x1-2", hxhEps[0].id)
    }

    // ── Extractor Parsers (Offline) ────────────────────────────

    @Test
    fun testOkRuMetadataJsonParser() {
        val sampleJson = """
            {
              "videos": [
                {"name": "mobile", "url": "https://cdn.example/mobile.mp4"},
                {"name": "sd", "url": "https://cdn.example/sd.mp4"},
                {"name": "hd", "url": "//cdn.example/hd.mp4"},
                {"name": "full", "url": "https://cdn.example/full.mp4", "disallowed": true}
              ],
              "hlsManifestUrl": "https://cdn.example/master.m3u8"
            }
        """.trimIndent()
        val parsed = OkRuExtractor.parseMetadataJson(sampleJson)
        assertNotNull(parsed)
        assertEquals(listOf("hd", "sd", "mobile"), parsed!!.mp4Candidates.map { it.quality })
        assertEquals("https://cdn.example/hd.mp4", parsed.mp4Candidates.first().url)
        assertEquals("https://cdn.example/master.m3u8", parsed.hlsUrl)

        val blocked = OkRuExtractor.parseMetadataJson("""{"error":"copyrightsRestricted"}""")
        assertNull(blocked)

        val uhdJson = """
            {
              "videos": [
                {"name": "full", "url": "https://cdn.example/1080.mp4"},
                {"name": "quad", "url": "https://cdn.example/1440.mp4"},
                {"name": "ultra", "url": "https://cdn.example/2160.mp4"}
              ]
            }
        """.trimIndent()
        val uhdParsed = OkRuExtractor.parseMetadataJson(uhdJson)
        assertNotNull(uhdParsed)
        assertEquals(listOf("ultra", "quad", "full"), uhdParsed!!.mp4Candidates.map { it.quality })
    }

    @Test
    fun testGoogleDriveConfirmFormParser() {
        val virusFormHtml = """
            <html><body>
              <form id="download-form" action="https://drive.usercontent.google.com/download" method="get">
                <input type="hidden" name="id" value="1AbCdEfG" />
                <input type="hidden" name="export" value="download" />
                <input type="hidden" name="confirm" value="t" />
                <input type="hidden" name="uuid" value="test-uuid-123" />
              </form>
            </body></html>
        """.trimIndent()
        val confirmed = GoogleDriveExtractor.parseConfirmUrl(
            virusFormHtml,
            "https://drive.usercontent.google.com/download?id=1AbCdEfG&export=download",
            "1AbCdEfG"
        )
        assertNotNull(confirmed)
        assertTrue(confirmed!!.contains("confirm=t"))
        assertTrue(confirmed.contains("uuid=test-uuid-123"))

        val errorHtml = "<html><body><p>Sorry, you can't view or download this file at this time.</p></body></html>"
        assertNull(GoogleDriveExtractor.parseConfirmUrl(errorHtml, "https://drive.google.com/", "1AbCdEfG"))

        // Blogger 2160p (itag=266) > 1440p (itag=264) > 1080p (itag=37) > 720p (itag=22) > 360p (itag=18)
        val u2160 = "https://r1.googlevideo.com/videoplayback?itag=266&mime=video%2Fmp4"
        val u1440 = "https://r1.googlevideo.com/videoplayback?itag=264&mime=video%2Fmp4"
        val u1080 = "https://r1.googlevideo.com/videoplayback?itag=37&mime=video%2Fmp4"
        val u720 = "https://r1.googlevideo.com/videoplayback?itag=22&mime=video%2Fmp4"
        val u360 = "https://r1.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4"
        assertTrue(
            com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u2160) >
                com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u1440)
        )
        assertTrue(
            com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u1440) >
                com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u1080)
        )
        assertTrue(
            com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u1080) >
                com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u720)
        )
        assertTrue(
            com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u720) >
                com.kanime.plugin.kanimarevival.extractor.BloggerExtractor.scoreUrl(u360)
        )
    }

    // ── Live Integration Tests Against animerevival.xyz ────────

    @Test
    fun testLiveFindSlugAliasesMultiSeasonAndQuirks() {
        // Filipino / Romaji aliases & Movie-buried TV search
        val yyhSlug = KAnimeRevival.findSlug("Yu Yu Hakusho")
        assertNotNull(yyhSlug)
        assertTrue("Expected Ghost Fighter slug, got $yyhSlug", yyhSlug!!.contains("ghost-fighter"))
        val yyhEps = KAnimeRevival.getEpisodes(yyhSlug)
        assertEquals("Ghost Fighter cumulative episodes", 112, yyhEps.size)

        val conanSlug = KAnimeRevival.findSlug("Detective Conan")
        assertNotNull(conanSlug)
        assertTrue("Expected Detective Conan TV slug, got $conanSlug", conanSlug!!.startsWith("tvshows::"))

        val hxhSlug = KAnimeRevival.findSlug("Hunter × Hunter (2011)")
        assertNotNull("Hunter x Hunter 2011 should resolve to HxH series", hxhSlug)
        val hxhEps = KAnimeRevival.getEpisodes(hxhSlug!!)
        assertTrue("HxH episodes should be >= 60, got ${hxhEps.size}", hxhEps.size >= 60)

        // Naruto Shippuden macron + unordered -x-N slugs
        val shipSlug = KAnimeRevival.findSlug("Naruto Shippūden")
        assertNotNull(shipSlug)
        assertTrue("Expected naruto-shippuden, got $shipSlug", shipSlug!!.contains("shippuden"))
        val shipEps = KAnimeRevival.getEpisodes(shipSlug)
        assertTrue("Expected >= 100 Naruto Shippuden eps, got ${shipEps.size}", shipEps.size >= 100)

        // Base Naruto must not mix Naruto Shippuden
        val narutoSlug = KAnimeRevival.findSlug("Naruto")
        assertNotNull(narutoSlug)
        assertFalse("Naruto should not include shippuden: $narutoSlug", narutoSlug!!.contains("shippuden"))

        // Split-season handling: MHA S1 vs S2
        val mha1Slug = KAnimeRevival.findSlug("My Hero Academia")
        val mha2Slug = KAnimeRevival.findSlug("My Hero Academia Season 2")
        assertNotNull(mha1Slug)
        assertNotNull(mha2Slug)
        assertEquals("MHA S1 should have 13 eps", 13, KAnimeRevival.getEpisodes(mha1Slug!!).size)
        assertEquals("MHA S2 should have 25 eps", 25, KAnimeRevival.getEpisodes(mha2Slug!!).size)

        // Cumulative Gintama (no spy-x-family sidebar Ep 1 contamination) & DBZ (no major-4x1)
        val gintamaSlug = KAnimeRevival.findSlug("Gintama")
        assertNotNull(gintamaSlug)
        val gintamaEps = KAnimeRevival.getEpisodes(gintamaSlug!!)
        assertTrue("Gintama cumulative >= 100, got ${gintamaEps.size}", gintamaEps.size >= 100)
        assertFalse("Gintama Ep 1 must not be spy-x-family", gintamaEps.first().id.contains("spy-x-family"))

        val dbzSlug = KAnimeRevival.findSlug("Dragon Ball Z")
        assertNotNull(dbzSlug)
        val dbzEps = KAnimeRevival.getEpisodes(dbzSlug!!)
        assertEquals("DBZ should have 291 eps without major-4x1", 291, dbzEps.size)
        assertTrue(dbzEps.none { it.id.contains("major") })

        // Baki Raitai 1x13..13x13 must yield 13 episodes
        val raitaiEps = KAnimeRevival.getEpisodes("tvshows::baki-the-great-raitai-tournament-saga")
        assertEquals(13, raitaiEps.size)
        assertEquals((1..13).toList(), raitaiEps.map { it.num.toInt() })
    }

    @Test
    fun testLiveOkRuGDrivePphpAndComingSoonHosts() {
        // Copyright-restricted OK.ru video (one-piece-16x579) must cleanly return null rather than failing/hanging
        val op579Servers = KAnimeRevival.getServers("ep::one-piece-16x579")
        val op579Ok = op579Servers.firstOrNull { it.sourceId.startsWith("okru::") }
        assertNotNull("Expected okru:: server on one-piece-16x579, got $op579Servers", op579Ok)
        assertNull("Copyright-blocked ok.ru video must return null", KAnimeRevival.getStream(op579Ok!!.sourceId))

        // Working OK.ru video (one-piece-16x582 or free-1x1) must resolve via StreamProxy
        val okServers = KAnimeRevival.getServers("ep::one-piece-16x582")
        val okSrv = okServers.firstOrNull { it.sourceId.startsWith("okru::") }
        assertNotNull("Expected okru:: server on one-piece-16x582, got $okServers", okSrv)
        val okStream = KAnimeRevival.getStream(okSrv!!.sourceId)
        assertNotNull("Working OK.ru stream must resolve via StreamProxy", okStream)
        assertTrue(okStream!!.streamUrl.startsWith("http://127.0.0.1"))

        // PlayHydrax (dragon-ball-z-5x7) uses Abyss AES-CTR layout and must resolve via StreamProxy
        val dbz57Servers = KAnimeRevival.getServers("ep::dragon-ball-z-5x7")
        val hydraxSrv = dbz57Servers.firstOrNull { it.sourceId.contains("playhydrax.com") }
        assertNotNull("Expected playhydrax.com abyss:: server on dbz-5x7, got $dbz57Servers", hydraxSrv)
        val hydraxStream = KAnimeRevival.getStream(hydraxSrv!!.sourceId)
        assertNotNull("PlayHydrax stream must resolve via StreamProxy", hydraxStream)
        assertTrue(hydraxStream!!.streamUrl.startsWith("http://127.0.0.1"))

        // Google Drive >100MB virus scan form (major-1x1 or naruto-1x109)
        val gdriveServers = KAnimeRevival.getServers("ep::major-1x1")
        val gdriveSrv = gdriveServers.firstOrNull { it.sourceId.startsWith("gdrive::") }
        if (gdriveSrv != null) {
            val gdriveStream = KAnimeRevival.getStream(gdriveSrv.sourceId)
            assertNotNull("GDrive stream on major-1x1 should bypass scan warning via StreamProxy", gdriveStream)
            assertTrue(gdriveStream!!.streamUrl.startsWith("http://127.0.0.1"))
        }

        // /player/p.php unwrap on jackie-chan-adventures-1x1
        val jackieEps = KAnimeRevival.getEpisodes("tvshows::jackie-chan-adventures")
        assertTrue("Jackie Chan must exclude slam-dunk outlier", jackieEps.none { it.id.contains("slam-dunk") })
        if (jackieEps.isNotEmpty()) {
            val jServers = KAnimeRevival.getServers(jackieEps.first().id)
            assertTrue(
                "p.php wrapper must unwrap to archive::/direct::, got $jServers",
                jServers.none { it.sourceId.contains("/player/p.php") }
            )
        }

        // Duplicate canonical slug resolution on Hunter x Hunter 1999 ep 1 -> -1x1 before -1x1-2 & archive.org works
        val hxh1999Eps = KAnimeRevival.getEpisodes("tvshows::hunter-x-hunter-1999-tagalog")
        assertTrue("Expected >= 60 HxH 1999 eps, got ${hxh1999Eps.size}", hxh1999Eps.size >= 60)
        assertEquals("ep::hunter-x-hunter-1x1|hunter-x-hunter-1x1-2", hxh1999Eps.first().id)
        val hxh1Servers = KAnimeRevival.getServers(hxh1999Eps.first().id)
        assertTrue("Expected archive:: server on HxH 1999 ep 1, got $hxh1Servers", hxhServersHasWorking(hxh1Servers))
        val hxh1Stream = KAnimeRevival.getStream(hxh1Servers.first { it.sourceId.startsWith("archive::") }.sourceId)
        assertNotNull("HxH 1999 archive.org stream should resolve", hxh1Stream)

        // Disabled/404 Google Drive (dbs-1x1) must return null rather than HTML
        val dbsServers = KAnimeRevival.getServers("ep::dragon-ball-super-1x1")
        for (srv in dbsServers.filter { it.sourceId.startsWith("gdrive::") }) {
            // If GDrive rejects download, getStream must cleanly return null (not a raw HTML URL)
            val st = KAnimeRevival.getStream(srv.sourceId)
            if (st != null) {
                assertFalse(st.streamUrl.contains("/preview"))
            }
        }
    }

    private fun hxhServersHasWorking(servers: List<com.kanime.plugin.kanimarevival.models.AnimeRevivalServer>): Boolean {
        return servers.any { it.sourceId.startsWith("archive::") || it.sourceId.startsWith("abyss::") || it.sourceId.startsWith("okru::") }
    }
}
