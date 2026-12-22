package com.kanime.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal val LocalClassicTheme = staticCompositionLocalOf { true }

val LightKanimeColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    inverseSurface = LightInverseSurface,
    inverseOnSurface = LightInverseOnSurface,
    inversePrimary = LightInversePrimary,
    surfaceTint = LightSurfaceTint,
    scrim = LightScrim
)

val DarkKanimeColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceDim = DarkSurfaceDim,
    surfaceBright = DarkSurfaceBright,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    inversePrimary = DarkInversePrimary,
    surfaceTint = DarkSurfaceTint,
    scrim = DarkScrim
)

val ChristmasLightColorScheme = lightColorScheme(
    primary = ChristmasLightPrimary,
    onPrimary = ChristmasLightOnPrimary,
    primaryContainer = ChristmasLightPrimaryContainer,
    onPrimaryContainer = ChristmasLightOnPrimaryContainer,
    secondary = ChristmasLightSecondary,
    onSecondary = ChristmasLightOnSecondary,
    secondaryContainer = ChristmasLightSecondaryContainer,
    onSecondaryContainer = ChristmasLightOnSecondaryContainer,
    tertiary = ChristmasLightTertiary,
    onTertiary = ChristmasLightOnTertiary,
    tertiaryContainer = ChristmasLightTertiaryContainer,
    onTertiaryContainer = ChristmasLightOnTertiaryContainer,
    error = ChristmasLightError,
    onError = ChristmasLightOnError,
    errorContainer = ChristmasLightErrorContainer,
    onErrorContainer = ChristmasLightOnErrorContainer,
    background = ChristmasLightBackground,
    onBackground = ChristmasLightOnBackground,
    surface = ChristmasLightSurface,
    onSurface = ChristmasLightOnSurface,
    surfaceVariant = ChristmasLightSurfaceVariant,
    onSurfaceVariant = ChristmasLightOnSurfaceVariant,
    outline = ChristmasLightOutline,
    outlineVariant = ChristmasLightOutlineVariant,
    surfaceDim = ChristmasLightSurfaceDim,
    surfaceBright = ChristmasLightSurfaceBright,
    surfaceContainerLowest = ChristmasLightSurfaceContainerLowest,
    surfaceContainerLow = ChristmasLightSurfaceContainerLow,
    surfaceContainer = ChristmasLightSurfaceContainer,
    surfaceContainerHigh = ChristmasLightSurfaceContainerHigh,
    surfaceContainerHighest = ChristmasLightSurfaceContainerHighest,
    inverseSurface = ChristmasLightInverseSurface,
    inverseOnSurface = ChristmasLightInverseOnSurface,
    inversePrimary = ChristmasLightInversePrimary,
    surfaceTint = ChristmasLightSurfaceTint,
    scrim = ChristmasLightScrim
)

val ChristmasDarkColorScheme = darkColorScheme(
    primary = ChristmasDarkPrimary,
    onPrimary = ChristmasDarkOnPrimary,
    primaryContainer = ChristmasDarkPrimaryContainer,
    onPrimaryContainer = ChristmasDarkOnPrimaryContainer,
    secondary = ChristmasDarkSecondary,
    onSecondary = ChristmasDarkOnSecondary,
    secondaryContainer = ChristmasDarkSecondaryContainer,
    onSecondaryContainer = ChristmasDarkOnSecondaryContainer,
    tertiary = ChristmasDarkTertiary,
    onTertiary = ChristmasDarkOnTertiary,
    tertiaryContainer = ChristmasDarkTertiaryContainer,
    onTertiaryContainer = ChristmasDarkOnTertiaryContainer,
    error = ChristmasDarkError,
    onError = ChristmasDarkOnError,
    errorContainer = ChristmasDarkErrorContainer,
    onErrorContainer = ChristmasDarkOnErrorContainer,
    background = ChristmasDarkBackground,
    onBackground = ChristmasDarkOnBackground,
    surface = ChristmasDarkSurface,
    onSurface = ChristmasDarkOnSurface,
    surfaceVariant = ChristmasDarkSurfaceVariant,
    onSurfaceVariant = ChristmasDarkOnSurfaceVariant,
    outline = ChristmasDarkOutline,
    outlineVariant = ChristmasDarkOutlineVariant,
    surfaceDim = ChristmasDarkSurfaceDim,
    surfaceBright = ChristmasDarkSurfaceBright,
    surfaceContainerLowest = ChristmasDarkSurfaceContainerLowest,
    surfaceContainerLow = ChristmasDarkSurfaceContainerLow,
    surfaceContainer = ChristmasDarkSurfaceContainer,
    surfaceContainerHigh = ChristmasDarkSurfaceContainerHigh,
    surfaceContainerHighest = ChristmasDarkSurfaceContainerHighest,
    inverseSurface = ChristmasDarkInverseSurface,
    inverseOnSurface = ChristmasDarkInverseOnSurface,
    inversePrimary = ChristmasDarkInversePrimary,
    surfaceTint = ChristmasDarkSurfaceTint,
    scrim = ChristmasDarkScrim
)

