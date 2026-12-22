package com.kanime.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.kanime.app.data.anilist.AniListAccount
import com.kanime.app.data.anilist.Account
import com.kanime.app.data.anilist.bundledClient
import com.kanime.app.ui.screens.AniListTokenDialog
import com.kanime.app.ui.screens.AniListIdentity
import com.kanime.app.ui.screens.ListPage
import com.kanime.app.ui.screens.ListViewModel
import com.kanime.app.ui.screens.AniListWelcome
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.OnboardingPreferences
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.ThemeStyle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class AniListWelcomeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun choosingGuestStartsSetupWithoutCompletingIt() {
        val context = RuntimeEnvironment.getApplication()
        OnboardingPreferences.reset(context)
        AniListAccount.init(context)
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                AniListWelcome(OnboardingPreferences::finishAccountStep)
            }
        }
        compose.waitUntil(timeoutMillis = 5000) { AniListAccount.ready.value }
        val signIn = compose.onNodeWithText("Sign in with AniList")
        if (bundledClient) signIn.performScrollTo().assertIsDisplayed().assertIsEnabled() else signIn.assertDoesNotExist()
        compose.onNodeWithText("Numeric client ID").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Sign in with token").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Continue as guest").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(OnboardingPreferences.accountStepFinished.value)
            assertFalse(OnboardingPreferences.isCompleted)
            OnboardingPreferences.markCompleted(context)
            assertTrue(OnboardingPreferences.isCompleted)
            OnboardingPreferences.reset(context)
            assertFalse(OnboardingPreferences.accountStepFinished.value)
            assertFalse(OnboardingPreferences.isCompleted)
        }
    }

    @Test
    @Config(qualifiers = "en-w820dp-h420dp-mdpi")
    fun changingWelcomeAppearanceKeepsLoginChoices() {
        val context = RuntimeEnvironment.getApplication()
        ThemePreferences.init(context)
        AniListAccount.init(context)
        val previous = ThemePreferences.themeStyleFlow.value
        try {
            compose.setContent {
                KAnimeTheme(updateSystemBars = false) { AniListWelcome {} }
            }
            compose.waitUntil(timeoutMillis = 5000) { AniListAccount.ready.value }
            compose.onNodeWithText("Appearance").performScrollTo().performClick()
            compose.onNodeWithText("Frosted glass").performClick()
            compose.runOnIdle { assertEquals(ThemeStyle.FROSTED_GLASS, ThemePreferences.themeStyleFlow.value) }
            if (bundledClient) compose.onNodeWithText("Sign in with AniList").performScrollTo().assertIsEnabled()
            compose.onNodeWithText("Sign in with token").performScrollTo().assertIsEnabled()
            compose.onNodeWithText("Continue as guest").performScrollTo().assertIsEnabled()
        } finally {
            compose.runOnIdle { ThemePreferences.setThemeStyle(context, previous) }
        }
    }

    @Test fun accountShortcutOpensMangaWithoutStaleFilters() {
        val vm = ListViewModel().apply {
            open(ListPage.Settings)
            query = "old search"
            filter = "Watching"
        }
        compose.setContent {
            KAnimeTheme(updateSystemBars = false) {
                AniListIdentity(Account(viewer = 1, name = "Viewer"), vm)
            }
        }
        compose.onNodeWithText("Manga").performClick()
        compose.runOnIdle {
            assertTrue(vm.manga)
            assertEquals("All", vm.filter)
            assertEquals("", vm.query)
            assertEquals(ListPage.Library, vm.stack.last())
            vm.back()
            assertEquals(ListPage.Settings, vm.stack.last())
        }
    }

    @Test fun tokenIsOnlySubmittedAfterExplicitPasteAndConfirmation() {
        val context = RuntimeEnvironment.getApplication()
        val clipboard = requireNotNull(context.getSystemService(ClipboardManager::class.java))
        val example = "example-header.example_payload.signature"
        clipboard.setPrimaryClip(ClipData.newPlainText("example", " $example\n"))
        var submitted: String? = null
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                AniListTokenDialog(onDismiss = {}, onConfirm = { submitted = it })
            }
        }
        val confirm = compose.onNodeWithText("Confirm token")
        confirm.assertIsNotEnabled()
        compose.onNodeWithText("Paste").performClick()
        confirm.assertIsEnabled()
        compose.runOnIdle { assertNull(submitted) }
        confirm.performClick()
        compose.runOnIdle { assertEquals(example, submitted) }
    }

    @Test fun malformedTokenCanBeCancelledWithoutSigningIn() {
        var cancelled = false
        compose.setContent {
            KAnimeTheme(updateSystemBars = false, animateTransition = false) {
                AniListTokenDialog(onDismiss = { cancelled = true }, onConfirm = { error("Unexpected submission") })
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("https://anilist.co/")
        compose.onNodeWithText("Confirm token").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertTrue(cancelled) }
    }
}
