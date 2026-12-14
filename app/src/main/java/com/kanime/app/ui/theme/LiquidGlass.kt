package com.kanime.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val LocalLiquidGlass = staticCompositionLocalOf { false }

internal val LiquidLightColorScheme = GlassLightColorScheme.copy(
    primary = Color(0xFF0054C6), surfaceTint = Color(0xFF0054C6),
    primaryContainer = Color(0xFFCFE4FF), onPrimaryContainer = Color(0xFF003E99),
    secondary = Color(0xFF6037A4), secondaryContainer = Color(0xFFEDE0FF),
    background = Color(0xFFEEF1FA), onBackground = Color(0xFF111525),
    surface = Color(0xFFFDFDFF), onSurface = Color(0xFF111525),
    surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFF1F4FD),
    surfaceContainerHighest = Color(0xFFE0E7F5), onSurfaceVariant = Color(0xFF333B51),
    outlineVariant = Color(0xFFA5B0C7)
)
internal val LiquidDarkColorScheme = GlassDarkColorScheme.copy(
    primary = Color(0xFF90C8FF), surfaceTint = Color(0xFF90C8FF),
    primaryContainer = Color(0xFF123D76), onPrimaryContainer = Color(0xFFD5EBFF),
    secondary = Color(0xFFD5C0FF), secondaryContainer = Color(0xFF463165),
    background = Color(0xFF080A14), onBackground = Color(0xFFF9FAFF),
    surface = Color(0xFF141623), onSurface = Color(0xFFF9FAFF),
    surfaceContainerLow = Color(0xFF141827), surfaceContainerHigh = Color(0xFF24283B),
    surfaceContainerHighest = Color(0xFF31364D), onSurfaceVariant = Color(0xFFD5DBEB),
    outlineVariant = Color(0xFF636984)
)

internal val liquidLightRim = BorderStroke(1.5.dp, Brush.linearGradient(
    0f to Color.White, 0.32f to Color(0xCCFFFFFF), 0.54f to Color(0x5593A4D1),
    0.78f to Color(0x66FFFFFF), 1f to Color.White
))
internal val liquidDarkRim = BorderStroke(1.5.dp, Brush.linearGradient(
    0f to Color(0xD0FFFFFF), 0.31f to Color(0x50CAD7FF), 0.54f to Color(0x23738DD5),
    0.82f to Color(0x50E9D7FF), 1f to Color(0xA3FFFFFF)
))
internal val liquidSheen = Brush.verticalGradient(
    0f to Color(0x70FFFFFF), 0.08f to Color(0x29FFFFFF), 0.48f to Color.Transparent,
    0.94f to Color(0x10739DFF), 1f to Color(0x46D0EBFF)
)

private val lightSpectrum = listOf(Color(0xFF7DE7FB), Color(0xFF87B8FF), Color(0xFFC2A7FF), Color(0xFFFFC8DE))
private val darkSpectrum = listOf(Color(0xFF086577), Color(0xFF143C85), Color(0xFF563891), Color(0xFF823665))

private fun liquidSpectrum(dark: Boolean) = if (dark) darkSpectrum else lightSpectrum

// The backdrop stays fixed behind scrolling content. No screen capture, blur or render layers.
internal fun Modifier.liquidBackdrop(dark: Boolean, simple: Boolean) = drawWithCache {
    val base = Brush.linearGradient(
        if (dark) listOf(Color(0xFF103957), Color(0xFF10152D), Color(0xFF422365), Color(0xFF5A274C))
        else listOf(Color(0xFFA2F4E9), Color(0xFFB3D3FF), Color(0xFFD1C5FF), Color(0xFFFFD9CD))
    )
    if (simple || size.minDimension <= 0f) return@drawWithCache onDrawBehind { drawRect(base) }

    val w = size.width
    val h = size.height
    val ribbon = Path().apply {
        moveTo(-0.1f * w, 0.44f * h)
        cubicTo(0.27f * w, -0.04f * h, 0.62f * w, 0.76f * h, 1.1f * w, 0.06f * h)
        lineTo(1.1f * w, 0.56f * h)
        cubicTo(0.66f * w, 1.14f * h, 0.42f * w, 0.30f * h, -0.1f * w, 0.88f * h)
        close()
    }
    val spectrum = Brush.linearGradient(
        colors = liquidSpectrum(dark),
        start = Offset(0f, h * 0.65f), end = Offset(w, h * 0.32f)
    )
    val highlight = Brush.linearGradient(
        listOf(Color.White, Color.Transparent, Color.White, Color.Transparent, Color.White)
    )
    val edge = Stroke(2.dp.toPx())
    onDrawBehind {
        drawRect(base)
        drawPath(ribbon, spectrum, alpha = 0.68f)
        drawPath(ribbon, highlight, alpha = if (dark) 0.33f else 0.78f, style = edge)
    }
}

/** Move only the painted capsule. The tabs and their touch targets stay in place. */
@Composable
internal fun Modifier.liquidSelection(index: Int, count: Int, gap: Dp): Modifier {
    if (!LocalLiquidGlass.current || index !in 0 until count) return this
    val simple = LocalLowPowerDevice.current
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val position = if (LocalReducedMotion.current) null else animateFloatAsState(
        targetValue = index.toFloat(),
        animationSpec = tween(
            durationMillis = if (simple) KanimeMotion.Short3 else KanimeMotion.Medium1,
            easing = KanimeMotion.Emphasized
        ),
        label = "LiquidTab"
    )
    return drawWithCache {
        val spacing = gap.roundToPx().toFloat()
        val width = (size.width - (count - 1) * spacing) / count
        if (width <= 0f || size.height <= 0f) return@drawWithCache onDrawBehind { }
        val lens = Size(width, size.height)
        val radius = CornerRadius(lens.minDimension / 2)
        val fill = Brush.linearGradient(
            colors = liquidSpectrum(dark),
            start = Offset(0f, lens.height * 0.2f),
            end = Offset(width, lens.height * 0.8f)
        )
        val edge = if (simple) null else Stroke(1.dp.toPx())
        val rim = if (dark) liquidDarkRim.brush else liquidLightRim.brush
        onDrawBehind {
            val tab = (position?.value ?: index.toFloat()).coerceIn(0f, count - 1f)
            val x = tab * (width + spacing)
            // Translate the brush with the capsule so both ends retain the same colors.
            translate(left = if (layoutDirection == LayoutDirection.Rtl) size.width - width - x else x) {
                drawRoundRect(fill, size = lens, cornerRadius = radius, alpha = if (dark) 0.82f else 0.78f)
                if (edge != null) {
                    drawRoundRect(liquidSheen, size = lens, cornerRadius = radius, alpha = 0.72f)
                    drawRoundRect(rim, size = lens, cornerRadius = radius, style = edge)
                }
            }
        }
    }
}
