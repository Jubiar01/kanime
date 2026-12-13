package com.kanime.app.ui.player

import com.kanime.app.ui.components.KanimeChoiceChip
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalIconButton
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.kanime.app.R
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.christmasCardFrame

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

/**
 * Attaches Android DynamicsProcessing (API 28+) configured for late-night anime watching:
 * gentle voice-presence EQ lift paired with dynamic compression & ceiling limiting.
 */
internal fun attachAudioNightMode(sessionId: Int): AudioEffect? {
    if (sessionId <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    var dp: DynamicsProcessing? = null
    return try {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            true,
            3,
            true,
            1,
            false,
            0,
            true
        ).build()

        dp = DynamicsProcessing(0, sessionId, config)
        dp.setPreEqBandAllChannelsTo(0, DynamicsProcessing.EqBand(true, 180f, -2.5f))
        dp.setPreEqBandAllChannelsTo(1, DynamicsProcessing.EqBand(true, 3500f, 3.5f))
        dp.setPreEqBandAllChannelsTo(2, DynamicsProcessing.EqBand(true, 10000f, -1.0f))

        val mbcBand = config.getMbcByChannelIndex(0).getBand(0).apply {
            isEnabled = true
            cutoffFrequency = 20000f
            threshold = -22f
            ratio = 4.0f
            kneeWidth = 6f
            attackTime = 12f
            releaseTime = 120f
            preGain = 2.0f
            postGain = 3.0f
        }
        dp.setMbcBandAllChannelsTo(0, mbcBand)

        val limiter = config.getLimiterByChannelIndex(0).apply {
            isEnabled = true
            threshold = -3.0f
            ratio = 8.0f
            attackTime = 2f
            releaseTime = 60f
            postGain = 1.5f
        }
        dp.setLimiterAllChannelsTo(limiter)
        check(dp.setEnabled(true) == AudioEffect.SUCCESS)
        dp
    } catch (error: Throwable) {
        Log.w("SoundBooster", "Could not enable Night Mode DynamicsProcessing", error)
        runCatching { dp?.release() }
        null
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun SessionAudioEffectHost(
    player: ExoPlayer,
    enabled: Boolean,
    effectKey: Any,
    onUnavailableChanged: (Boolean) -> Unit,
    createEffect: (sessionId: Int) -> AudioEffect?
) {
    if (!enabled) return

    DisposableEffect(player, effectKey) {
        var activeEffect: AudioEffect? = null
        fun attach(sessionId: Int) {
            runCatching { activeEffect?.release() }
            activeEffect = createEffect(sessionId)
            onUnavailableChanged(sessionId > 0 && activeEffect == null)
        }

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) = attach(audioSessionId)
        }
        player.addListener(listener)
        attach(player.audioSessionId)
        onDispose {
            player.removeListener(listener)
            runCatching { activeEffect?.release() }
            onUnavailableChanged(false)
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun PlayerSoundBoostEffect(
    player: ExoPlayer,
    level: SoundBoostLevel,
    onUnavailableChanged: (Boolean) -> Unit
) {
    SessionAudioEffectHost(
        player = player,
        enabled = level != SoundBoostLevel.OFF,
        effectKey = level,
        onUnavailableChanged = onUnavailableChanged,
        createEffect = { sessionId -> attachSoundBoost(sessionId, level) }
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun PlayerAudioNightModeEffect(
    player: ExoPlayer,
    enabled: Boolean,
    onUnavailableChanged: (Boolean) -> Unit
) {
    SessionAudioEffectHost(
        player = player,
        enabled = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
        effectKey = enabled,
        onUnavailableChanged = onUnavailableChanged,
        createEffect = ::attachAudioNightMode
    )
}

@Composable
internal fun SoundBoosterControls(
    selectedLevel: SoundBoostLevel,
    unavailable: Boolean,
    onSelect: (SoundBoostLevel) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.player_sound_booster), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoundBoostLevel.entries.forEach { level ->
                KanimeChoiceChip(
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
            Text(
                text = stringResource(R.string.player_boost_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
internal fun NightModeAudioRow(
    enabled: Boolean,
    supported: Boolean,
    unavailable: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.NightsStay,
                    contentDescription = null,
                    tint = if (enabled) IconTint.GREEN.color else IconTint.INDIGO.color,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.player_audio_night_mode),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            !supported -> stringResource(R.string.player_audio_night_mode_api_note)
                            unavailable -> stringResource(R.string.player_boost_unavailable)
                            else -> stringResource(R.string.player_audio_night_mode_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unavailable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = enabled,
                enabled = supported,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
internal fun AudioDelayControls(
    offsetMs: Int,
    onOffsetChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.player_audio_sync),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when {
                        offsetMs > 0 -> "+${offsetMs}ms"
                        offsetMs < 0 -> "${offsetMs}ms"
                        else -> stringResource(R.string.player_audio_sync_default)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (offsetMs != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KanimeTonalIconButton(
                    onClick = { onOffsetChange((offsetMs - 50).coerceAtLeast(-500)) },
                    enabled = offsetMs > -500,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.Remove,
                        contentDescription = "Audio -50ms",
                        tint = if (offsetMs > -500) IconTint.CORAL.color else LocalContentColor.current,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (offsetMs != 0) {
                    KanimeTextButton(onClick = { onOffsetChange(0) }) {
                        Text(stringResource(R.string.player_audio_sync_reset), style = MaterialTheme.typography.labelMedium)
                    }
                }
                KanimeTonalIconButton(
                    onClick = { onOffsetChange((offsetMs + 50).coerceAtMost(500)) },
                    enabled = offsetMs < 500,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Audio +50ms",
                        tint = if (offsetMs < 500) IconTint.GREEN.color else LocalContentColor.current,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
