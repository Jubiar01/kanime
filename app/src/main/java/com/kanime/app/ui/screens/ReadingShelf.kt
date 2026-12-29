package com.kanime.app.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.manga.*
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.SectionHeader
import com.kanime.app.ui.theme.KanimeSpacing
import kotlinx.coroutines.launch
import java.io.IOException

internal data class ReadingShelf(
    val entries: List<ReadingEntry>, val resume: (ReadingEntry) -> Unit, val history: () -> Unit,
    val readerOpen: Boolean = false,
    val saved: List<SavedContinuation> = emptyList(),
    val openSaved: (SavedContinuation) -> Unit = {},
    val removeSaved: (String) -> Unit = {}
)

internal data class ReadingRequest(val entry: ReadingEntry, val resume: Boolean) {
    val chapter = if (resume) entry.continueWith else entry.chapter
    val page = if (resume) entry.continuePage else entry.page
}

@Composable
internal fun rememberReadingShelf(active: Boolean, manage: () -> Unit): ReadingShelf? =
    rememberReadingShelf(active, openSaved = null, manage = manage)

@Composable
internal fun rememberReadingShelf(
    active: Boolean,
    openSaved: ((SavedContinuation) -> Unit)?,
    manage: () -> Unit
): ReadingShelf? {
    val context = LocalContext.current
    val store = remember(context) { ContinuationStore(context) }
    val changes by ContinuationStore.revision.collectAsStateWithLifecycle()
    val saved = remember(changes, active, openSaved != null) {
        if (com.kanime.app.BuildConfig.MANGA_CONTINUATIONS && openSaved != null) store.saved() else emptyList()
    }
    var recent by remember { mutableStateOf<List<ReadingEntry>>(emptyList()) }
    var showHistory by remember { mutableStateOf(false) }
    var request by remember { mutableStateOf<ReadingRequest?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    val open = request
    LaunchedEffect(active, revision, open) {
        if (active && open == null) recent = ReadingHistory.entries(context, recent = true, limit = 15)
    }
    if (showHistory) {
        HistorySheet(revision, dismiss = { showHistory = false }, removed = { revision++ }) {
            showHistory = false
            request = ReadingRequest(it, resume = false)
        }
    }
    if (open != null) {
        key(open) {
            ResumeReader(open, dismiss = { request = null }, manage = { request = null; manage() })
        }
    }
    return remember(recent, open != null, saved, openSaved) {
        if (recent.isEmpty() && saved.isEmpty()) null else ReadingShelf(recent, { request = ReadingRequest(it, true) },
            { showHistory = true }, open != null, saved, openSaved ?: { _ -> Unit }, store::remove)
    }
}

@Composable
internal fun ContinueReadingSection(shelf: ReadingShelf, horizontalPad: Dp) {
    Column {
        if (shelf.saved.isNotEmpty()) {
            Text(stringResource(R.string.ui_saved_continuations), Modifier.padding(horizontal = horizontalPad, vertical = 12.dp),
                style = MaterialTheme.typography.titleLarge)
            LazyRow(contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shelf.saved, key = { it.anime.id }) { saved ->
                    Card(Modifier.width(276.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(saved.anime.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                            if (saved.changed) Text(stringResource(R.string.ui_recommendation_changed), color = MaterialTheme.colorScheme.primary)
                            Text(saved.target?.label ?: "Recommendation unavailable")
                            saved.target?.takeIf { it.earlier.isNotEmpty() }?.let { mapping ->
                                TextButton({
                                    shelf.openSaved(saved.copy(target = mapping.copy(chapter = mapping.earlier)))
                                }) { Text("Start at Chapter ${mapping.earlier} for skipped material") }
                            }
                            Row {
                                TextButton({ shelf.openSaved(saved) }) {
                                    Text(if (saved.target == null) "Details" else "Read Manga")
                                }
                                TextButton({ shelf.removeSaved(saved.anime.id) }) { Text(stringResource(R.string.explore_remove_recent)) }
                            }
                        }
                    }
                }
            }
        }
        if (shelf.entries.isEmpty()) return@Column
        SectionHeader(
            title = stringResource(R.string.manga_continue), actionLabel = stringResource(R.string.manga_reading_history),
            onActionClick = shelf.history,
            modifier = Modifier.padding(horizontal = (horizontalPad - KanimeSpacing.lg).coerceAtLeast(0.dp))
        )
        LazyRow(contentPadding = PaddingValues(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
            items(shelf.entries, key = { it.series.key }) { entry ->
                KanimeCard(Modifier.width(260.dp), onClick = { shelf.resume(entry) }) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        HistoryCover(entry.series.manga, 76.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(entry.series.manga.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall)
                            Text(entry.continueWith.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall)
                            val status = when {
                                !entry.finished -> "Page ${entry.page + 1} of ${entry.pages}"
                                entry.next != null -> "Next chapter"
                                else -> "Read again"
                            }
                            Text("$status · ${entry.continueWith.language.uppercase()}",
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            if (!entry.finished) {
                                LinearProgressIndicator(progress = { (entry.page + 1f) / entry.pages },
                                    modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCover(manga: Manga, width: Dp) {
    val ref = manga.id.takeIf { it.startsWith("/manga/") }?.let { "https://mangapill.com$it" }
    val bounds = Modifier.width(width).aspectRatio(0.7f).clip(MaterialTheme.shapes.small)
    if (manga.cover.isBlank()) Icon(Icons.Rounded.MenuBook, null, bounds)
    else AsyncImage(mangaImageModel(manga.cover, ref), contentDescription = null,
        modifier = bounds, contentScale = ContentScale.Crop)
}

@Composable
private fun HistorySheet(revision: Int, dismiss: () -> Unit, removed: () -> Unit, open: (ReadingEntry) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var limit by remember { mutableIntStateOf(50) }
    var history by remember { mutableStateOf<List<ReadingEntry>?>(null) }
    LaunchedEffect(revision, limit) { history = ReadingHistory.entries(context, false, limit + 1) }
    KanimeBottomSheet(visible = true, onDismiss = dismiss) {
        KanimeBottomSheetHeader(title = stringResource(R.string.manga_reading_history),
            icon = Icons.Rounded.MenuBook, onCloseClick = dismiss, modifier = Modifier.padding(horizontal = 16.dp))
        val rows = history
        if (rows == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            if (rows.isEmpty()) item { Text(stringResource(R.string.ui_no_reading_history_yet), Modifier.padding(20.dp)) }
            items(rows.take(limit), key = { it.id }) { entry ->
                ListItem(
                    modifier = Modifier.clickable { open(entry) },
                    leadingContent = { HistoryCover(entry.series.manga, 46.dp) },
                    headlineContent = { Text(entry.series.manga.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Column {
                            Text("${entry.chapter.label} · ${entry.page + 1}/${entry.pages}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOf(entry.chapter.sourceLabel(entry.series.primary), entry.chapter.language.uppercase(),
                                DateUtils.getRelativeTimeSpanString(entry.updated).toString()).joinToString(" · "))
                        }
                    },
                    trailingContent = {
                        IconButton(onClick = {
                            scope.launch { if (ReadingHistory.remove(context, entry.id)) removed() }
                        }) { Icon(Icons.Rounded.Close, "Remove ${entry.chapter.label} from reading history") }
                    }
                )
            }
            if (rows.size > limit) item {
                TextButton(onClick = { limit += 50 }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ui_show_more)) }
            }
        }
    }
}

@Composable
internal fun ResumeReader(request: ReadingRequest, dismiss: () -> Unit, manage: () -> Unit) {
    val context = LocalContext.current
    val installed by PluginManager.sources.collectAsStateWithLifecycle()
    val series = request.entry.series
    val store = remember { MangaStore(context) }
    val backupId = store.englishBackup
    val plugins = if (series.primary in keiLabels || request.chapter.sourceId in keiLabels ||
        (series.auto && series.primary == MANGA_DEX && backupId in keiLabels)) {
        val sources = rememberMangaSources(installed)
        if (sources.loading) {
            AlertDialog(onDismissRequest = dismiss, text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
                confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } })
            return
        }
        sources.choices
    } else installed
    val primary = plugins.firstOrNull { it.id == series.primary && it.isMangaPlugin && it.isEnabled && it.isInstalled }
    // Resume the recorded edition even when the default backup has since changed.
    val savedBackup = request.chapter.sourceId.takeIf { it != series.primary }
    val fallback = if (series.auto) plugins.englishFallback(series.primary, savedBackup ?: backupId) else null
    val bridges = remember(primary, fallback) {
        listOfNotNull(primary, fallback).associate { it.id to MangaBridge(context, it) }
    }
    if (request.chapter.sourceId !in bridges) {
        AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.ui_manga_source_unavailable)) },
            text = { Text("Enable ${request.chapter.sourceLabel(series.primary)} to resume this edition.") },
            confirmButton = { TextButton(onClick = manage) { Text(stringResource(R.string.detail_manage_plugins)) } },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_close)) } })
        return
    }

    var marks by remember { mutableStateOf(store.bookmarks(series.animeId)) }
    var mode by remember { mutableStateOf(store.readingMode) }
    var chapter by remember { mutableStateOf(request.chapter) }
    var page by remember { mutableIntStateOf(request.page) }
    // Open the saved release immediately. Fetch the rest of the catalog independently.
    var catalog by remember(bridges) {
        mutableStateOf(chapterCatalog(listOfNotNull(chapter, request.entry.next).filter { it.sourceId in bridges }))
    }
    LaunchedEffect(bridges) {
        val main = bridges[series.primary] ?: return@LaunchedEffect
        try {
            val fresh = MangaCatalogs.load(main, fallback?.let { bridges[it.id] }, series.manga, store.language).catalog
            if (fresh.slotOf(chapter) != null) catalog = fresh
        } catch (_: IOException) {
            // The saved chapter can still load when the chapter listing is unavailable.
        }
    }
    val target = remember(chapter, page, catalog) {
        ReaderTarget(chapter, catalog.readingOrder(chapter), page, catalog)
    }
    MangaReader(bridges, series, primary?.name ?: series.primary, target, mode, setMode = {
        mode = it
        store.readingMode = it
    }, marks = marks, toggleBookmark = {
        marks = marks.toggle(it)
        store.saveBookmarks(series.animeId, marks)
    }, onNavigate = { selected, position ->
        chapter = selected
        page = position
        store.setTranslation(series.primary, series.manga.id, store.language, chapter.language)
    }, onClose = dismiss)
}
