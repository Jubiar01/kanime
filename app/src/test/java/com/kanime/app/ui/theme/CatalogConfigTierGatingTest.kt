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
    fun freshInstallsDefaultToSafePlaybackWithoutGpuShaders() {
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
    fun midHighTierDevicesAlsoDefaultToSafePlayback() {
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

        // The heavy Anime4K pipeline froze playback on mid-range GPUs, so it is opt-in only.
        assertFalse(DevicePerformanceTier.isLowTier(context))
        assertFalse(CatalogConfig.animeUpscaleEnabled)
        assertFalse(CatalogConfig.animeLineSharpening)
        assertFalse(CatalogConfig.animeDebandEnabled)
    }

    @Test
    fun v3MigrationRollsBackTheAutoEnabledHeavyPipeline() {
        val prefs = context.getSharedPreferences("kanime_catalog_prefs", Context.MODE_PRIVATE)
        // Exactly what the v2 (gpu-tier gated) migration wrote on mid/high tier devices.
        prefs.edit()
            .putBoolean("kanime_gpu_tier_gated_v2", true)
            .putBoolean("anime4k_upscale_enabled", true)
            .putBoolean("anime_line_sharpening", true)
            .putBoolean("anime4k_deband_enabled", true)
            .putString("anime4k_upscale_quality", AnimeUpscaleQuality.KANIME_CNN.id)
            .commit()

        CatalogConfig.init(context)

        assertFalse(CatalogConfig.animeUpscaleEnabled)
        assertFalse(CatalogConfig.animeLineSharpening)
        assertFalse(CatalogConfig.animeDebandEnabled)
        assertEquals(AnimeUpscaleQuality.FAST, CatalogConfig.animeUpscaleQuality)
        assertTrue(prefs.getBoolean("kanime_enhancement_safe_defaults_v3", false))
    }

    @Test
    fun v3MigrationKeepsUserChosenEnhancementSettings() {
        val prefs = context.getSharedPreferences("kanime_catalog_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("kanime_gpu_tier_gated_v2", true)
            .putBoolean("anime4k_upscale_enabled", true)
            .putBoolean("anime_line_sharpening", true)
            .putBoolean("anime4k_deband_enabled", true)
            .putString("anime4k_upscale_quality", AnimeUpscaleQuality.ULTRA.id)
            .commit()

        CatalogConfig.init(context)

        assertTrue(CatalogConfig.animeUpscaleEnabled)
        assertTrue(CatalogConfig.animeLineSharpening)
        assertTrue(CatalogConfig.animeDebandEnabled)
        assertEquals(AnimeUpscaleQuality.ULTRA, CatalogConfig.animeUpscaleQuality)
    }

    @Test
    fun v3MigrationRunsOnlyOnce() {
        val prefs = context.getSharedPreferences("kanime_catalog_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean("kanime_gpu_tier_gated_v2", true)
            .putBoolean("anime4k_upscale_enabled", true)
            .putBoolean("anime_line_sharpening", true)
            .putString("anime4k_upscale_quality", AnimeUpscaleQuality.KANIME_CNN.id)
            .putBoolean("kanime_enhancement_safe_defaults_v3", true) // already migrated
            .commit()

        CatalogConfig.init(context)

        // Already migrated: user re-enabled the preset themselves, respect it.
        assertTrue(CatalogConfig.animeUpscaleEnabled)
        assertTrue(CatalogConfig.animeLineSharpening)
        assertEquals(AnimeUpscaleQuality.KANIME_CNN, CatalogConfig.animeUpscaleQuality)
        assertFalse(CatalogConfig.smoothMotion60Fps)
    }

    @Test
    fun smoothMotion60FpsDefaultsOffAndPersistsUserToggle() {
        CatalogConfig.init(context)
        assertFalse(CatalogConfig.smoothMotion60Fps)

        CatalogConfig.setSmoothMotion60Fps(true)
        assertTrue(CatalogConfig.smoothMotion60Fps)

        CatalogConfig.resetForTests()
        CatalogConfig.init(context)
        assertTrue(CatalogConfig.smoothMotion60Fps)
    }
}
