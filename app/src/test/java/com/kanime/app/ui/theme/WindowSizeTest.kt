package com.kanime.app.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowSizeTest {

    @Test
    fun narrowPhoneUsesTightSpacingAndBottomNav() {
        val window = KanimeWindowSize(
            widthSizeClass = KanimeWindowWidthSizeClass.Compact,
            heightSizeClass = KanimeWindowHeightSizeClass.Medium,
            screenWidthDp = 320,
            screenHeightDp = 640,
            isLandscape = false
        )
        assertTrue(window.isCompactWidth)
        assertFalse(window.useNavigationRail)
        assertFalse(window.useTwoPaneDetail)
        assertEquals(KanimeSpacing.md, window.horizontalPadding)
        assertEquals(128.dp, window.cardWidth)
        assertEquals(124.dp, window.gridMinCellSize)
    }

    @Test
    fun standardPhonePortraitUsesBottomNavAndSinglePaneDetail() {
        val window = KanimeWindowSize(
            widthSizeClass = KanimeWindowWidthSizeClass.Compact,
            heightSizeClass = KanimeWindowHeightSizeClass.Medium,
            screenWidthDp = 390,
            screenHeightDp = 844,
            isLandscape = false
        )
        assertFalse(window.isCompactWidth)
        assertFalse(window.useNavigationRail)
        assertFalse(window.useTwoPaneDetail)
        assertEquals(KanimeSpacing.lg, window.horizontalPadding)
        assertEquals(148.dp, window.cardWidth)
        assertEquals(142.dp, window.gridMinCellSize)
    }

    @Test
    fun shortPhoneLandscapeUsesNavigationRailButAvoidsTwoPaneDetail() {
        val window = KanimeWindowSize(
            widthSizeClass = KanimeWindowWidthSizeClass.Medium,
            heightSizeClass = KanimeWindowHeightSizeClass.Compact,
            screenWidthDp = 844,
            screenHeightDp = 390,
            isLandscape = true
        )
        assertTrue(window.useNavigationRail)
        assertFalse(window.useTwoPaneDetail)
    }

    @Test
    fun unfoldedFoldableUsesNavigationRailAndTwoPaneDetail() {
        val window = KanimeWindowSize(
            widthSizeClass = KanimeWindowWidthSizeClass.Medium,
            heightSizeClass = KanimeWindowHeightSizeClass.Medium,
            screenWidthDp = 674,
            screenHeightDp = 841,
            isLandscape = false
        )
        assertTrue(window.useNavigationRail)
        assertTrue(window.useTwoPaneDetail)
        assertEquals(KanimeSpacing.xl, window.horizontalPadding)
    }

    @Test
    fun tabletUsesExpandedSpacingRailAndTwoPaneDetail() {
        val window = KanimeWindowSize(
            widthSizeClass = KanimeWindowWidthSizeClass.Expanded,
            heightSizeClass = KanimeWindowHeightSizeClass.Medium,
            screenWidthDp = 1280,
            screenHeightDp = 800,
            isLandscape = true
        )
        assertTrue(window.useNavigationRail)
        assertTrue(window.useTwoPaneDetail)
        assertEquals(KanimeSpacing.xxl, window.horizontalPadding)
    }
}
