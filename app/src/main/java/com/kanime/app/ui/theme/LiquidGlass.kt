package com.kanime.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val LocalLiquidGlass = staticCompositionLocalOf { false }

// Surfaces are neutral gray so the glass never picks up a blue/purple cast.
internal val LiquidLightColorScheme = GlassLightColorScheme.copy(
    primary = Color(0xFF0054C6), surfaceTint = Color(0xFF0054C6),
    primaryContainer = Color(0xFFCFE4FF), onPrimaryContainer = Color(0xFF003E99),
    secondary = Color(0xFF5A5A63), secondaryContainer = Color(0xFFE6E6EB),
    background = Color(0xFFF0F0F3), onBackground = Color(0xFF121214),
    surface = Color(0xFFFCFCFD), onSurface = Color(0xFF121214),
    surfaceVariant = Color(0xFFE4E4E9), surfaceDim = Color(0xFFDCDCE0), surfaceBright = Color(0xFFFCFCFD),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF5F5F7), surfaceContainerHigh = Color(0xFFF2F2F5),
    surfaceContainerHighest = Color(0xFFE6E6EA), onSurfaceVariant = Color(0xFF3A3A40),
    outline = Color(0xFF75757D), outlineVariant = Color(0xFFB2B2BA)
)
internal val LiquidDarkColorScheme = GlassDarkColorScheme.copy(
    primary = Color(0xFF90C8FF), surfaceTint = Color(0xFF90C8FF),
    primaryContainer = Color(0xFF123D76), onPrimaryContainer = Color(0xFFD5EBFF),
    secondary = Color(0xFFCFCFD6), secondaryContainer = Color(0xFF3A3A40),
    background = Color(0xFF0A0A0C), onBackground = Color(0xFFF6F6F8),
    surface = Color(0xFF141416), onSurface = Color(0xFFF6F6F8),
    surfaceVariant = Color(0xFF2E2E33), surfaceDim = Color(0xFF0A0A0C), surfaceBright = Color(0xFF353539),
    surfaceContainerLowest = Color(0xFF070708), surfaceContainerLow = Color(0xFF161618),
    surfaceContainer = Color(0xFF1B1B1E), surfaceContainerHigh = Color(0xFF242427),
    surfaceContainerHighest = Color(0xFF2F2F33), onSurfaceVariant = Color(0xFFD4D4DA),
    outline = Color(0xFF9A9AA2), outlineVariant = Color(0xFF65656D)
)

internal val liquidLightRim = BorderStroke(1.5.dp, Brush.linearGradient(
    0f to Color.White, 0.32f to Color(0xCCFFFFFF), 0.54f to Color(0x55B4B4BC),
    0.78f to Color(0x66FFFFFF), 1f to Color.White
))
internal val liquidDarkRim = BorderStroke(1.5.dp, Brush.linearGradient(
    0f to Color(0xD0FFFFFF), 0.31f to Color(0x50FFFFFF), 0.54f to Color(0x1FFFFFFF),
    0.82f to Color(0x45FFFFFF), 1f to Color(0xA3FFFFFF)
))
internal val liquidSheen = Brush.verticalGradient(
    0f to Color(0x70FFFFFF), 0.08f to Color(0x29FFFFFF), 0.48f to Color.Transparent,
    0.94f to Color(0x0AFFFFFF), 1f to Color(0x2EFFFFFF)
)

// Frosted capsule used for the selected tab. White glass, no color gradient.
private fun liquidSelectionFill(dark: Boolean) = if (dark) Color(0x38FFFFFF) else Color(0xEBFFFFFF)

// The backdrop stays fixed behind scrolling content. Neutral gray with a soft white glow only,
// and no screen capture, blur or render layers.
internal fun Modifier.liquidBackdrop(dark: Boolean, simple: Boolean) = drawWithCache {
    val base = if (dark) Color(0xFF0A0A0C) else Color(0xFFF0F0F3)
    if (simple || size.minDimension <= 0f) return@drawWithCache onDrawBehind { drawRect(base) }

    val glow = Brush.radialGradient(
        colors = listOf(Color.White.copy(alpha = if (dark) 0.07f else 0.85f), Color.Transparent),
        center = Offset(size.width * 0.5f, 0f),
        radius = size.maxDimension * 0.7f
    )
    onDrawBehind {
        drawRect(base)
        drawRect(glow)
    }
}

