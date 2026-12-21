package com.kanime.app.ui.player

import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.kanime.app.ui.components.KanimeCardDefaults
import com.kanime.app.ui.theme.glassTint
import androidx.compose.ui.text.style.TextAlign
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeSlider
import kotlin.math.roundToInt
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalIconButton
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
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

internal data class SoundBoostLevel(val decibels: Int) {
    init {
        require(decibels in 0..MAX_DB)
    }

    companion object {
        const val MAX_DB = 20
        val OFF = SoundBoostLevel(0)
    }
}

@Composable
internal fun SoundBoostLevel.label(): String =
    if (this == SoundBoostLevel.OFF) stringResource(R.string.player_boost_off)
    else stringResource(R.string.player_boost_decibels, decibels)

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

// SessionAudioEffectHost owns release. Keep the latest gain for replacement audio sessions.
private class LiveSoundBoost(private var level: SoundBoostLevel) {
    private var enhancer: LoudnessEnhancer? = null

    fun attach(sessionId: Int): LoudnessEnhancer? =
        attachSoundBoost(sessionId, level).also { enhancer = it }

    fun update(next: SoundBoostLevel, onUnavailableChanged: (Boolean) -> Unit) {
        if (level == next) return
        level = next
        val active = enhancer ?: return
        try {
            active.setTargetGain(next.decibels * 100)
            onUnavailableChanged(false)
        } catch (error: RuntimeException) {
            Log.w("SoundBooster", "Could not update playback gain", error)
            onUnavailableChanged(true)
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
    if (level == SoundBoostLevel.OFF) return
    val boost = remember(player) { LiveSoundBoost(level) }
    SessionAudioEffectHost(
        player = player,
        enabled = true,
        effectKey = boost,
        onUnavailableChanged = onUnavailableChanged,
        createEffect = boost::attach
    )
    SideEffect { boost.update(level, onUnavailableChanged) }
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
internal fun SoundBoostSlider(
    level: SoundBoostLevel,
    onChange: (SoundBoostLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val title = stringResource(R.string.player_sound_booster)
    val valueLabel = level.label()
    KanimeSlider(
        value = level.decibels.toFloat(),
        valueRange = 0f..SoundBoostLevel.MAX_DB.toFloat(),
        steps = SoundBoostLevel.MAX_DB - 1,
        onValueChange = { onChange(SoundBoostLevel(it.roundToInt())) },
        modifier = modifier.semantics {
            contentDescription = title
            stateDescription = valueLabel
        }
    )
}

@Composable
private fun BoostValueBadge(level: SoundBoostLevel) {
    val colors = MaterialTheme.colorScheme
    val enabled = level != SoundBoostLevel.OFF
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (enabled) colors.primaryContainer else colors.surfaceContainerHighest
    ) {
        Text(
            level.label(),
            color = if (enabled) colors.onPrimaryContainer else colors.onSurface,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 66.dp).padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
internal fun SoundBoosterOverlay(
    level: SoundBoostLevel,
    unavailable: Boolean,
    onChange: (SoundBoostLevel) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = modifier.widthIn(max = 344.dp).fillMaxWidth().christmasCardFrame(shape),
        shape = shape,
        color = colors.surfaceContainerHigh.glassTint(floating = true),
        contentColor = colors.onSurface,
        border = KanimeCardDefaults.border(),
        shadowElevation = 6.dp
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.VolumeUp, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                SoundBoostSlider(level, onChange, Modifier.weight(1f).padding(horizontal = 10.dp))
                BoostValueBadge(level)
                KanimeIconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, stringResource(R.string.action_close), tint = colors.onSurface)
                }
            }
            if (unavailable) {
                Text(
                    text = stringResource(R.string.player_boost_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                )
            }
        }
    }
}

@Composable
internal fun SoundBoosterControls(
    selectedLevel: SoundBoostLevel,
    unavailable: Boolean,
    onOpen: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val shape = MaterialTheme.shapes.medium
        Surface(
            onClick = onOpen,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().christmasCardFrame(shape)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.VolumeUp, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(R.string.player_sound_booster),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium
                )
                BoostValueBadge(selectedLevel)
                Icon(Icons.Default.ChevronRight, null)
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
