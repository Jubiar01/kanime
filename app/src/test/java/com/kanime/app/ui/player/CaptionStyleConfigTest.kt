package com.kanime.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionStyleConfigTest {

    @Test
    fun captionMarginsProvideComfortableEdgeAndBottomSpacingAcrossModes() {
        val landscapeLow = computeCaptionViewMarginsDp(CaptionPosition.LOW, isLandscape = true, isInPip = false)
        val landscapeNormal = computeCaptionViewMarginsDp(CaptionPosition.NORMAL, isLandscape = true, isInPip = false)
        val landscapeHigh = computeCaptionViewMarginsDp(CaptionPosition.HIGH, isLandscape = true, isInPip = false)
        val portraitInline = computeCaptionViewMarginsDp(CaptionPosition.NORMAL, isLandscape = false, isInPip = false, isFullscreen = false)
        val portraitFullscreen = computeCaptionViewMarginsDp(
            position = CaptionPosition.NORMAL,
            isLandscape = false,
            isInPip = false,
            isFullscreen = true,
            viewportWidthDp = 390f,
            viewportHeightDp = 844f,
            videoAspectRatio = 16f / 9f
        )
        val pipMargins = computeCaptionViewMarginsDp(CaptionPosition.NORMAL, isLandscape = false, isInPip = true)

        assertTrue(landscapeLow.horizontal >= 24)
        assertTrue(landscapeLow.bottom >= 16)
        assertTrue(landscapeNormal.bottom > landscapeLow.bottom)
        assertTrue(landscapeHigh.bottom > landscapeNormal.bottom)
        assertTrue(portraitInline.horizontal >= 16)
        assertTrue(portraitInline.bottom >= 12)
        assertTrue(portraitFullscreen.bottom > portraitInline.bottom)
        assertTrue(pipMargins.bottom < portraitInline.bottom)
    }

    @Test
    fun portraitFullscreenSubtitleSizesStayCompactAndAnchorRightBelowVideo() {
        val resolved = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = false,
            isFullscreen = true,
            viewportWidthDp = 390f,
            viewportHeightDp = 844f,
            videoAspectRatio = 16f / 9f,
            areControlsVisible = true
        )
        val videoBottomBarDp = ((844f - (390f / (16f / 9f))) / 2f).toInt()
        assertTrue(resolved.useFixedSpTextSize)
        assertTrue(resolved.textSizeSp in 13f..17f)
        assertEquals(0f, resolved.bottomPaddingFraction, 0.0001f)
        assertTrue(resolved.margins.bottom < videoBottomBarDp)
        assertTrue(resolved.margins.bottom >= 182)

        val highResolved = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.HIGH,
            isLandscape = false,
            isFullscreen = true,
            viewportWidthDp = 390f,
            viewportHeightDp = 844f,
            videoAspectRatio = 16f / 9f
        )
        assertTrue(highResolved.margins.bottom > videoBottomBarDp)

        val landscapeResolved = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = true
        )
        assertFalse(landscapeResolved.useFixedSpTextSize)
    }

    @Test
    fun captionPositionsScaleUpwardFromLowToHigh() {
        assertTrue(CaptionPosition.LOW.bottomPaddingFraction >= 0.06f)
        assertTrue(CaptionPosition.NORMAL.bottomPaddingFraction > CaptionPosition.LOW.bottomPaddingFraction)
        assertTrue(CaptionPosition.HIGH.bottomPaddingFraction > CaptionPosition.NORMAL.bottomPaddingFraction)
    }
}
