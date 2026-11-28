package com.kanime.plugin.kanimarevival

import com.kanime.plugin.kanimarevival.crypto.AbyssCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AbyssCryptoTest {

    @Test
    fun testMd5Hex() {
        val hash = AbyssCrypto.md5Hex("test")
        assertEquals("098f6bcd4621d373cade4e832627b4f6", hash)
    }

    @Test
    fun testMd5RawDigits() {
        assertEquals("1288803e64cf7a46d38d0e7036721cc9", AbyssCrypto.md5RawDigits(622456274L))
        assertEquals("fb805067cec501475a2d0065b524488a", AbyssCrypto.md5RawDigits(1327349495L))
        assertEquals("23f6735f2b92a825bc9aeffdb60ca455", AbyssCrypto.md5RawDigits(302830847L))
    }

    @Test
    fun testDecryptMediaAndTokenGeneration() {
        val slug = "TLNfkqSKx"
        val md5Id = 27831333L

        // 720p token verification against WebCrypto JS execution
        val token720 = AbyssCrypto.createStreamToken(md5Id, 2, 622456274L, slug)
        assertEquals("SE43aTlGNUxNK0pHSTdnalp3cHpvOXFQS0QySVEwUTlFWFphZGlXSXFWM1ZXM1V5bmc", token720)

        // 1080p token verification against WebCrypto JS execution
        val token1080 = AbyssCrypto.createStreamToken(md5Id, 3, 1327349495L, slug)
        assertEquals("NWl1MmM4OWF6Nk5TQ3ErQzR3ZE1hQ3JhS0RnWDFodHBNa0NycndvQUpBbDBxdnFDbk4w", token1080)
    }

    @Test
    fun testExtractStreamUrlFromRealHtml() {
        val embedHtml = KAnimeRevival.httpGet("https://abysscdn.com/?v=TLNfkqSKx", referer = "https://animerevival.xyz/")
        if (embedHtml.isNotBlank()) {
            val streamUrl = AbyssCrypto.extractStreamUrl(embedHtml)
            println("Extracted Abyss Stream URL: $streamUrl")
            assertNotNull(streamUrl)
            assertTrue(streamUrl!!.startsWith("https://"))
            assertTrue(streamUrl.contains("/sora/"))
        }
    }
}
