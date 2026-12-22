package com.kanime.app.ui.screens

import com.kanime.app.data.plugin.PluginManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.ui.theme.liquidControlBackground
import com.kanime.app.ui.theme.liquidPanelGlass
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.GlassTone
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.glassTint

private val detailLabels = intArrayOf(
    R.string.detail_tab_episodes, R.string.detail_tab_manga, R.string.detail_tab_details, R.string.detail_tab_more_info
)

@Composable
internal fun DetailTabBar(selectedTab: Int, onSelectTab: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = PillShape,
        color = colors.surfaceContainerHigh.glassTint(floating = true),
        border = if (LocalGlassTheme.current) glassBorder() else null
    ) {
        // Use the pane width, not the screen width, on foldables and in landscape.
        BoxWithConstraints(Modifier.padding(4.dp)) {
            val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val scroll = maxWidth < 320.dp * scale
            val showIcons = maxWidth >= 440.dp * scale
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup()
                    .then(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                detailLabels.forEachIndexed { index, label ->
                    val selected = selectedTab == index
                    val liquid = LocalLiquidGlass.current
                    val ink = when {
                        selected && liquid -> colors.onSurface
                        selected -> colors.onPrimary
                        else -> colors.onSurfaceVariant
                    }
                    Row(
                        modifier = Modifier
                            .then(if (scroll) Modifier else Modifier.weight(1f))
                            .heightIn(min = KanimeSpacing.minTouchTarget)
                            .clip(PillShape)
                            .then(
                                if (liquid && selected) Modifier.liquidPanelGlass(PillShape, GlassTone.Strong)
                                else Modifier.background(if (selected && !liquid) colors.primary else Color.Transparent)
                            )
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelectTab(index) })
                            .padding(horizontal = if (scroll) 16.dp else 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                    ) {
                        if (showIcons) {
                            val icon = when (index) {
                                0 -> Icons.AutoMirrored.Rounded.FormatListBulleted
                                1 -> Icons.Rounded.MenuBook
                                2 -> Icons.Rounded.Info
                                else -> Icons.Rounded.MoreHoriz
                            }
                            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = ink,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailSourceSelectorBar(
    activeSourceShortName: String,
    sourceAvailability: SourceAvailabilityState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    manga: Boolean = false,
    statusLabel: String? = null,
    packageName: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val sources by PluginManager.sources.collectAsStateWithLifecycle()
    val activeId by PluginManager.activeSourceId.collectAsStateWithLifecycle()
    val iconPackage = packageName ?: sources.firstOrNull { it.id == activeId }?.packageName.orEmpty()
    val available = sourceAvailability as? SourceAvailabilityState.Available
    val largeText = LocalDensity.current.fontScale > 1.3f
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer.glassTint(floating = true),
        border = if (LocalGlassTheme.current) glassBorder()
            else BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!largeText) {
                SourceIcon(iconPackage, Modifier.size(44.dp)) {
                    Box(
                        modifier = Modifier.size(40.dp).liquidControlBackground(CircleShape, GlassTone.Normal, colors.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (available == null && statusLabel == null) Icons.Rounded.HourglassEmpty
                            else if (manga) Icons.Rounded.MenuBook else Icons.Rounded.Extension,
                            contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    activeSourceShortName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.detail_plugin_label),
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant
                    )
                    val status = statusLabel ?: if (available != null) {
                        pluralStringResource(R.plurals.detail_available_episodes, available.episodeCount, available.episodeCount)
                    } else stringResource(R.string.detail_source_checking)
                    Text(
                        " · $status", style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.liquidControlBackground(PillShape, GlassTone.Strong, colors.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.detail_switch_plugin),
                    style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer
                )
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = colors.onPrimaryContainer)
            }
        }
    }
}

private val AnimeSourcePlugin.ready: Boolean get() = isInstalled && isEnabled

@Composable
internal fun SourcePickerSheetBody(
    availablePlugins: List<AnimeSourcePlugin>,
    activeSourceId: String,
    sourceAvailability: SourceAvailabilityState,
    onSelectPlugin: (AnimeSourcePlugin) -> Unit,
    onDismiss: () -> Unit,
    onManagePlugins: () -> Unit,
    onAuto: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var readyOnly by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf<Boolean?>(null) }
    val openExtensions = LocalOpenExtensions.current
    val unavailable = sourceAvailability as? SourceAvailabilityState.Unavailable
    val verified = remember(unavailable) {
        unavailable?.verifiedAlternatives?.mapTo(mutableSetOf()) { it.id }.orEmpty()
    }
    val ordered = remember(availablePlugins, activeSourceId, verified) {
        availablePlugins.sortedBy {
            when {
                !it.ready -> if (it.isInstalled) 3 else 4
                it.id == activeSourceId -> 0
                it.id in verified -> 1
                else -> 2
            }
        }
    }
    val readyCount = remember(ordered) { ordered.count { it.ready } }
    val visible = remember(ordered, readyOnly, query, kind) {
        ordered.filter { (!readyOnly || it.ready) && (kind == null || it.isExtension == kind) }
            .mapNotNull { plugin -> plugin.searchRank(query)?.let { plugin to it } }
            .sortedBy { it.second }
            .map { it.first }
    }
    val extensionCount = remember(ordered) { ordered.count { it.isExtension } }
    val mixed = extensionCount in 1 until ordered.size
    val searchHint = stringResource(R.string.detail_source_search_hint)
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.82f).dp)
            .padding(horizontal = KanimeSpacing.lg)
    ) {
        KanimeBottomSheetHeader(
            title = stringResource(if (onAuto == null) R.string.detail_source_sheet_title else R.string.manga_source_title),
            icon = if (onAuto == null) Icons.Rounded.Extension else Icons.Rounded.MenuBook,
            onCloseClick = onDismiss,
            trailingAction = {
                IconButton(onClick = onManagePlugins) {
                    Icon(Icons.Rounded.Settings, stringResource(R.string.detail_manage_plugins))
                }
            }
        )
        if (ordered.isNotEmpty()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    .semantics { contentDescription = searchHint },
                shape = PillShape,
                singleLine = true,
                placeholder = { Text(searchHint, maxLines = 1) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_clear))
                        }
                    }
                }
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp)
        ) {
            if (ordered.isNotEmpty()) {
                item(key = "filters", contentType = "filters") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KanimeFilterChip(
                            label = stringResource(R.string.detail_all_plugins, ordered.size),
                            selected = !readyOnly,
                            onClick = { readyOnly = false }
                        )
                        KanimeFilterChip(
                            label = stringResource(R.string.detail_ready_plugins, readyCount),
                            selected = readyOnly,
                            onClick = { readyOnly = true }
                        )
                        if (mixed) {
                            KanimeFilterChip(
                                label = "Plugins only",
                                selected = kind == false,
                                onClick = { kind = if (kind == false) null else false }
                            )
                            KanimeFilterChip(
                                label = "Extensions only",
                                selected = kind == true,
                                onClick = { kind = if (kind == true) null else true }
                            )
                        }
                    }
                }
            }
            if (onAuto != null && query.isBlank()) {
                item(key = "auto") {
                    SourceOptionRow(
                        name = stringResource(R.string.manga_source_auto),
                        subtitle = stringResource(R.string.manga_source_auto_hint),
                        selected = activeSourceId.isEmpty(), enabled = true, verified = false,
                        onSelect = onAuto
                    )
                }
            }
            if (visible.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(when {
                                ordered.isEmpty() && onAuto != null -> R.string.manga_install
                                ordered.isEmpty() -> R.string.detail_no_video_plugins
                                query.isNotBlank() -> R.string.detail_no_plugin_matches
                                else -> R.string.detail_no_ready_plugins
                            }),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium
                        )
                        androidx.compose.material3.TextButton(onClick = {
                            if (query.isNotBlank()) query = "" else onManagePlugins()
                        }) {
                            Text(stringResource(if (query.isNotBlank()) R.string.action_clear else R.string.detail_manage_plugins))
                        }
                    }
                }
            }
            listOf(false, true).forEach { extension ->
                val group = visible.filter { it.isExtension == extension }
                if (group.isNotEmpty() && extensionCount > 0) {
                    item(key = "header_$extension", contentType = "header") {
                        SourceGroupHeader(
                            extension, group.size,
                            if (extension && openExtensions != null) {
                                { onDismiss(); openExtensions(onAuto != null) }
                            } else null
                        )
                    }
                }
                items(group, key = { "plugin_${it.id}" }, contentType = { if (extension) "extension" else "plugin" }) { plugin ->
                    val selected = plugin.ready && activeSourceId == plugin.id
                    val select = { if (selected) onDismiss() else onSelectPlugin(plugin) }
                    if (extension) {
                        ExtensionOptionRow(
                            plugin, selected,
                            when {
                                selected && unavailable != null -> stringResource(R.string.detail_not_available)
                                selected -> stringResource(R.string.plugins_active)
                                plugin.id in verified -> stringResource(R.string.detail_verified_plugin)
                                else -> null
                            },
                            select
                        )
                    } else {
                        PluginOption(plugin, selected, plugin.id in verified, selected && unavailable != null, select)
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginOption(
    plugin: AnimeSourcePlugin,
    selected: Boolean,
    verified: Boolean,
    unavailable: Boolean,
    onSelect: () -> Unit
) {
    val status = when {
        !plugin.isInstalled -> R.string.plugins_not_installed
        !plugin.isEnabled -> R.string.plugins_disabled
        unavailable -> R.string.detail_not_available
        selected -> R.string.plugins_active
        verified -> R.string.detail_verified_plugin
        else -> R.string.plugins_ready
    }
    val version = plugin.installedVersion ?: plugin.version
    val subtitle = stringResource(status) + if (plugin.isInstalled && version.isNotBlank()) " · v$version" else ""
    SourceOptionRow(plugin.name.removeSuffix(" Extractor").trim(), subtitle, selected, plugin.ready, verified, onSelect, plugin.packageName)
}

@Composable
internal fun SourceOptionRow(
    name: String, subtitle: String, selected: Boolean, enabled: Boolean, verified: Boolean, onSelect: () -> Unit,
    packageName: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val ink = when {
        selected -> colors.onPrimaryContainer
        !enabled -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SourceIcon(packageName.orEmpty(), Modifier.size(44.dp)) {
            Icon(
                if (selected || verified) Icons.Rounded.CheckCircle else Icons.Rounded.Extension,
                contentDescription = null,
                tint = if (selected || verified) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                name, color = ink,
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        RadioButton(selected = selected, enabled = enabled, onClick = null)
    }
}
