package com.kanime.app.ui.screens

import androidx.compose.material.icons.filled.ErrorOutline
import com.kanime.app.ui.components.EmptyStateView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import com.kanime.app.data.manga.withoutSeason
import com.kanime.app.data.anilist.target
import com.kanime.app.data.anilist.Media

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.AniListApi
import com.kanime.app.data.manga.*
import com.kanime.app.data.model.Anime
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.theme.PillShape
import androidx.compose.material.icons.rounded.Search
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeTonalButton
import java.io.IOException

@Composable
internal fun mangaTabItems(
    anime: Anime, offline: Boolean, goOnline: () -> Unit, manage: () -> Unit, forceRefresh: Boolean,
    pause: () -> Unit
): LazyListScope.() -> Unit = mangaTabItems(
    anime, offline, goOnline, manage, forceRefresh, pending = null, consume = {}, pause = pause
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun mangaTabItems(
    anime: Anime, offline: Boolean, goOnline: () -> Unit, manage: () -> Unit, forceRefresh: Boolean,
    pending: Continuation?, consume: () -> Unit, standalone: Media? = null, nextChapter: Int? = null,
    pause: () -> Unit
): LazyListScope.() -> Unit {
    val installedPlugins by PluginManager.sources.collectAsStateWithLifecycle()
    val sources = rememberMangaSources(if (offline) emptyList() else installedPlugins)
    val plugins = sources.choices
    val context = LocalContext.current
    val store = remember(context) { MangaStore(context) }
    var pinnedId by remember(anime.id) { mutableStateOf(store.pinnedSource(anime.id)) }
    val backupId = store.englishBackup
    val waitingForSource = sources.loading && ((pinnedId ?: store.source)?.let { it in keiLabels } == true ||
        (pinnedId == null && backupId in keiLabels))
    val selection = if (waitingForSource) null else plugins.seriesSource(store.source, pinnedId, backupId)
    if (offline || selection == null) {
        val installed = installedPlugins.any { it.isMangaPlugin && it.isInstalled }
        return {
            item("manga_setup") {
                MangaPanel {
                    Icon(Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.primary)
                    if (sources.loading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        Text(when {
                            offline -> "Manga reading requires an internet connection."
                            sources.hasHost -> sources.error ?: "Install and enable a source in Manage extensions."
                            else -> "Read chapters here using a manga source."
                        })
                        KanimeFilledButton(onClick = if (offline) goOnline else manage) {
                            Text(when {
                                offline -> "Go online"
                                sources.hasHost -> "Manage manga plugins"
                                else -> stringResource(if (installed) R.string.manga_enable else R.string.manga_install)
                            })
                        }
                    }
                }
            }
        }
    }
    val source = selection.primary
    val fallback = selection.backup
    var marks by remember(anime.id) { mutableStateOf(store.bookmarks(anime.id)) }
    fun toggleBookmark(mark: PageBookmark) {
        marks = marks.toggle(mark)
        store.saveBookmarks(anime.id, marks)
    }
    return key(anime.id, source.id, selection.pinned, source.providerAuthority, source.installedVersion,
        store.language, fallback?.id, fallback?.providerAuthority, fallback?.installedVersion) {
        val bridge = remember { MangaBridge(context, source) }
        val englishBridge = remember(fallback) { fallback?.let { MangaBridge(context, it) } }
        val bridges = remember(bridge, englishBridge) {
            buildMap {
                put(source.id, bridge)
                if (englishBridge != null && fallback != null) put(fallback.id, englishBridge)
            }
        }
        val preferred = store.language
        val credit = when (source.id) {
            MANGA_DEX -> "MangaDex"
            MANGA_PILL -> "MangaPill"
            MANGA_FIRE -> "MangaFire"
            else -> source.name
        }
        var fallbackNotice by remember { mutableStateOf<String?>(null) }
        var language by remember { mutableStateOf(preferred) }
        var series by remember { mutableStateOf<Manga?>(null) }
        var candidates by remember { mutableStateOf<List<Manga>>(emptyList()) }
        var relations by remember { mutableStateOf<List<MangaRelation>>(emptyList()) }
        var finding by remember { mutableStateOf(true) }
        var manual by remember { mutableStateOf(store.match(source.id, anime.id) != null) }
        var attempted by rememberSaveable(pending?.chapter) { mutableStateOf(false) }
        var lookupError by remember { mutableStateOf<String?>(null) }
        var lookupToken by remember { mutableIntStateOf(0) }
        var picker by rememberSaveable { mutableStateOf(false) }
        var target by remember { mutableStateOf<ReaderTarget?>(null) }
        var showBookmarks by remember { mutableStateOf(false) }
        var mode by remember { mutableStateOf(store.readingMode) }
        var editionPicker by remember { mutableStateOf<ChapterSlot?>(null) }
        var progress by remember { mutableStateOf<ReadingProgress?>(null) }
        var catalog by remember { mutableStateOf<ChapterCatalog?>(null) }
        var batchProgress by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var retry by remember { mutableIntStateOf(0) }
        var search by remember { mutableStateOf("") }
        var descending by remember { mutableStateOf(false) }
        var onlySelected by remember { mutableStateOf(false) }

        fun select(item: Manga?, confirmed: Boolean = false) {
            if (item?.id != series?.id) {
                progress = null
                catalog = null
                error = null
                search = ""
                onlySelected = false
                language = preferred
            }
            lookupError = null
            series = if (standalone != null && item != null) {
                val exact = item.aniList == standalone.id || (item.mal != null && item.mal == standalone.mal)
                val conflict = item.derivative || (item.aniList != null && item.aniList != standalone.id) ||
                    (item.mal != null && standalone.mal != null && item.mal != standalone.mal)
                if (conflict || (!confirmed && !exact)) null else item.copy(aniList = standalone.id)
            } else if (item != null && pending != null && !pending.conflicts(item) &&
                (pending.exact(item) || confirmed)) {
                // Keep the user's source selection intact. Attach the confirmed IDs
                // to this reader session so its history can follow other translations.
                item.copy(aniList = pending.manga, mal = pending.mangaMal)
            } else item
        }

        LaunchedEffect(lookupToken, anime.anilistId, anime.malId) {
            if (series != null) return@LaunchedEffect
            finding = true
            lookupError = null
            try {
                val savedId = store.match(source.id, anime.id)
                manual = savedId != null
                if (savedId != null) {
                    select(bridge.details(savedId, store.matchTitle(source.id, anime.id)), confirmed = standalone != null)
                } else {
                    // A reviewed target has its own catalog IDs and search title, even for sequels.
                    relations = if (standalone != null) {
                        listOf(MangaRelation(standalone.id, standalone.mal, listOf(standalone.title)))
                    } else if (pending != null && pending.mangaTitle.isNotBlank()) {
                        listOf(MangaRelation(pending.manga, pending.mangaMal, listOf(pending.mangaTitle)))
                    } else AniListApi.mangaRelations(anime.anilistId, anime.malId)
                    val titles = searchTitles(anime, relations)
                    val match = lookupManga(source.id, titles, relations) { title ->
                        bridge.search(title, forceRefresh || lookupToken > 0)
                    }
                    candidates = match.candidates
                    select(match.selected)
                }
            } catch (e: IOException) {
                lookupError = e.message
            } finally {
                finding = false
            }
        }

        val current = series
        val readingSeries = remember(current, selection.pinned) {
            current?.let { ReadingSeries(anime.id, source.id, it, !selection.pinned) }
        }
        var readKeys by remember(readingSeries) {
            mutableStateOf(readingSeries?.let { store.readChapters(it) }.orEmpty())
        }
        LaunchedEffect(target == null, readingSeries) {
            if (target == null && readingSeries != null) {
                readKeys = store.readChapters(readingSeries)
                progress = store.progress(source.id, readingSeries.manga.id, language)
            }
        }
        fun switchLanguage(code: String) {
            if (current == null) return
            language = code
            store.setTranslation(source.id, current.id, preferred, code)
            progress = store.progress(source.id, current.id, code)
        }

        LaunchedEffect(current?.id, retry) {
            if (current == null) return@LaunchedEffect
            batchProgress = ""
            fallbackNotice = null
            error = null
            try {
                val result = MangaCatalogs.load(bridge, englishBridge, current, preferred, forceRefresh || retry > 0) { count, total ->
                    batchProgress = "$credit · $count of $total releases"
                }
                val loaded = result.catalog
                fallbackNotice = result.notice
                language = loaded.chooseLanguage(preferred, store.translation(source.id, current.id, preferred))
                progress = store.progress(source.id, current.id, language)
                catalog = loaded
            } catch (e: IOException) {
                error = e.message
            }
        }

        fun pin(id: String?) {
            if (pending == null) store.pinSource(anime.id, id)
            pinnedId = id
            picker = false
        }
        val otherSource: @Composable () -> Unit = {
            if (source.id == KEI_TCB) {
                val other = plugins.firstOrNull { it.id == KEI_PILL && it.isInstalled && it.isEnabled }
                    ?: plugins.firstOrNull { it.id == MANGA_PILL && it.isInstalled && it.isEnabled }
                if (other != null) {
                    KanimeFilledButton(onClick = { pin(other.id) }) { Text("Try ${other.name}") }
                } else {
                    Text(stringResource(R.string.ui_tcb_scans_has_a_limited_catalog_mangapil),
                        style = MaterialTheme.typography.bodySmall)
                    KanimeFilledButton(onClick = openExtensionManager(suggestMangaPill = true)) {
                        Text(stringResource(R.string.ui_set_up_mangapill))
                    }
                }
            }
        }
        fun choose(item: Manga) {
            if (pending == null) {
                store.select(source.id, anime.id, item.id, item.title)
                manual = true
            }
            select(item, confirmed = true)
            picker = false
        }
        if (picker) {
            MangaPicker(bridge, pending?.mangaTitle ?: (anime.englishTitle ?: anime.title).withoutSeason(),
                candidates, relations, { picker = false }, otherSource, ::choose)
        }

        val index = catalog
        val verified = current != null && pending != null && pending.exact(current)
        var history by remember(readingSeries, pending) { mutableStateOf<List<ReadingEntry>?>(null) }
        var historyFailed by remember(readingSeries, pending) { mutableStateOf(false) }
        var historyRetry by remember { mutableIntStateOf(0) }
        LaunchedEffect(readingSeries, pending, historyRetry) {
            if (verified && pending != null && readingSeries != null) {
                historyFailed = false
                history = ReadingHistory.forSeries(context, readingSeries, pending)
                historyFailed = history == null
            }
        }
        fun read(chapter: Chapter, page: Int? = null) {
            if (index == null || !chapter.available) return
            if (pending != null && target == null) attempted = true
            if (chapter.language != language) switchLanguage(chapter.language)
            val order = index.readingOrder(chapter)
            val previous = history?.firstOrNull { it.chapter.id == chapter.id &&
                it.chapter.sourceId == chapter.sourceId && it.chapter.language == chapter.language }
            val start = page ?: previous?.let { if (it.finished) 0 else it.page }
                ?: progress?.takeIf { it.chapterId == chapter.id }?.page ?: 0
            if (target == null) pause()
            target = ReaderTarget(chapter, order, start, index)
        }
        editionPicker?.let { slot ->
            EditionPicker(slot, language, { editionPicker = null }) { chapter ->
                editionPicker = null
                read(chapter)
            }
        }
        if (showBookmarks && index != null) {
            ReaderLibrary(
                catalog = index, order = emptyList(), active = null, marks = marks,
                onRemove = ::toggleBookmark, dismiss = { showBookmarks = false },
                open = { chapter, page -> showBookmarks = false; read(chapter, page) }
            )
        }
        if (readingSeries != null) {
            target?.let { initial ->
                MangaReader(
                    bridges, readingSeries, credit, initial,
                    mode = mode, setMode = { mode = it; store.readingMode = it },
                    marks = marks, toggleBookmark = ::toggleBookmark,
                    onNavigate = { chapter, page -> read(chapter, page) },
                    onClose = { target = null },
                    onRendered = { if (pending != null) consume() }
                )
            }
        }

        val saved = progress
        val resume = remember(index, saved?.chapterId, language) {
            if (saved == null) null else index?.slots?.asSequence()?.flatMap { it.readable.asSequence() }
                ?.firstOrNull { it.id == saved.chapterId && it.language == language }
        }
        val requestedSlot = remember(index, pending, verified) {
            if (verified && index != null) pending?.slot(index) else null
        }
        val desiredLanguage = current?.let { store.translation(source.id, it.id, preferred) } ?: preferred
        val choices = remember(requestedSlot, desiredLanguage) {
            requestedSlot?.readable.orEmpty().filter { it.language == desiredLanguage }
        }
        val latestEntry = remember(history, pending) {
            if (pending == null) null else history?.firstOrNull { pending.isAhead(it.chapter) }
        }
        val ahead = latestEntry?.continueWith ?: resume?.takeIf { verified && pending?.isAhead(it) == true }
        var resumeRequest by remember { mutableStateOf<ReadingRequest?>(null) }
        resumeRequest?.let { request ->
            ResumeReader(request, dismiss = { resumeRequest = null }, manage = { resumeRequest = null; manage() })
        }
        fun startRequested() {
            if (requestedSlot == null || requestedSlot.readable.isEmpty()) return
            val single = choices.singleOrNull()
            if (single == null) {
                editionPicker = requestedSlot
            } else {
                read(single)
            }
        }
        LaunchedEffect(pending, requestedSlot, ahead, finding, desiredLanguage, history, picker, editionPicker, showBookmarks) {
            if (!attempted && !finding && !picker && editionPicker == null && !showBookmarks &&
                history != null && target == null && ahead == null && choices.size == 1 &&
                index?.truncated == false &&
                (pinnedId == null || selection.pinned) && choices.first().sourceId.let { it.isEmpty() || it == source.id }) {
                startRequested()
            }
        }
        val rows = remember(index, current?.lastChapter, search, descending, onlySelected, language) {
            val list = index?.rows(current?.lastChapter.orEmpty(), search, language.takeIf { onlySelected }).orEmpty()
            if (descending) list.asReversed() else list
        }

        val content: LazyListScope.() -> Unit = {
            item("manga_source", contentType = "plugin_selector_bar") {
                MangaSourceButton(
                    plugins = plugins, selection = selection, count = index?.readableCount,
                    error = lookupError != null || error != null || (!finding && current == null),
                    onSelect = ::pin,
                    manage = manage
                )
            }
            item("manga_summary") {
                MangaPanel {
                    if (pending != null && !finding) {
                        Text(pending.label, style = MaterialTheme.typography.titleMedium)
                        if (ahead != null) {
                            Button({
                                if (latestEntry != null) {
                                    // Resuming another edition must not discard the adaptation
                                    // start, including when its original plugin is missing.
                                    attempted = true
                                    pause()
                                    resumeRequest = ReadingRequest(latestEntry, true)
                                } else read(ahead)
                            }) { Text("Resume reading · Ch. ${ahead.number}") }
                        }
                        when {
                            !verified -> {
                                Text(stringResource(R.string.ui_choose_the_intended_manga_to_continue_yo))
                                TextButton({ picker = true }) { Text(stringResource(R.string.ui_choose_manga)) }
                            }
                            historyFailed -> {
                                Text(stringResource(R.string.ui_reading_progress_could_not_be_checked))
                                TextButton({ historyRetry++ }) { Text(stringResource(R.string.schedule_retry)) }
                            }
                            index == null || history == null -> Unit
                            requestedSlot == null || requestedSlot.readable.isEmpty() -> {
                                Text("No unique readable match for Chapter ${pending.chapter}. Try another source or retry.")
                                TextButton({ catalog = null; retry++ }) { Text(stringResource(R.string.schedule_retry)) }
                            }
                            else -> {
                                if (choices.isEmpty()) Text(stringResource(R.string.ui_preferred_translation_unavailable_choose))
                                OutlinedButton({ startRequested() }) {
                                    Text(if (choices.size == 1) "Read Chapter ${pending.chapter}" else "Choose edition")
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.detail_tab_manga), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (index != null && marks.isNotEmpty()) {
                            IconButton(onClick = { showBookmarks = true }) {
                                Icon(Icons.Rounded.Bookmarks, "Bookmarks (${marks.size})")
                            }
                        }
                        IconButton(onClick = manage) {
                            Icon(Icons.Rounded.Settings, stringResource(R.string.manga_settings))
                        }
                    }
                    if (pinnedId != null && !selection.pinned) {
                        Text(stringResource(R.string.ui_your_selected_source_is_unavailable_usin),
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (finding) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.ui_finding_related_manga))
                    } else {
                        if (current != null) {
                            MangaSummary(current, current.matchesRelation(relations))
                            if (readingSeries != null && standalone == null) AniListChip(readingSeries.target())
                        }
                        else {
                            Text(lookupError ?: if (candidates.isEmpty()) "No matches on $credit."
                                else "Tap the right manga to start reading.")
                            MangaSuggestions(candidates.take(4), relations, ::choose)
                            if (!manual) otherSource()
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KanimeTonalButton(onClick = { picker = true }) { Text(stringResource(R.string.manga_change)) }
                            if (manual && pending == null) {
                                TextButton(onClick = {
                                    store.clearMatch(source.id, anime.id)
                                    manual = false
                                    select(null)
                                    lookupToken++
                                }) { Text(stringResource(R.string.ui_reset_match)) }
                            }
                            if (lookupError != null) {
                                TextButton(onClick = { lookupToken++ }) { Text(stringResource(R.string.action_retry)) }
                            }
                        }
                    }
                    if (current != null && index == null) {
                        val failure = error
                        if (failure == null) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(batchProgress.ifBlank { "Loading chapters…" }, style = MaterialTheme.typography.bodySmall)
                        } else {
                            EmptyStateView(Icons.Filled.ErrorOutline, failure, actionLabel = stringResource(R.string.action_retry), onAction = { retry++ })
                        }
                    }
                    if (index != null) {
                        if (source.id == "kmangadex" && PluginManager.isNewerVersion("1.1.0", source.installedVersion ?: "0")) {
                            Text(stringResource(R.string.ui_update_kmangadex_to_1_1_0_for_the_full_l))
                        }
                        index.latestNumber?.let { latest ->
                            Text("Highest listed chapter · $latest", style = MaterialTheme.typography.titleMedium)
                        }
                        val chapterCount = if (index.readableCount == 1) "1 readable chapter" else "${index.readableCount} readable chapters"
                        val languageCount = if (index.languages.size == 1) "1 language" else "${index.languages.size} languages"
                        Text("$chapterCount · $languageCount", style = MaterialTheme.typography.bodyMedium)
                        fallbackNotice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (!selection.pinned && source.id == MANGA_DEX && englishBridge == null && backupId.isNotEmpty()) {
                            TextButton(onClick = manage) { Text(stringResource(R.string.ui_configure_english_backup)) }
                        }
                        if (index.truncated) Text(stringResource(R.string.ui_showing_the_first_10_000_source_releases))
                        if (index.languages.isEmpty()) {
                            Text(stringResource(R.string.ui_no_pages_are_available_in_kanime_for_thi))
                        } else {
                            if (preferred !in index.languages) Text(
                                "No in-app pages in ${mangaLanguageName(preferred)}. Showing ${mangaLanguageName(language)}.",
                                style = MaterialTheme.typography.bodySmall)
                            LanguageMenu(index, language, ::switchLanguage)
                            val nextSlot = remember(index, nextChapter) {
                                nextChapter?.let { number -> index.slots.singleOrNull { it.number.toIntOrNull() == number } }
                            }
                            if (nextSlot != null && nextSlot.readable.isNotEmpty()) {
                                OutlinedButton({
                                    val edition = nextSlot.readable.singleOrNull { it.language == language }
                                    if (edition == null) editionPicker = nextSlot else read(edition)
                                }) { Text("Continue with chapter ${nextSlot.number}") }
                            }
                            if (resume != null && saved != null) {
                                KanimeFilledButton(onClick = { read(resume) }) {
                                    Text(stringResource(R.string.manga_continue) + " · ${saved.label} · p. ${saved.page + 1}")
                                }
                            }
                        }
                        if (index.slots.isNotEmpty()) {
                            OutlinedTextField(search, { search = it.take(80) }, singleLine = true,
                                label = { Text(stringResource(R.string.ui_chapter_number_or_title)) },
                                trailingIcon = {
                                    if (search.isNotEmpty()) TextButton(onClick = { search = "" }) { Text(stringResource(R.string.crash_clear)) }
                                }, modifier = Modifier.fillMaxWidth())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (index.languages.isNotEmpty()) {
                                    FilterChip(selected = onlySelected, onClick = { onlySelected = !onlySelected },
                                        label = { Text("${mangaLanguageName(language)} only") })
                                }
                                TextButton(onClick = { descending = !descending }) {
                                    Text(if (descending) "Newest first ↓" else "Oldest first ↑")
                                }
                            }
                            if (rows.isEmpty()) Text(stringResource(R.string.ui_no_matching_chapter_in_this_list))
                        }
                    }
                }
            }
            items(rows, key = { "manga_${it.id}" }) { row ->
                when (row) {
                    is ChapterRow.Gap -> {
                        val interval = if (row.first == row.last) row.first.toString() else "${row.first}–${row.last}"
                        Text("Ch. $interval · Unavailable in KAnime", Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    is ChapterRow.Entry -> ChapterCard(row.slot, language, saved,
                        isRead = row.slot.key in readKeys,
                        onSetRead = { read ->
                            if (readingSeries != null) readKeys = store.setRead(readingSeries, row.slot.key, read)
                        },
                        choose = { editionPicker = row.slot }, read = { read(it) })
                }
            }
        }
        content
    }
}

@Composable
private fun LanguageMenu(catalog: ChapterCatalog, language: String, onChoose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        KanimeTonalButton(onClick = { expanded = true }, enabled = catalog.languages.size > 1) {
            val count = catalog.counts[language] ?: 0
            Text("${mangaLanguageName(language)} · $count " + (if (count == 1) "chapter" else "chapters") +
                (if (catalog.languages.size > 1) " ▾" else ""))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            catalog.languages.forEach { code ->
                DropdownMenuItem(text = { Text("${mangaLanguageName(code)} · ${catalog.counts[code]}") },
                    onClick = { expanded = false; onChoose(code) })
            }
        }
    }
}

@Composable
private fun MangaSuggestions(items: List<Manga>, relations: List<MangaRelation>, choose: (Manga) -> Unit) {
    items.forEach { item ->
        KanimeCard(Modifier.fillMaxWidth(), onClick = { choose(item) }) {
            Box(Modifier.padding(10.dp)) { MangaSummary(item, item.matchesRelation(relations)) }
        }
    }
}

@Composable
private fun ChapterCard(
    slot: ChapterSlot, language: String, saved: ReadingProgress?, isRead: Boolean, onSetRead: (Boolean) -> Unit,
    choose: () -> Unit, read: (Chapter) -> Unit
) {
    val preferred = slot.readable.firstOrNull { it.language == language }
    val active = slot.readable.firstOrNull { it.id == saved?.chapterId } ?: preferred
    val click: (() -> Unit)? = when {
        active != null -> ({ read(active) })
        slot.readable.isNotEmpty() -> choose
        else -> null
    }
    val colors = MaterialTheme.colorScheme
    val current = active != null && saved?.chapterId == active.id
    val release = active ?: slot.releases.firstOrNull()
    val title = release?.title.orEmpty().ifBlank {
        if (slot.number.isBlank()) "One-shot" else "Chapter ${slot.number}"
    }
    val details = when {
        active != null -> listOf(
            active.volume.takeIf { it.isNotBlank() }?.let { "Vol. $it" }.orEmpty(),
            mangaLanguageName(active.language), active.sourceLabel(""), active.group
        ).filter { it.isNotBlank() }.joinToString(" · ")
        slot.readable.isEmpty() -> "Unavailable in KAnime"
        else -> "Read in " + slot.languages.take(3).joinToString(", ") { mangaLanguageName(it) } +
            if (slot.languages.size > 3) " +${slot.languages.size - 3}" else ""
    }
    KanimeCard(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp).fillMaxWidth()
            .then(if (current) Modifier.border(1.5.dp, colors.primary, MaterialTheme.shapes.medium) else Modifier),
        onClick = click
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(52.dp).clip(MaterialTheme.shapes.medium).background(
                    if (current) colors.primary
                    else if (isRead || slot.readable.isEmpty()) colors.surfaceContainerHighest
                    else colors.primaryContainer
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    slot.number.ifBlank { "1" }, maxLines = 1,
                    style = if (slot.number.length > 4) MaterialTheme.typography.labelMedium
                    else MaterialTheme.typography.titleMedium,
                    color = if (current) colors.onPrimary
                    else if (isRead || slot.readable.isEmpty()) colors.onSurfaceVariant
                    else colors.onPrimaryContainer
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isRead) colors.onSurfaceVariant else colors.onSurface
                )
                Text(
                    details, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant
                )
                if (current) Text(
                    "Continue · page ${(saved?.page ?: 0) + 1}",
                    style = MaterialTheme.typography.labelMedium, color = colors.primary
                )
                if (active != null && slot.readable.size > 1) Text(
                    "${slot.readable.size} sources & translations",
                    Modifier.clickable(onClick = choose).padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.primary
                )
            }
            if (slot.readable.isNotEmpty()) {
                IconButton(onClick = { onSetRead(!isRead) }) {
                    Icon(
                        if (isRead) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        if (isRead) "Mark unread" else "Mark read",
                        tint = if (isRead) colors.primary else colors.outline
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditionPicker(
    slot: ChapterSlot, language: String, dismiss: () -> Unit, selected: Chapter? = null, read: (Chapter) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val current = selected ?: slot.readable.firstOrNull { it.language == language }
    val choices = remember(slot, current, query) {
        slot.readable.sortedByDescending { it == current }.filter {
            listOf(it.sourceLabel(it.sourceId), mangaLanguageName(it.language), it.group, it.title)
                .any { text -> text.contains(query.trim(), ignoreCase = true) }
        }
    }
    KanimeBottomSheet(visible = true, onDismiss = dismiss) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            KanimeBottomSheetHeader(title = "Chapter source", subtitle = slot.label,
                icon = Icons.Rounded.MenuBook, onCloseClick = dismiss)
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.ui_filter_sources_or_translations)) }, shape = PillShape, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) })
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (choices.isEmpty()) item { Text(stringResource(R.string.ui_no_matching_releases)) }
                items(choices, key = { "${it.sourceId}:${it.id}" }) { edition ->
                    SourceOptionRow(
                        name = edition.sourceLabel(edition.sourceId),
                        subtitle = listOf(mangaLanguageName(edition.language), edition.group, edition.title)
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        selected = edition == current, enabled = true, verified = false, onSelect = { read(edition) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MangaPanel(content: @Composable ColumnScope.() -> Unit) {
    KanimeCard(Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun MangaSummary(manga: Manga, verified: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (manga.cover.isNotBlank()) {
            val referer = manga.id.takeIf { it.startsWith("/manga/") }?.let { "https://mangapill.com$it" }
            AsyncImage(mangaImageModel(manga.cover, referer), contentDescription = null,
                modifier = Modifier.width(78.dp).aspectRatio(0.7f).clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f)) {
            Text(manga.title, style = MaterialTheme.typography.titleMedium)
            if (manga.aniList != null && manga.id.startsWith("/manga/")) manga.aliases.firstOrNull {
                it != manga.title && it.any { c -> c in 'A'..'Z' || c in 'a'..'z' }
            }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (manga.status.isNotBlank()) Text(manga.status.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall)
            if (verified) Text(stringResource(R.string.ui_linked_adaptation), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            if (manga.derivative) Text(stringResource(R.string.ui_fan_edition), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun MangaPicker(
    bridge: MangaBridge, initial: String, suggestions: List<Manga>, relations: List<MangaRelation>,
    dismiss: () -> Unit, otherSource: @Composable () -> Unit, choose: (Manga) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(initial) }
    var search by remember { mutableStateOf(initial) }
    var request by remember { mutableIntStateOf(if (suggestions.isEmpty()) 1 else 0) }
    var results by remember { mutableStateOf(suggestions) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(request) {
        if (request == 0 || search.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        try {
            results = rankManga(bridge.search(search), relations, listOf(search))
        } catch (e: IOException) {
            error = e.message
        } finally {
            loading = false
        }
    }
    KanimeBottomSheet(visible = true, onDismiss = dismiss) {
        val focus = LocalFocusManager.current
        fun submit() {
            if (loading || title.isBlank()) return
            focus.clearFocus()
            search = title.trim()
            request++
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                KanimeBottomSheetHeader(title = stringResource(R.string.manga_change),
                    subtitle = bridge.name, icon = Icons.Rounded.MenuBook, onCloseClick = dismiss)
            }
            item {
                OutlinedTextField(title, { title = it.take(300) }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ui_manga_title)) }, singleLine = true, shape = PillShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    trailingIcon = {
                        IconButton(enabled = !loading && title.isNotBlank(), onClick = ::submit) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                    })
            }
            when {
                loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                error != null || results.isEmpty() -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(error ?: "No matches on ${bridge.name}. Try another title or source.")
                        if (error != null) {
                            TextButton(onClick = ::submit) { Text(stringResource(R.string.action_retry)) }
                        }
                        otherSource()
                    }
                }
                else -> items(results, key = { it.id }) { result ->
                    KanimeCard(Modifier.fillMaxWidth(), onClick = { choose(result) }) {
                        Box(Modifier.padding(12.dp)) { MangaSummary(result, result.matchesRelation(relations)) }
                    }
                }
            }
        }
    }
}
