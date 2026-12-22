package com.kanime.app.data.anilist

import androidx.media3.common.Player
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode

/** Independent of Wrapped. A discontinuity starts a new continuous segment, never a completion. */
internal class PlaybackCompletion(private val player: Player, var anime: Anime, private val episode: Episode) :
    Player.Listener {
    private var start = player.currentPosition
    private var observedPlayback = player.isPlaying
    private var sent = false

    init { player.addListener(this) }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) observedPlayback = true
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        start = newPosition.positionMs
        observedPlayback = player.isPlaying
    }

    fun sample(position: Long, duration: Long) {
        if (sent || episode.isSpecial || !observedPlayback || duration <= 0 || position <= start) return
        if (EpisodeProgress(start, duration).isWatched || !EpisodeProgress(position, duration).isWatched) return
        sent = true
        AniListAccount.completed(anime.target(), episode.episodeNumber)
    }

    fun close() { player.removeListener(this) }
}
