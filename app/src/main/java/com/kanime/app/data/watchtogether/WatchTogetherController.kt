package com.kanime.app.data.watchtogether

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceBridge
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceCoordinator
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

sealed interface WatchTogetherPhase {
    data object Idle : WatchTogetherPhase
    data class Joining(val code: String) : WatchTogetherPhase
    data class Active(val room: WatchTogetherRoomState) : WatchTogetherPhase
    data class Reconnecting(val room: WatchTogetherRoomState, val attempt: Int) : WatchTogetherPhase
}

@Immutable
data class WatchTogetherReactionEvent(
    val id: Long,
    val emoji: String,
    val senderNickname: String,
    val isLocal: Boolean = false,
    val laneFraction: Float = 0.5f,
    val expiresAtElapsedMs: Long = 0L,
)

@Immutable
data class WatchTogetherNotice(
    val id: Long,
    val message: String,
)

@Immutable
data class WatchTogetherUiState(
    val phase: WatchTogetherPhase = WatchTogetherPhase.Idle,
    val connectionState: WatchTogetherConnectionState = WatchTogetherConnectionState.DISCONNECTED,
    val nickname: String = "",
    val relayUrl: String = WatchTogetherClient.DEFAULT_RELAY_URL,
    val lastJoinCode: String = "",
    val errorMessage: String? = null,
    val activeReactions: List<WatchTogetherReactionEvent> = emptyList(),
    val latestNotice: WatchTogetherNotice? = null,
    // --- v1.5 additions -------------------------------------------------
    val chatMessages: List<WatchTogetherChatMessage> = emptyList(),
    val unreadChatCount: Int = 0,
    val voice: WatchTogetherVoiceState = WatchTogetherVoiceState(),
    val voiceInvite: WatchTogetherMember? = null,
    val voiceParticipantCount: Int = 0,
    /** "Just watching" leaves voice, hides chat and suppresses reactions. */
    val dndMode: Boolean = false,
    val pendingEpisodeRequest: WatchTogetherPendingEpisodeRequest? = null,
) {
    val isSessionActive: Boolean
        get() = phase is WatchTogetherPhase.Active || phase is WatchTogetherPhase.Reconnecting

    val activeRoom: WatchTogetherRoomState?
        get() = when (val p = phase) {
            is WatchTogetherPhase.Active -> p.room
            is WatchTogetherPhase.Reconnecting -> p.room
            else -> null
        }

    val isHost: Boolean
        get() = activeRoom?.isHost == true
}

/**
 * Coordinates Watch Together sessions for the player UI and [com.kanime.app.ui.viewmodel.AnimeViewModel].
 * v1.5 adds party chat, the P2P voice mesh (via [WatchTogetherVoiceCoordinator]), episode-change
 * requests, and DND ("just watching") mode. Sync behavior is untouched.
 */
