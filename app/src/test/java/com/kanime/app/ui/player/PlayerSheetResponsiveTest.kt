package com.kanime.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.kanime.app.ui.theme.KAnimeTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression coverage for [PlayerModalSheetShell]'s `isWide` flag.
 *
 * The shell's `maxWidth` parameter (580dp default) used to shadow the measured width inside
 * BoxWithConstraints, so every portrait sheet reported `isWide = true`, even on a 360dp phone,
 * and two-column layouts were squeezed into phone-width sheets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class PlayerSheetResponsiveTest {
    @get:Rule
    val compose = createComposeRule()

    private fun measureIsWide(widthDp: Int, heightDp: Int, isLandscape: Boolean): Boolean {
        var isWide: Boolean? = null
        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(width = widthDp.dp, height = heightDp.dp)) {
                    PlayerModalSheetShell(
                        title = "Playback Speed",
                        icon = Icons.Default.Speed,
                        isLandscape = isLandscape,
                        onDismiss = {}
                    ) { wide ->
                        isWide = wide
                    }
                }
            }
        }
        compose.waitForIdle()
        return requireNotNull(isWide) { "sheet content was never composed" }
    }

    @Config(sdk = [35], qualifiers = "en-w360dp-h800dp")
    @Test
    fun portraitPhoneSheetIsNotWide() {
        assertFalse(measureIsWide(widthDp = 360, heightDp = 800, isLandscape = false))
    }

    @Config(sdk = [35], qualifiers = "en-w412dp-h915dp")
    @Test
    fun largePortraitPhoneSheetIsStillNotWide() {
        assertFalse(measureIsWide(widthDp = 412, heightDp = 915, isLandscape = false))
    }

    @Config(sdk = [35], qualifiers = "en-w820dp-h1180dp")
    @Test
    fun portraitTabletSheetIsWide() {
        assertTrue(measureIsWide(widthDp = 820, heightDp = 1180, isLandscape = false))
    }

    @Config(sdk = [35], qualifiers = "en-w844dp-h390dp")
    @Test
    fun landscapePhoneSheetIsWide() {
        assertTrue(measureIsWide(widthDp = 844, heightDp = 390, isLandscape = true))
    }

    @Config(sdk = [35], qualifiers = "en-w400dp-h360dp")
    @Test
    fun veryNarrowLandscapeWindowFallsBackToSingleColumn() {
        // e.g. landscape split-screen: not enough width for a two-column sheet
        assertFalse(measureIsWide(widthDp = 400, heightDp = 360, isLandscape = true))
    }
}
