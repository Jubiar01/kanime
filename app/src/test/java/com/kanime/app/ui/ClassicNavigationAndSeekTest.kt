package com.kanime.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.kanime.app.WarmTabHost
import com.kanime.app.ui.components.KanimeNavItem
import com.kanime.app.ui.components.KanimeNavigationBar
import com.kanime.app.ui.player.PlayerSeekBar
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.viewmodel.NavTab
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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClassicNavigationAndSeekTest {
    @get:Rule val compose = createComposeRule()

    @Test fun classicReturnsToHome() = switchTabs(lowPower = false)
    @Test fun classicReturnsToHomeWithoutMotion() = switchTabs(lowPower = true)

    private fun switchTabs(lowPower: Boolean) {
        var current by mutableStateOf(NavTab.HOME)
        val items = listOf(
            KanimeNavItem("HOME", "Home", Icons.Default.Home, Icons.Default.Home),
            KanimeNavItem("EXPLORE", "Explore", Icons.Default.Explore, Icons.Default.Explore)
        )
        compose.setContent {
            KAnimeTheme(updateSystemBars = false) {
                CompositionLocalProvider(
                    LocalLowPowerDevice provides lowPower,
                    LocalReducedMotion provides lowPower
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).background(Color.Black).testTag("content")) {
                            WarmTabHost(current) { tab, _ ->
                                // A transparent home page exposes any retained Explore layer.
                                val color = if (tab == NavTab.HOME) Color.Transparent else Color.Red
                                Box(Modifier.fillMaxSize().background(color)) { Text(tab.name) }
                            }
                        }
                        KanimeNavigationBar(items, current.name, { current = NavTab.valueOf(it) })
                    }
                }
            }
        }
        repeat(3) {
            compose.onNodeWithContentDescription("Explore").performClick().assertIsSelected()
            compose.onNodeWithText("EXPLORE").assertIsDisplayed()
            assertEquals(Color.Red, compose.onNodeWithTag("content").captureToImage().toPixelMap()[80, 80])
            compose.onNodeWithContentDescription("Home").performClick().assertIsSelected()
            compose.onNodeWithText("HOME").assertIsDisplayed()
            assertEquals(Color.Black, compose.onNodeWithTag("content").captureToImage().toPixelMap()[80, 80])
        }
    }

    @Test fun timelineWaitsForDurationAndCancelsWithoutSeeking() {
        var duration by mutableStateOf(0L)
        val seeks = mutableListOf<Long>()
        val scrubbing = mutableListOf<Boolean>()
        compose.setContent {
            KAnimeTheme(updateSystemBars = false) {
                PlayerSeekBar(
                    positionProvider = { 0L },
                    durationProvider = { duration },
                    onSeek = { seeks.add(it) },
                    onScrubbingChanged = { scrubbing.add(it) }
                )
            }
        }
        val bar = compose.onNodeWithContentDescription("Seek bar")
        bar.performTouchInput { click(center) }
        bar.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(!it(0.5f)) }
        duration = 120_000L
        compose.waitForIdle()
        bar.performTouchInput {
            down(Offset(40f, 16f))
            moveTo(Offset(180f, 16f))
            cancel()
        }
        assertTrue(seeks.isEmpty())
        assertEquals(listOf(true, false), scrubbing)
    }

    @Test fun timelineDrawsWaveAndCommitsOnceOnRelease() {
        val seeks = mutableListOf<Long>()
        val scrubbing = mutableListOf<Boolean>()
        compose.setContent {
            KAnimeTheme(darkTheme = true, dynamicColor = false, updateSystemBars = false) {
                PlayerSeekBar(
                    positionProvider = { 90_000L },
                    durationProvider = { 450_000L },
                    onSeek = { seeks.add(it) },
                    onScrubbingChanged = { scrubbing.add(it) },
                    modifier = Modifier.width(304.dp).background(Color.Black)
                )
            }
        }
        val bar = compose.onNodeWithContentDescription("Seek bar").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("01:30").assertIsDisplayed()
        compose.onNodeWithText("07:30").performClick()
        compose.onNodeWithText("−06:00").assertIsDisplayed()
        val pixels = bar.captureToImage().toPixelMap()
        assertTrue(pixels[7, 18].red > pixels[7, 13].red)
        assertTrue(pixels[18, 13].red > pixels[18, 18].red)
        assertTrue(pixels[62, 5].red > 0.5f)
        assertTrue(pixels[100, 16].red < pixels[62, 16].red)
        bar.performTouchInput {
            down(Offset(62f, 16f))
            moveTo(Offset(110f, 16f))
            moveTo(Offset(152f, 16f))
        }
        assertTrue(seeks.isEmpty())
        bar.performTouchInput { up() }
        assertEquals(listOf(true, false), scrubbing)
        assertEquals(listOf(225_000L), seeks)
        bar.performTouchInput { click(Offset(2f, 16f)) }
        bar.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        assertEquals(listOf(225_000L, 0L, 450_000L), seeks)
    }
}
