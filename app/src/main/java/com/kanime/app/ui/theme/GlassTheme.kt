package com.kanime.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

internal val LocalGlassTheme = staticCompositionLocalOf { false }

// Keep Material roles opaque. Only surfaces that know what is behind them opt into translucency.
internal val GlassLightColorScheme = lightColorScheme(
    primary = Color(0xFF005B83), onPrimary = Color.White,
    primaryContainer = Color(0xFFB9E7FF), onPrimaryContainer = Color(0xFF00334F),
    secondary = Color(0xFF4B5193), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E0FF), onSecondaryContainer = Color(0xFF242A65),
    tertiary = Color(0xFF006960), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFACF4E6), onTertiaryContainer = Color(0xFF003E39),
    background = Color(0xFFE8F3FF), onBackground = Color(0xFF10233B),
    surface = Color(0xFFF4FAFF), onSurface = Color(0xFF10233B),
    surfaceVariant = Color(0xFFDCEAF8), onSurfaceVariant = Color(0xFF384D66),
    outline = Color(0xFF5D738E), outlineVariant = Color(0xFF9AB6D1),
    surfaceDim = Color(0xFFD1E0F0), surfaceBright = Color(0xFFFAFDFF),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF9FCFF),
    surfaceContainer = Color(0xFFEEF6FF), surfaceContainerHigh = Color(0xFFE1EEFB),
    surfaceContainerHighest = Color(0xFFD4E6F8),
    inverseSurface = Color(0xFF192D47), inverseOnSurface = Color(0xFFEAF5FF),
    inversePrimary = Color(0xFF87DEFF)
)

internal val GlassDarkColorScheme = darkColorScheme(
    primary = Color(0xFF87DEFF), onPrimary = Color(0xFF00354D),
    primaryContainer = Color(0xFF074F70), onPrimaryContainer = Color(0xFFD3F3FF),
    secondary = Color(0xFFBFC2FF), onSecondary = Color(0xFF232A62),
    secondaryContainer = Color(0xFF393F78), onSecondaryContainer = Color(0xFFE4E5FF),
    tertiary = Color(0xFF7FE0D1), onTertiary = Color(0xFF003832),
    tertiaryContainer = Color(0xFF005149), onTertiaryContainer = Color(0xFFACF4E6),
    background = Color(0xFF091428), onBackground = Color(0xFFECF6FF),
    surface = Color(0xFF0F1E34), onSurface = Color(0xFFECF6FF),
    surfaceVariant = Color(0xFF2B405C), onSurfaceVariant = Color(0xFFC1D4EA),
    outline = Color(0xFF94ABC5), outlineVariant = Color(0xFF4B6786),
    surfaceDim = Color(0xFF091428), surfaceBright = Color(0xFF344B68),
    surfaceContainerLowest = Color(0xFF060F20), surfaceContainerLow = Color(0xFF172C47),
    surfaceContainer = Color(0xFF1B314D), surfaceContainerHigh = Color(0xFF203958),
    surfaceContainerHighest = Color(0xFF2C4665),
    inverseSurface = Color(0xFFEAF5FF), inverseOnSurface = Color(0xFF192D47),
    inversePrimary = Color(0xFF005B83)
)

/** Size-relative light pools and a curved reflection, cached until the window changes size. */
@Composable
internal fun Modifier.glassBackdrop(): Modifier {
    if (!LocalGlassTheme.current) return this
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val simple = LocalLowPowerDevice.current
    if (LocalLiquidGlass.current) return liquidBackdrop(dark, simple)
    return drawWithCache {
        val base = Brush.linearGradient(
            if (dark) listOf(Color(0xFF103B50), Color(0xFF091428), Color(0xFF312953))
            else listOf(Color(0xFFB4F0FC), Color(0xFFE8F3FF), Color(0xFFCCC9FF))
        )
        if (simple || size.minDimension <= 0f) {
            return@drawWithCache onDrawBehind { drawRect(base) }
        }
        val w = size.width
        val h = size.height
        val glow = Brush.radialGradient(
            colors = listOf(if (dark) Color(0xFF403778) else Color(0xFFCEC3FF), Color.Transparent),
            center = Offset(w * 0.94f, h * 0.22f),
            radius = size.maxDimension * 0.56f
        )
        val wave = Path().apply {
            moveTo(0f, h * 0.66f)
            cubicTo(w * 0.42f, h * 0.32f, w * 0.64f, h * 0.78f, w, h * 0.36f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        val reflection = Brush.linearGradient(
            colors = listOf(if (dark) Color(0x552BCBE3) else Color(0x990CE3DC), Color.Transparent),
            start = Offset(0f, h * 0.53f),
            end = Offset(w * 0.35f, h * 0.94f)
        )
        onDrawBehind {
            drawRect(base)
            drawRect(glow)
            drawPath(wave, reflection)
        }
    }
}

// Floating controls need a dense tint to keep text readable as artwork scrolls behind them.
@Composable
internal fun Color.glassTint(floating: Boolean = false): Color {
    if (!LocalGlassTheme.current) return this
    val opacity = when {
        LocalLiquidGlass.current && floating -> 0.88f
        floating -> 0.93f
        LocalLowPowerDevice.current -> 0.82f
        LocalLiquidGlass.current -> 0.54f
        else -> 0.62f
    }
    return copy(alpha = minOf(alpha, opacity))
}

private val lightRim = BorderStroke(1.dp, Brush.linearGradient(
    listOf(Color.White, Color(0x5998B9DA), Color(0xF0FFFFFF))
))
private val darkRim = BorderStroke(1.dp, Brush.linearGradient(
    listOf(Color(0x99DBFAFF), Color(0x246FA0CA), Color(0x669AABFF))
))
private val sheen = Brush.linearGradient(
    0f to Color(0x66FFFFFF), 0.35f to Color.Transparent, 1f to Color(0x2287DFFF)
)

@Composable
internal fun glassBorder(): BorderStroke {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when {
        LocalLowPowerDevice.current -> BorderStroke(1.dp, Color.White.copy(alpha = if (dark) 0.22f else 0.8f))
        LocalLiquidGlass.current -> if (dark) liquidDarkRim else liquidLightRim
        dark -> darkRim
        else -> lightRim
    }
}

@Composable
internal fun Modifier.glassSheen(shape: Shape): Modifier {
    if (!LocalGlassTheme.current || LocalLowPowerDevice.current) return this
    return background(if (LocalLiquidGlass.current) liquidSheen else sheen, shape)
}
