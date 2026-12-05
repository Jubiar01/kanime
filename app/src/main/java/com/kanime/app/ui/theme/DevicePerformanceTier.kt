package com.kanime.app.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build

enum class PerformanceTier {
    LOW,
    MID,
    HIGH
}

data class PlaybackBufferProfile(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val prioritizeTimeOverSizeThresholds: Boolean = true
)

data class ImageLoaderProfile(
    val memoryCachePercent: Double,
    val diskCacheSizeBytes: Long,
    val allowRgb565: Boolean,
    val allowHardwareBitmaps: Boolean,
    val crossfadeMs: Int
)

/**
 * Classifies the host device once and caches its [PerformanceTier] so UI, Coil, and ExoPlayer
 * can scale down memory and animation overhead on mid-range and older Android devices.
 */
object DevicePerformanceTier {
    @Volatile
    private var cachedTier: PerformanceTier? = null

    fun tier(context: Context): PerformanceTier {
        cachedTier?.let { return it }
        val appContext = context.applicationContext ?: context
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        val totalRamGb = if (memoryInfo.totalMem > 0L) {
            memoryInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        } else {
            4.0
        }
        val computed = classify(
            totalRamGb = totalRamGb,
            isLowRamDevice = activityManager?.isLowRamDevice == true,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            sdkInt = Build.VERSION.SDK_INT
        )
        cachedTier = computed
        return computed
    }

    fun isLowTier(context: Context): Boolean = tier(context) == PerformanceTier.LOW

    fun isLowOrMidTier(context: Context): Boolean = tier(context) != PerformanceTier.HIGH

    fun playbackBufferProfile(tier: PerformanceTier): PlaybackBufferProfile = when (tier) {
        PerformanceTier.LOW -> PlaybackBufferProfile(
            minBufferMs = 12_000,
            maxBufferMs = 24_000,
            bufferForPlaybackMs = 1_500,
            bufferForPlaybackAfterRebufferMs = 3_000
        )
        PerformanceTier.MID -> PlaybackBufferProfile(
            minBufferMs = 15_000,
            maxBufferMs = 35_000,
            bufferForPlaybackMs = 2_000,
            bufferForPlaybackAfterRebufferMs = 4_000
        )
        PerformanceTier.HIGH -> PlaybackBufferProfile(
            minBufferMs = 20_000,
            maxBufferMs = 50_000,
            bufferForPlaybackMs = 2_500,
            bufferForPlaybackAfterRebufferMs = 5_000
        )
    }

    fun imageLoaderProfile(
        tier: PerformanceTier,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): ImageLoaderProfile {
        val hardwareSafe = sdkInt == 0 || sdkInt >= Build.VERSION_CODES.P
        return when (tier) {
            PerformanceTier.LOW -> ImageLoaderProfile(
                memoryCachePercent = 0.15,
                diskCacheSizeBytes = 64L * 1024L * 1024L,
                allowRgb565 = true,
                allowHardwareBitmaps = hardwareSafe,
                crossfadeMs = 0
            )
            PerformanceTier.MID -> ImageLoaderProfile(
                memoryCachePercent = 0.18,
                diskCacheSizeBytes = 96L * 1024L * 1024L,
                allowRgb565 = sdkInt in 1 until Build.VERSION_CODES.O,
                allowHardwareBitmaps = hardwareSafe,
                crossfadeMs = 90
            )
            PerformanceTier.HIGH -> ImageLoaderProfile(
                memoryCachePercent = 0.22,
                diskCacheSizeBytes = 120L * 1024L * 1024L,
                allowRgb565 = false,
                allowHardwareBitmaps = hardwareSafe,
                crossfadeMs = 120
            )
        }
    }

    internal fun classify(
        totalRamGb: Double,
        isLowRamDevice: Boolean,
        cpuCores: Int = Runtime.getRuntime().availableProcessors(),
        sdkInt: Int = Build.VERSION.SDK_INT
    ): PerformanceTier {
        val prePie = sdkInt in 1 until Build.VERSION_CODES.P
        val preAndroid11 = sdkInt in 1 until Build.VERSION_CODES.R
        return when {
            isLowRamDevice || totalRamGb < 4.5 || prePie || (cpuCores <= 4 && totalRamGb < 6.0) ->
                PerformanceTier.LOW
            totalRamGb < 7.5 || cpuCores <= 6 || preAndroid11 ->
                PerformanceTier.MID
            else ->
                PerformanceTier.HIGH
        }
    }

    internal fun resetCacheForTests() {
        cachedTier = null
    }
}
