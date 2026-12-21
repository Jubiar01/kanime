package com.kanime.app.data.watchtogether

import com.kanime.app.data.watchtogether.voice.WatchTogetherRttBucket
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceBridge
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceCoordinator
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceMicPermission
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoicePeerLink
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoicePhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

/** Records every bridge operation; engine behavior is faked, coordinator logic is real. */
internal class FakeVoiceBridge : WatchTogetherVoiceBridge {
    val ops = ConcurrentLinkedQueue<String>()
    var micEnabled: Boolean? = null
    var speakerEnabled: Boolean? = null
    var released = false
    var remoteSignals = mutableListOf<Pair<String, String>>()

    override fun createPeer(memberId: String, polite: Boolean) {
        ops += "create:$memberId:${if (polite) "polite" else "impolite"}"
    }

    override fun closePeer(memberId: String) {
        ops += "close:$memberId"
    }

    override fun handleRemoteSignal(memberId: String, signalJson: String) {
        remoteSignals += memberId to signalJson
    }

    override fun setMicEnabled(enabled: Boolean) {
        ops += "mic:$enabled"
        micEnabled = enabled
    }

    override fun setSpeakerphoneEnabled(enabled: Boolean) {
        ops += "speaker:$enabled"
        speakerEnabled = enabled
    }

    override fun setPlaybackVolume(percent: Int) {
        ops += "playback:$percent"
    }

    override fun setStatsVisible(visible: Boolean) {
        ops += "stats:$visible"
    }

    override fun release() {
        released = true
        ops += "release"
    }

    fun opLog(): List<String> = ops.toList()
}

@OptIn(ExperimentalCoroutinesApi::class)
class WatchTogetherVoiceStateMachineTest {

    private fun newCoordinator(
        bridge: FakeVoiceBridge?,
        nowElapsed: () -> Long,
        voiceStateSink: MutableList<Boolean> = mutableListOf(),
        graceMs: Long = WatchTogetherVoiceCoordinator.DEFAULT_BACKGROUND_GRACE_MS,
    ): WatchTogetherVoiceCoordinator {
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        return WatchTogetherVoiceCoordinator(
            scope = scope,
            engineFactory = bridge?.let { factory -> { _ -> factory } },
            sendVoiceState = { micMuted -> voiceStateSink += micMuted; true },
            elapsedRealtimeMs = nowElapsed,
            backgroundGraceMs = graceMs,
        )
    }

    @Test
    fun politenessIsDeterministicAndAntisymmetric() {
        assertTrue(WatchTogetherVoiceCoordinator.isPolitePair("m_zzz", "m_aaa"))
        assertFalse(WatchTogetherVoiceCoordinator.isPolitePair("m_aaa", "m_zzz"))
    }

    @Test
    fun firstConnectAudioWaitsForMicPermissionThenDeniedJoinsListenOnly() {
        val bridge = FakeVoiceBridge()
        var now = 1_000L
        val coordinator = newCoordinator(bridge, { now })

        coordinator.requestConnectAudio(
            localMemberId = "m_me",
            remoteMemberIds = listOf("m_a", "m_b"),
            pushToTalk = false,
        )
        // Permission unresolved: no engine, no peers yet.
        assertEquals(WatchTogetherVoiceMicPermission.REQUESTING, coordinator.state.value.micPermission)
        assertEquals(WatchTogetherVoicePhase.CONNECTING, coordinator.state.value.phase)
        assertTrue(bridge.opLog().isEmpty())

        coordinator.onMicPermissionResult(granted = false, remoteMemberIds = listOf("m_a", "m_b"))
        val state = coordinator.state.value
        assertEquals(WatchTogetherVoiceMicPermission.DENIED, state.micPermission)
        assertTrue(state.listenOnly)
        assertTrue(state.micMuted)
        // Engine started, peers exist, mic forced off. Politeness: "m_me" > "m_a"/"m_b" -> polite.
        assertEquals(
            listOf("speaker:false", "create:m_a:polite", "create:m_b:polite", "mic:false"),
            bridge.opLog(),
        )
        assertTrue(coordinator.state.value.peers.containsKey("m_a"))
        assertEquals(WatchTogetherVoicePeerLink.NEW, coordinator.state.value.peers["m_a"]!!.link)
    }

