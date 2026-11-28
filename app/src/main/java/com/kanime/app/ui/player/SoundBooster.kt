package com.kanime.app.ui.player

import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.kanime.app.R

internal enum class SoundBoostLevel(val decibels: Int) {
    OFF(0), LOW(3), MEDIUM(6), HIGH(9)
}

/** The caller owns the returned effect and releases it when the playback session ends. */
internal fun attachSoundBoost(sessionId: Int, level: SoundBoostLevel): LoudnessEnhancer? {
    // Session zero is Android's global output mix.
    if (sessionId <= 0 || level == SoundBoostLevel.OFF) return null
    var enhancer: LoudnessEnhancer? = null
    try {
        enhancer = LoudnessEnhancer(sessionId)
        enhancer.setTargetGain(level.decibels * 100)
        check(enhancer.setEnabled(true) == AudioEffect.SUCCESS)
        return enhancer
    } catch (error: RuntimeException) {
        Log.w("SoundBooster", "Could not enable boost for the playback session", error)
        enhancer?.release()
        return null
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun PlayerSoundBoostEffect(
    player: ExoPlayer,
    level: SoundBoostLevel,
    onUnavailableChanged: (Boolean) -> Unit
) {
    if (level == SoundBoostLevel.OFF) return

    DisposableEffect(player, level) {
        var enhancer: LoudnessEnhancer? = null
        fun attach(sessionId: Int) {
            enhancer?.release()
            enhancer = attachSoundBoost(sessionId, level)
            onUnavailableChanged(sessionId > 0 && enhancer == null)
        }

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) = attach(audioSessionId)
        }
        player.addListener(listener)
        attach(player.audioSessionId)
        onDispose {
            player.removeListener(listener)
            enhancer?.release()
            onUnavailableChanged(false)
        }
    }
}

@Composable
internal fun SoundBoosterControls(
    selectedLevel: SoundBoostLevel,
    unavailable: Boolean,
    onSelect: (SoundBoostLevel) -> Unit
) {
    Column {
        Text(stringResource(R.string.player_sound_booster), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoundBoostLevel.entries.forEach { level ->
                FilterChip(
                    selected = level == selectedLevel,
                    onClick = { onSelect(level) },
                    label = {
                        Text(
                            if (level == SoundBoostLevel.OFF) stringResource(R.string.player_boost_off)
                            else stringResource(R.string.player_boost_decibels, level.decibels)
                        )
                    }
                )
            }
        }
        if (unavailable) {
            Text(stringResource(R.string.player_boost_unavailable), style = MaterialTheme.typography.bodySmall)
        }
    }
}
