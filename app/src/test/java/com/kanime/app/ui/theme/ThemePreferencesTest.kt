package com.kanime.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePreferencesTest {

    @Test
    fun dynamicColorDefaultsToEnabledAndThemeModeDefaultsToSystem() {
        assertTrue(ThemePreferences.dynamicColorFlow.value)
        assertEquals(ThemeMode.SYSTEM, ThemePreferences.themeModeFlow.value)
    }

    @Test
    fun christmasThemeDefaultsToOff() {
        // The festive palette + snowfall must be strictly opt-in from Settings > Appearance.
        assertTrue(!ThemePreferences.christmasThemeFlow.value)
    }
}
