package com.kanime.app.data.extension

import com.google.protobuf.CodedOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.util.zip.GZIPOutputStream

class ExtensionIndexTest {
    @Test fun boundedCopyAbortsBeforeWritingAnOversizeBlock() {
        val output = ByteArrayOutputStream()
        assertThrows(IllegalArgumentException::class.java) {
            ByteArray(20000).inputStream().copyLimited(output, 17000)
        }
        assertTrue(output.size() <= 17000)
    }

    @Test fun duplicateCachedRowsHaveUniqueListKeys() {
        val saved = JSONObject("""{"url":"$url","medium":"ANIME","signingKey":"","extensions":[$row,$row]}""")
        val repo = ExtensionIndex.restored(saved)
        assertEquals(pkg, repo.releases.single().pkg)
    }

    private val url = "https://example.org/repo/index.min.json"
    private val pkg = "eu.kanade.tachiyomi.animeextension.en.example"
    private val manga = "eu.kanade.tachiyomi.extension.en.example"
    private val row = """{"name":"Aniyomi: Example","pkg":"$pkg","apk":"example.apk","code":"7","version":"14.7","lang":"en"}"""

    @Test fun legacyIndexSeparatesMediaAndChoosesNewestRelease() {
        val old = row.replace("\"7\"", "\"6\"")
        val data = """[$old,$row,${row.replace(pkg, manga)},${row.replace(pkg, "com.kanime.plugin.other")}]"""
        val repo = ExtensionIndex.load(Medium.ANIME, url) { data.toByteArray() }
        assertEquals(Release(pkg, "Example", "en", "14.7", 7, "https://example.org/repo/apk/example.apk", false),
            repo.releases.single())
        assertEquals(manga, ExtensionIndex.load(Medium.MANGA, url) { data.toByteArray() }.releases.single().pkg)
    }

    @Test fun shorthandFindsIndexWhenRepoJsonIsMissing() {
        val address = repositoryUrl("example/store")
        assertEquals("https://raw.githubusercontent.com/example/store/repo/repo.json", address)
        val result = ExtensionIndex.fetchRepository(Medium.ANIME, address) {
            if (!it.endsWith("index.min.json")) throw FileNotFoundException()
            "[$row]".toByteArray()
        }
        assertEquals(address, result.url)
        assertEquals("https://raw.githubusercontent.com/example/store/repo/apk/example.apk", result.releases.single().apk)
    }

    @Test fun linkedJsonUsesSignerAndAbsoluteResource() {
        val key = "ab".repeat(32)
        val repo = ExtensionIndex.load(Medium.ANIME, url) {
            when (it) {
                url -> """{"index_v2":"store.json"}"""
                "https://example.org/repo/store.json" -> """{"signingKey":"$key","extensionListUrl":"list.json"}"""
                else -> """{"extensions":[{"name":"Example","packageName":"$pkg","versionName":"16.1","versionCode":1,
                    "resources":{"apkUrl":"https://cdn.example.org/ext.apk"},"contentWarning":"CONTENT_WARNING_MIXED",
                    "sources":[{"language":"fr"}]}]}"""
            }.toByteArray()
        }
        assertEquals(key, repo.signer)
        assertEquals(Release(pkg, "Example", "fr", "16.1", 1, "https://cdn.example.org/ext.apk", true),
            repo.releases.single())
    }

    @Test fun rejectsInvalidAddressesUnexpectedPackagesAndCircularLinks() {
        listOf("http://example.org/index.json", "https://guest@example.org/index.pb", "https://example.org/a.apk",
            "https://example.org/index.pb#fragment").forEach {
            assertThrows(IllegalArgumentException::class.java) { repositoryUrl(it) }
        }
        listOf(row.replace("example.apk", "../bad.apk"), row.replace("example.apk", "http://example.org/app.apk"),
            row.replace(pkg, "com.kanime.app"), row.replace(pkg, manga)).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) {
                ExtensionIndex.load(Medium.ANIME, url) { "[$invalid]".toByteArray() }
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExtensionIndex.load(Medium.ANIME, url) { """{"index_v2":"$url"}""".toByteArray() }
        }
    }

    private fun message(write: CodedOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream()
        CodedOutputStream.newInstance(out).apply { write(); flush() }
        return out.toByteArray()
    }

    @Test fun compressedProtobufStoreRetainsSigningKeyAndLanguage() {
        val entry = message {
            writeString(1, "Example")
            writeString(2, manga)
            writeByteArray(3, message {
                writeString(1, "https://example.org/download.apk")
                writeString(2, "https://cdn.jsdelivr.net/gh/example/source/icon.png")
            })
            writeInt64(5, 106003)
            writeString(6, "1.6.3")
            writeByteArray(8, message { writeString(3, "en") })
        }
        val bytes = message {
            writeString(1, "Store")
            writeString(3, "a".repeat(64))
            writeByteArray(101, message { writeByteArray(1, entry) })
        }
        val buffer = ByteArrayOutputStream()
        GZIPOutputStream(buffer).use { it.write(bytes) }
        val repo = ExtensionIndex.load(Medium.MANGA, "https://example.org/index.pb") { buffer.toByteArray() }
        assertEquals("a".repeat(64), repo.signer)
        assertEquals("en", repo.releases.single().language)
        assertEquals(manga, repo.releases.single().pkg)
        assertEquals("https://cdn.jsdelivr.net/gh/example/source/icon.png", repo.releases.single().icon)
    }
}
