package com.kanime.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Flake budget per device tier at 1080p, scaled by the actual canvas area and clamped so tiny
 * windows do not look empty and tablets do not explode the count. LOW-tier devices never run the
 * animated path (the overlay renders a single static sprinkle there), so old phones pay zero
 * per-frame cost for the season.
 */
internal fun snowflakeBudget(widthPx: Float, heightPx: Float, tier: PerformanceTier): Int {
    if (widthPx <= 0f || heightPx <= 0f) return 0
    val refArea = 1080f * 1920f
    val areaFactor = ((widthPx * heightPx) / refArea).coerceIn(0.45f, 1.6f)
    val base = when (tier) {
        PerformanceTier.LOW -> 26
        PerformanceTier.MID -> 44
        PerformanceTier.HIGH -> 72
    }
    return (base * areaFactor).toInt().coerceIn(12, 110)
}

/** Fraction of flakes rendered as six-arm sprite crystals; the rest stay cheap far-distance dots. */
internal const val SNOWFLAKE_CRYSTAL_FRACTION = 0.45f

/**
 * Pre-rendered six-arm dendrite snowflake. Building real vector arms per flake per frame would
 * cost hundreds of stroke ops, so each variant is rasterized ONCE into a tiny bitmap and then
 * stamped per frame with a single GPU drawImage — as cheap as the plain circles it replaces.
 */
internal fun buildSnowflakeSprite(sizePx: Int, color: Color, seed: Long): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, sizePx)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply {
        this.color = color
        strokeWidth = (sizePx / 15f).coerceAtLeast(1f)
        style = PaintingStyle.Stroke
        strokeCap = StrokeCap.Round
        isAntiAlias = true
    }
    val rng = Random(seed)
    val c = sizePx / 2f
    val r = sizePx / 2f - paint.strokeWidth
    val branchAngleRad = (48f + rng.nextFloat() * 16f) * (PI.toFloat() / 180f) // ± from the spoke
    val branchInner = r * (0.42f + rng.nextFloat() * 0.10f)   // distance of the inner pair
    val branchOuter = r * (0.72f + rng.nextFloat() * 0.10f)   // distance of the outer pair
    val branchInnerLen = r * 0.22f
    val branchOuterLen = r * 0.15f
    val hubRadius = r * 0.14f

    // Each arm is pure trig on the unit spoke direction (no canvas transforms), so the sprite
    // rasterizes identically on every Compose version.
    repeat(6) { arm ->
        val spoke = arm * 60f * (PI.toFloat() / 180f)
        val dirX = cos(spoke)
        val dirY = sin(spoke)
        // Branch directions: spoke angle ± branch angle.
        val upX = cos(spoke - branchAngleRad)
        val upY = sin(spoke - branchAngleRad)
        val downX = cos(spoke + branchAngleRad)
        val downY = sin(spoke + branchAngleRad)

        // Main spoke
        canvas.drawLine(Offset(c, c), Offset(c + r * dirX, c + r * dirY), paint)
        // Paired branches (above and below the spoke)
        canvas.drawLine(
            p1 = Offset(c + branchInner * dirX, c + branchInner * dirY),
            p2 = Offset(
                c + (branchInner + branchInnerLen) * upX,
                c + (branchInner + branchInnerLen) * upY
            ),
            paint = paint
        )
        canvas.drawLine(
            p1 = Offset(c + branchInner * dirX, c + branchInner * dirY),
            p2 = Offset(
                c + (branchInner + branchInnerLen) * downX,
                c + (branchInner + branchInnerLen) * downY
            ),
            paint = paint
        )
        canvas.drawLine(
            p1 = Offset(c + branchOuter * dirX, c + branchOuter * dirY),
            p2 = Offset(
                c + (branchOuter + branchOuterLen) * upX,
                c + (branchOuter + branchOuterLen) * upY
            ),
            paint = paint
        )
        canvas.drawLine(
            p1 = Offset(c + branchOuter * dirX, c + branchOuter * dirY),
            p2 = Offset(
                c + (branchOuter + branchOuterLen) * downX,
                c + (branchOuter + branchOuterLen) * downY
            ),
            paint = paint
        )
    }
    // Hub
    canvas.drawCircle(Offset(c, c), hubRadius, paint)
    return bitmap
}

