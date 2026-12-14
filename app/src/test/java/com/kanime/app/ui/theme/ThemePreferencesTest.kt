package com.kanime.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePreferencesTest {

    @Test
    fun freshInstallUsesClassicWithDynamicColorAndSystemBrightness() {
        assertTrue(ThemePreferences.dynamicColorFlow.value)
        assertEquals(ThemeStyle.CLASSIC, ThemePreferences.themeStyleFlow.value)
        assertEquals(ThemeMode.SYSTEM, ThemePreferences.themeModeFlow.value)
    }

    @Test
    fun themeStylesRoundTripAndUnknownValuesFallBackToClassic() {
        for (style in ThemeStyle.entries) {
            assertEquals(style, ThemeStyle.fromId(style.id))
        }
        assertEquals(ThemeStyle.CLASSIC, ThemeStyle.fromId("unknown"))
    }

    @Test
    fun legacyChristmasIsRespectedUntilAnExplicitStyleIsSaved() {
        assertEquals(ThemeStyle.CHRISTMAS, ThemeStyle.fromId(null, legacyChristmas = true))
        assertEquals(ThemeStyle.CLASSIC, ThemeStyle.fromId(null, legacyChristmas = false))
        assertEquals(ThemeStyle.FROSTED_GLASS, ThemeStyle.fromId("frosted_glass", legacyChristmas = true))
        assertEquals(ThemeStyle.CLASSIC, ThemeStyle.fromId("default", legacyChristmas = true))
        assertEquals(ThemeStyle.LIQUID_GLASS, ThemeStyle.fromId("liquid_glass", legacyChristmas = true))
    }
}
