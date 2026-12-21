package com.kanime.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.manga.Chapter
import com.kanime.app.data.manga.MANGA_DEX
import com.kanime.app.data.manga.Manga
import com.kanime.app.data.manga.ReadingEntry
import com.kanime.app.data.manga.ReadingSeries
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.ui.screens.ContinueReadingSection
import com.kanime.app.ui.screens.ReadingShelf
import com.kanime.app.ui.screens.DetailSourceSelectorBar
import com.kanime.app.ui.screens.DetailTabBar
import com.kanime.app.ui.screens.SourceAvailabilityState
import com.kanime.app.ui.screens.SourcePickerSheetBody
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.ThemeStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class DetailControlsTest {
    @get:Rule val compose = createComposeRule()

    private fun capture(name: String) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        java.io.File("build/detail-$name.png").outputStream().use {
            image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tabsKeepSelectionAndSwitchActionAcrossThemes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = ThemePreferences.themeStyleFlow.value
        var selected by mutableIntStateOf(0)
        var switches = 0
        var dark by mutableStateOf(false)
        compose.setContent {
            KAnimeTheme(darkTheme = dark, dynamicColor = false, updateSystemBars = false) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        DetailTabBar(selected) { selected = it }
                        DetailSourceSelectorBar("KAnikoto", SourceAvailabilityState.Available("KAnikoto", 12), { switches++ })
                    }
                }
            }
        }
        try {
            for (style in ThemeStyle.entries) {
                ThemePreferences.setThemeStyle(context, style)
                dark = style != ThemeStyle.CLASSIC
                compose.waitForIdle()
                listOf("Episodes", "Manga", "Details", "More").forEachIndexed { index, label ->
                    val tab = compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                    tab.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick().assertIsSelected()
                    assertEquals(index, selected)
                    if (index == 0) capture(style.id)
                }
                compose.onNodeWithText("Switch").performClick()
            }
            assertEquals(ThemeStyle.entries.size, switches)
        } finally {
            ThemePreferences.setThemeStyle(context, original)
        }
    }

    @Test
    @Config(qualifiers = "en-w320dp-h640dp-mdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun largeTextOnSmallPhoneKeepsEveryControlReachable() {
        var selected by mutableIntStateOf(0)
        var opened = false
        compose.setContent {
            KAnimeTheme(updateSystemBars = false) {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f), LocalLowPowerDevice provides true) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        DetailTabBar(selected) { selected = it }
                        DetailSourceSelectorBar("A long plugin name", SourceAvailabilityState.Checking("Test"), { opened = true })
                    }
                }
            }
        }
        capture("narrow")
        compose.onNodeWithText("Manga").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithText("More").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithText("Episodes").performScrollTo().assertIsDisplayed().performClick().assertIsSelected()
        compose.onNodeWithText("Switch").performClick()
        assertTrue(opened)
    }

    private fun plugin(name: String, installed: Boolean = true, enabled: Boolean = true) =
        AnimeSourcePlugin(
            name, name, "com.example.$name", "1.0", author = "KAnime", description = "Source $name",
            isInstalled = installed, isEnabled = enabled, sourceUrl = "", apkFileName = "", apkSize = ""
        )

    @Test
    fun continueReadingShowsSavedPageAndOpensHistorySeparately() {
        val entry = ReadingEntry(
            ReadingSeries("anime", MANGA_DEX, Manga("series", "Sample manga"), true),
            Chapter("chapter", "1", "", "", "", sourceId = MANGA_DEX), 3, 10, null
        )
        var opened: ReadingEntry? = null
        var history = false
        compose.setContent {
            KAnimeTheme(updateSystemBars = false) {
                ContinueReadingSection(ReadingShelf(listOf(entry), { opened = it }, { history = true }), 12.dp)
            }
        }
        compose.onNodeWithText("Continue Reading").assertIsDisplayed()
        compose.onNodeWithText("Page 4 of 10 · EN").assertIsDisplayed()
        compose.onNodeWithText("Sample manga").performClick()
        assertEquals(entry, opened)
        compose.onNodeWithText("Reading history").performClick()
        assertTrue(history)
    }

    @Test
    fun mangaPickerOffersAutoAndOnlyReadyMangaPluginsCanBeSelected() {
        val ready = plugin("KMangaDex").copy(pluginType = "manga")
        val disabled = plugin("KMangaPill", enabled = false).copy(pluginType = "manga")
        var chosen by mutableStateOf("")
        compose.setContent {
            KAnimeTheme(updateSystemBars = false) {
                SourcePickerSheetBody(
                    listOf(ready, disabled), chosen, SourceAvailabilityState.Checking("Auto"),
                    onSelectPlugin = { chosen = it.id }, onDismiss = {}, onManagePlugins = {},
                    onAuto = { chosen = "" }
                )
            }
        }
        compose.onNodeWithText("Choose manga source").assertIsDisplayed()
        compose.onNodeWithText("Auto").assertIsSelected()
        compose.onNodeWithText("KMangaPill").assertIsNotEnabled()
        compose.onNodeWithText("Ready (1)").performClick()
        compose.onNodeWithText("KMangaPill").assertDoesNotExist()
        compose.onNodeWithText("KMangaDex").performClick().assertIsSelected()
        compose.onNodeWithText("Auto").performClick().assertIsSelected()
        assertEquals("", chosen)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun sourcePickerFiltersAndOnlySwitchesToReadyPlugins() {
        val plugins = listOf(plugin("AnimeKai"), plugin("Offline", enabled = false), plugin("Missing", installed = false), plugin("KAnikoto"))
        var chosen: String? = null
        var closed = false
        var managed = false
        compose.setContent {
            KAnimeTheme(darkTheme = true, dynamicColor = false, updateSystemBars = false) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    SourcePickerSheetBody(
                        plugins, "KAnikoto", SourceAvailabilityState.Available("KAnikoto", 12),
                        onSelectPlugin = { chosen = it.id },
                        onDismiss = { closed = true },
                        onManagePlugins = { managed = true }
                    )
                }
            }
        }
        capture("picker")
        val active = compose.onNodeWithText("KAnikoto").assertIsSelected()
        val other = compose.onNodeWithText("AnimeKai")
        assertTrue(active.fetchSemanticsNode().positionInRoot.y < other.fetchSemanticsNode().positionInRoot.y)
        active.performClick()
        assertTrue(closed && chosen == null)
        compose.onNodeWithText("Offline").assertIsNotEnabled()
        compose.onNodeWithText("Missing").assertIsNotEnabled()
        compose.onNodeWithText("Ready (2)").performClick()
        compose.onNodeWithText("Offline").assertDoesNotExist()
        compose.onNodeWithText("Missing").assertDoesNotExist()
        compose.onNodeWithContentDescription("Filter plugins…").performTextInput("notfound")
        compose.onNodeWithText("No matching plugins").assertIsDisplayed()
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNodeWithContentDescription("Filter plugins…").performTextInput("kai")
        active.assertDoesNotExist()
        other.performClick()
        assertEquals("AnimeKai", chosen)
        compose.onNodeWithContentDescription("Manage plugins").performClick()
        assertTrue(managed)
    }
}
