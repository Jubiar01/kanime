package com.kanime.app.ui

import com.kanime.app.data.anilist.Account
import com.kanime.app.data.anilist.Media
import com.kanime.app.data.anilist.target
import com.kanime.app.data.model.Anime
import com.kanime.app.ui.screens.ListPage
import com.kanime.app.ui.screens.ListViewModel
import com.kanime.app.ui.screens.playableAnime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AniListNavigationTest {
    private val show = Media(9, false, 102, "Example", "", "TV", 2025, "WINTER",
        12, "FINISHED", 0, 0, "", "")

    @Test fun animeUsesNativeDetailsAndRestoresTheFilteredLibrary() {
        val vm = ListViewModel()
        vm.open(ListPage.Settings)
        vm.openLibrary(false)
        vm.filter = "Watching"
        vm.query = "example"
        var opened: Anime? = null
        vm.openTitle(show) { opened = it }
        assertEquals("mal_102", opened?.id)
        assertEquals(show, vm.openedMedia(requireNotNull(opened).target()))
        assertTrue(vm.stack.isEmpty())
        vm.open(ListPage.Edit(show))
        vm.back()
        assertTrue(vm.stack.isEmpty())
        vm.detailClosed()
        assertEquals(listOf(ListPage.Settings, ListPage.Library), vm.stack.toList())
        assertEquals("Watching", vm.filter)
        assertEquals("example", vm.query)
        assertNull(vm.openedMedia(show.anime().target()))
    }

    @Test fun localMatchesPreferHistoryThenBookmarksAndNeverJustTheTitle() {
        val history = show.anime().copy(id = "provider:history")
        val saved = show.anime().copy(id = "provider:bookmark")
        val account = Account(matches = mapOf(history.target().local to show, saved.target().local to show))
        assertSame(history, account.playableAnime(show, sequenceOf(history), listOf(saved)))
        assertSame(saved, account.playableAnime(show, emptySequence(), listOf(saved)))
        val other = show.copy(id = 10, mal = null)
        assertEquals("al_10", account.playableAnime(other, sequenceOf(history), listOf(saved)).id)
    }

    @Test fun mangaKeepsChapterNavigationAndDisconnectClearsReturnState() {
        val vm = ListViewModel()
        val manga = show.copy(manga = true)
        vm.openTitle(manga) { fail("Manga should open its chapter panel") }
        assertEquals(ListPage.Detail(manga), vm.stack.last())
        vm.openTitle(show) {}
        vm.reset()
        vm.detailClosed()
        assertTrue(vm.stack.isEmpty())
    }
}
