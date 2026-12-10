package com.kanime.app.ui.player

import com.kanime.app.data.plugin.PluginServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackServerRecoveryTest {

    private fun server(name: String, sourceId: String, type: String = "sub") =
        PluginServer(name = name, sourceId = sourceId, type = type)

    @Test
    fun transientErrorsReconnectAndRefreshSameServerBeforeSwitching() {
        val tracker = ServerRecoveryTracker()
        tracker.onServerSelected("hd1")

        // First transient error (even at 0ms startup): reconnects on current URL.
        assertEquals(
            RecoveryAction.REPREPARE_SAME_URL,
            tracker.decideRecovery(
                nowMs = 1_000L,
                currentSourceId = "hd1",
                httpStatusCode = 502,
                isLoopbackUrl = true,
                autoSelectStream = true,
                hasFallbackCandidate = true,
            ),
        )

        // Second error in same burst (>500ms later): refreshes the SAME server instead of switching.
        assertEquals(
            RecoveryAction.REFRESH_SAME_SERVER,
            tracker.decideRecovery(
                nowMs = 3_000L,
                currentSourceId = "hd1",
                httpStatusCode = 502,
                isLoopbackUrl = true,
                autoSelectStream = true,
                hasFallbackCandidate = true,
            ),
        )

        // Only after both same-URL retry and fresh re-extraction fail does auto-select switch.
        assertEquals(
            RecoveryAction.SWITCH_TO_FALLBACK,
            tracker.decideRecovery(
                nowMs = 6_000L,
                currentSourceId = "hd1",
                httpStatusCode = 502,
                isLoopbackUrl = true,
                autoSelectStream = true,
                hasFallbackCandidate = true,
            ),
        )
    }

    @Test
    fun expiredRemoteTokenSkipsStaleReprepareAndRefreshesSameServer() {
        val tracker = ServerRecoveryTracker()
        tracker.onServerSelected("kwik-1")

        assertEquals(
            RecoveryAction.REFRESH_SAME_SERVER,
            tracker.decideRecovery(
                nowMs = 2_000L,
                currentSourceId = "kwik-1",
                httpStatusCode = 403,
                isLoopbackUrl = false,
                autoSelectStream = true,
                hasFallbackCandidate = true,
            ),
        )
    }

    @Test
    fun healthyPlaybackResetsTransientStrikesSoGoodServerStaysSelected() {
        val tracker = ServerRecoveryTracker(healthyResetDurationMs = 12_000L)
        tracker.onServerSelected("hd1")

        assertEquals(
            RecoveryAction.REPREPARE_SAME_URL,
            tracker.decideRecovery(1_000L, "hd1", null, isLoopbackUrl = false, autoSelectStream = true, hasFallbackCandidate = true),
        )
        assertEquals(
            RecoveryAction.REFRESH_SAME_SERVER,
            tracker.decideRecovery(3_000L, "hd1", null, isLoopbackUrl = false, autoSelectStream = true, hasFallbackCandidate = true),
        )

        // Play steadily for >= 12s -> strikes reset.
        assertFalse(tracker.onPlaybackStateTick(5_000L, isReadyAndPlaying = true, serverMarkedFailed = false))
        assertTrue(tracker.onPlaybackStateTick(17_500L, isReadyAndPlaying = true, serverMarkedFailed = false))

        // Another blip minutes later starts fresh on the SAME server instead of switching away.
        assertEquals(
            RecoveryAction.REPREPARE_SAME_URL,
            tracker.decideRecovery(120_000L, "hd1", null, isLoopbackUrl = false, autoSelectStream = true, hasFallbackCandidate = true),
        )
    }

    @Test
    fun manualServerSelectionNeverAutoSwitchesOnFailure() {
        val tracker = ServerRecoveryTracker()
        tracker.onServerSelected("hd2")

        assertEquals(
            RecoveryAction.REPREPARE_SAME_URL,
            tracker.decideRecovery(1_000L, "hd2", null, isLoopbackUrl = false, autoSelectStream = false, hasFallbackCandidate = true),
        )
        assertEquals(
            RecoveryAction.REFRESH_SAME_SERVER,
            tracker.decideRecovery(3_000L, "hd2", null, isLoopbackUrl = false, autoSelectStream = false, hasFallbackCandidate = true),
        )
        assertEquals(
            RecoveryAction.SHOW_MANUAL_RETRY,
            tracker.decideRecovery(6_000L, "hd2", null, isLoopbackUrl = false, autoSelectStream = false, hasFallbackCandidate = true),
        )
    }

    @Test
    fun duplicateErrorsWithinWindowAreDebounced() {
        val tracker = ServerRecoveryTracker(duplicateErrorWindowMs = 500L)
        tracker.onServerSelected("hd1")

        assertEquals(
            RecoveryAction.REPREPARE_SAME_URL,
            tracker.decideRecovery(1_000L, "hd1", null, isLoopbackUrl = false, autoSelectStream = true, hasFallbackCandidate = true),
        )
        assertEquals(
            RecoveryAction.NONE,
            tracker.decideRecovery(1_200L, "hd1", null, isLoopbackUrl = false, autoSelectStream = true, hasFallbackCandidate = true),
        )
    }

    @Test
    fun fallbackNeverCrossSwitchesSubToDubWhenMatchingAudioExists() {
        val servers = listOf(
            server("HD-1", "s1", type = "sub"),
            server("HD-2", "s2", type = "sub"),
            server("HD-1", "d1", type = "dub"),
        )

        assertEquals("s2", selectTransportFallbackCandidate(servers, setOf("s1"), "sub")?.sourceId)
        // Once all sub servers failed, do not switch audio language to dub automatically.
        assertNull(selectTransportFallbackCandidate(servers, setOf("s1", "s2"), "sub"))
    }

    @Test
    fun planServersToTryRespectsLockedManualServerPreference() {
        val servers = listOf(
            server("Vidstream-2", "v2", type = "sub"),
            server("HD-2", "h2", type = "sub"),
            server("HD-1", "h1", type = "sub"),
        )

        val locked = planServersToTry(
            sortedServers = servers,
            serverToUse = null,
            autoChain = false,
            preferredManualServerName = "HD-2",
            selectedAudioType = "sub",
            failedSourceIds = emptySet(),
            lockToPreferredManualServer = true,
        )
        assertEquals(listOf("h2"), locked.map { it.sourceId })
    }
}
