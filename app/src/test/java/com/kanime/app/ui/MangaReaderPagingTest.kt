package com.kanime.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.kanime.app.data.manga.ReadingMode
import com.kanime.app.ui.screens.ReaderViewport
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class MangaReaderPagingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun swipingAdvancesInTheSelectedDirectionAndSwitchingKeepsThePage() {
        var mode by mutableStateOf(ReadingMode.LEFT_TO_RIGHT)
        var page = 0
        compose.setContent {
            key(mode) {
                ReaderViewport(mode, start = page, pages = 5, toggleControls = {}, onPage = { page = it }) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals(1, page)
            mode = ReadingMode.RIGHT_TO_LEFT
        }
        compose.runOnIdle { assertEquals(1, page) }
        compose.onRoot().performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(2, page) }
    }
}
