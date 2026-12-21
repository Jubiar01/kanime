package com.kanime.app.data.watchtogether.voice

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class WatchTogetherVoicePhase {
    /** Voice fully off; no peer connections exist. */
    DISCONNECTED,

    /** User opted in; peers are being created / ICE is running. */
    CONNECTING,

    /** At least one peer link is up (audio can flow). */
    CONNECTED,

    /** Opt-in failed hard (e.g. engine unavailable). UI offers a retry; nothing crashes. */
    FAILED,
}

enum class WatchTogetherVoicePeerLink {
    /** Peer object requested but no exchange yet. */
    NEW,

    /** ICE/negotiation in progress. */
    CONNECTING,

    CONNECTED,

    /** ICE failed; the coordinator retries once before giving up. */
    FAILED,

    /** ICE failed after the single automatic retry. */
    UNAVAILABLE,
}

enum class WatchTogetherVoiceMicPermission { NOT_REQUESTED, REQUESTING, GRANTED, DENIED }

enum class WatchTogetherRttBucket { UNKNOWN, GOOD, OK, POOR }

@Immutable
data class WatchTogetherVoicePeer(
    val memberId: String,
    val link: WatchTogetherVoicePeerLink = WatchTogetherVoicePeerLink.NEW,
    /** Remote-reported mic state (from voice-state messages). */
    val micMuted: Boolean = true,
    val speaking: Boolean = false,
    val retriedOnce: Boolean = false,
)

@Immutable
data class WatchTogetherVoiceState(
    val phase: WatchTogetherVoicePhase = WatchTogetherVoicePhase.DISCONNECTED,
    val micPermission: WatchTogetherVoiceMicPermission = WatchTogetherVoiceMicPermission.NOT_REQUESTED,
    val micMuted: Boolean = false,
    /** Setting: push-to-talk instead of open mic (persisted in WatchTogetherPrefsStore). */
    val pushToTalk: Boolean = false,
    /** Live PTT press state; only meaningful when [pushToTalk] is true. */
    val pttActive: Boolean = false,
    val speakerOn: Boolean = false,
    /** Permission denied -> joined as listen-only; room and chat still work. */
    val listenOnly: Boolean = false,
    val peers: Map<String, WatchTogetherVoicePeer> = emptyMap(),
    val worstRtt: WatchTogetherRttBucket = WatchTogetherRttBucket.UNKNOWN,
    val backgroundGraceActive: Boolean = false,
) {
    val isJoined: Boolean
        get() = phase == WatchTogetherVoicePhase.CONNECTING || phase == WatchTogetherVoicePhase.CONNECTED

    val connectedPeerCount: Int
        get() = peers.count { it.value.link == WatchTogetherVoicePeerLink.CONNECTED }

    /** Effective mic-enablement handed to the engine after every state change. */
    val micEnabled: Boolean
        get() = !listenOnly && (if (pushToTalk) pttActive else !micMuted)
}

/**
 * Platform operations the coordinator drives. Faked in unit tests; implemented by
 * [WatchTogetherVoiceEngine] on top of the WebRTC SDK.
 */
interface WatchTogetherVoiceBridge {
    fun createPeer(memberId: String, polite: Boolean)
    fun closePeer(memberId: String)
    fun handleRemoteSignal(memberId: String, signalJson: String)
    fun setMicEnabled(enabled: Boolean)
    fun setPlaybackVolume(percent: Int)
    fun setSpeakerphoneEnabled(enabled: Boolean)
    fun setStatsVisible(visible: Boolean)
    fun release()
}

/** Callbacks the engine raises back into the coordinator. */
interface WatchTogetherVoiceBridgeListener {
    fun onPeerLinkChanged(memberId: String, link: WatchTogetherVoicePeerLink)
    fun onSpeakingChanged(memberId: String, speaking: Boolean)
    fun onRttChanged(bucket: WatchTogetherRttBucket)
    fun onEngineFailed(reason: String)
}

