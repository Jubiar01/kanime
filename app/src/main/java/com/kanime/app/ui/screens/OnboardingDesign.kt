package com.kanime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.ui.components.KanimeBrandIcon
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeChoiceGroup
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.theme.*

@Composable
internal fun SetupPage(
    title: String,
    description: String,
    icon: ImageVector?,
    wide: Boolean,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val space = KanimeSpacing
    @Composable fun Header() {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space.sm)) {
            Box(Modifier.size(136.dp, 96.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(76.dp).rotate(-14f).background(
                    colors.tertiary.copy(alpha = .18f), MaterialTheme.shapes.large))
                if (icon == null) KanimeBrandIcon(Modifier.size(72.dp))
                else Box(Modifier.size(72.dp).background(
                    Brush.linearGradient(listOf(colors.primaryContainer, colors.primaryContainer.copy(alpha = .84f))),
                    MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(34.dp), tint = colors.onPrimaryContainer)
                }
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.TopEnd).size(22.dp), tint = colors.primary)
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.BottomStart).size(14.dp), tint = colors.tertiary)
            }
            Text(title, Modifier.fillMaxWidth().semantics { heading() }, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(description, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
    if (wide) {
        Row(Modifier.widthIn(max = 944.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(space.xxl), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(.85f).verticalScroll(rememberScrollState()).padding(vertical = space.md)) { Header() }
            Column(Modifier.weight(1.35f).verticalScroll(rememberScrollState()).padding(vertical = space.md),
                verticalArrangement = Arrangement.spacedBy(space.md)) { content() }
        }
    } else {
        Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(vertical = space.lg), verticalArrangement = Arrangement.spacedBy(space.lg)) {
            Header()
            content()
        }
    }
}

@Composable
internal fun SetupBadgeIcon(image: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Icon(image, null, Modifier.size(40.dp).background(colors.primaryContainer, MaterialTheme.shapes.small)
        .padding(9.dp), tint = colors.onPrimaryContainer)
}

@Composable
private fun styleName(style: ThemeStyle) = stringResource(when (style) {
    ThemeStyle.CLASSIC -> R.string.settings_classic_style
    ThemeStyle.LIQUID_GLASS -> R.string.settings_liquid_glass
    ThemeStyle.FROSTED_GLASS -> R.string.settings_frosted_glass
    ThemeStyle.CHRISTMAS -> R.string.settings_christmas
})

@Composable
private fun modeName(mode: ThemeMode) = stringResource(when (mode) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
})

@Composable
internal fun SetupOverview(
    connected: Boolean,
    themeStyle: ThemeStyle,
    themeMode: ThemeMode,
    folder: String?,
    installed: Int,
    total: Int,
    appearance: () -> Unit,
    permissions: () -> Unit,
    plugins: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    @Composable fun Option(icon: ImageVector, label: String, value: String, click: () -> Unit) {
        KanimeCard(Modifier.fillMaxWidth(), onClick = click) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SetupBadgeIcon(icon)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (connected) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp), tint = colors.primary)
                Text(stringResource(R.string.onboarding_connected), color = colors.primary,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
        Option(Icons.Rounded.Palette, stringResource(R.string.onboarding_appearance_title),
            "${styleName(themeStyle)} · ${modeName(themeMode)}", appearance)
        Option(Icons.Rounded.FolderOpen, stringResource(R.string.onboarding_permissions_title),
            folder ?: stringResource(R.string.onboarding_perm_folder_choose), permissions)
        Option(Icons.Rounded.Extension, stringResource(R.string.onboarding_plugin_title),
            stringResource(R.string.onboarding_source_count, installed, total), plugins)
    }
}

@Composable
internal fun SetupAppearance(
    mode: ThemeMode, style: ThemeStyle, dynamic: Boolean, supportsDynamic: Boolean,
    onMode: (ThemeMode) -> Unit, onStyle: (ThemeStyle) -> Unit, onDynamic: (Boolean) -> Unit
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        KanimeCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth < 250.dp * LocalDensity.current.fontScale || style == ThemeStyle.CLASSIC) {
                        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { option ->
                                KanimeFilterChip(modeName(option), option == mode, { onMode(option) })
                            }
                        }
                    } else {
                        KanimeChoiceGroup(ThemeMode.entries, mode, onMode, Modifier.fillMaxWidth(),
                            equalWidths = true) { modeName(it) }
                    }
                }
                if (supportsDynamic && style == ThemeStyle.CLASSIC) {
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_dynamic_color), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.settings_dynamic_color_desc),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Switch(dynamic, onDynamic)
                    }
                }
            }
        }
        Text(stringResource(R.string.settings_theme_style), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ThemeStyle.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { option ->
                        val checked = option == style
                        val palette = kanimeColorScheme(option, dark, dynamic)
                        KanimeCard(Modifier.weight(1f).semantics { selected = checked },
                            onClick = { onStyle(option) }, role = Role.RadioButton,
                            containerColor = if (checked) colors.primaryContainer else colors.surfaceContainerLow) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Miniature player built from the same palette used by KAnimeTheme.
                                Row(Modifier.fillMaxWidth().height(58.dp).clip(MaterialTheme.shapes.small)
                                    .background(Brush.linearGradient(listOf(palette.background, palette.secondaryContainer)))
                                    .padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(30.dp)
                                        .background(palette.primary, CircleShape).padding(5.dp), tint = palette.onPrimary)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.fillMaxWidth(.9f).height(5.dp).background(palette.onSurface, CircleShape))
                                        Box(Modifier.fillMaxWidth(.56f).height(4.dp).background(palette.tertiary, CircleShape))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(styleName(option), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                    if (checked) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp),
                                        tint = colors.onPrimaryContainer)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