class WatchTogetherController(
    private val transport: WatchTogetherTransport = WatchTogetherClient(),
    mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    startSessionLoops: Boolean = true,
) {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val reactionCounter = AtomicLong(0L)
    private val noticeCounter = AtomicLong(0L)

    val session: WatchTogetherSession = WatchTogetherSession(
        transport = transport,
        scope = scope,
        elapsedRealtimeMs = elapsedRealtimeMs,
        startLoops = startSessionLoops,
    )

    val commands: SharedFlow<WatchTogetherCommand> = session.commands

    /** Set by the player UI once it can supply a platform voice engine (context available). */
    @Volatile
    private var voiceEngineFactory: ((localMemberId: String) -> WatchTogetherVoiceBridge?)? = null

    private var inviteTimeout: Job? = null
    private var nextInviteAtMs = 0L
    private var lastInviterId: String? = null
    private var startingCall = false

    val voiceCoordinator = WatchTogetherVoiceCoordinator(
        scope = scope,
        engineFactory = { localMemberId -> voiceEngineFactory?.invoke(localMemberId) },
        sendVoiceState = { micMuted ->
            val invite = startingCall
            startingCall = false
            session.onLocalVoiceStateChanged(micMuted, invite)
        },
        onVoiceLeft = session::onLocalVoiceLeft,
        elapsedRealtimeMs = elapsedRealtimeMs,
    )

    private val initialPrefs = WatchTogetherPrefsStore.get()
    // Slider updates are independent of room state so dragging cannot invalidate the whole player.
    private val _volumes = MutableStateFlow(initialPrefs.volumes)
    val volumes: StateFlow<WatchTogetherVolumes> = _volumes.asStateFlow()

    fun setVolumes(anime: Int = volumes.value.anime, voice: Int = volumes.value.voice) {
        val next = WatchTogetherVolumes(anime, voice).bounded()
        if (next.voice != volumes.value.voice) voiceCoordinator.setPlaybackVolume(next.voice)
        _volumes.value = next
    }

    fun saveVolumes() {
        if (volumes.value != WatchTogetherPrefsStore.get().volumes) {
            WatchTogetherPrefsStore.update(volumes = volumes.value)
        }
    }

    private val _state = MutableStateFlow(
        WatchTogetherUiState(
            nickname = initialPrefs.lastNickname,
            relayUrl = initialPrefs.lastRelayUrl,
            lastJoinCode = initialPrefs.lastJoinCode,
            voice = WatchTogetherVoiceState(pushToTalk = initialPrefs.voicePushToTalk),
        ),
    )
    val state: StateFlow<WatchTogetherUiState> = _state.asStateFlow()

    init {
        voiceCoordinator.setPlaybackVolume(initialPrefs.volumes.voice)
        scope.launch {
            var savedVolumes = initialPrefs.volumes
            WatchTogetherPrefsStore.stateFlow.collect { prefs ->
                if (prefs.volumes != savedVolumes) {
                    savedVolumes = prefs.volumes
                    setVolumes(savedVolumes.anime, savedVolumes.voice)
                }
                _state.update { current ->
                    current.copy(
                        nickname = prefs.lastNickname.ifBlank { current.nickname },
                        relayUrl = prefs.lastRelayUrl,
                        lastJoinCode = prefs.lastJoinCode.ifBlank { current.lastJoinCode },
                    )
                }
                voiceCoordinator.setPushToTalk(prefs.voicePushToTalk)
            }
        }

        scope.launch {
            session.sessionState.collect { sessState ->
                val previous = _state.value.phase
                val phase = when (sessState) {
                    WatchTogetherSessionState.Idle,
                    is WatchTogetherSessionState.Closed,
                    -> WatchTogetherPhase.Idle
                    is WatchTogetherSessionState.Joining -> WatchTogetherPhase.Joining(sessState.code)
                    is WatchTogetherSessionState.Active -> WatchTogetherPhase.Active(sessState.room)
                    is WatchTogetherSessionState.Reconnecting -> WatchTogetherPhase.Reconnecting(sessState.room, sessState.attempt)
                }
                _state.update {
                    if (phase is WatchTogetherPhase.Idle) {
                        it.copy(phase = phase, activeReactions = emptyList(), dndMode = false)
                    } else {
                        it.copy(phase = phase)
                    }
                }

                if (phase !is WatchTogetherPhase.Active) dismissVoiceInvite()
                when (sessState) {
                    is WatchTogetherSessionState.Active -> if (previous is WatchTogetherPhase.Reconnecting) {
                        voiceCoordinator.onSessionReconnected(session.voiceMicStates.value.keys, sessState.room.localMemberId)
                    }
                    WatchTogetherSessionState.Idle, is WatchTogetherSessionState.Closed -> {
                        nextInviteAtMs = 0L
                        lastInviterId = null
                        voiceCoordinator.onSessionClosed()
                    }
                    else -> Unit
                }
            }
        }

        scope.launch {
            transport.connectionState.collect { connState ->
                _state.update { it.copy(connectionState = connState) }
            }
        }

        scope.launch {
            session.reactions.collect { incoming ->
                if (_state.value.dndMode || !_state.value.isSessionActive) return@collect
                val id = reactionCounter.incrementAndGet()
                val lane = ((id * 37L) % 70L) / 100f + 0.15f
                val item = WatchTogetherReactionEvent(
                    id = id,
                    emoji = incoming.emoji,
                    senderNickname = incoming.senderNickname,
                    isLocal = incoming.isLocal,
                    laneFraction = lane,
                    expiresAtElapsedMs = elapsedRealtimeMs() + REACTION_DURATION_MS,
                )
                // Reactions also land inline in the chat stream as compact rows.
                session.chat.onReaction(
                    senderId = incoming.senderId,
                    senderNickname = incoming.senderNickname,
                    emoji = incoming.emoji,
                    isLocal = incoming.isLocal,
                )
                _state.update { current ->
                    val reactions = current.activeReactions
                    val visible = if (reactions.size < MAX_REACTIONS) reactions else reactions.drop(1)
                    current.copy(activeReactions = visible + item)
                }
            }
        }

        // One sleeper for the entire burst, even if many more reactions arrive than fit on screen.
        scope.launch {
            while (isActive) {
                val oldest = state.first { it.activeReactions.isNotEmpty() }.activeReactions.first()
                delay((oldest.expiresAtElapsedMs - elapsedRealtimeMs()).coerceAtLeast(1L))
                val cutoff = maxOf(oldest.expiresAtElapsedMs, elapsedRealtimeMs())
                _state.update { current ->
                    current.copy(activeReactions = current.activeReactions.dropWhile { it.expiresAtElapsedMs <= cutoff })
                }
            }
        }

        scope.launch {
            session.notices.collect { message ->
                val notice = WatchTogetherNotice(id = noticeCounter.incrementAndGet(), message = message)
                _state.update { it.copy(latestNotice = notice) }
            }
        }

        scope.launch {
            session.errors.collect { message ->
                _state.update { it.copy(errorMessage = message) }
            }
        }

        // Chat store -> UiState.
        scope.launch {
            session.chat.messages.collect { messages ->
                _state.update { it.copy(chatMessages = messages) }
            }
        }
        scope.launch {
            session.chat.unreadCount.collect { unread ->
                _state.update { it.copy(unreadChatCount = unread) }
            }
        }

        // Voice coordinator -> UiState.
        scope.launch {
            voiceCoordinator.state.collect { voice ->
                _state.update { it.copy(voice = voice) }
            }
        }

        // Room membership alone never creates an audio connection.
        scope.launch {
            session.voiceMicStates.collect { micStates ->
                voiceCoordinator.onVoiceRosterChanged(micStates)
                _state.update { current ->
                    current.copy(
                        voiceParticipantCount = micStates.size,
                        voiceInvite = current.voiceInvite?.takeIf { it.id in micStates },
                    )
                }
            }
        }

        scope.launch {
            session.voiceInvites.collect { sender ->
                val current = _state.value
                val now = elapsedRealtimeMs()
                if (current.dndMode || current.phase !is WatchTogetherPhase.Active ||
                    current.voice.isJoined || current.voiceInvite != null ||
                    (lastInviterId == sender.id && now < nextInviteAtMs) ||
                    sender.id !in session.voiceMicStates.value
                ) return@collect
                nextInviteAtMs = now + INVITE_DURATION_MS
                lastInviterId = sender.id
                _state.update { it.copy(voiceInvite = sender) }
                inviteTimeout?.cancel()
                inviteTimeout = scope.launch {
                    delay(INVITE_DURATION_MS)
                    _state.update { it.copy(voiceInvite = null) }
                }
            }
        }

        // Remote WebRTC signaling -> coordinator.
        scope.launch {
            session.voiceSignals.collect { event ->
                voiceCoordinator.onRemoteSignal(event.fromMemberId, event.signalJson)
            }
        }

        // Episode requests -> UiState.
        scope.launch {
            session.pendingEpisodeRequest.collect { pending ->
                _state.update { it.copy(pendingEpisodeRequest = pending) }
            }
        }

        // No periodic wakeups while voice is off or the player is in the foreground.
        if (startSessionLoops) {
            scope.launch {
                while (isActive) {
                    voiceCoordinator.state.first { it.backgroundGraceActive }
                    delay(VOICE_TICK_INTERVAL_MS)
                    voiceCoordinator.tick()
                }
            }
        }
    }

    /** Called from the player UI once per composition to enable voice (needs a Context). */
    fun attachVoiceEngineFactory(factory: (localMemberId: String) -> WatchTogetherVoiceBridge?) {
        voiceEngineFactory = factory
    }

    // --------------------------------------------------------------------------------- room

    fun createRoom(
        nickname: String,
        relayUrl: String = _state.value.relayUrl,
        animeId: String,
        episodeNumber: Int,
        positionMs: Long,
        isPlaying: Boolean,
        playbackSpeed: Float,
    ) {
        val cleanNick = WatchTogetherCodes.sanitizeNickname(nickname)
        val cleanUrl = relayUrl.trim().ifBlank { WatchTogetherClient.DEFAULT_RELAY_URL }
        WatchTogetherPrefsStore.update(nickname = cleanNick, relayUrl = cleanUrl)
        _state.update { it.copy(errorMessage = null, nickname = cleanNick, relayUrl = cleanUrl) }
        session.createRoom(
            nickname = cleanNick,
            relayUrl = cleanUrl,
            animeId = animeId,
            episodeNumber = episodeNumber,
            positionMs = positionMs,
            playing = isPlaying,
            speed = playbackSpeed,
        )
    }

    fun joinRoom(
        code: String,
        nickname: String,
        relayUrl: String = _state.value.relayUrl,
        currentAnimeId: String = "",
        currentEpisodeNumber: Int = 1,
        currentPositionMs: Long = 0L,
        isPlaying: Boolean = false,
        playbackSpeed: Float = 1.0f,
    ): Boolean {
        val cleanNick = WatchTogetherCodes.sanitizeNickname(nickname)
        val cleanUrl = relayUrl.trim().ifBlank { WatchTogetherClient.DEFAULT_RELAY_URL }
        val normalizedCode = WatchTogetherCodes.normalizeAndValidateCode(code)
        if (normalizedCode == null) {
            _state.update { it.copy(errorMessage = "Enter a valid 6-character room code") }
            return false
        }
        WatchTogetherPrefsStore.update(
            nickname = cleanNick,
            relayUrl = cleanUrl,
            joinCode = normalizedCode,
        )
        _state.update {
            it.copy(
                errorMessage = null,
                nickname = cleanNick,
                relayUrl = cleanUrl,
                lastJoinCode = normalizedCode,
            )
        }
        return session.joinRoom(
            code = normalizedCode,
            nickname = cleanNick,
            relayUrl = cleanUrl,
            currentAnimeId = currentAnimeId,
            currentEpisodeNumber = currentEpisodeNumber,
            currentPositionMs = currentPositionMs,
            currentPlaying = isPlaying,
            currentSpeed = playbackSpeed,
        )
    }

    fun leaveRoom() {
        session.leaveRoom()
        _state.update { it.copy(errorMessage = null, activeReactions = emptyList(), dndMode = false) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun updatePreferences(
        nickname: String? = null,
        relayUrl: String? = null,
    ) {
        WatchTogetherPrefsStore.update(nickname = nickname, relayUrl = relayUrl)
        _state.update { current ->
            current.copy(
                nickname = nickname?.let { WatchTogetherCodes.sanitizePlainText(it, WatchTogetherProtocol.MAX_NICKNAME_LENGTH) }
                    ?: current.nickname,
                relayUrl = relayUrl?.trim()?.ifBlank { WatchTogetherClient.DEFAULT_RELAY_URL }
                    ?: current.relayUrl,
            )
        }
    }

    fun updateLocalPlaybackState(
        animeId: String,
        episodeNumber: Int,
        positionMs: Long,
        isPlaying: Boolean,
        isBuffering: Boolean,
        isUserScrubbing: Boolean,
        playbackSpeed: Float,
    ) {
        session.updateLocalSnapshot(
            animeId = animeId,
            episodeNumber = episodeNumber,
            positionMs = positionMs,
            playing = isPlaying,
            buffering = isBuffering,
            scrubbing = isUserScrubbing,
            speed = playbackSpeed,
        )
    }

    fun onLocalPlay(positionMs: Long) {
        session.onLocalPlay(positionMs)
    }

    fun onLocalPause(positionMs: Long) {
        session.onLocalPause(positionMs)
    }

    fun onLocalSeek(positionMs: Long) {
        session.onLocalSeek(positionMs)
    }

    fun onLocalSpeedChanged(speed: Float) {
        session.onLocalSpeedChanged(speed)
    }

    fun onLocalEpisodeSelected(animeId: String, episodeNumber: Int) {
        session.onLocalEpisodeSelected(animeId, episodeNumber)
    }

    fun sendReaction(emoji: String): Boolean {
        return !_state.value.dndMode && session.sendReaction(emoji)
    }

    // --------------------------------------------------------------------------------- v1.5

    fun sendChat(text: String): Boolean = session.sendChat(text)

    /** Chat panel open/collapsed: collapsing arms the unread badge. */
    fun setChatPanelOpen(open: Boolean) {
        session.chat.setPanelOpen(open)
    }

    fun setDndMode(enabled: Boolean) {
        if (enabled) {
            dismissVoiceInvite()
            voiceCoordinator.disconnectAudio()
        }
        _state.update { it.copy(dndMode = enabled, activeReactions = emptyList()) }
    }

    fun dismissVoiceInvite() {
        inviteTimeout?.cancel()
        inviteTimeout = null
        if (_state.value.voiceInvite != null) _state.update { it.copy(voiceInvite = null) }
    }

    /**
     * Opt-in voice join. When RECORD_AUDIO is unresolved the caller must run the runtime
     * prompt and report back via [onMicPermissionResult]; denial joins listen-only.
     */
    fun connectAudio(): Boolean {
        if (_state.value.dndMode || _state.value.phase !is WatchTogetherPhase.Active) return false
        val room = _state.value.activeRoom ?: return false
        // An acceptance stays an acceptance even if the inviter leaves during the permission prompt.
        if (!voiceCoordinator.state.value.isJoined) {
            startingCall = session.voiceMicStates.value.isEmpty() && _state.value.voiceInvite == null
        }
        dismissVoiceInvite()
        voiceCoordinator.requestConnectAudio(
            localMemberId = room.localMemberId,
            remoteMemberIds = session.voiceMicStates.value.keys,
            pushToTalk = WatchTogetherPrefsStore.get().voicePushToTalk,
        )
        voiceCoordinator.onVoiceRosterChanged(session.voiceMicStates.value)
        return voiceCoordinator.state.value.micPermission != com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceMicPermission.REQUESTING
    }

    fun onMicPermissionResult(granted: Boolean) {
        if (!_state.value.isSessionActive) return
        voiceCoordinator.onMicPermissionResult(granted, session.voiceMicStates.value.keys)
        voiceCoordinator.onVoiceRosterChanged(session.voiceMicStates.value)
    }

    fun disconnectAudio() {
        voiceCoordinator.disconnectAudio()
    }

    fun toggleMicMuted() {
        voiceCoordinator.toggleMicMuted()
    }

    fun setPttActive(active: Boolean) {
        voiceCoordinator.setPttActive(active)
    }

    fun toggleSpeaker() {
        voiceCoordinator.toggleSpeaker()
    }

    fun setPushToTalk(enabled: Boolean) {
        WatchTogetherPrefsStore.update(voicePushToTalk = enabled)
        voiceCoordinator.setPushToTalk(enabled)
    }

    fun requestEpisodeChange(animeId: String, episodeNumber: Int): Boolean {
        return session.requestEpisodeChange(animeId, episodeNumber)
    }

    fun approveEpisodeRequest(): Boolean = session.approveEpisodeRequest()

    fun dismissEpisodeRequest() {
        session.dismissEpisodeRequest()
    }

    /** Player UI foreground transitions drive the 30s voice teardown grace timer. */
    fun onPlayerForegroundChanged(isForeground: Boolean) {
        if (isForeground) {
            voiceCoordinator.onForegrounded()
        } else {
            voiceCoordinator.onBackgrounded()
        }
    }

    fun dispose() {
        voiceCoordinator.onSessionClosed()
        session.dispose()
        scope.cancel()
    }

    companion object {
        private const val INVITE_DURATION_MS = 30_000L
        private const val MAX_REACTIONS = 12
        const val REACTION_DURATION_MS = 2_000L
        const val VOICE_TICK_INTERVAL_MS = 1_000L
    }
}
