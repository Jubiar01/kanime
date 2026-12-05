package com.kanime.plugin.kanikoto

import com.kanime.plugin.kanikoto.proxy.AnikotoEmbedHelper
import com.kanime.plugin.kanikoto.proxy.AnikotoStreamCrypto
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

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

        val uhdAndQhd = JSONArray().apply {
            put(JSONObject().put("file", "https://cdn.example/video-1080p.mp4").put("label", "1080p"))
            put(JSONObject().put("file", "https://cdn.example/video-1440p.mp4").put("label", "1440p"))
            put(JSONObject().put("file", "https://cdn.example/video-720p.mp4").put("label", "720p"))
        }
        assertEquals("https://cdn.example/video-1440p.mp4", KAnikoto.selectBestSourceFile(uhdAndQhd))

        val with2160p = JSONArray().apply {
            put(JSONObject().put("file", "https://cdn.example/video-1440p.mp4").put("label", "1440p"))
            put(JSONObject().put("file", "https://cdn.example/video-2160p.mp4").put("label", "2160p"))
            put(JSONObject().put("file", "https://cdn.example/video-1080p.mp4").put("label", "1080p"))
        }
        assertEquals("https://cdn.example/video-2160p.mp4", KAnikoto.selectBestSourceFile(with2160p))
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

    @Test
    fun extractsScriptKeysDecryptsEncPayloadAndInfersContainerType() {
        val sampleScript = """
            const SOURCE_ENC_KEY="UnitTestKey12345",SOURCE_ENC_IV="UnitTestIv123456";
            const CDN_TOKEN_SECRET="UnitTestSecretKeyForHmac";
        """.trimIndent()
        val keys = AnikotoStreamCrypto.extractKeysFromScriptText(sampleScript)
        assertNotNull(keys)
        assertEquals("UnitTestKey12345", keys!!.sourceEncKey)
        assertEquals("UnitTestIv123456", keys.sourceEncIv)
        assertEquals("UnitTestSecretKeyForHmac", keys.cdnTokenSecret)

        val keyBytes = ByteArray(32).apply {
            val src = keys.sourceEncKey.toByteArray(Charsets.UTF_8)
            System.arraycopy(src, 0, this, 0, src.size)
        }
        val ivBytes = ByteArray(16).apply {
            val src = keys.sourceEncIv.toByteArray(Charsets.UTF_8)
            System.arraycopy(src, 0, this, 0, src.size)
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        val payloadJson = """{"file":"https://cdn.example/0123456789abcdef0123456789abcdef/fedcba9876543210fedcba9876543210/master.m3u8"}"""
        val enc = AnikotoStreamCrypto.encodeBase64UrlNoPad(cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8)))

        val dec = AnikotoStreamCrypto.decryptAesCbcString(enc, keys.sourceEncKey, keys.sourceEncIv)
        val url = AnikotoStreamCrypto.parseDecryptedSourceUrl(dec) { KAnikoto.selectBestSourceFile(it) }
        assertEquals(
            "https://cdn.example/0123456789abcdef0123456789abcdef/fedcba9876543210fedcba9876543210/master.m3u8",
            url
        )
        val signed = AnikotoStreamCrypto.signMegaPlayUrl(url!!, keys.cdnTokenSecret, nowEpochSec = 1_700_000_000L)
        assertTrue(signed.contains("token="))

        assertEquals("mp4", AnikotoStreamCrypto.inferStreamType("https://cdn.example/ep1.mp4?token=abc"))
        assertEquals("hls", AnikotoStreamCrypto.inferStreamType("https://cdn.example/master.m3u8"))
    }

    @Test
    fun extractsFullIvContainingInnerSingleQuoteAndRejectsCorruptedUrl() {
        val sampleWithInnerQuote = """
            SOURCE_ENC_KEY="i?LMTAx0Q6,:}50U",SOURCE_ENC_IV="W0;27ToaUpl_P%'c",CDN_TOKEN_SECRET="MpCdnT0k3n!9f2K#xQ7vL5mR8wN1pY4s";
        """.trimIndent()
        val keys = AnikotoStreamCrypto.extractKeysFromScriptText(sampleWithInnerQuote)
        assertNotNull(keys)
        assertEquals("i?LMTAx0Q6,:}50U", keys!!.sourceEncKey)
        assertEquals("W0;27ToaUpl_P%'c", keys.sourceEncIv)
        assertEquals(16, keys.sourceEncIv.toByteArray(Charsets.UTF_8).size)
        assertEquals("MpCdnT0k3n!9f2K#xQ7vL5mR8wN1pY4s", keys.cdnTokenSecret)

        // Also test escaped quote syntax (e.g. \' inside double or single-quoted literals)
        val escapedJs = """
            SOURCE_ENC_KEY="key1234567890123",SOURCE_ENC_IV='ab"cd\'efghijklm';
        """.trimIndent()
        val escKeys = AnikotoStreamCrypto.extractKeysFromScriptText(escapedJs)
        assertNotNull(escKeys)
        assertEquals("""ab"cd'efghijklm""", escKeys!!.sourceEncIv)

        // Malformed space-containing URL from bad IV decryption must be rejected cleanly
        assertEquals(
            null,
            AnikotoStreamCrypto.parseDecryptedSourceUrl("""{"file":"https L/fetch.nexabloom.top/master.m3u8"}""") {
                KAnikoto.selectBestSourceFile(it)
            }
        )
    }

    @Test
    fun mapperParsesPlayableUrlsAndFiltersCloudflareDownloadLinks() {
        val downloadOnlyMapperJson = """
            {
              "Kiwi": {
                "sub": {
                  "download": {
                    "720p": "https://pahe.nekostream.site/EqmUA",
                    "1080p": "https://pahe.nekostream.site/fmkoo"
                  }
                }
              },
              "status": {"time": 1796288772}
            }
        """.trimIndent()
        assertTrue(AnikotoEmbedHelper.parseMapperCandidates(downloadOnlyMapperJson).isEmpty())

        val mixedMapperJson = """
            {
              "Kiwi-Stream": {
                "sub": {
                  "url": "serverCode123",
                  "download": {
                    "1080p": "https://pahe.nekostream.site/fmkoo"
                  }
                },
                "dub": {
                  "download": {
                    "720p": "https://cdn.example/video-720p.mp4",
                    "2160p": "https://cdn.example/video-2160p.mp4"
                  }
                }
              },
              "status": {"time": 1796288772}
            }
        """.trimIndent()
        val parsed = AnikotoEmbedHelper.parseMapperCandidates(mixedMapperJson)
        assertEquals(2, parsed.size)
        assertEquals("Kiwi Stream", parsed[0].displayName)
        assertEquals("sub", parsed[0].audioType)
        assertEquals("serverCode123", parsed[0].url)
        assertEquals("tpl", parsed[0].svId)
        assertTrue(parsed[0].downloadUrls.isEmpty())

        assertEquals("dub", parsed[1].audioType)
        assertNull(parsed[1].url)
        assertEquals(
            "https://cdn.example/video-2160p.mp4",
            AnikotoEmbedHelper.selectBestDownloadUrl(parsed[1].downloadUrls)
        )
    }

    @Test
    fun normalizesEpisodeMapperSlugsAndUnwrapsKiwiAjaxResults() {
        assertEquals(
            "12-5",
            AnikotoEmbedHelper.normalizeEpisodeMapperSlug(
                listOf("slug", "12.5", "ids", "mal", "ts", "12-5"),
                "12.5"
            )
        )
        assertEquals(
            "1",
            AnikotoEmbedHelper.normalizeEpisodeMapperSlug(
                listOf("slug", "1.0", "ids", "mal", "ts"),
                "1.0"
            )
        )

        val encoded = AnikotoStreamCrypto.encodeBase64UrlNoPad("https://stream.example/master.m3u8".toByteArray())
        assertEquals(
            "https://stream.example/master.m3u8",
            AnikotoEmbedHelper.unwrapKiwiAjaxResult("https://anikototv.bz/embed#$encoded")
        )
        assertEquals(
            "https://megaplay.buzz/stream/s-2/1234/sub",
            AnikotoEmbedHelper.unwrapKiwiAjaxResult("https://megaplay.buzz/stream/s-2/1234/sub")
        )
        assertNull(AnikotoEmbedHelper.unwrapKiwiAjaxResult("https://pahe.nekostream.site/fmkoo"))
    }
}
