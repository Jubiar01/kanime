package com.kanime.app.data.watchtogether

import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.roundToLong

sealed interface DriftAction {
    data object None : DriftAction
    data class NudgeSpeed(val targetSpeed: Float) : DriftAction
    data class RestoreSpeed(val exactSpeed: Float) : DriftAction
    data class SeekTo(val positionMs: Long, val restoreSpeed: Float? = null) : DriftAction
}

/**
 * Anchor-on-receive monotonic drift engine for Watch Together followers.
 *
 * Never compares wall-clock timestamps across devices; instead anchors the host's reported
 * position against the local monotonic [elapsedRealtimeMs] clock on receipt and extrapolates
 * expected position locally.
 */
class WatchTogetherClock(
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private var hasAnchor: Boolean = false
    private var anchorPositionMs: Long = 0L
    private var anchorElapsedMs: Long = 0L
    private var anchorPlaying: Boolean = false
    private var anchorSpeed: Float = 1.0f

    private var isNudging: Boolean = false
    private var lastCorrectiveSeekElapsedMs: Long = -1L
    private var hasPerformedSeek: Boolean = false

    private var awaitingPlaybackStartAfterSwitch: Boolean = false
    private var catchUpUntilElapsedMs: Long = 0L

    val hasValidAnchor: Boolean
        get() = hasAnchor

    val anchoredSpeed: Float
        get() = anchorSpeed

    val anchoredPlaying: Boolean
        get() = anchorPlaying

    fun isInCatchUpWindow(nowElapsedMs: Long = elapsedRealtimeMs()): Boolean {
        return awaitingPlaybackStartAfterSwitch && nowElapsedMs < catchUpUntilElapsedMs
    }

    fun onHostStateReceived(
        positionMs: Long,
        playing: Boolean,
        speed: Float,
        nowElapsedMs: Long = elapsedRealtimeMs(),
    ) {
        anchorPositionMs = positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
        anchorElapsedMs = nowElapsedMs
        anchorPlaying = playing
        anchorSpeed = speed.coerceIn(WatchTogetherProtocol.MIN_SPEED, WatchTogetherProtocol.MAX_SPEED)
        hasAnchor = true
        if (!playing) {
            isNudging = false
        }
    }

    fun onHardPlayIntent(
        positionMs: Long? = null,
        nowElapsedMs: Long = elapsedRealtimeMs(),
    ) {
        val basePos = positionMs?.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
            ?: if (hasAnchor) expectedPositionMs(nowElapsedMs) else 0L
        anchorPositionMs = basePos
        anchorElapsedMs = nowElapsedMs
        anchorPlaying = true
        hasAnchor = true
    }

    fun onHardPauseIntent(
        positionMs: Long? = null,
        nowElapsedMs: Long = elapsedRealtimeMs(),
    ) {
        val basePos = positionMs?.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
            ?: if (hasAnchor) expectedPositionMs(nowElapsedMs) else 0L
        anchorPositionMs = basePos
        anchorElapsedMs = nowElapsedMs
        anchorPlaying = false
        hasAnchor = true
        isNudging = false
    }

    fun onEpisodeSwitched(nowElapsedMs: Long = elapsedRealtimeMs()) {
        hasAnchor = false
        anchorPositionMs = 0L
        anchorElapsedMs = nowElapsedMs
        isNudging = false
        awaitingPlaybackStartAfterSwitch = true
        catchUpUntilElapsedMs = nowElapsedMs + CATCH_UP_WINDOW_MS
    }

    fun onFollowerPlaybackState(
        isPlaying: Boolean,
        nowElapsedMs: Long = elapsedRealtimeMs(),
    ) {
        if (isPlaying && awaitingPlaybackStartAfterSwitch) {
            awaitingPlaybackStartAfterSwitch = false
        } else if (awaitingPlaybackStartAfterSwitch && nowElapsedMs >= catchUpUntilElapsedMs) {
            awaitingPlaybackStartAfterSwitch = false
        }
    }

    fun expectedPositionMs(nowElapsedMs: Long = elapsedRealtimeMs()): Long {
        if (!hasAnchor) return 0L
        if (!anchorPlaying) return anchorPositionMs
        val elapsed = (nowElapsedMs - anchorElapsedMs).coerceAtLeast(0L)
        val delta = (elapsed.toDouble() * anchorSpeed.toDouble()).roundToLong()
        return (anchorPositionMs + delta).coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
    }

    fun evaluateDrift(
        actualPositionMs: Long,
        isBuffering: Boolean,
        isUserScrubbing: Boolean,
        currentAppliedSpeed: Float = anchorSpeed,
        nowElapsedMs: Long = elapsedRealtimeMs(),
    ): DriftAction {
        if (!hasAnchor) return DriftAction.None
        if (isUserScrubbing || isBuffering) return DriftAction.None

        if (awaitingPlaybackStartAfterSwitch) {
            if (nowElapsedMs < catchUpUntilElapsedMs) {
                return DriftAction.None
            }
            awaitingPlaybackStartAfterSwitch = false
        }

        val expected = expectedPositionMs(nowElapsedMs)
        val driftMs = expected - actualPositionMs.coerceAtLeast(0L)
        val absDrift = abs(driftMs)

        if (!anchorPlaying) {
            val needSpeedRestore = isNudging || abs(currentAppliedSpeed - anchorSpeed) > SPEED_EPSILON
            isNudging = false
            if (absDrift > SEEK_THRESHOLD_MS && canSeek(nowElapsedMs)) {
                markSeek(nowElapsedMs)
                return DriftAction.SeekTo(
                    positionMs = expected,
                    restoreSpeed = if (needSpeedRestore) anchorSpeed else null,
                )
            }
            if (needSpeedRestore) {
                return DriftAction.RestoreSpeed(anchorSpeed)
            }
            return DriftAction.None
        }

        if (absDrift > SEEK_THRESHOLD_MS) {
            if (!canSeek(nowElapsedMs)) return DriftAction.None
            val needRestore = isNudging || abs(currentAppliedSpeed - anchorSpeed) > SPEED_EPSILON
            isNudging = false
            markSeek(nowElapsedMs)
            return DriftAction.SeekTo(
                positionMs = expected,
                restoreSpeed = if (needRestore) anchorSpeed else null,
            )
        }

        if (absDrift >= NUDGE_MIN_THRESHOLD_MS) {
            val factor = if (driftMs > 0L) NUDGE_BEHIND_FACTOR else NUDGE_AHEAD_FACTOR
            val targetSpeed = (anchorSpeed * factor).coerceIn(
                WatchTogetherProtocol.MIN_SPEED,
                WatchTogetherProtocol.MAX_SPEED,
            )
            isNudging = true
            return if (abs(currentAppliedSpeed - targetSpeed) > SPEED_EPSILON) {
                DriftAction.NudgeSpeed(targetSpeed)
            } else {
                DriftAction.None
            }
        }

        if (absDrift < RESTORE_THRESHOLD_MS) {
            if (isNudging || abs(currentAppliedSpeed - anchorSpeed) > SPEED_EPSILON) {
                isNudging = false
                return DriftAction.RestoreSpeed(anchorSpeed)
            }
            return DriftAction.None
        }

        // Between 50ms and 99ms: keep existing nudge until drift drops below 50ms,
        // or do nothing if we were not nudging.
        return DriftAction.None
    }

    fun reset() {
        hasAnchor = false
        anchorPositionMs = 0L
        anchorElapsedMs = 0L
        anchorPlaying = false
        anchorSpeed = 1.0f
        isNudging = false
        lastCorrectiveSeekElapsedMs = -1L
        hasPerformedSeek = false
        awaitingPlaybackStartAfterSwitch = false
        catchUpUntilElapsedMs = 0L
    }

    private fun canSeek(nowElapsedMs: Long): Boolean {
        return !hasPerformedSeek || (nowElapsedMs - lastCorrectiveSeekElapsedMs) >= SEEK_DEBOUNCE_MS
    }

    private fun markSeek(nowElapsedMs: Long) {
        hasPerformedSeek = true
        lastCorrectiveSeekElapsedMs = nowElapsedMs
    }

    companion object {
        const val NUDGE_MIN_THRESHOLD_MS = 100L
        const val RESTORE_THRESHOLD_MS = 50L
        const val SEEK_THRESHOLD_MS = 400L
        const val SEEK_DEBOUNCE_MS = 2_000L
        const val CATCH_UP_WINDOW_MS = 10_000L
        const val NUDGE_BEHIND_FACTOR = 1.03f
        const val NUDGE_AHEAD_FACTOR = 0.97f
        private const val SPEED_EPSILON = 0.001f
    }
}
