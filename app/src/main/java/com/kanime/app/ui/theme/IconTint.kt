package com.kanime.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Shared icon accents. Choose the shade from the icon's surface, including in forced-dark players. */
enum class IconTint(
    private val light: Color,
    private val dark: Color,
    private val christmasLight: Color,
    private val christmasDark: Color
) {
    VIOLET(Color(0xFF6941B3), Color(0xFFCDB5FF), Color(0xFF77396E), Color(0xFFF1BDE7)),
    TEAL(Color(0xFF006B62), Color(0xFF78DED0), Color(0xFF00665D), Color(0xFF8AE1CE)),
    CORAL(Color(0xFFAA3831), Color(0xFFFFB4A9), ChristmasLightSecondary, ChristmasDarkSecondary),
    AMBER(Color(0xFF895000), Color(0xFFFFCA79), ChristmasLightTertiary, ChristmasDarkTertiary),
    GREEN(Color(0xFF30672E), Color(0xFFA2DB96), ChristmasLightPrimary, ChristmasDarkPrimary),
    INDIGO(Color(0xFF414EA3), Color(0xFFBBC3FF), Color(0xFF424F84), Color(0xFFC3CEFF)),
    BLUE(Color(0xFF155D9B), Color(0xFF9DCEFF), Color(0xFF165E78), Color(0xFFA4E1FA)),
    ROSE(Color(0xFFA02C65), Color(0xFFFFB0D1), Color(0xFF942B4E), Color(0xFFFFB4C8));

    val color: Color
        @Composable @ReadOnlyComposable
        get() = on(MaterialTheme.colorScheme.surface)

    @Composable
    @ReadOnlyComposable
    fun on(container: Color): Color {
        // Glass containers are translucent, so judge them by what they look like over the surface.
        val effective = if (container.alpha < 1f) container.compositeOver(MaterialTheme.colorScheme.surface) else container
        return resolve(effective, LocalChristmasTheme.current)
    }

    internal fun resolve(container: Color, christmas: Boolean): Color {
        val darkSurface = container.luminance() < 0.3f
        return when {
            christmas -> if (darkSurface) christmasDark else christmasLight
            darkSurface -> dark
            else -> light
        }
    }

    // Video controls sit on a dark scrim even when the surrounding screen is light.
    val onVideo: Color
        @Composable @ReadOnlyComposable
        get() = lerp(on(Color.Black), Color.White, 0.32f)

    companion object {
        /** Keep the button's disabled content color and give enabled actions a warm highlight. */
        val onPrimary: Color
            @Composable @ReadOnlyComposable
            get() {
                val content = LocalContentColor.current
                if (content.alpha < 1f) return content
                // Player glass buttons are frosted, so keep the label color instead of the dark onPrimary.
                if (LocalPlayerGlass.current && LocalLiquidGlass.current) return content
                val scheme = MaterialTheme.colorScheme
                return lerp(scheme.onPrimary, AMBER.on(scheme.primary), 0.35f)
            }
    }
}
