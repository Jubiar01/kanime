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

    @Test
    fun landscapeFullscreenClearsHudControlsAndAdaptsAcrossScreenSizes() {
        val compact = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = true,
            isFullscreen = true,
            viewportWidthDp = 640f,
            viewportHeightDp = 360f,
            areControlsVisible = true
        )
        val phoneHidden = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = true,
            isFullscreen = true,
            viewportWidthDp = 844f,
            viewportHeightDp = 390f,
            areControlsVisible = false
        )
        val phoneVisible = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = true,
            isFullscreen = true,
            viewportWidthDp = 844f,
            viewportHeightDp = 390f,
            areControlsVisible = true
        )
        val phoneHighVisible = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.HIGH,
            isLandscape = true,
            isFullscreen = true,
            viewportWidthDp = 844f,
            viewportHeightDp = 390f,
            areControlsVisible = true
        )
        val tablet = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = true,
            isFullscreen = true,
            viewportWidthDp = 1280f,
            viewportHeightDp = 800f,
            areControlsVisible = false
        )

        // HUD visibility lifts bottom margin cleanly above seekbar + pill dock
        assertTrue(compact.margins.bottom >= 92)
        assertTrue(phoneVisible.margins.bottom > phoneHidden.margins.bottom)
        assertTrue(phoneVisible.margins.bottom >= 106)
        assertTrue(phoneHighVisible.margins.bottom > phoneVisible.margins.bottom)

        // Horizontal cutout & readable line width margins scale across screen sizes
        assertTrue(phoneHidden.margins.horizontal >= 72)
        assertTrue(tablet.margins.horizontal > phoneHidden.margins.horizontal)

        // Text pixel size stays constant when controls show/hide instead of shrinking
        val hiddenContentH = 390f - phoneHidden.margins.top - phoneHidden.margins.bottom
        val visibleContentH = 390f - phoneVisible.margins.top - phoneVisible.margins.bottom
        assertEquals(
            phoneHidden.fractionalTextSize * hiddenContentH,
            phoneVisible.fractionalTextSize * visibleContentH,
            0.25f
        )

        // Tablet subtitles stay proportionally compressed instead of oversized linear growth
        val phoneCaptionDp = phoneHidden.fractionalTextSize * hiddenContentH
        val tabletContentH = 800f - tablet.margins.top - tablet.margins.bottom
        val tabletCaptionDp = tablet.fractionalTextSize * tabletContentH
        assertTrue(tabletCaptionDp > phoneCaptionDp)
        assertTrue(tabletCaptionDp < 40f)
    }

    @Test
    fun landscapeInlinePlayerKeepsCompactMarginsWithoutFullscreenHudFloor() {
        val inlineLandscape = resolveCaptionLayout(
            textSize = CaptionTextSize.MEDIUM,
            position = CaptionPosition.NORMAL,
            isLandscape = true,
            isFullscreen = false,
            viewportWidthDp = 460f,
            viewportHeightDp = 259f,
            areControlsVisible = true
        )
        assertFalse(inlineLandscape.useFixedSpTextSize)
        assertTrue(inlineLandscape.margins.bottom <= 20)
        assertTrue(inlineLandscape.margins.horizontal in 14..32)
    }
}
