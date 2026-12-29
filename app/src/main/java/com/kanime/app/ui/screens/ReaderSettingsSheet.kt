package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kanime.app.data.manga.ColorModel
import com.kanime.app.data.manga.MangaColorizer
import com.kanime.app.data.manga.ReaderBackground
import com.kanime.app.data.manga.ReaderOptions
import com.kanime.app.data.manga.ReadingMode
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeChoiceGroup
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.glassTint

internal data class ColorSettings(
    val enabled: Boolean, val model: ColorModel,
    val downloading: ColorModel?, val percent: Int, val error: String?
)

// Colors, shapes and type all come from the theme the user picked.
@Composable
internal fun ReaderSettingsSheet(
    mode: ReadingMode, color: ColorSettings, dismiss: () -> Unit, selectMode: (ReadingMode) -> Unit,
    toggleColor: (Boolean) -> Unit, selectModel: (ColorModel) -> Unit, deleteModel: (ColorModel) -> Unit,
    options: ReaderOptions, changeOptions: (ReaderOptions) -> Unit,
    autoScroll: Boolean, setAutoScroll: (Boolean) -> Unit
) {
    KanimeBottomSheet(visible = true, onDismiss = dismiss) {
        KanimeBottomSheetHeader(
            title = "Reader settings", subtitle = "Changes apply right away", icon = Icons.Rounded.Tune,
            onCloseClick = dismiss, modifier = Modifier.padding(horizontal = 16.dp)
        )
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Section("Reading mode") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KanimeChoiceGroup(
                        options = ReadingMode.entries.toList(), selectedOption = mode, onSelect = selectMode,
                        modifier = Modifier.fillMaxWidth(), equalWidths = true,
                        icon = {
                            when (it) {
                                ReadingMode.SCROLL -> Icons.Rounded.SwapVert
                                ReadingMode.LEFT_TO_RIGHT -> Icons.Rounded.ArrowForward
                                ReadingMode.RIGHT_TO_LEFT -> Icons.Rounded.ArrowBack
                            }
                        }
                    ) {
                        when (it) {
                            ReadingMode.SCROLL -> "Scroll"
                            ReadingMode.LEFT_TO_RIGHT -> "LTR"
                            ReadingMode.RIGHT_TO_LEFT -> "RTL"
                        }
                    }
                    Text(mode.label, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (mode == ReadingMode.SCROLL) {
                    ToggleRow(Icons.Rounded.SwipeVertical, IconTint.BLUE, "Auto-scroll",
                        "Starts when the menu is hidden", autoScroll, setAutoScroll)
                    if (autoScroll) {
                        val speed = options.scrollSpeed.toInt()
                        DetailSlider(
                            "Scroll speed", options.scrollSpeed, 20f..200f, readout = "$speed",
                            detail = when {
                                speed < 60 -> "Slow, for text-heavy pages"
                                speed < 120 -> "Comfortable reading pace"
                                else -> "Fast, for skimming"
                            },
                            low = "Slow", high = "Fast"
                        ) { changeOptions(options.copy(scrollSpeed = it)) }
                    }
                }
            }

            Section("Colorization") {
                ToggleRow(Icons.Rounded.Palette, IconTint.ROSE, "Colorize pages",
                    "AI color, processed on your phone", color.enabled, toggleColor)
                val context = LocalContext.current
                ColorModel.entries.forEach { model ->
                    val downloaded = MangaColorizer.isReady(context, model)
                    val chosen = model == color.model
                    HorizontalDivider()
                    SettingsRow(
                        icon = if (chosen) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                        iconTint = IconTint.INDIGO, title = model.label,
                        subtitle = "${model.detail}\n" + when {
                            color.downloading == model -> "Downloading… ${color.percent}%"
                            downloaded -> "Downloaded · ${model.sizeLabel}"
                            else -> "Tap to download · ${model.sizeLabel}"
                        },
                        modifier = Modifier.semantics { selected = chosen },
                        selected = chosen, role = Role.RadioButton, onClick = { selectModel(model) },
                        trailing = if (downloaded) {
                            {
                                IconButton(onClick = { deleteModel(model) }) {
                                    Icon(Icons.Rounded.Delete, "Delete ${model.label} model")
                                }
                            }
                        } else null
                    )
                    if (color.downloading == model) {
                        LinearProgressIndicator(
                            progress = { color.percent / 100f },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                color.error?.let {
                    Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }

            Section("Controls") {
                ToggleRow(Icons.Rounded.TouchApp, IconTint.TEAL, "Tap sides to turn",
                    "Tap the middle to show the menu", options.tapToTurn) {
                    changeOptions(options.copy(tapToTurn = it))
                }
                HorizontalDivider()
                ToggleRow(Icons.Rounded.VolumeUp, IconTint.AMBER, "Volume keys",
                    "Volume down goes forward", options.volumeKeys) {
                    changeOptions(options.copy(volumeKeys = it))
                }
            }

            Section("Display") {
                val percent = (options.brightness * 100).toInt()
                DetailSlider(
                    "Page brightness", options.brightness, 0.3f..1f, readout = "$percent%",
                    detail = when {
                        percent >= 100 -> "Original page"
                        percent >= 70 -> "Slightly dimmed"
                        percent >= 50 -> "Dimmed, for night reading"
                        else -> "Very dark"
                    },
                    low = "30%", high = "100%"
                ) { changeOptions(options.copy(brightness = it)) }
                Column(Modifier.padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ui_page_background), style = MaterialTheme.typography.titleSmall)
                    KanimeChoiceGroup(
                        options = ReaderBackground.entries.toList(), selectedOption = options.background,
                        onSelect = { changeOptions(options.copy(background = it)) },
                        modifier = Modifier.fillMaxWidth(), equalWidths = true
                    ) { it.label }
                }
                ToggleRow(Icons.Rounded.ScreenLockPortrait, IconTint.GREEN, "Keep screen on",
                    "While the reader is open", options.keepScreenOn) {
                    changeOptions(options.copy(keepScreenOn = it))
                }
                HorizontalDivider()
                ToggleRow(Icons.Rounded.Bolt, IconTint.CORAL, "Preload pages",
                    "Gets the next page ready early", options.preload) {
                    changeOptions(options.copy(preload = it))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(start = 4.dp, top = 8.dp),
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow.glassTint(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (LocalGlassTheme.current) glassBorder() else null
    ) {
        Column(content = content)
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector, tint: IconTint, title: String, detail: String, checked: Boolean, change: (Boolean) -> Unit
) {
    SettingsRow(
        icon = icon, iconTint = tint, title = title, subtitle = detail,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = change),
        trailing = { Switch(checked = checked, onCheckedChange = null) }
    )
}