@Composable
internal fun kanimeColorScheme(style: ThemeStyle, darkTheme: Boolean, dynamicColor: Boolean): androidx.compose.material3.ColorScheme {
    return when {
        style == ThemeStyle.LIQUID_GLASS ->
            if (darkTheme) LiquidDarkColorScheme else LiquidLightColorScheme
        style == ThemeStyle.FROSTED_GLASS ->
            if (darkTheme) GlassDarkColorScheme else GlassLightColorScheme
        style == ThemeStyle.CHRISTMAS ->
            if (darkTheme) ChristmasDarkColorScheme else ChristmasLightColorScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkKanimeColorScheme
        else -> LightKanimeColorScheme
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KAnimeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = ThemePreferences.DEFAULT_DYNAMIC_COLOR,
    updateSystemBars: Boolean = true,
    @Suppress("UNUSED_PARAMETER") animateTransition: Boolean = true,
    playerGlass: Boolean = false,
    styleOverride: ThemeStyle? = null,
    content: @Composable () -> Unit
) {
    val preferredStyle by ThemePreferences.themeStyleFlow.collectAsStateWithLifecycle()
    val style = styleOverride ?: preferredStyle
    val classic = style == ThemeStyle.CLASSIC
    val colorScheme = kanimeColorScheme(style, darkTheme, dynamicColor)

    val windowSize = rememberKanimeWindowSize()
    val tier = DevicePerformanceTier.tier(LocalContext.current)
    val lowPowerDevice = tier == PerformanceTier.LOW
    val reducedMotion = rememberReduceMotion() || lowPowerDevice

    val view = LocalView.current
    if (updateSystemBars && !view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            window?.let {
                val insetsController = WindowCompat.getInsetsController(it, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                it.decorView.setBackgroundColor(colorScheme.background.toArgb())
            }
        }
    }

    CompositionLocalProvider(
        LocalWindowSizeClass provides windowSize,
        LocalReducedMotion provides reducedMotion,
        LocalLowPowerDevice provides lowPowerDevice,
        LocalClassicTheme provides classic,
        LocalChristmasTheme provides (style == ThemeStyle.CHRISTMAS),
        LocalGlassTheme provides (style == ThemeStyle.FROSTED_GLASS || style == ThemeStyle.LIQUID_GLASS),
        LocalLiquidGlass provides (style == ThemeStyle.LIQUID_GLASS)
    ) {
        // Keep one composition when switching styles so navigation and scroll state survive.
        MaterialTheme(
            motionScheme = kanimeMotionScheme(tier, reducedMotion, classic),
            colorScheme = colorScheme,
            typography = if (classic) ClassicTypography else Typography,
            shapes = if (classic) ClassicShapes else KanimeShapes,
            content = { if (playerGlass) PlayerGlassTheme(content) else content() }
        )
    }
}
