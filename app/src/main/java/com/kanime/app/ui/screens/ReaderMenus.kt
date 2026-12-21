package com.kanime.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kanime.app.data.manga.*
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

@Composable
internal fun MangaSourceButton(
    plugins: List<AnimeSourcePlugin>, selection: SourceSelection, count: Int?, error: Boolean,
    onSelect: (String?) -> Unit, manage: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val sources = remember(plugins) { plugins.filter { it.isMangaPlugin } }
    val name = if (selection.pinned) selection.primary.name else "Auto · ${selection.primary.name}"
    val state = SourceAvailabilityState.Checking(name)
    DetailSourceSelectorBar(
        activeSourceShortName = name, sourceAvailability = state, onClick = { expanded = true },
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        manga = true,
        statusLabel = when {
            error -> stringResource(R.string.detail_not_available)
            count != null -> pluralStringResource(R.plurals.manga_available_chapters, count, count)
            else -> null
        }
    )
    KanimeBottomSheet(visible = expanded, onDismiss = { expanded = false }) {
        SourcePickerSheetBody(
            availablePlugins = sources,
            activeSourceId = if (selection.pinned) selection.primary.id else "",
            sourceAvailability = state,
            onSelectPlugin = { expanded = false; onSelect(it.id) },
            onDismiss = { expanded = false },
            onManagePlugins = { expanded = false; manage() },
            onAuto = { expanded = false; onSelect(null) }
        )
    }
}

@Composable
private fun SourceOption(name: String, detail: String, selected: Boolean, select: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = select)
        .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ReadingModeMenu(mode: ReadingMode, dismiss: () -> Unit, select: (ReadingMode) -> Unit) {
    KanimeBottomSheet(visible = true, onDismiss = dismiss) {
        LazyColumn(Modifier.fillMaxWidth().selectableGroup()) {
            item { Text("Reading mode", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge) }
            items(ReadingMode.entries.toList()) { option ->
                val help = when (option) {
                    ReadingMode.SCROLL -> "Scroll down through the chapter."
                    ReadingMode.LEFT_TO_RIGHT -> "Swipe left for the next page."
                    ReadingMode.RIGHT_TO_LEFT -> "Swipe right for the next page."
                }
                SourceOption(option.label, help, option == mode) { select(option) }
            }
        }
    }
}

@Composable
internal fun ReaderLibrary(
    catalog: ChapterCatalog, order: List<Chapter>, active: Chapter?, marks: List<PageBookmark>,
    onRemove: (PageBookmark) -> Unit, dismiss: () -> Unit, open: (Chapter, Int) -> Unit,
    readKeys: Set<String> = emptySet()
) {
    var savedOnly by remember { mutableStateOf(active == null) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(order, query) {
        val term = query.trim()
        if (term.isEmpty()) order else order.filter { it.label.contains(term, ignoreCase = true) }
            .sortedByDescending { it.number == term }
    }
    val start = remember(order, active) { if (active == null) 0 else order.indexOf(active).coerceAtLeast(0) }
    val chapters = rememberLazyListState(initialFirstVisibleItemIndex = start)
    if (!savedOnly) LaunchedEffect(query) { chapters.scrollToItem(if (query.isBlank()) start else 0) }

    KanimeBottomSheet(visible = true, onDismiss = dismiss) {
        KanimeBottomSheetHeader(
            title = if (active == null) "Bookmarks" else "Jump to chapter",
            icon = if (active == null) Icons.Rounded.Bookmark else Icons.Rounded.MenuBook,
            onCloseClick = dismiss, modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (active != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KanimeFilterChip("Chapters", selected = !savedOnly, onClick = { savedOnly = false })
                KanimeFilterChip("Bookmarks (${marks.size})", selected = savedOnly, onClick = { savedOnly = true })
            }
        }
        if (savedOnly) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                if (marks.isEmpty()) item {
                    Text("Tap the bookmark icon on a page to save it here.", Modifier.padding(20.dp))
                }
                items(marks) { mark ->
                    val edition = remember(catalog, mark) { mark.resolve(catalog) }
                    val source = when (mark.sourceId) {
                        MANGA_DEX -> "MangaDex"
                        MANGA_PILL -> "MangaPill"
                        else -> keiLabels[mark.sourceId]?.let { "$it · Keiyoushi" } ?: mark.sourceId
                    }
                    ListItem(
                        headlineContent = { Text("${mark.label} · p. ${mark.page + 1}") },
                        supportingContent = {
                            Text("$source · ${mangaLanguageName(mark.language)}" +
                                if (edition == null) " · Unavailable with this source" else "")
                        },
                        trailingContent = {
                            IconButton(onClick = { onRemove(mark) }) {
                                Icon(Icons.Rounded.Bookmark, "Remove bookmark for ${mark.label}, page ${mark.page + 1}")
                            }
                        },
                        modifier = Modifier.clickable(enabled = edition != null) {
                            if (edition != null) open(edition, mark.page)
                        }
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(80) }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Chapter number or title") }, shape = PillShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            )
            LazyColumn(state = chapters, modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                if (filtered.isEmpty()) item { Text("No matching chapters.", Modifier.padding(20.dp)) }
                items(filtered, key = { "${it.sourceId}:${it.id}" }) { item ->
                    ListItem(
                        headlineContent = { Text(item.label) },
                        supportingContent = {
                            val status = if (catalog.slotOf(item)?.key?.let { it in readKeys } == true) "Read" else "Unread"
                            Text(listOf(status, item.sourceLabel(item.sourceId), mangaLanguageName(item.language), item.group)
                                .filter { it.isNotBlank() }.joinToString(" · "))
                        },
                        trailingContent = {
                            if (item == active) Icon(Icons.Rounded.Check, "Current chapter", tint = MaterialTheme.colorScheme.primary)
                        },
                        modifier = Modifier.clickable { if (item == active) dismiss() else open(item, 0) }
                    )
                }
            }
        }
    }
}
