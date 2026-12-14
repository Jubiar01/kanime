package com.kanime.app.data.watchtogether

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

@Immutable
data class WatchTogetherRoomState(
    val code: String,
    val localMemberId: String,
    val hostId: String,
    val members: List<WatchTogetherMember>,
    val animeId: String = "",
    val episodeNumber: Int = 1,
    val hostPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f,
) {
    val isHost: Boolean
        get() = localMemberId.isNotBlank() && localMemberId == hostId

    val hostMember: WatchTogetherMember?
        get() = members.firstOrNull { it.id == hostId }
}

sealed interface WatchTogetherSessionState {
    data object Idle : WatchTogetherSessionState
    data class Joining(val code: String, val nickname: String) : WatchTogetherSessionState
    data class Active(val room: WatchTogetherRoomState) : WatchTogetherSessionState
    data class Reconnecting(val room: WatchTogetherRoomState, val attempt: Int = 1) : WatchTogetherSessionState
    data class Closed(val reason: String? = null) : WatchTogetherSessionState
}

sealed interface WatchTogetherCommand {
    data class Play(val positionMs: Long? = null) : WatchTogetherCommand
    data object Pause : WatchTogetherCommand
    data class SeekTo(val positionMs: Long) : WatchTogetherCommand
    data class SetPlaybackSpeed(val speed: Float) : WatchTogetherCommand
    data class SwitchEpisode(
        val animeId: String,
        val episodeNumber: Int,
        val positionMs: Long = 0L,
        val playing: Boolean = true,
        val speed: Float = 1.0f,
    ) : WatchTogetherCommand
}

data class WatchTogetherIncomingReaction(
    val senderId: String,
    val senderNickname: String,
    val emoji: String,
    val isLocal: Boolean = false,
)

/** Remote WebRTC signaling handed to the voice coordinator. */
data class WatchTogetherVoiceSignalEvent(
    val fromMemberId: String,
    val signalJson: String,
)

@Immutable
data class WatchTogetherPendingEpisodeRequest(
    val requesterId: String,
    val requesterNickname: String,
    val animeId: String,
    val episodeNumber: Int,
)

/**
 * Watch Together session state machine:
 * Idle -> Joining -> Active(roomState) -> Reconnecting -> Closed.
 *
 * Host is authoritative for playback state and broadcasts `host-state` every 2s and on changes.
 * Followers apply host state/intents and run [WatchTogetherClock] drift correction.
 * On host disconnect >10s, promotes the earliest-joined member as new host.
 */
