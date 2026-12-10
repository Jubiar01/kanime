package com.kanime.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Covers the Christmas snowfall engine's performance contract: flake budgets scale with device
 * tier and canvas area, never exceed the clamp, and the particle simulation stays allocation-free
 * and in-bounds across frames — including huge frame gaps after app resume.
 */
class SnowfallTest {

    @Test
    fun budgetScalesWithTierAtReferenceSize() {
        val refW = 1080f
        val refH = 1920f
        val low = snowflakeBudget(refW, refH, PerformanceTier.LOW)
        val mid = snowflakeBudget(refW, refH, PerformanceTier.MID)
        val high = snowflakeBudget(refW, refH, PerformanceTier.HIGH)
        assertTrue("LOW ($low) should be cheapest", low < mid)
        assertTrue("MID ($mid) should be cheaper than HIGH", mid < high)
    }

    @Test
    fun budgetStaysWithinClampAcrossScreenSizes() {
        val sizes = listOf(360f to 640f, 1080f to 1920f, 2560f to 1600f, 3840f to 2160f)
        for (tier in PerformanceTier.entries) {
            for ((w, h) in sizes) {
                val budget = snowflakeBudget(w, h, tier)
                assertTrue("budget $budget out of range for $tier at ${w}x$h", budget in 12..110)
            }
        }
    }

    @Test
    fun budgetIsZeroForEmptyCanvas() {
        assertEquals(0, snowflakeBudget(0f, 1920f, PerformanceTier.HIGH))
        assertEquals(0, snowflakeBudget(1080f, 0f, PerformanceTier.HIGH))
    }

    @Test
    fun hostDoesNotGrowArraysAndStaysInBoundsAcrossManyFrames() {
        val width = 1080f
        val height = 1920f
        val host = SnowHost()
        host.seed(width, height, PerformanceTier.MID)
        val expected = host.flakeCount
        assertTrue("expected a real budget, got $expected", expected in 12..110)

        // Simulate ~10 minutes at 60fps.
        var now = 0L
        repeat(36_000) {
            now += 16_666_667L
            host.step(now)
        }

        assertEquals("capacity must never grow across frames", expected, host.flakeCount)
        val (xs, ys, radii) = host.snapshotForTest()
        for (i in xs.indices) {
            assertTrue("x out of wrap bounds", xs[i] >= -radii[i] - 0.01f && xs[i] <= width + radii[i] + 0.01f)
            assertTrue("y out of recycle bounds", ys[i] >= -radii[i] - 0.01f && ys[i] <= height + 0.01f)
        }
    }

    @Test
    fun stepClampsHugeFrameGapsSoFlakesDoNotTeleport() {
        val width = 1080f
        val height = 1920f
        val host = SnowHost()
        host.seed(width, height, PerformanceTier.HIGH)
        host.step(0L)
        val (_, ysBefore, _) = host.snapshotForTest()

        // 10s gap (app backgrounded): a single flake may advance at most maxSpeed * maxDt.
        val maxSpeedPxPerSec = 52f * 1.15f
        val maxStepPx = maxSpeedPxPerSec * 0.064f
        host.step(10_000_000_000L)
        val (_, ysAfter, radii) = host.snapshotForTest()
        for (i in ysAfter.indices) {
            // Flakes near the bottom recycle to the top; both cases stay inside the canvas.
            assertTrue(ysAfter[i] >= -radii[i] - 0.01f && ysAfter[i] <= height + 0.01f)
            val jumped = ysAfter[i] - ysBefore[i]
            assertTrue(
                "flake moved $jumped px in one frame",
                abs(jumped) <= maxStepPx || ysAfter[i] < ysBefore[i] // recycled to top
            )
        }
    }

    @Test
    fun staticSeedKeepsBudgetAndBounds() {
        val host = SnowHost()
        host.seedStatic(800f, 1600f, PerformanceTier.LOW)
        assertTrue(host.flakeCount in 12..110)
        val (xs, ys, radii) = host.snapshotForTest()
        for (i in xs.indices) {
            assertTrue(xs[i] >= -radii[i] - 0.01f && xs[i] <= 800f + radii[i] + 0.01f)
            assertTrue(ys[i] >= -radii[i] - 0.01f && ys[i] <= 1600f + 0.01f)
        }
    }

    @Test
    fun seedSplitsDepthIntoCrystalsAndFarDots() {
        val host = SnowHost()
        host.seed(1080f, 1920f, PerformanceTier.HIGH)
        val (crystals, _) = host.motionSnapshotForTest()
        val crystalCount = crystals.count { it }
        val dotCount = crystals.size - crystalCount
        // Both depth layers must exist so near flakes show six-arm shapes while far flakes stay
        // cheap dots — the mixed rendering is what keeps the frame cost near the circle-only build.
        assertTrue("expected far dots, got none", dotCount > 0)
        assertTrue("expected crystals, got none", crystalCount > 0)
    }

    @Test
    fun crystalRotationStaysWithinFullCircleAcrossManyFrames() {
        val host = SnowHost()
        host.seed(1080f, 1920f, PerformanceTier.HIGH)
        var now = 0L
        repeat(12_000) {
            now += 16_666_667L
            host.step(now)
        }
        val (crystals, angles) = host.motionSnapshotForTest()
        for (i in angles.indices) {
            if (!crystals[i]) continue
            assertTrue("angle ${angles[i]} out of [0,360)", angles[i] in 0f..360f)
        }
    }
}
