package com.kanime.app.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w390dp-h844dp-mdpi")
class PlayerSpeedGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun rewindUsesElapsedTimeAndStopsAtTheBeginning() {
        assertEquals(8_000L, rewindPosition(10_000L, 1_000L))
        assertEquals(0L, rewindPosition(500L, 2_000L))
    }

    @Test
    fun releasesEachHoldWithoutSeekingOrTogglingControls() {
        var enabled by mutableStateOf(true)
        val presses = mutableListOf<PlaybackHold?>()
        var otherActions = 0
        compose.setContent {
            Box(
                Modifier.fillMaxSize().playerTapGestures(
                    onTap = { otherActions++ },
                    onDoubleTapLeft = { otherActions++ },
                    onDoubleTapRight = { otherActions++ },
                    onPlayPauseToggle = { otherActions++ },
                    onSpeedLongPress = { presses.add(it) },
                    playbackGesturesEnabled = enabled
                )
            )
        }
        fun press(fraction: Float) {
            compose.onRoot().performTouchInput { longClick(Offset(width * fraction, center.y)) }
        }

        press(0.8f)
        press(0.5f)
        press(0.2f)
        compose.runOnIdle { enabled = false }
        press(0.8f)
        press(0.2f)
        compose.runOnIdle {
            assertEquals(listOf(PlaybackHold.FORWARD, null, PlaybackHold.REWIND, null), presses)
            assertEquals(0, otherActions)
        }
    }
}
