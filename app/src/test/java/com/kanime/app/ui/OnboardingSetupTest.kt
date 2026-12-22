package com.kanime.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kanime.app.ui.screens.OnboardingContent
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemeStyle
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-mdpi")
class OnboardingSetupTest {
    @get:Rule val compose = createComposeRule()
    private var finished = false
    private var permissionRequested = false
    private var selected = ThemeStyle.CLASSIC

    private fun show(name: String = "") {
        compose.setContent {
            var style by remember { mutableStateOf(selected) }
            KAnimeTheme(updateSystemBars = false, dynamicColor = false, styleOverride = style) {
                OnboardingContent(
                    themeMode = ThemeMode.SYSTEM, themeStyle = style, accountName = name,
                    onThemeStyleChange = { selected = it; style = it },
                    dynamicColor = false, supportsDynamicColor = true, supportsPerAppInstallPerm = true,
                    installPermGranted = false, showOpenSettingsFallback = false, routedForPermission = false,
                    isOnline = false, pluginFolderName = null, plugins = emptyList(), catalogVersion = 1,
                    isCheckingCatalog = false, catalogCheckFailed = true, pendingCatalogUpdate = null,
                    downloadingPluginId = null, downloadProgress = 0f, downloadErrorPluginId = null,
                    onThemeModeChange = {}, onDynamicColorChange = {},
                    onRequestInstallPermission = { permissionRequested = true }, onOpenAppSettings = {},
                    onChoosePluginFolder = {}, onCheckCatalog = {}, onApplyCatalogUpdate = {},
                    onDownloadOrInstallPlugin = { _, _ -> }, onInstallAllPending = { _, _ -> },
                    onFinish = { finished = true }
                )
            }
        }
    }

    @Test fun signedInUserCanChangeThemeAndFinishOffline() {
        show("Akira")
        compose.onNodeWithText("Welcome, Akira").assertIsDisplayed()
        compose.onNodeWithText("Get started").performClick()
        compose.onNodeWithText("Liquid Glass").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(ThemeStyle.LIQUID_GLASS, selected) }
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Allow").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(permissionRequested) }
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Step 4 of 5").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Explore KAnime").performClick()
        compose.runOnIdle { assertTrue(finished) }
    }

    @Test
    @Config(qualifiers = "en-w820dp-h420dp-mdpi")
    fun guestCanJumpToPermissionsGoBackAndSkip() {
        show()
        compose.onNodeWithText("Connected to AniList").assertDoesNotExist()
        compose.onNodeWithText("Permissions").performScrollTo().performClick()
        compose.onNodeWithText("Step 3 of 5").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Step 2 of 5").assertIsDisplayed()
        compose.onNodeWithText("Skip").performClick()
        compose.runOnIdle { assertTrue(finished) }
    }
}
