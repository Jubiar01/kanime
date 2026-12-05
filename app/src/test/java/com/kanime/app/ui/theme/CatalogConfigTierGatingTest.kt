package com.kanime.app.ui.theme

import android.app.ActivityManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CatalogConfigTierGatingTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DevicePerformanceTier.resetCacheForTests()
        CatalogConfig.resetForTests()
        context.getSharedPreferences("kanime_catalog_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        CatalogConfig.resetForTests()
        DevicePerformanceTier.resetCacheForTests()
        context.getSharedPreferences("kanime_catalog_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun lowTierDeviceDisablesDefaultShadersAndUsesFastPreset() {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Shadows.shadowOf(am).setIsLowRamDevice(true)

        CatalogConfig.init(context)

        assertTrue(DevicePerformanceTier.isLowTier(context))
        assertFalse(CatalogConfig.animeUpscaleEnabled)
        assertFalse(CatalogConfig.animeLineSharpening)
        assertFalse(CatalogConfig.animeDebandEnabled)
        assertEquals(AnimeUpscaleQuality.FAST, CatalogConfig.animeUpscaleQuality)
    }

    @Test
    fun midHighTierDeviceEnablesTrainedKAnimeCnnByDefault() {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val shadowAm = Shadows.shadowOf(am)
        shadowAm.setIsLowRamDevice(false)
        shadowAm.setMemoryInfo(
            ActivityManager.MemoryInfo().apply {
                totalMem = 8L * 1024L * 1024L * 1024L
                availMem = 4L * 1024L * 1024L * 1024L
            }
        )

        CatalogConfig.init(context)

        assertFalse(DevicePerformanceTier.isLowTier(context))
        assertTrue(CatalogConfig.animeUpscaleEnabled)
        assertTrue(CatalogConfig.animeLineSharpening)
        assertTrue(CatalogConfig.animeDebandEnabled)
        assertEquals(AnimeUpscaleQuality.KANIME_CNN, CatalogConfig.animeUpscaleQuality)
    }
}
