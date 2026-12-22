@file:Suppress("RestrictedApi")

package com.kanime.app.ui

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.ui.screens.ExtensionSettingsPage
import com.kanime.app.ui.theme.KAnimeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class ExtensionSettingsPageTest {
    @get:Rule val compose = createComposeRule()

    private fun showSettings(dark: Boolean, build: (Context) -> Preference): PreferenceManager {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val context = ContextThemeWrapper(app, androidx.appcompat.R.style.Theme_AppCompat_DayNight_NoActionBar)
        val manager = PreferenceManager(context).apply { sharedPreferencesName = "source_settings_test" }
        val screen = manager.createPreferenceScreen(context)
        screen.addPreference(build(context))
        manager.setPreferences(screen)
        val adapter = PreferenceGroupAdapter(screen)
        val parent = RecyclerView(context)
        var dialog by mutableStateOf<Preference?>(null)
        manager.setOnDisplayPreferenceDialogListener { dialog = it }
        compose.setContent {
            KAnimeTheme(darkTheme = dark, dynamicColor = false, updateSystemBars = false) {
                ExtensionSettingsPage("Anikoto", "en", adapter, parent, dialog,
                    dismissDialog = { dialog = null }, onBack = {}, onError = { throw it })
            }
        }
        return manager
    }

    @Test fun firstRowIsVisibleAndChoiceUsesTheSourceListenerAndStorage() {
        val manager = showSettings(dark = true) { context ->
            ListPreference(context).apply {
                key = "mirror"
                title = "Preferred Mirror"
                entries = arrayOf<CharSequence>("Mirror A", "Mirror B", "Unavailable")
                entryValues = arrayOf<CharSequence>("a", "b", "blocked")
                setDefaultValue("a")
                setOnPreferenceChangeListener { _, value -> value != "blocked" }
            }
        }
        compose.onNodeWithText("Preferred Mirror").assertIsDisplayed().performClick()
        compose.onNodeWithText("Mirror B").performClick()
        compose.onNodeWithText("Mirror B").assertIsDisplayed()
        compose.onNodeWithText("Preferred Mirror").performClick()
        compose.onNodeWithText("Unavailable").performClick()
        compose.runOnIdle { assertEquals("b", manager.sharedPreferences?.getString("mirror", null)) }
    }

    @Test fun exclusionsAreOnlyCommittedOnConfirmation() {
        val manager = showSettings(dark = false) { context ->
            MultiSelectListPreference(context).apply {
                key = "excluded"
                title = "Exclude Servers"
                entries = arrayOf<CharSequence>("Server A", "Server B")
                entryValues = arrayOf<CharSequence>("a", "b")
                setDefaultValue(setOf("a"))
                positiveButtonText = "Apply"
                negativeButtonText = "Cancel"
            }
        }
        compose.onNodeWithText("Exclude Servers").performClick()
        compose.onNodeWithText("Server B").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(setOf("a"), manager.sharedPreferences?.getStringSet("excluded", null)) }
        compose.onNodeWithText("Exclude Servers").performClick()
        compose.onNodeWithText("Server B").performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.runOnIdle { assertEquals(setOf("a", "b"), manager.sharedPreferences?.getStringSet("excluded", null)) }
    }
}
