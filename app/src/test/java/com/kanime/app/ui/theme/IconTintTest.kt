package com.kanime.app.ui.theme

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconTintTest {
    @Test
    fun christmasAccentsMatchTheActiveSurface() {
        for (scheme in listOf(ChristmasLightColorScheme, ChristmasDarkColorScheme)) {
            assertEquals(scheme.primary, IconTint.GREEN.resolve(scheme.surface, christmas = true))
            assertEquals(scheme.secondary, IconTint.CORAL.resolve(scheme.surface, christmas = true))
            assertEquals(scheme.tertiary, IconTint.AMBER.resolve(scheme.surface, christmas = true))
        }
    }

    @Test
    fun iconsContrastWithSurfacesAndSelectedContainers() {
        val schemes = listOf(
            LightKanimeColorScheme to false,
            DarkKanimeColorScheme to false,
            GlassLightColorScheme to false,
            GlassDarkColorScheme to false,
            LiquidLightColorScheme to false,
            LiquidDarkColorScheme to false,
            ChristmasLightColorScheme to true,
            ChristmasDarkColorScheme to true
        )
        for ((scheme, christmas) in schemes) {
            val backgrounds = listOf(
                scheme.surface, scheme.surfaceContainerLow, scheme.surfaceContainer,
                scheme.surfaceContainerHigh, scheme.surfaceContainerHighest,
                scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer
            )
            for (background in backgrounds) {
                for (tint in IconTint.entries) {
                    val icon = tint.resolve(background, christmas).luminance()
                    val base = background.luminance()
                    val contrast = (maxOf(icon, base) + 0.05f) / (minOf(icon, base) + 0.05f)
                    assertTrue("$tint on $background has contrast $contrast", contrast >= 3f)
                }
            }
        }
    }
}
