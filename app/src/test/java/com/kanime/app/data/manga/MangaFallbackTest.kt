package com.kanime.app.data.manga

import com.kanime.app.data.plugin.AnimeSourcePlugin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class MangaFallbackTest {
    private val dex = Chapter("dex-1", "1", "1", "", "Group", sourceId = MANGA_DEX)
    private val pill = Chapter("pill-1", "1.0", "", "", "", sourceId = MANGA_PILL)

    @Test
    fun usesOnlyAnEnabledInstalledEnglishBackup() {
        val plugin = AnimeSourcePlugin(
            id = MANGA_PILL, name = "KMangaPill", packageName = "sample", version = "1.0",
            author = "", description = "", isInstalled = true, pluginType = "manga",
            sourceUrl = "", apkFileName = "", apkSize = ""
        )
        assertEquals(plugin, listOf(plugin).englishFallback(MANGA_DEX))
        assertNull(listOf(plugin.copy(isEnabled = false)).englishFallback(MANGA_DEX))
        assertNull(listOf(plugin.copy(isInstalled = false)).englishFallback(MANGA_DEX))
        assertNull(listOf(plugin.copy(pluginType = "video")).englishFallback(MANGA_DEX))
        assertNull(listOf(plugin).englishFallback(MANGA_PILL))

        val fire = plugin.copy(id = MANGA_FIRE, name = "KMangaFire")
        assertEquals(plugin, listOf(fire, plugin).englishFallback(MANGA_DEX))
        assertEquals(fire, listOf(fire, plugin).englishFallback(MANGA_DEX, MANGA_FIRE))
        assertNull(listOf(fire).englishFallback(MANGA_DEX))

        val default = plugin.copy(id = MANGA_DEX)
        val sources = listOf(default, plugin)
        assertEquals(SourceSelection(default, plugin, false), sources.seriesSource(MANGA_DEX, null))
        assertEquals(SourceSelection(default, null, true), sources.seriesSource(MANGA_DEX, MANGA_DEX))
        assertEquals(SourceSelection(plugin, null, true), sources.seriesSource(MANGA_DEX, MANGA_PILL))
        assertEquals(SourceSelection(default, null, false),
            listOf(default, plugin.copy(isEnabled = false)).seriesSource(MANGA_DEX, MANGA_PILL))
    }

    @Test
    fun mangaFireAddsMissingEnglishChaptersAndProvidesAnAlternate() {
        val first = pill.copy(sourceId = MANGA_FIRE, id = "fire-1")
        val second = first.copy(id = "fire-2", number = "2")
        val catalog = combinedCatalog(chapterCatalog(listOf(dex)), chapterCatalog(listOf(first, second)))
        assertEquals(listOf(dex, second), catalog.readingOrder(dex))
        assertEquals(first, catalog.alternateFor(dex))
        assertEquals("MangaFire", second.sourceLabel("MangaDex"))
    }

    @Test
    fun matchesOnlyTheOriginalSeries() {
        val original = Manga("dex", "One Piece", aniList = 30013, mal = 13)
        val correct = original.copy(id = "pill")
        val side = Manga("side", "One Piece Party")
        val color = correct.copy(id = "colored", derivative = true)
        assertEquals(correct, fallbackMatch(original, listOf(side, color, correct)))
        assertNull(fallbackMatch(original, listOf(side, color, correct.copy(mal = 99))))
        assertNull(fallbackMatch(original, listOf(Manga("a", "One Piece"), Manga("b", "ONE PIECE"))))
        assertNull(fallbackMatch(original.copy(derivative = true), listOf(correct)))
    }

    @Test
    fun fillsGapsWithoutReplacingReadableChaptersOrMixingLanguages() {
        val missing = dex.copy(id = "dex-2", number = "2", available = false)
        val third = dex.copy(id = "dex-3", number = "3")
        val french = missing.copy(id = "fr", language = "fr", available = true)
        val second = pill.copy(id = "pill-2", number = "2")
        val thousand = pill.copy(id = "pill-1000", number = "1000")
        val catalog = combinedCatalog(chapterCatalog(listOf(dex, missing, french, third)),
            chapterCatalog(listOf(pill, second, thousand)))
        assertEquals(4, catalog.counts["en"])
        assertEquals(listOf(dex, second, third, thousand), catalog.readingOrder(dex))
        assertEquals(listOf(french), catalog.readingOrder(french))
        assertEquals(pill, catalog.alternateFor(dex))
        assertNull(catalog.alternateFor(french))
        assertNull(catalog.alternateFor(third))
        assertEquals(listOf(dex, second, third, thousand), catalog.readingOrder(second))
    }

    @Test
    fun keiyoushiCanFillAnEnglishGapWithoutReplacingTheOriginalEdition() {
        val alternate = pill.copy(sourceId = KEI_TCB)
        val second = alternate.copy(id = "chapter2", number = "2")
        val catalog = combinedCatalog(chapterCatalog(listOf(dex)),
            chapterCatalog(listOf(alternate, second, second.copy(id = "wrong", number = "3", language = "fr"))))
        assertEquals(alternate, catalog.alternateFor(dex))
        assertEquals(listOf(dex, second), catalog.readingOrder(dex))
        assertEquals(listOf(alternate, second), catalog.readingOrder(alternate))
        assertNull(catalog.alternateFor(alternate))
    }

    @Test
    fun switchesOnceOnMissingPagesAndKeepsWorkingPrimary() = runBlocking {
        val calls = mutableListOf<String>()
        val pages = ChapterPages(listOf(RemotePage("https://example.org/1.jpg", null)))
        val first = resolveChapter(dex, pill) {
            calls.add(it.sourceId)
            pages
        }
        assertEquals(dex, first.chapter)
        assertEquals(listOf(MANGA_DEX), calls)
        calls.clear()
        val replacement = resolveChapter(dex, pill) {
            calls.add(it.sourceId)
            if (it == dex) throw IOException("Removed")
            pages
        }
        assertEquals(listOf(MANGA_DEX, MANGA_PILL), calls)
        assertEquals(pill, replacement.chapter)
    }

    @Test
    fun avoidsVolumeAmbiguityAndSurvivesCatalogOutages() {
        val primary = chapterCatalog(listOf(dex, dex.copy(id = "v2", volume = "2")))
        val backup = chapterCatalog(listOf(pill))
        assertNull(combinedCatalog(primary, backup).alternateFor(dex))
        assertEquals(primary, combinedCatalog(primary, null))
        assertEquals(backup, combinedCatalog(null, backup))
    }
}
