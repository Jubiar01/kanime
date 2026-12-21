package com.kanime.plugin.kkeiyoushi

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import eu.kanade.tachiyomi.source.model.*
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class ExtensionTest {
    private fun message(block: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val output = CodedOutputStream.newInstance(bytes)
        output.block()
        output.flush()
        return bytes.toByteArray()
    }

    private fun index(signer: String = STORE_CERT, pkg: String = Pilot.TCB.pkg,
                      warning: Int = 1, lang: String = "en", domain: String = "github.com") =
        CodedInputStream.newInstance(message {
            writeString(3, signer)
            writeByteArray(101, message {
                writeByteArray(1, message {
                    writeString(2, pkg)
                    writeByteArray(3, message {
                        writeString(1, "https://$domain/keiyoushi/extensions/releases/download/123-0/tachiyomi-en.tcbscans-v1.6.1.apk")
                    })
                    writeString(4, "1.6")
                    writeInt64(5, 106001L)
                    writeString(6, "1.6.1")
                    writeInt32(7, warning)
                    writeByteArray(8, message {
                        writeInt64(1, Pilot.TCB.sourceId)
                        writeString(3, lang)
                    })
                    writeString(99, "ignored")
                })
            })
        })

    @Test fun catalogValidatesPublisherPackageUrlAndSource() {
        assertEquals(Pilot.TCB, Store.decode(index()).single().pilot)
        assertThrows(IllegalArgumentException::class.java) { Store.decode(index(signer = "other")) }
        assertTrue(Store.decode(index(pkg = "unknown")).isEmpty())
        assertTrue(Store.decode(index(warning = 3)).isEmpty())
        assertTrue(Store.decode(index(lang = "fr")).isEmpty())
        assertTrue(Store.decode(index(domain = "github.com.example.org")).isEmpty())
        assertFalse(compatibleVersion(107001, "1.7.1"))
        assertFalse(compatibleVersion(106002, "1.6.1"))
    }

    @Test fun idsAndChapterNumbersRemainUnambiguous() {
        assertEquals("10.5", chapterNumber("Ch. 10.5 - Special", -1f))
        assertEquals("1001", chapterNumber("Chapter 1001", -1f))
        assertEquals("", chapterNumber("Cover 2026", -1f))
        assertEquals("3", chapterNumber("Chapter 12", 3f))
        listOf("//elsewhere", "https://example.org", "/../file", "").forEach { id ->
            assertThrows(IllegalArgumentException::class.java) { relativeId(id) }
        }
    }

    @Test fun adapterServesLargeCatalogAndRefreshesOrderedImageUrls() = runBlocking {
        val source = Example()
        val adapter = ReaderAdapter(Pilot.TCB, source)
        val id = adapter.search("Example").getJSONArray("items").getJSONObject(0).getString("id")
        assertEquals("Example", adapter.details(id, "").getString("title"))
        assertEquals(1001, adapter.chapters(id, 0, false, "en").getInt("total"))
        val last = adapter.chapters(id, 960, false, "en").getJSONArray("items")
        assertEquals(41, last.length())
        assertEquals("1001", last.getJSONObject(40).getString("number"))
        assertEquals(0, adapter.chapters(id, 0, false, "fr").getInt("total"))
        assertEquals(1, source.loads)
        adapter.chapters(id, 0, false, "en", force = true)
        assertEquals(2, source.loads)
        val chapter = last.getJSONObject(40).getString("id")
        assertEquals("https://example.org/1/first", adapter.pages(chapter).getJSONArray("pages").getString(0))
        assertEquals("https://example.org/2/first", adapter.pages(chapter).getJSONArray("pages").getString(0))
    }

    @Test fun fireflyAliasesUseTheSameVerifiedMangaPillSeries() = runBlocking {
        val path = "/manga/7143/hotaru-no-yomeiri"
        val requested = mutableListOf<String>()
        val source = object : Example() {
            override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage {
                requested.add(query)
                return MangasPage(listOf(
                    SManga.create().apply { title = "Hotaru no Hikari"; url = "/manga/1804/hotaru-no-hikari" },
                    SManga.create().apply { title = "Hotaru no Yomeiri"; url = path }
                ), false)
            }
        }
        val pill = ReaderAdapter(Pilot.PILL, source)
        for (title in listOf("Firefly Wedding", "HOTARU no Yomeiri", "Firefly Marriage", "ホタルの嫁入り")) {
            val rows = pill.search(title).getJSONArray("items")
            assertEquals(path, rows.getJSONObject(0).getString("id"))
            assertEquals(159142, rows.getJSONObject(0).getInt("anilistId"))
            assertTrue(rows.getJSONObject(0).getJSONArray("aliases").toString().contains("Firefly Wedding"))
            assertFalse(rows.getJSONObject(1).has("anilistId"))
        }
        assertEquals(List(4) { "Hotaru no Yomeiri" }, requested)
        assertFalse(ReaderAdapter(Pilot.TCB, source).search("Firefly Wedding")
            .getJSONArray("items").getJSONObject(0).has("anilistId"))
    }

    @Test fun emptySearchRequiresAConfirmedChapterBeforeDirectLookupCanMatch() = runBlocking {
        val source = object : Example() {
            override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
                MangasPage(emptyList(), false)
            override suspend fun getMangaUpdate(manga: SManga, chapters: List<SChapter>,
                fetchDetails: Boolean, fetchChapters: Boolean) = SMangaUpdate(manga, listOf(
                    SChapter.create().apply { url = "/chapters/7143-10079000/hotaru-no-yomeiri-chapter-79" }
                ))
        }
        val pill = ReaderAdapter(Pilot.PILL, source)
        val match = pill.search("Firefly Wedding").getJSONArray("items").getJSONObject(0)
        assertEquals("Hotaru no Yomeiri", match.getString("title"))
        assertEquals(0, ReaderAdapter(Pilot.TCB, source).search("Firefly Wedding").getJSONArray("items").length())
        val unrelated = ReaderAdapter(Pilot.PILL, Example()).search("Firefly Wedding").getJSONArray("items")
        assertFalse(unrelated.getJSONObject(0).has("anilistId"))
        assertEquals(1, unrelated.length())
    }

    private open class Example : HttpSource() {
        override val id = Pilot.TCB.sourceId
        override val name = "Example"
        override val lang = "en"
        override val baseUrl = "https://example.org"
        override val supportsLatest = false
        var loads = 0
        private var attempts = 0
        private val series = SManga.create().apply { url = "/example"; title = "Example" }
        override fun getMangaUrl(manga: SManga) = baseUrl + manga.url
        override fun getChapterUrl(chapter: SChapter) = baseUrl + chapter.url
        override suspend fun getPopularManga(page: Int) = MangasPage(listOf(series), false)
        override suspend fun getLatestUpdates(page: Int) = getPopularManga(page)
        override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) = getPopularManga(page)
        override suspend fun getMangaUpdate(manga: SManga, chapters: List<SChapter>,
            fetchDetails: Boolean, fetchChapters: Boolean): SMangaUpdate {
            loads++
            return SMangaUpdate(series, (1001 downTo 1).map { n ->
                SChapter.create().apply { name = "Chapter $n"; url = "/chapter/$n" }
            })
        }
        override suspend fun getPageList(chapter: SChapter): List<Page> {
            attempts++
            return listOf(Page(1, imageUrl = "$baseUrl/$attempts/second"), Page(0, imageUrl = "$baseUrl/$attempts/first"))
        }
    }
}
