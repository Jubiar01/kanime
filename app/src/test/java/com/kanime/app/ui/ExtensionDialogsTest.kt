package com.kanime.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.kanime.app.data.extension.Installed
import com.kanime.app.data.extension.Medium
import com.kanime.app.data.extension.Release
import com.kanime.app.data.extension.Repository
import com.kanime.app.data.extension.Row
import com.kanime.app.ui.screens.AddRepositoryDialog
import com.kanime.app.ui.screens.TrustExtensionDialog
import com.kanime.app.ui.theme.KAnimeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h740dp-mdpi")
class ExtensionDialogsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun invalidAddressCanBeCorrectedAndRetriedInPlace() {
        var address by mutableStateOf("")
        var error by mutableStateOf<String?>(null)
        var submitted: String? = null
        compose.setContent {
            KAnimeTheme(darkTheme = false, dynamicColor = false, updateSystemBars = false) {
                AddRepositoryDialog(Medium.MANGA, address, busy = false, error = error,
                    onAddressChange = { address = it; error = null },
                    onDismiss = { kotlin.error("Unexpected dismissal") },
                    onSubmit = { submitted = it; error = "Repository already added." })
            }
        }
        val add = compose.onNode(hasText("Add repository") and hasClickAction())
        add.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("http://example.org/index.pb")
        add.performClick()
        compose.onNodeWithText("Use an HTTPS repository URL", substring = true).assertExists()
        compose.runOnIdle { assertNull(submitted) }
        compose.onNodeWithContentDescription("Clear").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("owner/repository")
        add.performClick()
        compose.onNodeWithText("Repository already added.").assertExists()
        compose.runOnIdle {
            assertEquals("https://raw.githubusercontent.com/owner/repository/repo/repo.json", submitted)
            assertEquals("owner/repository", address)
        }
    }

    @Test fun trustShowsInstalledIdentityAndBlocksMismatchedSigners() {
        val pkg = "eu.kanade.tachiyomi.animeextension.en.example"
        val release = Release(pkg, "Example", "en", "16.3", 3, "https://example.org/source.apk", false)
        val installed = Installed(pkg, "16.2", 2, "a".repeat(64), "token", "path", listOf("Entry"))
        val repo = Repository(Medium.ANIME, "https://example.org/index.json", "", listOf(release))
        var row by mutableStateOf(Row(repo, release, installed, null, enabled = false, configurable = true))
        var confirmations = 0
        compose.setContent {
            KAnimeTheme(darkTheme = true, dynamicColor = false, updateSystemBars = false) {
                TrustExtensionDialog(row, busy = false, error = null, onDismiss = {}, onConfirm = { confirmations++ })
            }
        }
        compose.onNodeWithText("v16.2", substring = true).assertExists()
        compose.onNodeWithText(pkg).assertExists()
        compose.onNodeWithText(installed.signer).assertExists()
        compose.onNodeWithText("does not declare a signing key", substring = true).assertExists()
        compose.onNodeWithText("Trust and enable").assertIsEnabled()
        compose.runOnIdle { row = row.copy(repo = repo.copy(signer = "b".repeat(64))) }
        compose.onNodeWithText("Trust and enable").assertIsNotEnabled()
        compose.runOnIdle { row = row.copy(repo = repo.copy(signer = installed.signer)) }
        compose.onNodeWithText("Trust and enable").performClick()
        compose.runOnIdle { assertEquals(1, confirmations) }
    }
}
