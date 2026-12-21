package com.kanime.app.data.stats

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.model.Anime
import java.util.TimeZone
import java.util.UUID

internal class PlaybackTracker(
    private val player: Player, var anime: Anime, private val episode: Int,
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
    private val wall: () -> Long = System::currentTimeMillis
) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private val session = UUID.randomUUID().toString()
    private var sequence = 0L
    private var since: Long? = null
    private var started = 0L
    private var zone = TimeZone.getDefault()
    private var completedPass = false
    private val tick: Runnable = Runnable { checkpoint(keepPlaying = true) }

    init {
        ActivityRepository.trackers += this
        player.addListener(this)
        restart()
    }

    fun restart() {
        if (!ActivityRepository.enabled.value || since != null || !player.isPlaying) return
        since = elapsed()
        started = wall()
        zone = TimeZone.getDefault()
        handler.postDelayed(tick, 30_000)
    }

    private fun checkpoint(
        position: Long = player.currentPosition, duration: Long = player.duration, keepPlaying: Boolean = false
    ) {
        val from = since ?: return
        val end = elapsed()
        val start = started
        val observedZone = zone
        handler.removeCallbacks(tick)
        since = null
        if (keepPlaying && player.isPlaying && ActivityRepository.enabled.value) {
            // Adjacent checkpoints share the same monotonic boundary, including
            // the time spent formatting dates and submitting the prior write.
            since = end
            started = wall()
            zone = TimeZone.getDefault()
            handler.postDelayed(tick, 30_000)
        }
        val ms = end - from
        if (ms <= 0) return
        // Credits spanning New Year are still part of the same playthrough.
        val completion = if (!completedPass && EpisodeProgress(position, duration).isWatched) {
            completedPass = true
            dayAt(start + ms - 1, observedZone)
        } else null
        ActivityRepository.record(session, ++sequence, anime, episode, start, ms, observedZone, completion)
    }

    fun progress(position: Long, duration: Long) {
        if (since != null && !completedPass && EpisodeProgress(position, duration).isWatched) {
            checkpoint(position, duration, keepPlaying = true)
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) restart() else checkpoint()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        checkpoint(oldPosition.positionMs, player.duration, keepPlaying = true)
        if (newPosition.positionMs < oldPosition.positionMs &&
            !EpisodeProgress(newPosition.positionMs, player.duration).isWatched) completedPass = false
        restart()
    }

    fun stop() {
        checkpoint()
        completedPass = false
    }

    fun close() {
        stop()
        player.removeListener(this)
        ActivityRepository.trackers -= this
    }
}
