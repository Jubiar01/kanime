package com.kanime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kanime.app.BuildConfig
import com.kanime.app.R
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.theme.KanimeWindowHeightSizeClass
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.liquidSelection
import com.kanime.app.ui.viewmodel.LibraryTab

internal enum class LibraryFilter(val label: String, val tab: LibraryTab? = null) {
    ALL("All"),
    AIRING("Airing", LibraryTab.SAVED),
    COMPLETED("Completed", LibraryTab.SAVED),
    UPCOMING("Upcoming", LibraryTab.SAVED),
    IN_PROGRESS("In progress", LibraryTab.HISTORY),
    WATCHED("Watched", LibraryTab.HISTORY),
    DOWNLOADED("Downloaded", LibraryTab.DOWNLOADS),
    ACTIVE("Active", LibraryTab.DOWNLOADS),
    FAILED("Failed", LibraryTab.DOWNLOADS)
}

@Composable
internal fun LibraryHeader(
    showTitle: Boolean,
    search: String,
    onSearch: (String) -> Unit,
    filter: LibraryFilter,
    onFilter: (LibraryFilter) -> Unit,
    activeTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    onWrapped: () -> Unit,
    onToggleTheme: (() -> Unit)?,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val compactHeight = LocalWindowSizeClass.current.heightSizeClass == KanimeWindowHeightSizeClass.Compact
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val inlineSearch = compactHeight && maxWidth >= 530.dp && fontScale <= 1.15f
        val compactActions = maxWidth < 330.dp || fontScale > 1.22f
        val stackedTabs = maxWidth < 325.dp || fontScale > 1.12f
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showTitle) {
                    Text(
                        stringResource(R.string.library_title),
                        (if (inlineSearch) Modifier else Modifier.weight(1f)).semantics { heading() },
                        style = if (compactActions || inlineSearch) MaterialTheme.typography.headlineSmall
                            else MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                } else if (!inlineSearch) Spacer(Modifier.weight(1f))
                if (inlineSearch) {
                    LibrarySearch(search, onSearch, activeTab, filter, onFilter, Modifier.weight(1f))
                }
                LocalLists.current?.let { lists ->
                    val account by lists.account.collectAsState()
                    KanimeIconButton(onClick = {
                        lists.open(if (account.viewer > 0) ListPage.Library else ListPage.Settings)
                    }) {
                        if (account.avatar.isNotEmpty()) {
                            coil3.compose.AsyncImage(account.avatar, "My AniList", Modifier.size(32.dp).clip(CircleShape))
                        } else Text(stringResource(R.string.ui_al), style = MaterialTheme.typography.labelLarge)
                    }
                }
                if (onClear != null) {
                    KanimeIconButton(onClick = onClear) {
                        Icon(Icons.Default.DeleteSweep, stringResource(R.string.action_clear), tint = colors.error)
                    }
                }
                if (onToggleTheme != null) {
                    KanimeIconButton(onClick = onToggleTheme) {
                        Icon(
                            if (colors.background.luminance() < 0.5f) Icons.Default.LightMode else Icons.Default.DarkMode,
                            stringResource(R.string.action_toggle_theme), Modifier.size(20.dp), tint = colors.onSurfaceVariant
                        )
                    }
                }
                if (BuildConfig.WRAPPED) {
                    KanimeCard(onClick = {
                        focus.clearFocus()
                        onWrapped()
                    }, shape = CircleShape) {
                        Row(
                            Modifier.heightIn(min = 44.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.BarChart, if (compactActions) "Wrapped" else null, Modifier.size(21.dp),
                                tint = if (LocalGlassTheme.current) colors.tertiary else colors.primary)
                            if (!compactActions) Text(stringResource(R.string.ui_wrapped), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            if (!inlineSearch) LibrarySearch(search, onSearch, activeTab, filter, onFilter, Modifier.fillMaxWidth())
            LibraryTabs(activeTab, onSelectTab, stackedTabs)
        }
    }
}

@Composable
private fun LibrarySearch(
    search: String,
    onSearch: (String) -> Unit,
    activeTab: LibraryTab,
    filter: LibraryFilter,
    onFilter: (LibraryFilter) -> Unit,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var expanded by remember(activeTab) { mutableStateOf(false) }
    KanimeCard(modifier, shape = CircleShape) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Search, null, Modifier.size(21.dp), tint = colors.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = search,
                onValueChange = onSearch,
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                decorationBox = { field ->
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        if (search.isEmpty()) {
                            val hint = if (filter == LibraryFilter.ALL) "Search titles" else "Search · ${filter.label}"
                            Text(hint, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        field()
                    }
                }
            )
            if (search.isNotEmpty()) {
                KanimeIconButton(onClick = { onSearch("") }) {
                    Icon(Icons.Default.Close, "Clear search", Modifier.size(18.dp))
                }
            }
            Box {
                KanimeIconButton(onClick = {
                    focus.clearFocus()
                    expanded = true
                }) {
                    Icon(
                        Icons.Outlined.Tune, "Filter library", Modifier.size(22.dp),
                        tint = if (filter == LibraryFilter.ALL) colors.onSurfaceVariant else colors.primary
                    )
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    LibraryFilter.entries.forEach { option ->
                        if (option.tab == null || option.tab == activeTab) {
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = if (option == filter) {
                                    { Icon(Icons.Default.Check, "Selected", tint = colors.primary) }
                                } else null,
                                onClick = {
                                    expanded = false
                                    onFilter(option)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTabs(active: LibraryTab, onSelect: (LibraryTab) -> Unit, stacked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val liquid = LocalLiquidGlass.current
    val focus = LocalFocusManager.current
    val gap = 2.dp
    KanimeCard(Modifier.fillMaxWidth(), shape = CircleShape) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().padding(3.dp)
                .drawBehind {
                    if (!liquid || active == LibraryTab.HISTORY) return@drawBehind
                    // Only the two tabs outside the selected capsule need a separator.
                    val firstSelected = (active == LibraryTab.SAVED) == (layoutDirection == LayoutDirection.Ltr)
                    val x = size.width * (if (firstSelected) 2f else 1f) / 3f
                    drawLine(
                        colors.onSurface.copy(alpha = 0.22f),
                        Offset(x, size.height * 0.2f), Offset(x, size.height * 0.8f),
                        strokeWidth = 0.5.dp.toPx()
                    )
                }
                .liquidSelection(active.ordinal, LibraryTab.entries.size, gap),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            LibraryTab.entries.forEach { tab ->
                val selected = active == tab
                val ink = when {
                    !selected -> colors.onSurfaceVariant
                    liquid -> colors.onSurface
                    else -> colors.onPrimaryContainer
                }
                val (icon, title) = when (tab) {
                    LibraryTab.SAVED -> Icons.Outlined.BookmarkBorder to R.string.library_saved
                    LibraryTab.HISTORY -> Icons.Outlined.History to R.string.library_history
                    LibraryTab.DOWNLOADS -> Icons.Outlined.Download to R.string.library_downloads
                }
                val item = Modifier.weight(1f).clip(CircleShape)
                    .background(if (selected && !liquid) colors.primaryContainer else Color.Transparent)
                    .selectable(selected, role = Role.Tab) {
                        focus.clearFocus()
                        onSelect(tab)
                    }
                    .heightIn(min = if (stacked) 54.dp else 44.dp)
                val content: @Composable () -> Unit = {
                    Icon(icon, null, Modifier.size(18.dp), tint = ink)
                    Text(
                        stringResource(title), style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (stacked) {
                    Column(item, horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) { content() }
                } else {
                    Row(item, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) { content() }
                }
            }
        }
    }
}