private val hudSmoke = Color(0xFF0B0B0D)
private val hudRim = BorderStroke(1.dp, liquidDarkRim.brush)
private val hudRimSimple = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
private val hudHighlight = Color(0x38FFFFFF)

/**
 * Player HUD button surface for Liquid Glass: smoky translucent glass, the same specular rim as the
 * tab bar, and (when [highlighted]) an extra frosted-white lift. Paints static brushes only,
 * with no blur, RenderEffect or offscreen layer, so it stays cheap over a playing video. Low-power
 * devices get a flat translucent fill and a hairline instead of the sheen. Other themes: no-op.
 */
@Composable
internal fun Modifier.liquidHudGlass(shape: Shape, highlighted: Boolean = false): Modifier {
    if (!LocalLiquidGlass.current) return this
    val simple = LocalLowPowerDevice.current
    val base = background(hudSmoke.copy(alpha = if (simple) 0.64f else 0.46f), shape)
    return base
        .then(if (highlighted) Modifier.background(hudHighlight, shape) else Modifier)
        .then(if (simple) Modifier else Modifier.background(liquidSheen, shape, alpha = 0.55f))
        .border(if (simple) hudRimSimple else hudRim, shape)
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
        val fill = liquidSelectionFill(dark)
        val edge = if (simple) null else Stroke(1.dp.toPx())
        val rim = if (dark) liquidDarkRim.brush else liquidLightRim.brush
        onDrawBehind {
            val tab = (position?.value ?: index.toFloat()).coerceIn(0f, count - 1f)
            val x = tab * (width + spacing)
            // Translate the capsule only; the fill is a flat frosted tone.
            translate(left = if (layoutDirection == LayoutDirection.Rtl) size.width - width - x else x) {
                drawRoundRect(fill, size = lens, cornerRadius = radius)
                if (edge != null) {
                    drawRoundRect(liquidSheen, size = lens, cornerRadius = radius, alpha = 0.72f)
                    drawRoundRect(rim, size = lens, cornerRadius = radius, style = edge)
                }
            }
        }
    }
}

/** True inside the player dialog while Liquid Glass is on, so shared buttons and chips go glassy. */
internal val LocalPlayerGlass = staticCompositionLocalOf { false }

internal enum class GlassTone { Strong, Normal, Outline, Flat }

private val panelRimDark = BorderStroke(1.dp, liquidDarkRim.brush)
private val panelRimLight = BorderStroke(1.dp, Color(0x24000000))
private val panelRimSimpleDark = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))

/**
 * Translucent frosted panel for player dialog controls (buttons, chips, rows). Static brushes
 * only, like [liquidHudGlass]. Does nothing outside Liquid Glass.
 */
@Composable
internal fun Modifier.liquidPanelGlass(shape: Shape, tone: GlassTone = GlassTone.Normal): Modifier {
    if (!LocalLiquidGlass.current || tone == GlassTone.Flat) return this
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val simple = LocalLowPowerDevice.current
    val fill = when (tone) {
        GlassTone.Strong -> if (dark) Color(0x42FFFFFF) else Color(0xE6FFFFFF)
        GlassTone.Normal -> if (dark) Color(0x24FFFFFF) else Color(0x99FFFFFF)
        else -> Color.Transparent
    }
    val rim = when {
        !dark -> panelRimLight
        simple -> panelRimSimpleDark
        else -> panelRimDark
    }
    return this
        .then(if (fill == Color.Transparent) Modifier else Modifier.background(fill, shape))
        .then(if (simple || tone == GlassTone.Outline) Modifier else Modifier.background(liquidSheen, shape, alpha = 0.45f))
        .border(rim, shape)
}

/** Smoky sheet / card container for player dialogs. Translucent, so it never needs a shadow. */
@Composable
internal fun playerGlassSheetColor(): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val simple = LocalLowPowerDevice.current
    return if (dark) Color(0xFF0E0E10).copy(alpha = if (simple) 0.94f else 0.82f)
    else Color(0xFFF7F7F9).copy(alpha = if (simple) 0.96f else 0.86f)
}

@Composable
internal fun playerGlassSheetBorder(): BorderStroke {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when {
        !dark -> BorderStroke(1.dp, Color(0x26000000))
        LocalLowPowerDevice.current -> panelRimSimpleDark
        else -> BorderStroke(1.dp, liquidDarkRim.brush)
    }
}

