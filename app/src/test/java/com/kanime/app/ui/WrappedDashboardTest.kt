package com.kanime.app.ui

import android.content.Context
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.stats.ActivityDay
import com.kanime.app.data.stats.RecapPalette
import com.kanime.app.data.stats.YearStats
import com.kanime.app.data.stats.monthlyWatchMs
import com.kanime.app.data.stats.recap
import com.kanime.app.ui.screens.WrappedDashboard
import com.kanime.app.ui.theme.KAnimeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class WrappedDashboardTest {
    @get:Rule val compose = createComposeRule()

    private val sample = YearStats(
        year = 2026, since = "2026-01-05",
        days = mapOf(
            "2026-01-05" to ActivityDay(ms = 600_000L),
            "2026-11-09" to ActivityDay(ms = 1_800_000L, episodes = 2, chapters = 3),
            "2026-11-10" to ActivityDay(ms = 1_200_000L)
        ),
        genres = listOf("Fantasy", "Adventure"), studios = listOf("Bones"),
        current = 0, longest = 2
    )

    @Test
    fun dashboardShowsSelectedYearAndOpensTheRecapForItsData() {
        var selectedYear = 2026
        var share: YearStats? = null
        compose.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false) {
                WrappedDashboard(
                    year = selectedYear, currentYear = 2026, currentMonth = Calendar.DECEMBER,
                    data = sample, tracking = true, error = null, loadFailed = false,
                    onYearSelected = { selectedYear = it }, onRetry = {}, onShare = { share = it }, onBack = {}
                )
            }
        }
        compose.onNodeWithText("1.0").assertIsDisplayed()
        compose.onNodeWithContentDescription("Previous month").performClick()
        compose.onNodeWithText("November").assertIsDisplayed()
        compose.onNodeWithContentDescription("2026-11-09", substring = true).performClick()
        compose.onNodeWithText("30 minutes · 2 episodes · 3 chapters", substring = true).assertExists()
        compose.onNodeWithText("Fantasy").performScrollTo().performClick()
        compose.onNodeWithText("Adventure").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Share my Wrapped").performScrollTo().performClick()
        compose.runOnIdle { assertSame(sample, share) }
        compose.onNodeWithContentDescription("Choose year").performScrollTo().performClick()
        compose.onNodeWithText("2025").performClick()
        compose.runOnIdle { assertEquals(2025, selectedYear) }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun exportUsesMonthlyTotalsAndTheSuppliedPalette() {
        val monthly = sample.monthlyWatchMs()
        assertEquals(12, monthly.size)
        assertEquals(3_000_000L, monthly[Calendar.NOVEMBER])
        assertEquals(0L, monthly[Calendar.DECEMBER])
        assertEquals(sample.ms, monthly.sum())
        val palette = RecapPalette(Color.BLACK, Color.WHITE, Color.CYAN, Color.LTGRAY,
            Color.DKGRAY, Color.GRAY, Color.BLUE)
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        val bitmap = sample.recap(palette, resources)
        try {
            assertEquals(1080, bitmap.width)
            assertEquals(1920, bitmap.height)
            assertEquals(palette.background, bitmap.getPixel(0, 1919))
            assertEquals(palette.panel, bitmap.getPixel(100, 720))
        } finally {
            bitmap.recycle()
        }
    }
}