/**
 * Plain-JVM particle holder: all state lives in pre-allocated primitive arrays, so the animation
 * loop allocates nothing per frame. [step] mutates arrays; [draw] only reads them. A depth split
 * keeps far flakes as cheap circles while near flakes render as rotating six-arm sprites.
 */
internal class SnowHost(private val random: Random = Random(20261225)) {
    private var count = 0
    private var widthPx = 0f
    private var heightPx = 0f

    private var x = FloatArray(0)
    private var y = FloatArray(0)
    private var radiusPx = FloatArray(0)
    private var fallSpeedPx = FloatArray(0)
    private var swayPhase = FloatArray(0)
    private var swayFreq = FloatArray(0)
    private var swayAmpPx = FloatArray(0)
    private var alpha = FloatArray(0)
    private var isCrystal = BooleanArray(0)
    private var variant = IntArray(0)
    private var angleDeg = FloatArray(0)
    private var spinDegPerSec = FloatArray(0)

    private var lastFrameNanos = 0L
    private var elapsedSec = 0f

    val flakeCount: Int get() = count

    fun seed(widthPx: Float, heightPx: Float, tier: PerformanceTier) {
        this.widthPx = widthPx
        this.heightPx = heightPx
        count = snowflakeBudget(widthPx, heightPx, tier)
        ensureCapacity(count)
        for (i in 0 until count) {
            x[i] = random.nextFloat() * widthPx
            y[i] = random.nextFloat() * heightPx
            seedFlake(i)
        }
    }

    /** Static sprinkle for low-power / reduced-motion devices: natural spread, zero animation. */
    fun seedStatic(widthPx: Float, heightPx: Float, tier: PerformanceTier) {
        seed(widthPx, heightPx, tier)
        elapsedSec = random.nextFloat() * 60f
        for (i in 0 until count) {
            x[i] += sin(swayPhase[i] + elapsedSec * swayFreq[i]) * swayAmpPx[i]
            if (x[i] < -radiusPx[i]) x[i] += widthPx else if (x[i] > widthPx + radiusPx[i]) x[i] -= widthPx
        }
        lastFrameNanos = 0L
    }

    private fun seedFlake(i: Int) {
        val depth = random.nextFloat() // 0 = far/small/slow, 1 = near/big/fast
        val crystal = depth >= (1f - SNOWFLAKE_CRYSTAL_FRACTION)
        isCrystal[i] = crystal
        radiusPx[i] = if (crystal) lerp(6f, 14f, depth) else lerp(1.1f, 2.6f, depth)
        fallSpeedPx[i] = lerp(16f, 52f, depth) * (0.85f + random.nextFloat() * 0.3f)
        swayPhase[i] = random.nextFloat() * (2f * PI.toFloat())
        swayFreq[i] = lerp(0.35f, 1.1f, random.nextFloat())
        swayAmpPx[i] = lerp(5f, 18f, random.nextFloat())
        alpha[i] = if (crystal) lerp(0.55f, 0.95f, depth) else lerp(0.35f, 0.7f, depth)
        variant[i] = if (crystal) random.nextInt(SNOWFLAKE_VARIANTS) else 0
        angleDeg[i] = random.nextFloat() * 360f
        // Slow lazy tumble; near flakes spin a touch faster for parallax.
        spinDegPerSec[i] = (random.nextFloat() - 0.5f) * 2f * lerp(6f, 16f, depth)
    }