/**
 * Colour roles for the player dialog: neutral gray glass. Roles stay solid so the many
 * `.copy(alpha = ...)` calls in the player keep working; the frosted look comes from
 * [liquidPanelGlass] and the translucent sheet colour. Active states are a lighter gray and the
 * accent is plain white/black, so nothing carries a coloured gradient.
 */
private fun playerGlassScheme(base: ColorScheme, dark: Boolean): ColorScheme = if (dark) {
    base.copy(
        primary = Color.White, onPrimary = Color(0xFF0B0B0D),
        primaryContainer = Color(0xFF4A4A51), onPrimaryContainer = Color.White,
        secondary = Color(0xFFD4D4DA), onSecondary = Color(0xFF0B0B0D),
        secondaryContainer = Color(0xFF35353A), onSecondaryContainer = Color.White,
        tertiary = Color(0xFFD4D4DA), tertiaryContainer = Color(0xFF35353A), onTertiaryContainer = Color.White,
        background = Color(0xFF0A0A0C), onBackground = Color(0xFFF6F6F8),
        surface = Color(0xFF111113), onSurface = Color(0xFFF6F6F8),
        surfaceVariant = Color(0xFF2B2B30), onSurfaceVariant = Color(0xFFCFCFD6),
        surfaceTint = Color.Transparent,
        outline = Color(0xFF9A9AA2), outlineVariant = Color(0xFF55555C),
        surfaceContainerLowest = Color(0xFF0C0C0E), surfaceContainerLow = Color(0xFF161618),
        surfaceContainer = Color(0xFF1B1B1E), surfaceContainerHigh = Color(0xFF222225),
        surfaceContainerHighest = Color(0xFF2B2B2F),
        inverseSurface = Color(0xFFEDEDF0), inverseOnSurface = Color(0xFF111113),
        inversePrimary = Color(0xFF111113)
    )
} else {
    base.copy(
        primary = Color(0xFF16161A), onPrimary = Color.White,
        primaryContainer = Color(0xFFD6D6DD), onPrimaryContainer = Color(0xFF121214),
        secondary = Color(0xFF55555D), onSecondary = Color.White,
        secondaryContainer = Color(0xFFE1E1E6), onSecondaryContainer = Color(0xFF121214),
        tertiary = Color(0xFF55555D), tertiaryContainer = Color(0xFFE1E1E6), onTertiaryContainer = Color(0xFF121214),
        background = Color(0xFFF0F0F3), onBackground = Color(0xFF121214),
        surface = Color(0xFFF8F8FA), onSurface = Color(0xFF121214),
        surfaceVariant = Color(0xFFE4E4E9), onSurfaceVariant = Color(0xFF3A3A40),
        surfaceTint = Color.Transparent,
        outline = Color(0xFF75757D), outlineVariant = Color(0xFFC4C4CB),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F7F9),
        surfaceContainer = Color(0xFFF1F1F4), surfaceContainerHigh = Color(0xFFEBEBEF),
        surfaceContainerHighest = Color(0xFFE3E3E8),
        inverseSurface = Color(0xFF1C1C1F), inverseOnSurface = Color(0xFFF6F6F8),
        inversePrimary = Color(0xFFF6F6F8)
    )
}

/** Re-skins everything inside the player dialog with the neutral glass roles. No-op outside Liquid Glass. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayerGlassTheme(content: @Composable () -> Unit) {
    if (!LocalLiquidGlass.current) {
        content()
        return
    }
    val base = MaterialTheme.colorScheme
    val dark = base.surface.luminance() < 0.5f
    val scheme = remember(base, dark) { playerGlassScheme(base, dark) }
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        motionScheme = MaterialTheme.motionScheme
    ) {
        CompositionLocalProvider(LocalPlayerGlass provides true, content = content)
    }
}

/** Container color for a small control: transparent in Liquid Glass (the panel glass paints it), else [fallback]. */
@Composable
internal fun liquidControlColor(fallback: Color): Color =
    if (LocalLiquidGlass.current) Color.Transparent else fallback

/** Background for small pills and circles: frosted glass in Liquid Glass, else a plain [fallback] fill. */
@Composable
internal fun Modifier.liquidControlBackground(shape: Shape, tone: GlassTone, fallback: Color): Modifier =
    if (LocalLiquidGlass.current) liquidPanelGlass(shape, tone) else background(fallback, shape)
