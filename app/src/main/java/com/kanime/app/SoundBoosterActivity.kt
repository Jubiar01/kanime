package com.kanime.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.player.SoundBoostSlider
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.player.SoundBoostLevel
import com.kanime.app.ui.player.label
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBackdrop
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences

class SoundBoosterActivity : ComponentActivity() {
    companion object {
        internal fun open(context: Context) {
            context.startActivity(Intent(context, SoundBoosterActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ThemePreferences.init(applicationContext)
        CatalogConfig.init(applicationContext)
        setContent {
            val mode by ThemePreferences.themeModeFlow.collectAsStateWithLifecycle()
            val dynamicColor by ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            KAnimeTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                val level by CatalogConfig.soundBoostLevelFlow.collectAsStateWithLifecycle()
                SoundBoosterScreen(level, CatalogConfig::setSoundBoostLevel, ::finish)
            }
        }
    }
}

@Composable
private fun SoundBoosterScreen(
    level: SoundBoostLevel,
    onChange: (SoundBoostLevel) -> Unit,
    onClose: () -> Unit
) {
    val title = stringResource(R.string.player_sound_booster)
    val valueLabel = level.label()
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize().glassBackdrop(),
        color = if (LocalGlassTheme.current) Color.Transparent else colors.background,
        contentColor = colors.onBackground
    ) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KanimeIconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.onBackground)
                }
                KanimeCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = colors.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.VolumeUp, null, Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        valueLabel,
                                        style = MaterialTheme.typography.displaySmall,
                                        color = colors.onPrimaryContainer
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    repeat(SoundBoostLevel.MAX_DB) { index ->
                                        val bar = colors.onPrimaryContainer
                                        Spacer(
                                            Modifier.weight(1f).height((8 + index * 2).dp)
                                                .background(
                                                    if (index < level.decibels) bar else bar.copy(alpha = 0.18f),
                                                    RoundedCornerShape(3.dp)
                                                )
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        SoundBoostSlider(level, onChange, Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                stringResource(R.string.player_boost_off),
                                color = colors.onSurface,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                stringResource(R.string.player_boost_decibels, SoundBoostLevel.MAX_DB),
                                color = colors.onSurface,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(R.string.player_boost_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        KanimeTextButton(
                            onClick = { onChange(SoundBoostLevel.OFF) },
                            enabled = level != SoundBoostLevel.OFF
                        ) {
                            Text(
                                stringResource(R.string.player_boost_reset),
                                color = if (level == SoundBoostLevel.OFF) colors.onSurfaceVariant else colors.primary
                            )
                        }
                    }
                }
                KanimeFilledButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_done), color = colors.onPrimary)
                }
            }
        }
    }
}