/**
 * Pure voice-session state machine for the audio mesh (fully unit-testable with a faked
 * [WatchTogetherVoiceBridge]).
 *
 * Responsibilities:
 * - Opt-in join/leave ("connect audio" is never automatic).
 * - Peer lifecycle mirrors room membership: member joined -> create peer; member left -> close.
 * - Deterministic perfect-negotiation politeness: `polite = localMemberId > remoteMemberId`.
 * - ICE failure -> retry once -> mark peer UNAVAILABLE (never crash).
 * - Push-to-talk vs open mic, self mute, listen-only after permission denial.
 * - Background grace: when the player UI leaves the foreground, peers are torn down after
 *   [backgroundGraceMs] unless the user returns ([tick] drives expiry from a monotonic clock).
 * - Reconnect rebuild: on session reconnect the peers are rebuilt from the fresh member list
 *   and the local voice-state is re-sent.
 */
class WatchTogetherVoiceCoordinator(
    private val scope: CoroutineScope,
    /** memberId -> platform bridge (may return null to disable voice); factory itself optional. */
    private val engineFactory: ((localMemberId: String) -> WatchTogetherVoiceBridge?)? = null,
    private val sendVoiceState: (micMuted: Boolean) -> Boolean = { false },
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val backgroundGraceMs: Long = DEFAULT_BACKGROUND_GRACE_MS,
    private val onVoiceLeft: () -> Unit = {},
) : WatchTogetherVoiceBridgeListener {

    private val _state = MutableStateFlow(WatchTogetherVoiceState())
    val state: StateFlow<WatchTogetherVoiceState> = _state.asStateFlow()

    private var localMemberId: String = ""
    private var bridge: WatchTogetherVoiceBridge? = null
    private var backgroundedAtElapsedMs: Long? = null
    private var statsVisible = false
    private var playbackVolume = 100

    /** Affects incoming voice only, including when joined listen-only. */
    fun setPlaybackVolume(percent: Int) {
        val bounded = percent.coerceIn(0, 100)
        if (bounded == playbackVolume) return
        playbackVolume = bounded
        bridge?.setPlaybackVolume(bounded)
    }

    fun setStatsVisible(visible: Boolean) {
        if (statsVisible == visible) return
        statsVisible = visible
        bridge?.setStatsVisible(visible && backgroundedAtElapsedMs == null)
    }

    // ------------------------------------------------------------------ opt-in join/leave

    /**
     * UI entry point for "connect audio". When the mic permission has not been resolved yet,
     * the state machine parks in [WatchTogetherVoiceMicPermission.REQUESTING] and waits for
     * [onMicPermissionResult]; the caller is expected to launch the runtime prompt.
     */
    fun requestConnectAudio(localMemberId: String, remoteMemberIds: Collection<String>, pushToTalk: Boolean) {
        if (state.value.phase == WatchTogetherVoicePhase.CONNECTED ||
            state.value.phase == WatchTogetherVoicePhase.CONNECTING
        ) {
            return
        }
        this.localMemberId = localMemberId
        val denied = _state.value.micPermission == WatchTogetherVoiceMicPermission.DENIED
        _state.value = _state.value.copy(
            phase = WatchTogetherVoicePhase.CONNECTING,
            listenOnly = denied,
            micMuted = denied || _state.value.micMuted,
            pushToTalk = pushToTalk,
            pttActive = false,
        )
        if (engineFactory == null) {
            failVoice("Voice engine unavailable")
            return
        }
        if (_state.value.micPermission == WatchTogetherVoiceMicPermission.NOT_REQUESTED ||
            _state.value.micPermission == WatchTogetherVoiceMicPermission.REQUESTING
        ) {
            _state.value = _state.value.copy(micPermission = WatchTogetherVoiceMicPermission.REQUESTING)
            return
        }
        startEngine(remoteMemberIds)
    }

    /** Runtime RECORD_AUDIO result. Denied -> join as listen-only; the room still works. */
    fun onMicPermissionResult(granted: Boolean, remoteMemberIds: Collection<String>) {
        val current = _state.value
        if (current.micPermission != WatchTogetherVoiceMicPermission.REQUESTING) return
        _state.value = current.copy(
            micPermission = if (granted) {
                WatchTogetherVoiceMicPermission.GRANTED
            } else {
                WatchTogetherVoiceMicPermission.DENIED
            },
            listenOnly = !granted,
            micMuted = !granted,
        )
        if (_state.value.phase == WatchTogetherVoicePhase.CONNECTING ||
            _state.value.phase == WatchTogetherVoicePhase.FAILED
        ) {
            if (granted || _state.value.listenOnly) {
                startEngine(remoteMemberIds)
            }
        }
    }

    fun disconnectAudio(reason: String = "User left voice") {
        teardown(phase = WatchTogetherVoicePhase.DISCONNECTED)
    }

    // ------------------------------------------------------------------ membership changes

    /** Only participants advertising voice should incur peer or negotiation work. */
    fun onVoiceRosterChanged(micStates: Map<String, Boolean>) {
        if (bridge == null) return
        if (micStates.keys != state.value.peers.keys) onRoomMembersChanged(micStates.keys)
        micStates.forEach { (memberId, muted) -> setRemoteMicState(memberId, muted) }
    }

    private fun phaseFor(peers: Map<String, WatchTogetherVoicePeer>): WatchTogetherVoicePhase =
        if (peers.values.any { it.link == WatchTogetherVoicePeerLink.CONNECTED }) {
            WatchTogetherVoicePhase.CONNECTED
        } else {
            WatchTogetherVoicePhase.CONNECTING
        }

    /** Align the peer set with the current voice participants. */
    fun onRoomMembersChanged(remoteMemberIds: Collection<String>) {
        val current = _state.value
        if (current.phase != WatchTogetherVoicePhase.CONNECTED &&
            current.phase != WatchTogetherVoicePhase.CONNECTING
        ) {
            return
        }
        val targets = remoteMemberIds.filter { it != localMemberId }.toSet()
        val active = bridge ?: return
        val toAdd = targets - current.peers.keys
        val toRemove = current.peers.keys - targets

        var peers = current.peers
        toRemove.forEach { memberId ->
            active.closePeer(memberId)
            peers = peers - memberId
        }
        toAdd.forEach { memberId ->
            active.createPeer(memberId, polite = isPolite(memberId))
            peers = peers + (memberId to WatchTogetherVoicePeer(memberId = memberId))
        }
        if (peers != current.peers) {
            _state.value = current.copy(peers = peers, phase = phaseFor(peers))
        }
    }

    /** Reconnect rebuild: fresh room-state arrived after a transport drop. */
    fun onSessionReconnected(remoteMemberIds: Collection<String>, memberId: String = localMemberId) {
        localMemberId = memberId
        val current = _state.value
        if (current.phase != WatchTogetherVoicePhase.CONNECTED &&
            current.phase != WatchTogetherVoicePhase.CONNECTING
        ) {
            return
        }
        if (bridge == null) return
        teardownPeers()
        _state.value = current.copy(phase = WatchTogetherVoicePhase.CONNECTING, peers = emptyMap())
        onRoomMembersChanged(remoteMemberIds)
        // Re-announce our mic state so other members' chips recover instantly.
        sendVoiceState(!_state.value.micEnabled)
    }

    fun onSessionClosed() {
        teardown(phase = WatchTogetherVoicePhase.DISCONNECTED)
    }

    // ------------------------------------------------------------------ mic / speaker / PTT

    fun toggleMicMuted() {
        val current = _state.value
        if (current.listenOnly || current.pushToTalk) return
        setMicMuted(!current.micMuted)
    }

    fun setMicMuted(muted: Boolean) {
        val current = _state.value
        if (current.listenOnly) return
        _state.value = current.copy(micMuted = muted)
        applyMicState()
        sendVoiceState(muted)
    }

    fun setPushToTalk(enabled: Boolean) {
        val current = _state.value
        if (current.pushToTalk == enabled) return
        _state.value = current.copy(pushToTalk = enabled, pttActive = false)
        applyMicState()
        if (bridge != null) sendVoiceState(!_state.value.micEnabled)
    }

    /** Push-to-talk press/release; ignored in open-mic mode. */
    fun setPttActive(active: Boolean) {
        val current = _state.value
        if (!current.pushToTalk || current.listenOnly || current.pttActive == active) return
        _state.value = current.copy(pttActive = active)
        applyMicState()
        if (bridge != null) sendVoiceState(!_state.value.micEnabled)
    }

    fun toggleSpeaker() {
        val next = !_state.value.speakerOn
        _state.value = _state.value.copy(speakerOn = next)
        bridge?.setSpeakerphoneEnabled(next)
    }

    fun setRemoteMicState(memberId: String, muted: Boolean) {
        val current = _state.value
        val peer = current.peers[memberId] ?: return
        if (peer.micMuted == muted) return
        _state.value = current.copy(
            peers = current.peers + (memberId to peer.copy(micMuted = muted)),
        )
    }

    // ------------------------------------------------------------------ backgrounding rule

    /** Player UI left the foreground: start the 30s grace timer (no foreground service in v1.5). */
    fun onBackgrounded() {
        if (_state.value.pttActive) setPttActive(false)
        val current = _state.value
        if (current.phase != WatchTogetherVoicePhase.CONNECTED &&
            current.phase != WatchTogetherVoicePhase.CONNECTING
        ) {
            return
        }
        if (backgroundedAtElapsedMs != null) return
        backgroundedAtElapsedMs = elapsedRealtimeMs()
        bridge?.setStatsVisible(false)
        _state.value = current.copy(backgroundGraceActive = true)
    }

    fun onForegrounded() {
        backgroundedAtElapsedMs = null
        if (_state.value.backgroundGraceActive) {
            bridge?.setStatsVisible(statsVisible)
            _state.value = _state.value.copy(backgroundGraceActive = false)
        }
    }

    /** Driven by the controller loop; expires the background grace window. */
    fun tick(nowElapsedMs: Long = elapsedRealtimeMs()) {
        val since = backgroundedAtElapsedMs ?: return
        if ((nowElapsedMs - since) >= backgroundGraceMs) {
            backgroundedAtElapsedMs = null
            disconnectAudio()
        }
    }

    // ------------------------------------------------------------------ bridge listener

    override fun onPeerLinkChanged(memberId: String, link: WatchTogetherVoicePeerLink) {
        val current = _state.value
        val peer = current.peers[memberId] ?: return
        if (peer.link == link || peer.link == WatchTogetherVoicePeerLink.UNAVAILABLE) return
        var updatedPeer = peer.copy(link = link, speaking = false)
        when (link) {
            WatchTogetherVoicePeerLink.FAILED -> {
                if (!peer.retriedOnce) {
                    // Retry once: close and recreate the peer from scratch.
                    updatedPeer = updatedPeer.copy(retriedOnce = true, link = WatchTogetherVoicePeerLink.CONNECTING)
                    bridge?.closePeer(memberId)
                    bridge?.createPeer(memberId, polite = isPolite(memberId))
                } else {
                    bridge?.closePeer(memberId)
                    updatedPeer = updatedPeer.copy(link = WatchTogetherVoicePeerLink.UNAVAILABLE)
                }
            }
            else -> Unit
        }
        val peers = current.peers + (memberId to updatedPeer)
        _state.value = current.copy(peers = peers, phase = phaseFor(peers))
    }

    override fun onSpeakingChanged(memberId: String, speaking: Boolean) {
        val current = _state.value
        val peer = current.peers[memberId] ?: return
        if (peer.speaking == speaking) return
        _state.value = current.copy(peers = current.peers + (memberId to peer.copy(speaking = speaking)))
    }

    override fun onRttChanged(bucket: WatchTogetherRttBucket) {
        if (_state.value.worstRtt == bucket) return
        _state.value = _state.value.copy(worstRtt = bucket)
    }

    override fun onEngineFailed(reason: String) {
        failVoice(reason)
    }

    // ------------------------------------------------------------------ signaling

    /** Remote voice-signal arrived via the session; forward into the engine. */
    fun onRemoteSignal(fromMemberId: String, signalJson: String) {
        val current = _state.value
        if (current.phase != WatchTogetherVoicePhase.CONNECTED &&
            current.phase != WatchTogetherVoicePhase.CONNECTING
        ) {
            return
        }
        if (current.peers[fromMemberId] == null) {
            // Unknown sender (joined meanwhile?): lazily add ONLY the missing peer.
            // Never pass a partial member set here — onRoomMembersChanged closes peers that
            // are absent from the target list, which would tear down the whole mesh.
            onRoomMembersChanged(current.peers.keys + fromMemberId)
        }
        bridge?.handleRemoteSignal(fromMemberId, signalJson)
    }

    private fun startEngine(remoteMemberIds: Collection<String>) {
        val factory = engineFactory ?: return
        val activeBridge = try {
            factory(localMemberId)
        } catch (t: Throwable) {
            failVoice(t.message ?: "Voice engine failed to start")
            return
        } ?: run {
            failVoice("Voice engine unavailable")
            return
        }
        bridge = activeBridge
        // Announce before any offer/ICE can arrive on the other end.
        sendVoiceState(!_state.value.micEnabled)
        activeBridge.setSpeakerphoneEnabled(_state.value.speakerOn)
        if (playbackVolume != 100) activeBridge.setPlaybackVolume(playbackVolume)
        if (statsVisible && backgroundedAtElapsedMs == null) activeBridge.setStatsVisible(true)
        var peers = emptyMap<String, WatchTogetherVoicePeer>()
        remoteMemberIds.filter { it != localMemberId }.forEach { memberId ->
            activeBridge.createPeer(memberId, polite = isPolite(memberId))
            peers = peers + (memberId to WatchTogetherVoicePeer(memberId = memberId))
        }
        _state.value = _state.value.copy(
            phase = WatchTogetherVoicePhase.CONNECTING,
            peers = peers,
        )
        applyMicState()
    }

    private fun applyMicState() {
        bridge?.setMicEnabled(_state.value.micEnabled)
    }

    private fun isPolite(remoteMemberId: String): Boolean = localMemberId > remoteMemberId

    private fun failVoice(reason: String) {
        teardown(phase = WatchTogetherVoicePhase.FAILED)
    }

    private fun teardownPeers() {
        val activeBridge = bridge ?: return
        _state.value.peers.keys.forEach { memberId ->
            runCatching { activeBridge.closePeer(memberId) }
        }
    }

    private fun teardown(phase: WatchTogetherVoicePhase) {
        if (bridge != null) onVoiceLeft()
        teardownPeers()
        bridge?.release()
        bridge = null
        backgroundedAtElapsedMs = null
        _state.value = WatchTogetherVoiceState(
            micPermission = _state.value.micPermission,
            pushToTalk = _state.value.pushToTalk,
            speakerOn = false,
            listenOnly = false,
            phase = phase,
        )
    }

    companion object {
        const val DEFAULT_BACKGROUND_GRACE_MS = 30_000L

        /** Deterministic, collision-free politeness shared by both peers. */
        fun isPolitePair(localMemberId: String, remoteMemberId: String): Boolean {
            return localMemberId > remoteMemberId
        }
    }
}
