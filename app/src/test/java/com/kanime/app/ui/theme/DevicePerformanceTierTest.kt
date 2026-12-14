package com.kanime.app.ui.theme

import androidx.compose.animation.core.SnapSpec
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePerformanceTierTest {

    @Test
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    fun lowTierAndReducedMotionSkipMaterialTransitions() {
        for (tier in PerformanceTier.entries) {
            for (reduced in listOf(false, true)) {
                val motion = kanimeMotionScheme(tier, reduced)
                val instant = tier == PerformanceTier.LOW || reduced
                assertEquals(instant, motion.defaultSpatialSpec<Float>() is SnapSpec)
                assertEquals(instant, motion.fastEffectsSpec<Float>() is SnapSpec)
            }
        }
    }

    @Test
    fun lowTierBoundsImageDensityWithoutUpscaling() {
        assertEquals(2f, imageDecodeDensity(3.5f, lowPower = true), 0f)
        assertEquals(1.5f, imageDecodeDensity(1.5f, lowPower = true), 0f)
        assertEquals(3.5f, imageDecodeDensity(3.5f, lowPower = false), 0f)
    }

    @Test
    fun lowRamFlagForcesLowTier() {
        val tier = DevicePerformanceTier.classify(
            totalRamGb = 8.0,
            isLowRamDevice = true,
            cpuCores = 8,
            sdkInt = 33
        )
        assertEquals(PerformanceTier.LOW, tier)
    }

    @Test
    fun olderAndroidPrePieForcesLowTier() {
        val tier = DevicePerformanceTier.classify(
            totalRamGb = 6.0,
            isLowRamDevice = false,
            cpuCores = 8,
            sdkInt = 27
        )
        assertEquals(PerformanceTier.LOW, tier)
    }

    @Test
    fun sub45GbOrQuadCoreMidRamIsLowTier() {
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceTier.classify(totalRamGb = 3.8, isLowRamDevice = false, cpuCores = 8, sdkInt = 33)
        )
        assertEquals(
            PerformanceTier.LOW,
            DevicePerformanceTier.classify(totalRamGb = 5.5, isLowRamDevice = false, cpuCores = 4, sdkInt = 31)
        )
    }

    @Test
    fun midRangeAndFlagshipTiersClassifyAccurately() {
        assertEquals(
            PerformanceTier.MID,
            DevicePerformanceTier.classify(totalRamGb = 6.0, isLowRamDevice = false, cpuCores = 8, sdkInt = 33)
        )
        assertEquals(
            PerformanceTier.HIGH,
            DevicePerformanceTier.classify(totalRamGb = 8.0, isLowRamDevice = false, cpuCores = 8, sdkInt = 33)
        )
    }

    @Test
    fun bufferAndImageProfilesScaleConservativeOnLowerTiers() {
        val lowBuf = DevicePerformanceTier.playbackBufferProfile(PerformanceTier.LOW)
        val midBuf = DevicePerformanceTier.playbackBufferProfile(PerformanceTier.MID)
        val highBuf = DevicePerformanceTier.playbackBufferProfile(PerformanceTier.HIGH)

        assertTrue(lowBuf.maxBufferMs < midBuf.maxBufferMs)
        assertTrue(midBuf.maxBufferMs < highBuf.maxBufferMs)
        assertTrue(lowBuf.bufferForPlaybackMs < highBuf.bufferForPlaybackMs)

        val lowImgLegacy = DevicePerformanceTier.imageLoaderProfile(PerformanceTier.LOW, sdkInt = 27)
        val lowImgModern = DevicePerformanceTier.imageLoaderProfile(PerformanceTier.LOW, sdkInt = 28)
        val midImg = DevicePerformanceTier.imageLoaderProfile(PerformanceTier.MID, sdkInt = 33)
        val highImg = DevicePerformanceTier.imageLoaderProfile(PerformanceTier.HIGH, sdkInt = 33)

        assertTrue(lowImgModern.memoryCachePercent < midImg.memoryCachePercent)
        assertTrue(midImg.memoryCachePercent < highImg.memoryCachePercent)
        assertTrue(lowImgModern.diskCacheSizeBytes < midImg.diskCacheSizeBytes)
        assertTrue(midImg.diskCacheSizeBytes < highImg.diskCacheSizeBytes)
        assertEquals(0, lowImgModern.crossfadeMs)
        assertTrue(lowImgModern.allowRgb565)
        assertFalse(highImg.allowRgb565)
        assertFalse(lowImgLegacy.allowHardwareBitmaps)
        assertTrue(lowImgModern.allowHardwareBitmaps)
    }
}
