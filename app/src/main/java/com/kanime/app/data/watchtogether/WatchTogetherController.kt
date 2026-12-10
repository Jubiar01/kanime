package com.kanime.app.data.watchtogether

import android.os.SystemClock
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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

    private val initialPrefs = WatchTogetherPrefsStore.get()
    private val _state = MutableStateFlow(
        WatchTogetherUiState(
            nickname = initialPrefs.lastNickname,
            relayUrl = initialPrefs.lastRelayUrl,
            lastJoinCode = initialPrefs.lastJoinCode,
        ),
    )
    val state: StateFlow<WatchTogetherUiState> = _state.asStateFlow()

    init {
        scope.launch {
            WatchTogetherPrefsStore.stateFlow.collect { prefs ->
                _state.update { current ->
                    current.copy(
                        nickname = prefs.lastNickname.ifBlank { current.nickname },
                        relayUrl = prefs.lastRelayUrl,
                        lastJoinCode = prefs.lastJoinCode.ifBlank { current.lastJoinCode },
                    )
                }
            }
        }

        scope.launch {
            session.sessionState.collect { sessState ->
                val phase = when (sessState) {
                    WatchTogetherSessionState.Idle,
                    is WatchTogetherSessionState.Closed,
                    -> WatchTogetherPhase.Idle
                    is WatchTogetherSessionState.Joining -> WatchTogetherPhase.Joining(sessState.code)
                    is WatchTogetherSessionState.Active -> WatchTogetherPhase.Active(sessState.room)
                    is WatchTogetherSessionState.Reconnecting -> WatchTogetherPhase.Reconnecting(sessState.room, sessState.attempt)
                }
                _state.update { it.copy(phase = phase) }
            }
        }

        scope.launch {
            transport.connectionState.collect { connState ->
                _state.update { it.copy(connectionState = connState) }
            }
        }

        scope.launch {
            session.reactions.collect { incoming ->
                val id = reactionCounter.incrementAndGet()
                val lane = ((id * 37L) % 70L) / 100f + 0.15f
                val item = WatchTogetherReactionEvent(
                    id = id,
                    emoji = incoming.emoji,
                    senderNickname = incoming.senderNickname,
                    isLocal = incoming.isLocal,
                    laneFraction = lane,
                )
                _state.update { current ->
                    current.copy(activeReactions = (current.activeReactions + item).takeLast(12))
                }
                launch {
                    delay(REACTION_DURATION_MS)
                    _state.update { current ->
                        current.copy(activeReactions = current.activeReactions.filterNot { it.id == id })
                    }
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
    }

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
        _state.update { it.copy(errorMessage = null, activeReactions = emptyList()) }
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
        return session.sendReaction(emoji)
    }

    fun dispose() {
        session.dispose()
        scope.cancel()
    }

    companion object {
        const val REACTION_DURATION_MS = 2_000L
    }
}
