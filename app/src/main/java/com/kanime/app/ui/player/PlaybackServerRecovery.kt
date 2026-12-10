package com.kanime.app.ui.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.ui.screens.preferredServerOrder
import java.net.URI
import java.util.Locale

internal enum class RecoveryAction {
    NONE,
    REPREPARE_SAME_URL,
    REFRESH_SAME_SERVER,
    SWITCH_TO_FALLBACK,
    SHOW_MANUAL_RETRY,
}

/**
 * Coordinates transport-error recovery for the active server without prematurely abandoning a
 * healthy server:
 * 1. Transient errors first reconnect on the current URL (including at `0ms` startup).
 * 2. Persistent or expired-token errors purge only this server's cached link and re-extract a
 *    fresh URL from the *same* server.
 * 3. Healthy continuous playback (`>= 12s`) clears earlier transient strikes so long episodes keep
 *    using the good server instead of cumulative glitches forcing a server switch.
 * 4. Switching to another server happens only when same-server recovery is exhausted AND auto
 *    selection is enabled (`autoSelectStream == true`). Manual server picks never auto-hop.
 */
internal class ServerRecoveryTracker(
    private val healthyResetDurationMs: Long = DEFAULT_HEALTHY_RESET_MS,
    private val duplicateErrorWindowMs: Long = DEFAULT_DUPLICATE_WINDOW_MS,
    private val maxRepreparesPerBurst: Int = 1,
    private val maxSameServerRefreshesPerBurst: Int = 1,
) {
    private var activeSourceId: String? = null
    private var reprepareAttempts: Int = 0
    private var refreshAttempts: Int = 0
    private var readyPlayingSinceMs: Long? = null
    private var lastActionAtMs: Long = Long.MIN_VALUE

    fun onServerSelected(serverSourceId: String?) {
        activeSourceId = serverSourceId
        reprepareAttempts = 0
        refreshAttempts = 0
        readyPlayingSinceMs = null
        lastActionAtMs = Long.MIN_VALUE
    }

    /**
     * Tracks continuous `STATE_READY && isPlaying` duration. Returns `true` when the active
     * server has played smoothly long enough to clear earlier transient strikes.
     */
    fun onPlaybackStateTick(nowMs: Long, isReadyAndPlaying: Boolean, serverMarkedFailed: Boolean = false): Boolean {
        if (!isReadyAndPlaying) {
            readyPlayingSinceMs = null
            return false
        }
        val since = readyPlayingSinceMs
        if (since == null) {
            readyPlayingSinceMs = nowMs
            return false
        }
        val hadStrikes = reprepareAttempts > 0 || refreshAttempts > 0 || serverMarkedFailed
        if (hadStrikes && (nowMs - since) >= healthyResetDurationMs) {
            reprepareAttempts = 0
            refreshAttempts = 0
            return true
        }
        return false
    }

    fun decideRecovery(
        nowMs: Long,
        currentSourceId: String?,
        httpStatusCode: Int?,
        isLoopbackUrl: Boolean,
        autoSelectStream: Boolean,
        hasFallbackCandidate: Boolean,
    ): RecoveryAction {
        if (lastActionAtMs != Long.MIN_VALUE && (nowMs - lastActionAtMs) in 0L until duplicateErrorWindowMs) {
            return RecoveryAction.NONE
        }
        if (currentSourceId != activeSourceId) {
            onServerSelected(currentSourceId)
        }
        readyPlayingSinceMs = null

        val expiredRemoteToken = !isLoopbackUrl && httpStatusCode in EXPIRED_HTTP_CODES
        if (!expiredRemoteToken && reprepareAttempts < maxRepreparesPerBurst) {
            reprepareAttempts++
            lastActionAtMs = nowMs
            return RecoveryAction.REPREPARE_SAME_URL
        }

        if (refreshAttempts < maxSameServerRefreshesPerBurst && !currentSourceId.isNullOrBlank()) {
            refreshAttempts++
            lastActionAtMs = nowMs
            return RecoveryAction.REFRESH_SAME_SERVER
        }

        lastActionAtMs = nowMs
        return if (autoSelectStream && hasFallbackCandidate) {
            RecoveryAction.SWITCH_TO_FALLBACK
        } else {
            RecoveryAction.SHOW_MANUAL_RETRY
        }
    }

    companion object {
        const val DEFAULT_HEALTHY_RESET_MS: Long = 12_000L
        const val DEFAULT_DUPLICATE_WINDOW_MS: Long = 500L
        private val EXPIRED_HTTP_CODES = setOf(403, 404, 410)
    }
}

internal fun isLoopbackStreamUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val host = runCatching { URI(url.trim()).host?.lowercase(Locale.ROOT) }.getOrNull() ?: return false
    return host == "127.0.0.1" || host == "localhost" || host == "::1"
}

internal fun extractHttpStatusCode(error: PlaybackException): Int? {
    var cause: Throwable? = error.cause
    var depth = 0
    while (cause != null && depth < 8) {
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return cause.responseCode
        }
        cause = cause.cause
        depth++
    }
    return null
}

/**
 * Plans the ordered list of servers [resolveStream] should attempt.
 *
 * Explicit server requests without [autoChain] keep only the chosen server; automatic fallback
 * walks untried servers matching [selectedAudioType] first (and never crosses from Sub to Dub when
 * matching servers exist).
 */
internal fun planServersToTry(
    sortedServers: List<PluginServer>,
    serverToUse: PluginServer?,
    autoChain: Boolean,
    preferredManualServerName: String?,
    selectedAudioType: String,
    failedSourceIds: Set<String>,
    lockToPreferredManualServer: Boolean = false,
): List<PluginServer> {
    if (serverToUse != null) {
        if (!autoChain) return listOf(serverToUse)
        val sameAudioRemainder = sortedServers.filter {
            it.type.equals(selectedAudioType, ignoreCase = true) &&
                it.sourceId != serverToUse.sourceId &&
                it.sourceId !in failedSourceIds
        }
        val fallbackRemainder = if (sortedServers.any { it.type.equals(selectedAudioType, ignoreCase = true) }) {
            sameAudioRemainder
        } else {
            sortedServers.filter {
                it.sourceId != serverToUse.sourceId && it.sourceId !in failedSourceIds
            }
        }
        return listOf(serverToUse) + fallbackRemainder
    }

    val manualName = preferredManualServerName?.trim()?.takeIf { it.isNotBlank() }
    if (manualName != null) {
        val preferred = sortedServers.firstOrNull {
            it.name.equals(manualName, ignoreCase = true) && it.type.equals(selectedAudioType, ignoreCase = true)
        } ?: sortedServers.firstOrNull { it.name.equals(manualName, ignoreCase = true) }
        if (preferred != null) {
            return if (lockToPreferredManualServer) {
                listOf(preferred)
            } else {
                listOf(preferred) + sortedServers.filter { it.sourceId != preferred.sourceId }
            }
        }
    }

    return sortedServers
}

internal fun selectTransportFallbackCandidate(
    availableServers: List<PluginServer>,
    failedSourceIds: Set<String>,
    selectedAudioType: String,
): PluginServer? {
    val sameAudioPool = availableServers.filter { it.type.equals(selectedAudioType, ignoreCase = true) }
    val pool = if (sameAudioPool.isNotEmpty()) sameAudioPool else availableServers
    return pool
        .sortedWith(preferredServerOrder(selectedAudioType))
        .firstOrNull { it.sourceId !in failedSourceIds }
}