class WatchTogetherSession(
    private val transport: WatchTogetherTransport,
    private val scope: CoroutineScope,
    val clock: WatchTogetherClock = WatchTogetherClock(),
    /** In-memory party chat; nothing is persisted (v1.5). */
    val chat: WatchTogetherChat = WatchTogetherChat(),
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val epochMs: () -> Long = { System.currentTimeMillis() },
    private val hostHeartbeatIntervalMs: Long = DEFAULT_HOST_HEARTBEAT_MS,
    private val driftEvalIntervalMs: Long = DEFAULT_DRIFT_EVAL_MS,
    private val hostMigrationTimeoutMs: Long = DEFAULT_HOST_MIGRATION_TIMEOUT_MS,
    startLoops: Boolean = true,
) {
    private val _sessionState = MutableStateFlow<WatchTogetherSessionState>(WatchTogetherSessionState.Idle)
    val sessionState: StateFlow<WatchTogetherSessionState> = _sessionState.asStateFlow()

    private val _commands = MutableSharedFlow<WatchTogetherCommand>(extraBufferCapacity = 64)
    val commands: SharedFlow<WatchTogetherCommand> = _commands.asSharedFlow()

    private val _reactions = MutableSharedFlow<WatchTogetherIncomingReaction>(extraBufferCapacity = 64)
    val reactions: SharedFlow<WatchTogetherIncomingReaction> = _reactions.asSharedFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    // --- v1.5: voice + episode requests ---------------------------------------------------

    /** Remote WebRTC signaling envelopes for the voice mesh (voice-signal). */
    private val _voiceSignals = MutableSharedFlow<WatchTogetherVoiceSignalEvent>(extraBufferCapacity = 128)
    val voiceSignals: SharedFlow<WatchTogetherVoiceSignalEvent> = _voiceSignals.asSharedFlow()

    private val _voiceInvites = MutableSharedFlow<WatchTogetherMember>(extraBufferCapacity = 8)
    val voiceInvites: SharedFlow<WatchTogetherMember> = _voiceInvites.asSharedFlow()
    private var localVoiceMuted: Boolean? = null

    /** Only remote members who joined voice are in this map. Muting keeps the peer alive. */
    private val _voiceMicStates = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val voiceMicStates: StateFlow<Map<String, Boolean>> = _voiceMicStates.asStateFlow()

    /** Latest follower episode-change request awaiting host action (null when none). */
    private val _pendingEpisodeRequest = MutableStateFlow<WatchTogetherPendingEpisodeRequest?>(null)
    val pendingEpisodeRequest: StateFlow<WatchTogetherPendingEpisodeRequest?> =
        _pendingEpisodeRequest.asStateFlow()

    /** TURN config from the last room-joined (STUN-only when null). */
    private val _turnConfig = MutableStateFlow<WatchTogetherTurnConfig?>(null)
    val turnConfig: StateFlow<WatchTogetherTurnConfig?> = _turnConfig.asStateFlow()

    /** Episode-request outcomes for the requester (true = approved); surfaced as a toast. */
    private val _episodeRequestResults = MutableSharedFlow<Boolean>(extraBufferCapacity = 8)
    val episodeRequestResults: SharedFlow<Boolean> = _episodeRequestResults.asSharedFlow()

    private var pendingCode: String = ""
    private var pendingNickname: String = "Guest"
    private var lastMemberId: String? = null
    private var hasReceivedFirstHostState: Boolean = false

    // Authoritative local / host snapshot fed from player ticks and local gestures.
    private var localAnimeId: String = ""
    private var localEpisodeNumber: Int = 1
    private var localPositionMs: Long = 0L
    private var localPlaying: Boolean = false
    private var localBuffering: Boolean = false
    private var localScrubbing: Boolean = false
    private var localSpeed: Float = 1.0f
    private var appliedFollowerSpeed: Float = 1.0f
    private var wasLocalBufferingSent: Boolean? = null

    private var lastHostBroadcastElapsedMs: Long = 0L
    private var lastHostSeenElapsedMs: Long = 0L
    private var hostDisconnectedSinceElapsedMs: Long? = null

    private var eventCollectorJob: Job? = null
    private var maintenanceJob: Job? = null

    init {
        eventCollectorJob = scope.launch {
            transport.events.collect { event ->
                handleTransportEvent(event)
            }
        }
        if (startLoops) {
            maintenanceJob = scope.launch {
                while (true) {
                    // Park until a room is active. Position updates must never reset the drift timer.
                    if (sessionState.value !is WatchTogetherSessionState.Active) {
                        sessionState.first { it is WatchTogetherSessionState.Active }
                    }
                    delay(driftEvalIntervalMs)
                    tick(elapsedRealtimeMs())
                }
            }
        }
    }

    fun createRoom(
        nickname: String,
        relayUrl: String,
        animeId: String,
        episodeNumber: Int,
        positionMs: Long,
        playing: Boolean,
        speed: Float,
        code: String = WatchTogetherCodes.generateCode(),
    ) {
        val validCode = WatchTogetherCodes.normalizeAndValidateCode(code) ?: WatchTogetherCodes.generateCode()
        updateLocalSnapshot(
            animeId = animeId,
            episodeNumber = episodeNumber,
            positionMs = positionMs,
            playing = playing,
            buffering = false,
            scrubbing = false,
            speed = speed,
        )
        startJoin(validCode, nickname, relayUrl)
    }

    fun joinRoom(
        code: String,
        nickname: String,
        relayUrl: String,
        currentAnimeId: String = "",
        currentEpisodeNumber: Int = 1,
        currentPositionMs: Long = 0L,
        currentPlaying: Boolean = false,
        currentSpeed: Float = 1.0f,
    ): Boolean {
        val validCode = WatchTogetherCodes.normalizeAndValidateCode(code)
        if (validCode == null) {
            _errors.tryEmit("Enter a valid 6-character room code")
            return false
        }
        updateLocalSnapshot(
            animeId = currentAnimeId,
            episodeNumber = currentEpisodeNumber,
            positionMs = currentPositionMs,
            playing = currentPlaying,
            buffering = false,
            scrubbing = false,
            speed = currentSpeed,
        )
        startJoin(validCode, nickname, relayUrl)
        return true
    }

    private fun startJoin(code: String, nickname: String, relayUrl: String) {
        if (_sessionState.value is WatchTogetherSessionState.Active ||
            _sessionState.value is WatchTogetherSessionState.Reconnecting
        ) {
            sendEnvelope(WatchTogetherPayload.Leave)
        }
        clock.reset()
        lastMemberId = null
        hasReceivedFirstHostState = false
        hostDisconnectedSinceElapsedMs = null
        wasLocalBufferingSent = null
        pendingCode = code
        pendingNickname = WatchTogetherCodes.sanitizeNickname(nickname)
        _sessionState.value = WatchTogetherSessionState.Joining(code = pendingCode, nickname = pendingNickname)
        transport.connect(relayUrl)
    }

    fun leaveRoom(reason: String = "Left watch party") {
        val current = _sessionState.value
        if (current is WatchTogetherSessionState.Active || current is WatchTogetherSessionState.Reconnecting) {
            sendEnvelope(WatchTogetherPayload.Leave)
        }
        transport.disconnect(reason)
        resetInternalState()
        _sessionState.value = WatchTogetherSessionState.Closed(reason)
    }

    fun resetToIdle() {
        transport.disconnect("Reset")
        resetInternalState()
        _sessionState.value = WatchTogetherSessionState.Idle
    }

    fun dispose() {
        eventCollectorJob?.cancel()
        maintenanceJob?.cancel()
        transport.disconnect("Session disposed")
        resetInternalState()
    }

    fun updateLocalSnapshot(
        animeId: String,
        episodeNumber: Int,
        positionMs: Long,
        playing: Boolean,
        buffering: Boolean,
        scrubbing: Boolean,
        speed: Float,
    ) {
        localAnimeId = animeId
        localEpisodeNumber = episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER)
        localPositionMs = positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
        localPlaying = playing
        localBuffering = buffering
        localScrubbing = scrubbing
        localSpeed = speed.coerceIn(WatchTogetherProtocol.MIN_SPEED, WatchTogetherProtocol.MAX_SPEED)

        val state = _sessionState.value
        if (state is WatchTogetherSessionState.Active) {
            clock.onFollowerPlaybackState(isPlaying = playing, nowElapsedMs = elapsedRealtimeMs())
            if (!state.room.isHost && wasLocalBufferingSent != buffering) {
                wasLocalBufferingSent = buffering
                sendEnvelope(WatchTogetherPayload.Buffering(isBuffering = buffering))
            }
        }
    }

    fun onLocalPlay(positionMs: Long) {
        val safePos = positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
        localPositionMs = safePos
        localPlaying = true
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return
        if (active.room.isHost) {
            mutateHostRoom { it.copy(hostPositionMs = safePos, isPlaying = true) }
            sendEnvelope(WatchTogetherPayload.IntentPlay)
            broadcastHostState(force = true)
        } else {
            sendEnvelope(WatchTogetherPayload.IntentPlay)
        }
    }

    fun onLocalPause(positionMs: Long) {
        val safePos = positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
        localPositionMs = safePos
        localPlaying = false
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return
        if (active.room.isHost) {
            mutateHostRoom { it.copy(hostPositionMs = safePos, isPlaying = false) }
            sendEnvelope(WatchTogetherPayload.IntentPause)
            broadcastHostState(force = true)
        } else {
            sendEnvelope(WatchTogetherPayload.IntentPause)
        }
    }

    fun onLocalSeek(positionMs: Long) {
        val safePos = positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
        localPositionMs = safePos
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return
        if (active.room.isHost) {
            mutateHostRoom { it.copy(hostPositionMs = safePos) }
            sendEnvelope(WatchTogetherPayload.IntentSeek(safePos))
            broadcastHostState(force = true)
        } else {
            sendEnvelope(WatchTogetherPayload.IntentSeek(safePos))
        }
    }

    fun onLocalSpeedChanged(speed: Float) {
        val safeSpeed = speed.coerceIn(WatchTogetherProtocol.MIN_SPEED, WatchTogetherProtocol.MAX_SPEED)
        localSpeed = safeSpeed
        appliedFollowerSpeed = safeSpeed
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return
        if (active.room.isHost) {
            mutateHostRoom { it.copy(playbackSpeed = safeSpeed) }
            broadcastHostState(force = true)
        }
    }

    fun onLocalEpisodeSelected(animeId: String, episodeNumber: Int) {
        val safeAnimeId = WatchTogetherCodes.sanitizeAnimeId(animeId) ?: return
        val safeEp = episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER)
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return
        if (active.room.isHost) {
            localAnimeId = safeAnimeId
            localEpisodeNumber = safeEp
            localPositionMs = 0L
            localPlaying = true
            mutateHostRoom {
                it.copy(
                    animeId = safeAnimeId,
                    episodeNumber = safeEp,
                    hostPositionMs = 0L,
                    isPlaying = true,
                )
            }
            sendEnvelope(WatchTogetherPayload.IntentEpisode(safeAnimeId, safeEp))
            broadcastHostState(force = true)
        } else {
            sendEnvelope(WatchTogetherPayload.IntentEpisode(safeAnimeId, safeEp))
        }
    }

    fun sendReaction(emoji: String): Boolean {
        if (emoji !in WatchTogetherProtocol.ALLOWED_REACTION_SET) return false
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return false
        if (!sendEnvelope(WatchTogetherPayload.Reaction(emoji))) return false
        _reactions.tryEmit(
            WatchTogetherIncomingReaction(
                senderId = active.room.localMemberId,
                senderNickname = pendingNickname,
                emoji = emoji,
                isLocal = true,
            ),
        )
        return true
    }

    // --- v1.5 actions ------------------------------------------------------------------------

    /** Only echo a message after the transport accepts it. The relay has no delivery receipts. */
    fun sendChat(rawText: String?): Boolean {
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return false
        return chat.send(rawText, active.room.localMemberId, pendingNickname) { text ->
            sendEnvelope(WatchTogetherPayload.Chat(text))
        } != null
    }

    /** Outbound WebRTC signaling for the voice mesh (directed to [toMemberId]). */
    fun sendVoiceSignal(toMemberId: String, signalJson: String): Boolean {
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return false
        if (toMemberId.isBlank() || toMemberId == active.room.localMemberId) return false
        return sendEnvelope(WatchTogetherPayload.VoiceSignal(toMemberId, signalJson))
    }

    /** Invite once when starting a call. Joining it, muting and reconnecting are silent. */
    fun onLocalVoiceStateChanged(micMuted: Boolean, startingCall: Boolean = false): Boolean {
        val invite = startingCall && localVoiceMuted == null && _voiceMicStates.value.isEmpty()
        localVoiceMuted = micMuted
        if (_sessionState.value !is WatchTogetherSessionState.Active) return false
        return sendEnvelope(WatchTogetherPayload.VoiceState(micMuted, invite = invite))
    }

    fun onLocalVoiceLeft() {
        if (localVoiceMuted == null) return
        localVoiceMuted = null
        if (_sessionState.value is WatchTogetherSessionState.Active) {
            sendEnvelope(WatchTogetherPayload.VoiceState(micMuted = true, inVoice = false))
        }
    }

    /** Follower -> host episode-change request (directed to the host). */
    fun requestEpisodeChange(animeId: String, episodeNumber: Int): Boolean {
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return false
        val room = active.room
        if (room.isHost) return false
        val safeAnimeId = WatchTogetherCodes.sanitizeAnimeId(animeId) ?: return false
        val safeEp = episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER)
        return sendEnvelope(
            WatchTogetherPayload.EpisodeRequest(animeId = safeAnimeId, episodeNumber = safeEp),
            to = room.hostId,
        )
    }

    /**
     * Host approves the pending follower request. Approval reuses the EXISTING intent-episode
     * path via [onLocalEpisodeSelected] — no new sync logic.
     */
    fun approveEpisodeRequest(): Boolean {
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return false
        if (!active.room.isHost) return false
        val pending = _pendingEpisodeRequest.value ?: return false
        _pendingEpisodeRequest.value = null
        onLocalEpisodeSelected(pending.animeId, pending.episodeNumber)
        sendEnvelope(
            WatchTogetherPayload.EpisodeRequestResult(
                approved = true,
                animeId = pending.animeId,
                episodeNumber = pending.episodeNumber,
            ),
            to = pending.requesterId,
        )
        return true
    }

    /** Host dismisses the pending follower request. */
    fun dismissEpisodeRequest(): Boolean {
        val active = (_sessionState.value as? WatchTogetherSessionState.Active) ?: return false
        if (!active.room.isHost) return false
        val pending = _pendingEpisodeRequest.value ?: return false
        _pendingEpisodeRequest.value = null
        sendEnvelope(
            WatchTogetherPayload.EpisodeRequestResult(
                approved = false,
                animeId = pending.animeId,
                episodeNumber = pending.episodeNumber,
            ),
            to = pending.requesterId,
        )
        return true
    }

    fun tick(nowElapsedMs: Long = elapsedRealtimeMs()) {
        val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
        val room = active.room
        if (room.isHost) {
            if ((nowElapsedMs - lastHostBroadcastElapsedMs) >= hostHeartbeatIntervalMs) {
                broadcastHostState(force = true, nowElapsedMs = nowElapsedMs)
            }
            return
        }

        // Host liveness check: if host has been disconnected or silent >10s, migrate to earliest-joined member.
        val deadSince = hostDisconnectedSinceElapsedMs ?: lastHostSeenElapsedMs
        if ((nowElapsedMs - deadSince) > hostMigrationTimeoutMs) {
            if (tryClientSideHostMigration(room, nowElapsedMs)) {
                return
            }
        }

        // Evaluate follower drift every tick (500ms).
        evaluateAndEmitDrift(nowElapsedMs)
    }

    private fun handleTransportEvent(event: WatchTogetherTransportEvent) {
        when (event) {
            WatchTogetherTransportEvent.Opened -> {
                val state = _sessionState.value
                val joinCode = when (state) {
                    is WatchTogetherSessionState.Joining -> state.code
                    is WatchTogetherSessionState.Reconnecting -> state.room.code
                    else -> pendingCode
                }
                if (joinCode.isNotBlank()) {
                    sendEnvelope(
                        WatchTogetherPayload.Join(
                            code = joinCode,
                            nickname = pendingNickname,
                            memberId = lastMemberId,
                        ),
                    )
                }
            }

            is WatchTogetherTransportEvent.Message -> handleEnvelope(event.envelope)

            is WatchTogetherTransportEvent.Disconnected -> {
                val current = _sessionState.value
                if (event.willReconnect) {
                    when (current) {
                        is WatchTogetherSessionState.Active -> {
                            _sessionState.value = WatchTogetherSessionState.Reconnecting(current.room, event.attempt)
                        }
                        is WatchTogetherSessionState.Reconnecting -> {
                            _sessionState.value = current.copy(attempt = event.attempt)
                        }
                        else -> Unit
                    }
                } else if (current !is WatchTogetherSessionState.Idle && current !is WatchTogetherSessionState.Closed) {
                    resetInternalState()
                    _sessionState.value = WatchTogetherSessionState.Closed(event.reason.ifBlank { "Disconnected" })
                }
            }

            is WatchTogetherTransportEvent.Error -> {
                _errors.tryEmit(event.message)
                if (_sessionState.value is WatchTogetherSessionState.Joining) {
                    resetInternalState()
                    _sessionState.value = WatchTogetherSessionState.Closed(event.message)
                }
            }
        }
    }

    private fun handleEnvelope(envelope: WatchTogetherEnvelope) {
        val nowElapsed = elapsedRealtimeMs()
        when (val payload = envelope.payload) {
            is WatchTogetherPayload.RoomJoined -> {
                val prevState = _sessionState.value
                val wasReconnecting = prevState is WatchTogetherSessionState.Reconnecting
                val prevRoom = when (prevState) {
                    is WatchTogetherSessionState.Active -> prevState.room
                    is WatchTogetherSessionState.Reconnecting -> prevState.room
                    else -> null
                }
                lastMemberId = payload.memberId
                pendingCode = payload.code
                lastHostSeenElapsedMs = nowElapsed
                hostDisconnectedSinceElapsedMs = null
                _turnConfig.value = payload.turnConfig
                // Fresh room view: rebuild voice mic chips from scratch (reconnect rebuild is
                // completed by the voice coordinator observing the session-state transition).
                _voiceMicStates.value = emptyMap()
                _pendingEpisodeRequest.value = null

                val isHostNow = payload.memberId == payload.hostId
                val room = WatchTogetherRoomState(
                    code = payload.code,
                    localMemberId = payload.memberId,
                    hostId = payload.hostId,
                    members = payload.members,
                    animeId = if (isHostNow) localAnimeId else (prevRoom?.animeId ?: ""),
                    episodeNumber = if (isHostNow) localEpisodeNumber else (prevRoom?.episodeNumber ?: 1),
                    hostPositionMs = if (isHostNow) localPositionMs else (prevRoom?.hostPositionMs ?: 0L),
                    isPlaying = if (isHostNow) localPlaying else (prevRoom?.isPlaying ?: false),
                    playbackSpeed = if (isHostNow) localSpeed else (prevRoom?.playbackSpeed ?: 1.0f),
                )
                _sessionState.value = WatchTogetherSessionState.Active(room)

                if (wasReconnecting) {
                    // Re-anchor follower clock from next host-state on reconnect.
                    if (!room.isHost) {
                        clock.reset()
                        hasReceivedFirstHostState = false
                    }
                    _notices.tryEmit("Reconnected to party ${room.code}")
                } else {
                    _notices.tryEmit(
                        if (room.isHost) "Watch party ${room.code} created" else "Joined watch party ${room.code}",
                    )
                }

                if (room.isHost) {
                    broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                }
            }

            is WatchTogetherPayload.RoomFull -> {
                _errors.tryEmit("Room is full (max ${WatchTogetherProtocol.MAX_MEMBERS} members)")
                transport.disconnect("Room full")
                resetInternalState()
                _sessionState.value = WatchTogetherSessionState.Closed("Room is full")
            }

            is WatchTogetherPayload.RoomState -> {
                val activeRoom = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> s.room
                    is WatchTogetherSessionState.Reconnecting -> s.room
                    else -> return
                }
                val oldIds = activeRoom.members.map { it.id }.toSet()
                val newIds = payload.members.map { it.id }.toSet()
                _voiceMicStates.value = _voiceMicStates.value.filterKeys { id ->
                    payload.members.any { it.id == id && it.connected }
                }
                // The relay stores no voice roster. Tell new or returning members directly.
                localVoiceMuted?.let { muted ->
                    payload.members.forEach { member ->
                        if (member.connected && member.id != activeRoom.localMemberId &&
                            activeRoom.members.none { it.id == member.id && it.connected }
                        ) {
                            sendEnvelope(WatchTogetherPayload.VoiceState(muted), to = member.id)
                        }
                    }
                }
                payload.members.filter { it.id !in oldIds && it.id != activeRoom.localMemberId }.forEach { joined ->
                    _notices.tryEmit("${joined.nickname} joined")
                }
                activeRoom.members.filter { it.id !in newIds && it.id != activeRoom.localMemberId }.forEach { left ->
                    _notices.tryEmit("${left.nickname} left")
                }

                val hostChanged = payload.hostId != activeRoom.hostId
                val newHostMember = payload.members.firstOrNull { it.id == payload.hostId }
                if (hostChanged) {
                    lastHostSeenElapsedMs = nowElapsed
                    hostDisconnectedSinceElapsedMs = null
                } else if (newHostMember != null) {
                    if (!newHostMember.connected && hostDisconnectedSinceElapsedMs == null) {
                        hostDisconnectedSinceElapsedMs = nowElapsed
                    } else if (newHostMember.connected) {
                        hostDisconnectedSinceElapsedMs = null
                    }
                }

                val becameHost = !activeRoom.isHost && payload.hostId == activeRoom.localMemberId
                val updatedRoom = activeRoom.copy(
                    hostId = payload.hostId,
                    members = payload.members,
                    animeId = if (becameHost && localAnimeId.isNotBlank()) localAnimeId else activeRoom.animeId,
                    episodeNumber = if (becameHost) localEpisodeNumber else activeRoom.episodeNumber,
                    hostPositionMs = if (becameHost) localPositionMs else activeRoom.hostPositionMs,
                    isPlaying = if (becameHost) localPlaying else activeRoom.isPlaying,
                    playbackSpeed = if (becameHost) localSpeed else activeRoom.playbackSpeed,
                )
                _sessionState.value = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> WatchTogetherSessionState.Active(updatedRoom)
                    is WatchTogetherSessionState.Reconnecting -> s.copy(room = updatedRoom)
                    else -> WatchTogetherSessionState.Active(updatedRoom)
                }

                if (hostChanged) {
                    if (updatedRoom.isHost) {
                        clock.reset()
                        appliedFollowerSpeed = localSpeed
                        _notices.tryEmit("You are now the host")
                        broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                    } else {
                        _notices.tryEmit("${newHostMember?.nickname ?: "Member"} is now the host")
                    }
                } else if (updatedRoom.isHost && (newIds - oldIds).isNotEmpty()) {
                    // Immediately sync newly joined or reconnected followers.
                    broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                }
            }

            is WatchTogetherPayload.HostState -> {
                val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
                val room = active.room
                if (room.isHost || envelope.from != room.hostId) return

                lastHostSeenElapsedMs = nowElapsed
                hostDisconnectedSinceElapsedMs = null

                val episodeChanged = localAnimeId.isNotBlank() &&
                    (payload.animeId != localAnimeId || payload.episodeNumber != localEpisodeNumber)
                val initialJoinEpisodeMismatch = !hasReceivedFirstHostState &&
                    (payload.animeId != localAnimeId || payload.episodeNumber != localEpisodeNumber)
                val wasFirstState = !hasReceivedFirstHostState
                hasReceivedFirstHostState = true

                val prevPlaying = room.isPlaying
                val prevSpeed = room.playbackSpeed
                val updatedRoom = room.copy(
                    animeId = payload.animeId,
                    episodeNumber = payload.episodeNumber,
                    hostPositionMs = payload.positionMs,
                    isPlaying = payload.playing,
                    playbackSpeed = payload.speed,
                )
                _sessionState.value = WatchTogetherSessionState.Active(updatedRoom)

                if (episodeChanged || initialJoinEpisodeMismatch) {
                    clock.onEpisodeSwitched(nowElapsed)
                    clock.onHostStateReceived(payload.positionMs, payload.playing, payload.speed, nowElapsed)
                    appliedFollowerSpeed = payload.speed
                    _commands.tryEmit(
                        WatchTogetherCommand.SwitchEpisode(
                            animeId = payload.animeId,
                            episodeNumber = payload.episodeNumber,
                            positionMs = payload.positionMs,
                            playing = payload.playing,
                            speed = payload.speed,
                        ),
                    )
                    return
                }

                clock.onHostStateReceived(payload.positionMs, payload.playing, payload.speed, nowElapsed)

                if (wasFirstState || prevPlaying != payload.playing ||
                    (!clock.isInCatchUpWindow(nowElapsed) && !localBuffering && localPlaying != payload.playing)
                ) {
                    if (payload.playing) {
                        _commands.tryEmit(WatchTogetherCommand.Play())
                    } else {
                        _commands.tryEmit(WatchTogetherCommand.Pause)
                    }
                }
                if (wasFirstState || abs(prevSpeed - payload.speed) > 0.001f ||
                    (!clock.isInCatchUpWindow(nowElapsed) && abs(appliedFollowerSpeed - payload.speed) > 0.001f &&
                        abs(clock.expectedPositionMs(nowElapsed) - localPositionMs) < WatchTogetherClock.RESTORE_THRESHOLD_MS)
                ) {
                    appliedFollowerSpeed = payload.speed
                    _commands.tryEmit(WatchTogetherCommand.SetPlaybackSpeed(payload.speed))
                }
                if (wasFirstState) {
                    if (abs(payload.positionMs - localPositionMs) > WatchTogetherClock.SEEK_THRESHOLD_MS) {
                        _commands.tryEmit(WatchTogetherCommand.SeekTo(payload.positionMs))
                    }
                } else {
                    evaluateAndEmitDrift(nowElapsed)
                }
            }

            WatchTogetherPayload.IntentPlay -> {
                val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
                val room = active.room
                if (room.isHost) {
                    if (envelope.from == room.localMemberId) return
                    localPlaying = true
                    mutateHostRoom { it.copy(isPlaying = true, hostPositionMs = localPositionMs) }
                    _commands.tryEmit(WatchTogetherCommand.Play())
                    sendEnvelope(WatchTogetherPayload.IntentPlay)
                    broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                } else if (envelope.from == room.hostId) {
                    lastHostSeenElapsedMs = nowElapsed
                    clock.onHardPlayIntent(nowElapsedMs = nowElapsed)
                    _sessionState.value = WatchTogetherSessionState.Active(room.copy(isPlaying = true))
                    _commands.tryEmit(WatchTogetherCommand.Play())
                }
            }

            WatchTogetherPayload.IntentPause -> {
                val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
                val room = active.room
                if (room.isHost) {
                    if (envelope.from == room.localMemberId) return
                    localPlaying = false
                    mutateHostRoom { it.copy(isPlaying = false, hostPositionMs = localPositionMs) }
                    _commands.tryEmit(WatchTogetherCommand.Pause)
                    sendEnvelope(WatchTogetherPayload.IntentPause)
                    broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                } else if (envelope.from == room.hostId) {
                    lastHostSeenElapsedMs = nowElapsed
                    clock.onHardPauseIntent(nowElapsedMs = nowElapsed)
                    _sessionState.value = WatchTogetherSessionState.Active(room.copy(isPlaying = false))
                    _commands.tryEmit(WatchTogetherCommand.Pause)
                }
            }

            is WatchTogetherPayload.IntentSeek -> {
                val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
                val room = active.room
                if (room.isHost) {
                    if (envelope.from == room.localMemberId) return
                    localPositionMs = payload.positionMs
                    mutateHostRoom { it.copy(hostPositionMs = payload.positionMs) }
                    _commands.tryEmit(WatchTogetherCommand.SeekTo(payload.positionMs))
                    sendEnvelope(WatchTogetherPayload.IntentSeek(payload.positionMs))
                    broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                } else if (envelope.from == room.hostId) {
                    lastHostSeenElapsedMs = nowElapsed
                    clock.onHostStateReceived(payload.positionMs, room.isPlaying, room.playbackSpeed, nowElapsed)
                    _sessionState.value = WatchTogetherSessionState.Active(room.copy(hostPositionMs = payload.positionMs))
                    _commands.tryEmit(WatchTogetherCommand.SeekTo(payload.positionMs))
                }
            }

            is WatchTogetherPayload.IntentEpisode -> {
                val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
                val room = active.room
                if (room.isHost) {
                    if (envelope.from == room.localMemberId) return
                    localAnimeId = payload.animeId
                    localEpisodeNumber = payload.episodeNumber
                    localPositionMs = 0L
                    localPlaying = true
                    mutateHostRoom {
                        it.copy(
                            animeId = payload.animeId,
                            episodeNumber = payload.episodeNumber,
                            hostPositionMs = 0L,
                            isPlaying = true,
                        )
                    }
                    _commands.tryEmit(
                        WatchTogetherCommand.SwitchEpisode(
                            animeId = payload.animeId,
                            episodeNumber = payload.episodeNumber,
                            positionMs = 0L,
                            playing = true,
                            speed = room.playbackSpeed,
                        ),
                    )
                    sendEnvelope(WatchTogetherPayload.IntentEpisode(payload.animeId, payload.episodeNumber))
                    broadcastHostState(force = true, nowElapsedMs = nowElapsed)
                } else if (envelope.from == room.hostId) {
                    lastHostSeenElapsedMs = nowElapsed
                    clock.onEpisodeSwitched(nowElapsed)
                    _sessionState.value = WatchTogetherSessionState.Active(
                        room.copy(
                            animeId = payload.animeId,
                            episodeNumber = payload.episodeNumber,
                            hostPositionMs = 0L,
                            isPlaying = true,
                        ),
                    )
                    _commands.tryEmit(
                        WatchTogetherCommand.SwitchEpisode(
                            animeId = payload.animeId,
                            episodeNumber = payload.episodeNumber,
                            positionMs = 0L,
                            playing = true,
                            speed = room.playbackSpeed,
                        ),
                    )
                }
            }

            is WatchTogetherPayload.Reaction -> {
                val room = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> s.room
                    is WatchTogetherSessionState.Reconnecting -> s.room
                    else -> return
                }
                if (envelope.from == room.localMemberId) return
                val senderName = room.members.firstOrNull { it.id == envelope.from }?.nickname ?: "Member"
                _reactions.tryEmit(
                    WatchTogetherIncomingReaction(
                        senderId = envelope.from,
                        senderNickname = senderName,
                        emoji = payload.emoji,
                        isLocal = false,
                    ),
                )
            }

            is WatchTogetherPayload.Buffering -> Unit
            WatchTogetherPayload.Leave -> Unit
            is WatchTogetherPayload.Join -> Unit

            is WatchTogetherPayload.Chat -> {
                val room = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> s.room
                    is WatchTogetherSessionState.Reconnecting -> s.room
                    else -> return
                }
                if (envelope.from == room.localMemberId) return
                val senderName = room.members.firstOrNull { it.id == envelope.from }?.nickname ?: "Member"
                chat.onIncoming(
                    senderId = envelope.from,
                    senderNickname = senderName,
                    rawText = payload.text,
                    sentAtEpochMs = envelope.ts,
                )
            }

            is WatchTogetherPayload.VoiceSignal -> {
                val room = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> s.room
                    is WatchTogetherSessionState.Reconnecting -> s.room
                    else -> return
                }
                if (envelope.from == room.localMemberId) return
                // The relay already routed on body.to; double-check it is addressed to us.
                if (payload.to != room.localMemberId) return
                if (localVoiceMuted == null || envelope.from !in _voiceMicStates.value) return
                _voiceSignals.tryEmit(
                    WatchTogetherVoiceSignalEvent(
                        fromMemberId = envelope.from,
                        signalJson = payload.signal,
                    ),
                )
            }

            is WatchTogetherPayload.VoiceState -> {
                val room = (_sessionState.value as? WatchTogetherSessionState.Active)?.room ?: return
                if (envelope.from == room.localMemberId) return
                val member = room.members.firstOrNull { it.id == envelope.from && it.connected } ?: return
                val current = _voiceMicStates.value
                if (!payload.inVoice) {
                    _voiceMicStates.value = current - member.id
                } else if (current[member.id] != payload.micMuted) {
                    _voiceMicStates.value = current + (member.id to payload.micMuted)
                    if (payload.invite && member.id !in current && localVoiceMuted == null) {
                        _voiceInvites.tryEmit(member)
                    }
                }
            }

            is WatchTogetherPayload.EpisodeRequest -> {
                val room = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> s.room
                    is WatchTogetherSessionState.Reconnecting -> s.room
                    else -> return
                }
                if (!room.isHost) return
                if (envelope.from == room.localMemberId) return
                val requester = room.members.firstOrNull { it.id == envelope.from } ?: return
                _pendingEpisodeRequest.value = WatchTogetherPendingEpisodeRequest(
                    requesterId = requester.id,
                    requesterNickname = requester.nickname,
                    animeId = payload.animeId,
                    episodeNumber = payload.episodeNumber,
                )
            }

            is WatchTogetherPayload.EpisodeRequestResult -> {
                val room = when (val s = _sessionState.value) {
                    is WatchTogetherSessionState.Active -> s.room
                    is WatchTogetherSessionState.Reconnecting -> s.room
                    else -> return
                }
                if (room.isHost) return
                if (envelope.from != room.hostId) return
                _episodeRequestResults.tryEmit(payload.approved)
                _notices.tryEmit(
                    if (payload.approved) {
                        "Episode change to EP ${payload.episodeNumber} approved"
                    } else {
                        "Episode request dismissed by host"
                    },
                )
            }

            is WatchTogetherPayload.ErrorNotice -> {
                val msg = when (payload.reason) {
                    "rate-limited" -> "Too many rooms created. Try again shortly."
                    "invalid-code" -> "Invalid room code."
                    else -> "Watch Together error: ${payload.reason}"
                }
                _errors.tryEmit(msg)
                if (_sessionState.value is WatchTogetherSessionState.Joining) {
                    transport.disconnect(payload.reason)
                    resetInternalState()
                    _sessionState.value = WatchTogetherSessionState.Closed(msg)
                }
            }
        }
    }

    private fun tryClientSideHostMigration(
        room: WatchTogetherRoomState,
        nowElapsedMs: Long,
    ): Boolean {
        val candidate = selectNextHost(room.members, excludingHostId = room.hostId) ?: return false
        val remainingMembers = room.members.filter { it.id != room.hostId || it.connected }
        lastHostSeenElapsedMs = nowElapsedMs
        hostDisconnectedSinceElapsedMs = null

        val updatedRoom = room.copy(
            hostId = candidate.id,
            members = remainingMembers,
            animeId = if (candidate.id == room.localMemberId && localAnimeId.isNotBlank()) localAnimeId else room.animeId,
            episodeNumber = if (candidate.id == room.localMemberId) localEpisodeNumber else room.episodeNumber,
            hostPositionMs = if (candidate.id == room.localMemberId) localPositionMs else room.hostPositionMs,
            isPlaying = if (candidate.id == room.localMemberId) localPlaying else room.isPlaying,
            playbackSpeed = if (candidate.id == room.localMemberId) localSpeed else room.playbackSpeed,
        )
        _sessionState.value = WatchTogetherSessionState.Active(updatedRoom)
        if (updatedRoom.isHost) {
            clock.reset()
            appliedFollowerSpeed = localSpeed
            _notices.tryEmit("You are now the host")
            broadcastHostState(force = true, nowElapsedMs = nowElapsedMs)
        } else {
            _notices.tryEmit("${candidate.nickname} is now the host")
        }
        return true
    }

    private fun evaluateAndEmitDrift(nowElapsedMs: Long) {
        val action = clock.evaluateDrift(
            actualPositionMs = localPositionMs,
            isBuffering = localBuffering,
            isUserScrubbing = localScrubbing,
            currentAppliedSpeed = appliedFollowerSpeed,
            nowElapsedMs = nowElapsedMs,
        )
        when (action) {
            DriftAction.None -> Unit
            is DriftAction.NudgeSpeed -> {
                appliedFollowerSpeed = action.targetSpeed
                _commands.tryEmit(WatchTogetherCommand.SetPlaybackSpeed(action.targetSpeed))
            }
            is DriftAction.RestoreSpeed -> {
                appliedFollowerSpeed = action.exactSpeed
                _commands.tryEmit(WatchTogetherCommand.SetPlaybackSpeed(action.exactSpeed))
            }
            is DriftAction.SeekTo -> {
                action.restoreSpeed?.let { spd ->
                    appliedFollowerSpeed = spd
                    _commands.tryEmit(WatchTogetherCommand.SetPlaybackSpeed(spd))
                }
                _commands.tryEmit(WatchTogetherCommand.SeekTo(action.positionMs))
            }
        }
    }

    private fun broadcastHostState(force: Boolean, nowElapsedMs: Long = elapsedRealtimeMs()) {
        val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
        if (!active.room.isHost) return
        val effectiveAnimeId = localAnimeId.ifBlank { active.room.animeId }
        if (effectiveAnimeId.isBlank()) return
        if (!force && (nowElapsedMs - lastHostBroadcastElapsedMs) < hostHeartbeatIntervalMs) return

        val hasLocalPlayback = localAnimeId.isNotBlank()
        val effectiveEpisode = if (hasLocalPlayback) localEpisodeNumber else active.room.episodeNumber
        val effectivePosition = if (hasLocalPlayback) {
            localPositionMs
        } else if (clock.hasValidAnchor) {
            clock.expectedPositionMs(nowElapsedMs)
        } else {
            active.room.hostPositionMs
        }
        val effectivePlaying = if (hasLocalPlayback) localPlaying else active.room.isPlaying
        val effectiveSpeed = if (hasLocalPlayback) localSpeed else active.room.playbackSpeed

        lastHostBroadcastElapsedMs = nowElapsedMs
        val payload = WatchTogetherPayload.HostState(
            animeId = effectiveAnimeId,
            episodeNumber = effectiveEpisode,
            positionMs = effectivePosition,
            playing = effectivePlaying,
            speed = effectiveSpeed,
        )
        _sessionState.value = WatchTogetherSessionState.Active(
            active.room.copy(
                animeId = payload.animeId,
                episodeNumber = payload.episodeNumber,
                hostPositionMs = payload.positionMs,
                isPlaying = payload.playing,
                playbackSpeed = payload.speed,
            ),
        )
        sendEnvelope(payload)
    }

    private inline fun mutateHostRoom(transform: (WatchTogetherRoomState) -> WatchTogetherRoomState) {
        val active = _sessionState.value as? WatchTogetherSessionState.Active ?: return
        _sessionState.value = WatchTogetherSessionState.Active(transform(active.room))
    }

    private fun sendEnvelope(payload: WatchTogetherPayload, to: String = ""): Boolean {
        val fromId = lastMemberId.orEmpty()
        return transport.send(
            WatchTogetherEnvelope(
                version = WatchTogetherProtocol.PROTOCOL_VERSION,
                type = payload.type,
                from = fromId,
                ts = epochMs(),
                payload = payload,
                to = to,
            ),
        )
    }

    private fun resetInternalState() {
        clock.reset()
        pendingCode = ""
        lastMemberId = null
        hasReceivedFirstHostState = false
        lastHostBroadcastElapsedMs = 0L
        lastHostSeenElapsedMs = 0L
        hostDisconnectedSinceElapsedMs = null
        wasLocalBufferingSent = null
        localVoiceMuted = null
        _voiceMicStates.value = emptyMap()
        _pendingEpisodeRequest.value = null
        _turnConfig.value = null
        chat.clear()
    }

    companion object {
        const val DEFAULT_HOST_HEARTBEAT_MS = 2_000L
        const val DEFAULT_DRIFT_EVAL_MS = 500L
        const val DEFAULT_HOST_MIGRATION_TIMEOUT_MS = 10_000L

        internal fun selectNextHost(
            members: List<WatchTogetherMember>,
            excludingHostId: String,
        ): WatchTogetherMember? {
            return members.withIndex()
                .filter { (_, member) -> member.id != excludingHostId && member.connected }
                .minByOrNull { (index, member) ->
                    if (member.joinedAtMs > 0L) member.joinedAtMs else index.toLong()
                }
                ?.value
        }
    }
}