    fun step(nowNanos: Long) {
        if (count == 0 || widthPx <= 0f) return
        val dt = if (lastFrameNanos == 0L) 0f else ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.064f)
        lastFrameNanos = nowNanos
        elapsedSec += dt
        val w = widthPx
        val h = heightPx
        for (i in 0 until count) {
            y[i] += fallSpeedPx[i] * dt
            if (y[i] - radiusPx[i] > h) {
                y[i] = -radiusPx[i]
                x[i] = random.nextFloat() * w
                seedFlake(i)
            }
            if (isCrystal[i]) {
                angleDeg[i] = (angleDeg[i] + spinDegPerSec[i] * dt).mod(360f)
            }
        }
    }

    fun draw(scope: DrawScope, sprites: List<ImageBitmap>) {
        if (count == 0) return
        val w = widthPx
        val sway = elapsedSec
        for (i in 0 until count) {
            val cx = x[i] + sin(swayPhase[i] + sway * swayFreq[i]) * swayAmpPx[i]
            val wrapped = when {
                cx < -radiusPx[i] -> cx + w
                cx > w + radiusPx[i] -> cx - w
                else -> cx
            }
            val flakeAlpha = alpha[i]
            val crystal = isCrystal[i] && sprites.isNotEmpty()
            if (crystal) {
                val sprite = sprites[variant[i] % sprites.size]
                val size = (radiusPx[i] * 2f).toInt().coerceIn(6, 64)
                val half = size / 2f
                scope.rotate(degrees = angleDeg[i], pivot = Offset(wrapped, y[i])) {
                    drawImage(
                        image = sprite,
                        dstOffset = IntOffset((wrapped - half).toInt(), (y[i] - half).toInt()),
                        dstSize = IntSize(size, size),
                        alpha = flakeAlpha,
                        filterQuality = FilterQuality.Low
                    )
                }
            } else {
                scope.drawCircle(
                    color = flakeColor.copy(alpha = flakeAlpha),
                    radius = radiusPx[i],
                    center = Offset(wrapped, y[i])
                )
            }
        }
    }

    var flakeColor: Color = Color.White

    /** Test-only snapshots so tests can assert bounds without reflection. */
    internal fun snapshotForTest(): Triple<FloatArray, FloatArray, FloatArray> =
        Triple(x.copyOf(count), y.copyOf(count), radiusPx.copyOf(count))

    internal fun motionSnapshotForTest(): Pair<BooleanArray, FloatArray> =
        Pair(isCrystal.copyOf(count), angleDeg.copyOf(count))

    private fun ensureCapacity(n: Int) {
        if (x.size >= n) return
        x = FloatArray(n); y = FloatArray(n); radiusPx = FloatArray(n)
        fallSpeedPx = FloatArray(n); swayPhase = FloatArray(n)
        swayFreq = FloatArray(n); swayAmpPx = FloatArray(n); alpha = FloatArray(n)
        isCrystal = BooleanArray(n); variant = IntArray(n)
        angleDeg = FloatArray(n); spinDegPerSec = FloatArray(n)
    }

    private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t
}

internal const val SNOWFLAKE_VARIANTS = 3

/**
 * Animated snowfall for the Christmas theme. Mounted above the app shell (never above video), it
 * does not intercept touches and costs one invalidated Canvas draw per frame — no recomposition,
 * no allocations in the hot path. Crystals are pre-rasterized sprites stamped with drawImage and
 * a per-flake rotation; far flakes stay as circles. Low-power devices and reduced-motion users
 * get a single static sprinkle instead of the animation.
 */
@Composable
fun SnowfallOverlay(
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = false
) {
    if (!LocalChristmasTheme.current) return

    val lowPower = LocalLowPowerDevice.current
    val reducedMotion = LocalReducedMotion.current
    val tier = DevicePerformanceTier.tier(LocalContext.current)
    val density = LocalDensity.current
    val animate = !lowPower && !reducedMotion

    // Snow-white flakes glow on the pine-dark palette; a frost-blue tint keeps them visible on
    // the snow-white light palette.
    val flakeColor = if (isDarkTheme) Color.White else Color(0xFF9FB4CE)

    // Three hand-varied dendrite shapes, rasterized once per palette change (tiny 56px bitmaps).
    val sprites = remember(flakeColor) {
        List(SNOWFLAKE_VARIANTS) { index ->
            buildSnowflakeSprite(sizePx = 56, color = flakeColor, seed = 777L + index)
        }
    }

    val host = remember { SnowHost() }
    val frameTick = remember { mutableLongStateOf(0L) }
    var canvasSizePx by remember { mutableStateOf(IntSize.Zero) }

    Box(modifier.onSizeChanged { canvasSizePx = it }) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick.longValue // subscribe the draw phase to frame updates (no recomposition)
            host.flakeColor = flakeColor
            host.draw(this, sprites)
        }
    }

    LaunchedEffect(canvasSizePx, tier, animate, density) {
        if (canvasSizePx.width <= 0 || canvasSizePx.height <= 0) return@LaunchedEffect
        if (animate) {
            host.seed(canvasSizePx.width.toFloat(), canvasSizePx.height.toFloat(), tier)
            while (true) {
                withFrameNanos { now ->
                    host.step(now)
                    frameTick.longValue = now
                }
            }
        } else {
            host.seedStatic(canvasSizePx.width.toFloat(), canvasSizePx.height.toFloat(), tier)
            frameTick.longValue++ // single static draw
        }
    }
}