    @Test
    fun grantedPermissionEnablesOpenMicAndSendsVoiceState() {
        val bridge = FakeVoiceBridge()
        val voiceStates = mutableListOf<Boolean>()
        val coordinator = newCoordinator(bridge, { 1_000L }, voiceStateSink = voiceStates)

        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(granted = true, remoteMemberIds = listOf("m_a"))

        assertFalse(coordinator.state.value.listenOnly)
        assertTrue(coordinator.state.value.micEnabled)
        assertEquals(true, bridge.micEnabled)
        // Voice-state announced on join.
        assertEquals(listOf(false), voiceStates)
    }

    @Test
    fun pushToTalkOnlyEnablesMicWhilePressed() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })

        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = true)
        coordinator.onMicPermissionResult(granted = true, remoteMemberIds = listOf("m_a"))
        assertEquals(false, bridge.micEnabled)

        // Open-mic toggle must be ignored in PTT mode.
        coordinator.toggleMicMuted()
        assertEquals(false, bridge.micEnabled)

        coordinator.setPttActive(true)
        assertEquals(true, bridge.micEnabled)
        coordinator.setPttActive(false)
        assertEquals(false, bridge.micEnabled)
    }

    @Test
    fun deniedPermissionStillMeansListenOnlyAfterLeavingAndRejoiningVoice() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("me", listOf("peer"), pushToTalk = false)
        coordinator.onMicPermissionResult(false, listOf("peer"))
        coordinator.disconnectAudio()
        coordinator.requestConnectAudio("me", listOf("peer"), pushToTalk = true)
        coordinator.setPttActive(true)
        assertTrue(coordinator.state.value.listenOnly)
        assertEquals(false, bridge.micEnabled)
    }

    @Test
    fun pushToTalkAnnouncesActualMicStateAndRestoresOpenMicMute() {
        val bridge = FakeVoiceBridge()
        val states = mutableListOf<Boolean>()
        val coordinator = newCoordinator(bridge, { 1_000L }, voiceStateSink = states)
        coordinator.requestConnectAudio("me", listOf("peer"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("peer"))
        coordinator.toggleMicMuted()
        coordinator.setPushToTalk(true)
        states.clear()
        coordinator.setPttActive(true)
        assertEquals(true, bridge.micEnabled)
        coordinator.onBackgrounded()
        assertFalse(coordinator.state.value.pttActive)
        assertEquals(listOf(false, true), states)
        coordinator.onForegrounded()
        coordinator.setPushToTalk(false)
        assertEquals(false, bridge.micEnabled)
    }

    @Test
    fun openMicMuteTogglesMicAndBroadcastsVoiceState() {
        val bridge = FakeVoiceBridge()
        val voiceStates = mutableListOf<Boolean>()
        val coordinator = newCoordinator(bridge, { 1_000L }, voiceStateSink = voiceStates)

        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        voiceStates.clear()

        coordinator.toggleMicMuted()
        assertTrue(coordinator.state.value.micMuted)
        assertEquals(false, bridge.micEnabled)
        assertEquals(listOf(true), voiceStates)

        coordinator.toggleMicMuted()
        assertFalse(coordinator.state.value.micMuted)
        assertEquals(true, bridge.micEnabled)
        assertEquals(listOf(true, false), voiceStates)
    }

    @Test
    fun peerSetFollowsRoomMembershipChanges() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        bridge.ops.clear()

        // Member joined -> peer created; member left -> peer closed; local id never peers.
        // "m_new" sorts after "m_me", so the local side is the impolite peer.
        coordinator.onRoomMembersChanged(listOf("m_me", "m_a", "m_new"))
        assertTrue(bridge.opLog().contains("create:m_new:impolite"))
        assertEquals(setOf("m_a", "m_new"), coordinator.state.value.peers.keys)

        coordinator.onRoomMembersChanged(listOf("m_me", "m_new"))
        assertTrue(bridge.opLog().contains("close:m_a"))
        assertEquals(setOf("m_new"), coordinator.state.value.peers.keys)
    }

    @Test
    fun membershipChangesIgnoredWhileVoiceOff() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.onRoomMembersChanged(listOf("m_a", "m_b"))
        assertTrue(bridge.opLog().isEmpty())
        assertTrue(coordinator.state.value.peers.isEmpty())
    }

    @Test
    fun iceFailureRetriesOnceThenMarksPeerUnavailable() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_b"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_b"))
        bridge.ops.clear()

        coordinator.onPeerLinkChanged("m_b", WatchTogetherVoicePeerLink.CONNECTED)
        assertEquals(WatchTogetherVoicePeerLink.CONNECTED, coordinator.state.value.peers["m_b"]!!.link)
        assertEquals(WatchTogetherVoicePhase.CONNECTED, coordinator.state.value.phase)

        coordinator.onPeerLinkChanged("m_b", WatchTogetherVoicePeerLink.FAILED)
        // First failure: retry once (close + recreate), peer back to CONNECTING.
        assertTrue(bridge.opLog().containsAll(listOf("close:m_b", "create:m_b:polite")))
        val retried = coordinator.state.value.peers["m_b"]!!
        assertTrue(retried.retriedOnce)
        assertEquals(WatchTogetherVoicePeerLink.CONNECTING, retried.link)

        coordinator.onPeerLinkChanged("m_b", WatchTogetherVoicePeerLink.FAILED)
        assertEquals(WatchTogetherVoicePeerLink.UNAVAILABLE, coordinator.state.value.peers["m_b"]!!.link)
    }

    @Test
    fun statsRunOnlyWithTheRoomPanelVisibleInForeground() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("me", listOf("peer"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("peer"))
        coordinator.setStatsVisible(true)
        coordinator.setStatsVisible(true)
        coordinator.onBackgrounded()
        coordinator.onForegrounded()
        coordinator.setStatsVisible(false)
        assertEquals(
            listOf("stats:true", "stats:false", "stats:true", "stats:false"),
            bridge.opLog().filter { it.startsWith("stats:") },
        )
    }

    @Test
    fun speakingIndicatorsAndRttBucketFlowIntoState() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))

        coordinator.onSpeakingChanged("m_a", true)
        assertTrue(coordinator.state.value.peers["m_a"]!!.speaking)
        coordinator.onSpeakingChanged("m_a", false)
        assertFalse(coordinator.state.value.peers["m_a"]!!.speaking)

        assertEquals(WatchTogetherRttBucket.UNKNOWN, coordinator.state.value.worstRtt)
        coordinator.onRttChanged(WatchTogetherRttBucket.GOOD)
        assertEquals(WatchTogetherRttBucket.GOOD, coordinator.state.value.worstRtt)
        coordinator.onRttChanged(WatchTogetherRttBucket.POOR)
        assertEquals(WatchTogetherRttBucket.POOR, coordinator.state.value.worstRtt)
    }

    @Test
    fun remoteSignalsForwardToBridgeAndUnknownSendersCreatePeers() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        bridge.ops.clear()

        coordinator.onRemoteSignal("m_a", """{"kind":"offer","sdp":"v=0"}""")
        assertEquals(1, bridge.remoteSignals.size)
        assertEquals("m_a" to """{"kind":"offer","sdp":"v=0"}""", bridge.remoteSignals.first())

        // Unknown sender while voice active: lazily creates a peer, then feeds the signal.
        coordinator.onRemoteSignal("m_new", """{"kind":"answer","sdp":"v=0"}""")
        assertTrue(bridge.opLog().contains("create:m_new:impolite"))
        assertEquals(2, bridge.remoteSignals.size)
    }

    @Test
    fun remoteSignalFromUnknownMemberKeepsExistingPeers() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        bridge.ops.clear()

        // A signal from a member we have not peered with yet (late voice joiner) must add
        // ONLY that peer — never tear down the peers we already have.
        coordinator.onRemoteSignal("m_new", """{"kind":"offer","sdp":"v=0"}""")
        assertEquals(setOf("m_a", "m_new"), coordinator.state.value.peers.keys)
        assertFalse(bridge.opLog().contains("close:m_a"))
        assertTrue(bridge.opLog().contains("create:m_new:impolite"))
        assertEquals(1, bridge.remoteSignals.size)
    }

    @Test
    fun backgroundGraceTimerClosesPeersAfterThirtySeconds() {
        val bridge = FakeVoiceBridge()
        var now = 10_000L
        val coordinator = newCoordinator(bridge, { now }, graceMs = 30_000L)
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        bridge.ops.clear()

        // Player UI leaves foreground: grace starts, peers stay.
        coordinator.onBackgrounded()
        assertTrue(coordinator.state.value.backgroundGraceActive)
        assertTrue(coordinator.state.value.peers.isNotEmpty())

        now += 29_000L
        coordinator.tick(now)
        assertTrue(coordinator.state.value.backgroundGraceActive)
        assertTrue(coordinator.state.value.peers.isNotEmpty())

        now += 1_500L // crosses the 30s boundary
        coordinator.tick(now)
        assertFalse(coordinator.state.value.backgroundGraceActive)
        assertEquals(WatchTogetherVoicePhase.DISCONNECTED, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.peers.isEmpty())
        assertTrue(bridge.opLog().contains("close:m_a"))
        assertTrue(bridge.released)
    }

    @Test
    fun returningToForegroundCancelsGraceTimer() {
        val bridge = FakeVoiceBridge()
        var now = 10_000L
        val coordinator = newCoordinator(bridge, { now })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        bridge.ops.clear()

        coordinator.onBackgrounded()
        now += 25_000L
        coordinator.tick(now)
        assertTrue(coordinator.state.value.backgroundGraceActive)

        coordinator.onForegrounded()
        assertFalse(coordinator.state.value.backgroundGraceActive)
        now += 10_000L
        coordinator.tick(now)
        // Still in the session: grace was cancelled before expiry.
        assertEquals(WatchTogetherVoicePhase.CONNECTING, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.peers.isNotEmpty())
    }

    @Test
    fun reconnectRebuildsPeersAndResendsVoiceState() {
        val bridge = FakeVoiceBridge()
        val voiceStates = mutableListOf<Boolean>()
        val coordinator = newCoordinator(bridge, { 1_000L }, voiceStateSink = voiceStates)
        coordinator.requestConnectAudio("m_me", listOf("m_a", "m_b"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a", "m_b"))
        coordinator.setMicMuted(true)
        voiceStates.clear()
        bridge.ops.clear()

        coordinator.onSessionReconnected(listOf("m_me", "m_b", "m_new"))
        assertTrue(bridge.opLog().containsAll(listOf("close:m_a", "close:m_b", "create:m_b:polite", "create:m_new:impolite")))
        assertEquals(setOf("m_b", "m_new"), coordinator.state.value.peers.keys)
        // Local mic state re-announced after the transport came back.
        assertEquals(listOf(true), voiceStates)
    }

    @Test
    fun disconnectAudioTearsEverythingDown() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))
        bridge.ops.clear()

        coordinator.disconnectAudio()
        assertEquals(WatchTogetherVoicePhase.DISCONNECTED, coordinator.state.value.phase)
        assertTrue(coordinator.state.value.peers.isEmpty())
        assertTrue(bridge.opLog().contains("close:m_a"))
        assertTrue(bridge.released)
        // Mic permission is remembered: reconnecting audio later skips the prompt.
        assertEquals(WatchTogetherVoiceMicPermission.GRANTED, coordinator.state.value.micPermission)
    }

    @Test
    fun missingEngineFailsGracefullyWithoutCrashing() {
        val coordinator = newCoordinator(bridge = null, nowElapsed = { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        assertEquals(WatchTogetherVoicePhase.FAILED, coordinator.state.value.phase)
        assertNull(coordinator.state.value.peers["m_a"])
    }

    @Test
    fun remoteMicStateUpdatesChipsOnlyForKnownPeers() {
        val bridge = FakeVoiceBridge()
        val coordinator = newCoordinator(bridge, { 1_000L })
        coordinator.requestConnectAudio("m_me", listOf("m_a"), pushToTalk = false)
        coordinator.onMicPermissionResult(true, listOf("m_a"))

        coordinator.setRemoteMicState("m_a", muted = false)
        assertFalse(coordinator.state.value.peers["m_a"]!!.micMuted)

        // Unknown member: silently ignored.
        coordinator.setRemoteMicState("m_ghost", muted = true)
        assertNull(coordinator.state.value.peers["m_ghost"])
    }
}
