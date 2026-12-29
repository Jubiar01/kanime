package com.kanime.app

import com.kanime.app.ui.player.anime.AnimeEnhancementStatus
import com.kanime.app.ui.player.anime.AnimeShaderEffect
import com.kanime.app.ui.player.anime.AnimeShaderStatusTracker
import com.kanime.app.ui.player.anime.AnimeShaders
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.player.anime.DeviceGpuProfiler
import com.kanime.app.ui.player.anime.EffectiveShaderTier
import com.kanime.app.ui.player.anime.GpuTier
import com.kanime.app.ui.player.anime.MpvTextureSize
import com.kanime.app.ui.player.anime.MpvUserShaderParser
import com.kanime.app.ui.player.anime.MpvUserShaderPass
import com.kanime.app.ui.player.anime.animePassFragmentShader
import com.kanime.app.ui.player.anime.planTargetSlots
import com.kanime.app.ui.player.anime.toAnimeEnhancementStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MpvUserShaderTest {
    private fun assetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/anime4k/$name"),
            File("app/src/main/assets/anime4k/$name"),
        )
        return candidates.first { it.exists() }
    }

    private fun shader(name: String): List<MpvUserShaderPass> =
        MpvUserShaderParser.parse(assetFile(name).readText())

    private fun upscaleShader(name: String): List<MpvUserShaderPass> =
        MpvUserShaderParser.parse(AnimeShaders.withMinimumUpscaleTarget(assetFile(name).readText()))

    private val clampHighlights = shader("Anime4K_Clamp_Highlights.glsl")
    private val debandFast = shader("Anime4K_Deband_Fast.glsl")
    private val upscaleS = upscaleShader("Anime4K_Upscale_CNN_x2_S.glsl")
    private val upscaleM = upscaleShader("Anime4K_Upscale_CNN_x2_M.glsl")
    private val upscaleDenoiseM = upscaleShader("Anime4K_Upscale_Denoise_CNN_x2_M.glsl")
    private val restoreS = shader("Anime4K_Restore_CNN_S.glsl")
    private val restoreM = shader("Anime4K_Restore_CNN_M.glsl")
    private val finalSharpen = shader("Nuvio_Line_Sharpen.glsl")
    private val darken = shader("Anime4K_Darken_HQ.glsl")
    private val thin = shader("Anime4K_Thin_HQ.glsl")

    @Test
    fun parsesAllBundledAnime4kShaders() {
        assertEquals(3, clampHighlights.size)
        assertEquals("PREKERNEL", clampHighlights.last().hook)
        assertEquals(5, upscaleS.size)
        assertEquals(9, upscaleM.size)
        assertEquals(9, upscaleDenoiseM.size)
        assertEquals(4, restoreS.size)
        assertEquals(8, restoreM.size)
        assertEquals(5, darken.size)
        assertEquals(8, thin.size)
        assertEquals(1, finalSharpen.size)
        assertEquals(listOf("MAIN", "conv2d_last_tf"), upscaleM.last().binds)
        assertEquals("MAIN", upscaleM.last().save)
        assertEquals("conv2d_last_tf.w 2 *", upscaleM.last().width)
        assertTrue(upscaleM.all { it.hook == "MAIN" && it.body.contains("vec4 hook()") })
        assertTrue(upscaleDenoiseM.all { it.hook == "MAIN" && it.body.contains("vec4 hook()") })
        assertTrue(restoreM.none { it.body.contains("//!") })
    }

    @Test
    fun plansFullHighChainWithPrekernelHighlightClamp() {
        val chain = clampHighlights + restoreM + darken + thin + upscaleM + finalSharpen
        val plan = AnimeShaderEffect.planFor(chain, 1920, 1080, 2560, 1440)
        assertEquals(chain.size, plan.passes.size)
        // PREKERNEL clamp pass must execute LAST at upscaled 3840x2160 resolution
        assertEquals("PREKERNEL", plan.passes.last().pass.hook)
        assertEquals(listOf("MAIN", "STATSMAX"), plan.passes.last().binds)
        assertEquals(MpvTextureSize(3840, 2160), plan.passes.last().size)
        assertEquals(MpvTextureSize(2560, 1440), plan.outputSize)
        assertEquals(
            AnimeEnhancementStatus(true, true, 1920, 1080, 2560, 1440),
            plan.toAnimeEnhancementStatus(MpvTextureSize(1920, 1080), restoreM + darken + thin + finalSharpen, upscaleM),
        )
        assertTrue(animePassFragmentShader(plan.passes.last()).contains("clamp(hook().rgb, 0.0, 1.0)"))
    }

    @Test
    fun fboPoolReusesTexturesWithoutReadWriteAliasing() {
        val chain = clampHighlights + restoreM + darken + thin + upscaleDenoiseM + finalSharpen
        val plan = AnimeShaderEffect.planFor(chain, 1920, 1080, 2712, 1220)
        val slots = planTargetSlots(plan.passes, plan.outputSize)
        assertEquals(plan.passes.size, slots.size)

        // Verify zero read/write aliasing across every pass
        val activeSlotByName = mutableMapOf<String, Int>("MAIN" to -1)
        plan.passes.forEachIndexed { index, planned ->
            val writeSlot = slots[index]?.slotIndex ?: -2
            planned.binds.forEach { bindName ->
                val readSlot = activeSlotByName[bindName] ?: -1
                if (readSlot >= 0 && writeSlot >= 0) {
                    assertNotEquals(
                        "Pass $index (${planned.pass.description}) aliased read '$bindName' and write '${planned.target}' on slot $writeSlot",
                        readSlot,
                        writeSlot,
                    )
                }
            }
            if (writeSlot >= 0) {
                activeSlotByName[planned.target] = writeSlot
            }
        }

        // Verify dramatic VRAM reduction compared to unpooled per-pass FBO allocation
        val uniqueSlots = slots.filterNotNull().map { it.slotIndex }.toSet().size
        assertTrue("Expected <= 14 pooled FBOs for ${plan.passes.size} passes, got $uniqueSlots", uniqueSlots <= 14)
    }

    @Test
    fun tunesSharpenStrengthDefinesCleanly() {
        val raw = assetFile("Nuvio_Line_Sharpen.glsl").readText()
        val crisp = AnimeShaders.withSharpenStrength(raw, AnimeSharpenStrength.CRISP)
        assertTrue(crisp.contains("#define NUVIO_SHARPEN_STRENGTH 6.20"))
        assertTrue(crisp.contains("#define NUVIO_DARK_OVERSHOOT 0.38"))
        assertTrue(crisp.contains("#define NUVIO_BRIGHT_OVERSHOOT 0.16"))
        assertTrue(crisp.contains("#define NUVIO_LINE_DARKEN 0.22"))
        val parsed = MpvUserShaderParser.parse(crisp)
        assertEquals(1, parsed.size)
        assertEquals(
            listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_M.glsl",
                "Anime4K_Darken_HQ.glsl",
                "Anime4K_Thin_HQ.glsl",
                "Nuvio_Line_Sharpen.glsl",
                "Anime4K_Upscale_Denoise_CNN_x2_M.glsl",
            ),
            AnimeShaders.shaderNames(true, true, AnimeUpscaleQuality.ULTRA, highResInput = false),
        )
        assertEquals(
            listOf(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_S.glsl",
                "Anime4K_Darken_HQ.glsl",
                "Nuvio_Line_Sharpen.glsl",
                "Anime4K_Upscale_Denoise_CNN_x2_M.glsl",
            ),
            AnimeShaders.shaderNames(true, true, AnimeUpscaleQuality.ULTRA, highResInput = true),
        )
    }

    @Test
    fun classifiesDeviceGpusAndBuildsAdaptiveTierLadders() {
        assertEquals(GpuTier.HIGH, DeviceGpuProfiler.classify("Adreno (TM) 830"))
        assertEquals(GpuTier.HIGH, DeviceGpuProfiler.classify("Adreno (TM) 740"))
        assertEquals(GpuTier.HIGH, DeviceGpuProfiler.classify("Immortalis-G720 MC12"))
        assertEquals(GpuTier.MEDIUM, DeviceGpuProfiler.classify("Mali-G615 MC6"))
        assertEquals(GpuTier.MEDIUM, DeviceGpuProfiler.classify("Adreno (TM) 725"))
        assertEquals(GpuTier.LOW, DeviceGpuProfiler.classify("Mali-G57 MC2"))
        assertEquals(GpuTier.LOW, DeviceGpuProfiler.classify("Adreno (TM) 619"))
        assertEquals(GpuTier.LOW, DeviceGpuProfiler.classify("Adreno (TM) 750", isLowRam = true))

        assertEquals(
            listOf(EffectiveShaderTier.HIGH, EffectiveShaderTier.FAST, EffectiveShaderTier.ULTRA_LIGHT),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.AUTO, GpuTier.MEDIUM, highResInput = true),
        )
        assertEquals(
            listOf(EffectiveShaderTier.FAST, EffectiveShaderTier.ULTRA_LIGHT),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.AUTO, GpuTier.LOW, highResInput = true),
        )
        assertEquals(
            listOf(EffectiveShaderTier.ULTRA, EffectiveShaderTier.HIGH, EffectiveShaderTier.FAST, EffectiveShaderTier.ULTRA_LIGHT),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.AUTO, GpuTier.HIGH, highResInput = true),
        )
    }

    @Test
    fun autoReservesGpuTimeForInterpolationAndHighFrameRates() {
        fun first(gpu: GpuTier, width: Int, motion: Boolean, fps: Float, quality: AnimeUpscaleQuality = AnimeUpscaleQuality.AUTO) =
            AnimeShaders.resolveTierLadder(quality, gpu, width >= 1600, width, motion, fps).first()

        assertEquals(EffectiveShaderTier.FAST, first(GpuTier.MEDIUM, 1280, false, 24f))
        assertEquals(EffectiveShaderTier.FAST, first(GpuTier.MEDIUM, 1920, true, 24f))
        assertEquals(EffectiveShaderTier.ULTRA_LIGHT, first(GpuTier.LOW, 1280, true, 24f))
        assertEquals(EffectiveShaderTier.FAST, first(GpuTier.HIGH, 1920, false, 60f))
        assertEquals(EffectiveShaderTier.HIGH, first(GpuTier.HIGH, 1280, true, 24f))
        assertEquals(EffectiveShaderTier.KANIME_CNN, first(GpuTier.MEDIUM, 1280, true, 60f, AnimeUpscaleQuality.KANIME_CNN))
    }

    @Test
    fun statusTrackerIgnoresStaleClears() {
        val updates = mutableListOf<AnimeEnhancementStatus?>()
        val tracker = AnimeShaderStatusTracker { updates += it }
        val oldProgram = Any()
        val newProgram = Any()
        val status = AnimeEnhancementStatus(true, false, 1920, 1080, 1920, 1080)
        tracker.publish(oldProgram, status)
        tracker.publish(newProgram, status)
        tracker.clear(oldProgram)
        assertEquals(listOf<AnimeEnhancementStatus?>(status), updates)
        tracker.clear(newProgram)
        assertEquals(listOf(status, null), updates)
    }

    @Test
    fun evaluatesMpvExpressions() {
        val sizes = mapOf("MAIN" to (1280f to 720f), "OUTPUT" to (2560f to 1440f))
        val lookup = { name: String, dimension: Char ->
            sizes[name]?.let { if (dimension == 'w') it.first else it.second }
        }
        assertEquals(1f, MpvUserShaderParser.evaluate("OUTPUT.w MAIN.w / 1.200 > OUTPUT.h MAIN.h / 1.200 > *", lookup))
        assertEquals(2560f, MpvUserShaderParser.evaluate("MAIN.width 2 *", lookup))
        assertEquals(0f, MpvUserShaderParser.evaluate("1 !", lookup))
        assertNull(MpvUserShaderParser.evaluate("MISSING.w", lookup))
    }

    @Test
    fun parsesAndPlansTrainedKAnimeMidHighCnnShaders() {
        val kanimeRestore = shader("KAnime_MidHigh_Restore_CNN.glsl")
        val kanimeUpscale = upscaleShader("KAnime_MidHigh_Upscale_CNN_x2.glsl")

        assertEquals(8, kanimeRestore.size)
        assertEquals(listOf("kanime_r0", "kanime_r1", "kanime_r2", "kanime_r3", "kanime_r4", "kanime_r5", "kanime_r6", "MAIN"), kanimeRestore.map { it.save })
        assertEquals(listOf("MAIN", "kanime_r0", "kanime_r1", "kanime_r2", "kanime_r3", "kanime_r4", "kanime_r5", "kanime_r6"), kanimeRestore.last().binds)

        assertEquals(9, kanimeUpscale.size)
        assertEquals("kanime_subpix", kanimeUpscale[7].save)
        assertEquals("kanime_subpix.w 2 *", kanimeUpscale.last().width)
        assertTrue(kanimeRestore.all { it.hook == "MAIN" && it.body.contains("vec4 hook()") })
        assertTrue(kanimeUpscale.all { it.hook == "MAIN" && it.body.contains("vec4 hook()") })

        val chain = clampHighlights + kanimeRestore + darken + finalSharpen + kanimeUpscale
        val plan = AnimeShaderEffect.planFor(chain, 1280, 720, 2560, 1440)
        assertEquals(chain.size, plan.passes.size)
        assertEquals(MpvTextureSize(2560, 1440), plan.outputSize)

        val slots = planTargetSlots(plan.passes, plan.outputSize)
        assertEquals(plan.passes.size, slots.size)
        val activeSlotByName = mutableMapOf("MAIN" to -1)
        plan.passes.forEachIndexed { idx, planned ->
            val writeSlot = slots[idx]?.slotIndex ?: -2
            planned.binds.forEach { bindName ->
                val readSlot = activeSlotByName[bindName] ?: -1
                if (readSlot >= 0 && writeSlot >= 0) {
                    assertNotEquals(readSlot, writeSlot)
                }
            }
            if (writeSlot >= 0) activeSlotByName[planned.target] = writeSlot
        }

        // An explicitly picked model always leads the ladder on GPUs that can attempt it; the
        // wall-clock FPS governor steps down if the device cannot sustain it.
        assertEquals(
            listOf(
                EffectiveShaderTier.KANIME_CNN,
                EffectiveShaderTier.HIGH,
                EffectiveShaderTier.FAST,
                EffectiveShaderTier.ULTRA_LIGHT,
            ),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.KANIME_CNN, GpuTier.MEDIUM, highResInput = true)
        )
        assertEquals(
            listOf(
                EffectiveShaderTier.KANIME_CNN,
                EffectiveShaderTier.HIGH,
                EffectiveShaderTier.FAST,
                EffectiveShaderTier.ULTRA_LIGHT,
            ),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.KANIME_CNN, GpuTier.LOW, highResInput = true)
        )
        assertTrue(
            AnimeShaders.shaderNames(true, true, AnimeUpscaleQuality.KANIME_CNN)
                .containsAll(listOf("KAnime_MidHigh_Restore_CNN.glsl", "KAnime_MidHigh_Upscale_CNN_x2.glsl"))
        )
    }

    @Test
    fun parsesAndPlansKAnimeLiteShaders() {
        val restore = shader("KAnime_Low_Restore_CNN.glsl")
        val upscale = upscaleShader("KAnime_Low_Upscale_CNN_x2.glsl")
        assertEquals(4, restore.size)
        assertEquals(5, upscale.size)

        val chain = clampHighlights + restore + finalSharpen + upscale
        val plan = AnimeShaderEffect.planFor(chain, 854, 480, 1708, 960)
        assertEquals(chain.size, plan.passes.size)
        assertEquals(MpvTextureSize(1708, 960), plan.outputSize)

        assertEquals(
            listOf(EffectiveShaderTier.KANIME_LITE, EffectiveShaderTier.ULTRA_LIGHT),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.KANIME_LITE, GpuTier.LOW, highResInput = false)
        )
        assertTrue(
            AnimeShaders.shaderNames(true, true, AnimeUpscaleQuality.KANIME_LITE)
                .containsAll(listOf("KAnime_Low_Restore_CNN.glsl", "KAnime_Low_Upscale_CNN_x2.glsl"))
        )
    }

    @Test
    fun debandShaderAnd4kSuperSamplingPlanCleanly() {
        assertEquals(1, debandFast.size)
        assertEquals("MAIN", debandFast.single().hook)
        assertTrue(debandFast.single().body.contains("fract("))
        assertTrue(animePassFragmentShader(MpvUserShaderParser.plan(debandFast, MpvTextureSize(1920, 1080), MpvTextureSize(1920, 1080)).passes.single()).contains("precision highp float"))

        val withDeband = AnimeShaders.shaderNames(true, true, AnimeUpscaleQuality.ULTRA, highResInput = false, debandEnabled = true)
        assertEquals("Anime4K_Deband_Fast.glsl", withDeband.first())

        assertEquals(3840 to 2160, DeviceGpuProfiler.maxUpscaleTarget(GpuTier.HIGH, prefer4k = true))
        assertEquals(3840 to 2160, DeviceGpuProfiler.maxUpscaleTarget(GpuTier.MEDIUM, prefer4k = true))
        assertEquals(1920 to 1080, DeviceGpuProfiler.maxUpscaleTarget(GpuTier.LOW, prefer4k = true))

        val chain4k = debandFast + clampHighlights + restoreM + darken + upscaleDenoiseM + finalSharpen
        val plan4k = AnimeShaderEffect.planFor(
            passes = chain4k,
            inputWidth = 1920,
            inputHeight = 1080,
            displayLongSide = 3840,
            displayShortSide = 2160,
            minUpscaleLongSide = AnimeShaders.ULTRA_4K_LONG_SIDE,
            minUpscaleShortSide = AnimeShaders.ULTRA_4K_SHORT_SIDE,
        )
        assertEquals(MpvTextureSize(3840, 2160), plan4k.outputSize)
        assertEquals("A4K 4K • SHARP", AnimeEnhancementStatus(true, true, 1920, 1080, 3840, 2160).badgeLabel())
    }

    @Test
    fun uhd2160AndQhd1440InputsStepDownShaderTiersSafely() {
        val upscaleS = MpvUserShaderParser.parse(assetFile("Anime4K_Upscale_CNN_x2_S.glsl").readText())

        // 2160p (3840x2160) UHD inputs must route straight to single-pass ULTRA_LIGHT
        // so heavy multi-pass RGBA16F CNN FBOs never stall or OOM mobile GPUs.
        listOf(
            AnimeUpscaleQuality.AUTO,
            AnimeUpscaleQuality.KANIME_CNN,
            AnimeUpscaleQuality.ULTRA,
            AnimeUpscaleQuality.HIGH,
            AnimeUpscaleQuality.FAST,
        ).forEach { quality ->
            listOf(GpuTier.HIGH, GpuTier.MEDIUM, GpuTier.LOW).forEach { gpu ->
                assertEquals(
                    listOf(EffectiveShaderTier.ULTRA_LIGHT),
                    AnimeShaders.resolveTierLadder(quality, gpu, highResInput = true, inputLongSide = 3840),
                )
            }
        }

        // 1440p (2560x1440) QHD inputs keep the explicit model first on capable GPUs and stay
        // memory-safe (single light tier) on LOW GPUs.
        assertEquals(
            listOf(
                EffectiveShaderTier.KANIME_CNN,
                EffectiveShaderTier.HIGH,
                EffectiveShaderTier.FAST,
                EffectiveShaderTier.ULTRA_LIGHT,
            ),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.KANIME_CNN, GpuTier.HIGH, highResInput = true, inputLongSide = 2560),
        )
        assertEquals(
            listOf(EffectiveShaderTier.ULTRA_LIGHT),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.KANIME_CNN, GpuTier.LOW, highResInput = true, inputLongSide = 2560),
        )

        // 1080p (1920x1080) preserves full KANIME_CNN quality
        assertEquals(
            listOf(
                EffectiveShaderTier.KANIME_CNN,
                EffectiveShaderTier.HIGH,
                EffectiveShaderTier.FAST,
                EffectiveShaderTier.ULTRA_LIGHT,
            ),
            AnimeShaders.resolveTierLadder(AnimeUpscaleQuality.KANIME_CNN, GpuTier.MEDIUM, highResInput = true, inputLongSide = 1920),
        )

        // When 2160p input enters ULTRA_LIGHT (FINAL_SHARPEN + UPSCALE_S) with display cap 1920x1080,
        // UPSCALE_S's WHEN condition skips 2x FBO allocation (>7K) and preserves native 3840x2160 output.
        val plan2160 = AnimeShaderEffect.planFor(
            passes = finalSharpen + upscaleS,
            inputWidth = 3840,
            inputHeight = 2160,
            displayLongSide = 1920,
            displayShortSide = 1080,
            minUpscaleLongSide = 1920,
            minUpscaleShortSide = 1080,
        )
        assertEquals(MpvTextureSize(3840, 2160), plan2160.outputSize)
        assertEquals(1, plan2160.passes.size)
    }
}
