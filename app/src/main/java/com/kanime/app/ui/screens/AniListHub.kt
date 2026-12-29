package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeChoiceGroup
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBackdrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.kanime.app.data.anilist.*
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.Anime
import com.kanime.app.data.manga.ReadingHistory
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.data.anilist.Target
import com.kanime.app.ui.components.LocalKanimeSnackbar

import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

internal sealed class ListPage(val heading: String) {
    data object Settings : ListPage("AniList")
    data object Library : ListPage("My AniList")
    data object Changes : ListPage("Pending changes")
    data object Imports : ListPage("Review local titles")
    data object Profile : ListPage("Profile")
    data class Find(val target: Target) : ListPage("Match on AniList")
    data class Detail(val media: Media) : ListPage(if (media.manga) "Manga" else "AniList extras")
    data class Edit(val media: Media, val review: Boolean = false) : ListPage("Edit AniList entry")
}

// Keep the local ID (episode choices, downloads and resume position) for an existing match.
internal fun Account.playableAnime(media: Media, history: Sequence<Anime>, saved: List<Anime>): Anime {
    require(!media.manga)
    // Restrict the full library lookup to the one MAL ID that can match this title.
    val uniqueMal by lazy {
        media.mal != null && entries.values.singleOrNull {
            !it.media.manga && it.media.mal == media.mal
        }?.media?.id == media.id
    }
    return (history + saved.asSequence()).firstOrNull { anime ->
        val target = anime.target()
        val linked = matches[target.local]
        when {
            linked != null -> linked.key == media.key
            target.id != null -> target.id == media.id
            else -> target.mal != null && target.mal == media.mal && uniqueMal
        }
    } ?: media.anime()
}

internal class ListViewModel : ViewModel() {
    val account = AniListAccount.state
    val stack = mutableStateListOf<ListPage>()
    var manga by mutableStateOf(false)
    var filter by mutableStateOf("All")
    var query by mutableStateOf("")
    var sort by mutableStateOf("Recent")
    var profileSection by mutableStateOf("Favorites")
    private var returnStack: List<ListPage>? = null
    private var openedTitle by mutableStateOf<Pair<String, Media>?>(null)

    fun openTitle(media: Media, navigate: (Anime) -> Unit) {
        if (media.manga) {
            open(ListPage.Detail(media))
            return
        }
        val local = account.value.playableAnime(media,
            WatchHistoryStore.historyFlow.value.asSequence().map { it.anime }, WatchHistoryStore.watchlistFlow.value)
        if (returnStack == null) returnStack = stack.toList()
        stack.clear()
        openedTitle = local.target().local to media
        navigate(local)
    }

    fun openedMedia(target: Target): Media? = openedTitle?.takeIf { it.first == target.local }?.second

    fun detailClosed() {
        val previous = returnStack ?: return
        returnStack = null
        openedTitle = null
        if (stack.isEmpty()) stack.addAll(previous)
    }

    fun open(page: ListPage) {
        val index = stack.indexOf(page)
        if (index < 0) stack.add(page)
        else while (stack.lastIndex > index) back()
    }
    fun back() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun openLibrary(forManga: Boolean) {
        manga = forManga
        filter = "All"
        query = ""
        open(ListPage.Library)
    }
    fun reset() {
        returnStack = null
        openedTitle = null
        profileSection = "Favorites"
        sort = "Recent"
        stack.clear()
        query = ""
        filter = "All"
        manga = false
    }
}

internal val LocalLists = staticCompositionLocalOf<ListViewModel?> { null }
internal val LocalOpenListTitle = staticCompositionLocalOf<(Media) -> Unit> { error("Missing AniList host") }

@Composable
internal fun AniListHost(anime: AnimeViewModel, selectedAnimeId: String?, content: @Composable () -> Unit) {
    val vm: ListViewModel = viewModel()
    val account by vm.account.collectAsStateWithLifecycle()
    val page = vm.stack.lastOrNull()
    val snackbar = LocalKanimeSnackbar.current
    var lastPrompt by remember(account.viewer) { mutableStateOf<Pending?>(null) }
    LaunchedEffect(account.queue, page) {
        val prompt = account.queue.values.lastOrNull { it.issue == "Confirm progress" }
        if (prompt == null) lastPrompt = null
        if (page == null && prompt != null && prompt != lastPrompt) {
            lastPrompt = prompt
            val media = prompt.base.media
            snackbar?.showMessage("Update ${media.title} to ${prompt.proposed.progress} on AniList?", "Review") {
                val current = vm.account.value
                if (current.viewer == account.viewer && current.queue[media.key] == prompt)
                    vm.open(ListPage.Edit(media, true))
            }
        }
    }
    var lastSynced by remember(account.viewer) { mutableStateOf<Pending?>(null) }
    LaunchedEffect(account.queue) {
        val update = account.queue.values.lastOrNull { it.automatic && it.issue.isEmpty() }
            ?: return@LaunchedEffect
        if (page == null && update != lastSynced) {
            lastSynced = update
            val media = update.base.media
            val unit = if (media.manga) "Chapter" else "Episode"
            snackbar?.showMessage("$unit ${update.proposed.progress} of ${media.title} is syncing to AniList", "Edit") {
                val current = vm.account.value
                if (current.viewer == account.viewer) vm.open(ListPage.Edit(media, media.key in current.queue))
            }
        }
    }
    LaunchedEffect(account.viewer) {
        if (account.viewer == 0 && page != ListPage.Settings) vm.reset()
    }
    LaunchedEffect(selectedAnimeId) {
        if (selectedAnimeId == null) vm.detailClosed()
    }
    val openTitle = remember(vm, anime) { { media: Media -> vm.openTitle(media, anime::openAnime) } }
    // The dialog leaves composition entirely while KAnime's native detail screen is visible.
    val gridState = key(account.viewer, vm.manga, vm.filter, vm.sort) { rememberLazyGridState() }
    CompositionLocalProvider(LocalLists provides vm, LocalOpenListTitle provides openTitle) {
        content()
        if (page != null && (account.viewer != 0 || page == ListPage.Settings)) {
            Dialog(onDismissRequest = vm::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                val colors = MaterialTheme.colorScheme
                Surface(Modifier.systemBarsPadding().imePadding().widthIn(max = 760.dp)
                    .fillMaxSize().glassBackdrop(),
                    color = if (LocalGlassTheme.current) Color.Transparent else colors.background,
                    contentColor = colors.onBackground) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                            val root = vm.stack.size == 1
                            IconButton(onClick = vm::back) {
                                Icon(if (root) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack,
                                    if (root) "Close" else "Back")
                            }
                            Text(page.heading, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (account.viewer > 0 && page != ListPage.Settings) {
                                IconButton(onClick = { vm.open(ListPage.Settings) }) {
                                    if (account.avatar.isBlank()) Icon(Icons.Rounded.AccountCircle, "Account")
                                    else AsyncImage(account.avatar, "Account", Modifier.size(34.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop)
                                }
                            }
                        }
                        if (account.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (account.error.isNotBlank()) Surface(shape = MaterialTheme.shapes.medium,
                            color = colors.errorContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(account.error, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                if (account.viewer > 0 && !account.expired)
                                    KanimeTextButton(AniListAccount::retry) { Text(stringResource(R.string.schedule_retry)) }
                            }
                        }
                        if (account.queue.isNotEmpty() && page != ListPage.Changes && page !is ListPage.Edit) {
                            Surface(onClick = { vm.open(ListPage.Changes) }, shape = MaterialTheme.shapes.medium,
                                color = colors.tertiaryContainer, modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Rounded.Schedule, null, Modifier.size(20.dp))
                                    Text("Review changes · ${account.queue.size}", Modifier.weight(1f),
                                        style = MaterialTheme.typography.labelLarge)
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                                }
                            }
                        }
                        key(account.viewer, page) {
                            when (page) {
                                ListPage.Settings -> AccountPanel(account, vm)
                                ListPage.Library -> AniListLibrary(account, vm, gridState)
                                ListPage.Profile -> SocialPanel(account, vm)
                                ListPage.Imports -> LocalReview(account, vm)
                                ListPage.Changes -> PendingPanel(account, vm)
                                is ListPage.Find -> FindMatch(account, vm, page.target)
                                is ListPage.Edit -> EntryEditor(account, vm, page.media, page.review)
                                is ListPage.Detail -> MediaPanel(account, vm, page.media, anime)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ListChoices(
    labels: List<String>, selected: String, counts: Map<String, Int> = emptyMap(), choose: (String) -> Unit
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { label ->
            val text = counts[label]?.let { "$label  $it" } ?: label
            KanimeFilterChip(text, label == selected, { choose(label) })
        }
    }
}

@Composable
internal fun TrackingMode(a: Account, key: String, title: String, inherit: Boolean = false) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    val options = (if (inherit) listOf("Default") else emptyList()) +
        listOf(Tracking.Automatic, Tracking.Ask, Tracking.Off).map { it.name }
    ListChoices(options, a.modes[key]?.name ?: if (inherit) "Default" else Tracking.Automatic.name) {
        AniListAccount.settings(key, Tracking.entries.firstOrNull { mode -> mode.name == it })
    }
}

@Composable
private fun AccountPanel(a: Account, vm: ListViewModel) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (a.viewer > 0) {
            AniListIdentity(a, vm)
            KanimeCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrackingMode(a, "anime", "Episode tracking")
                    TrackingMode(a, "manga", "Chapter tracking")
                    Text("Automatic updates AniList when you finish the next episode or chapter of a title on your list. " +
                        "It still asks before completing a title or skipping ahead. Ask reviews every update.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ui_personalized_home_rows), Modifier.weight(1f))
                        Switch(a.home, { AniListAccount.toggleHome() })
                    }
                }
            }
            KanimeCard(Modifier.fillMaxWidth(), onClick = { vm.open(ListPage.Imports) }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.ui_review_local_titles), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.ui_match_your_saved_titles_and_history_to_a), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
        }
        if ((a.viewer == 0 || a.expired) && !a.error.contains("unlock")) {
            AniListSignIn(a)
        }
        if (a.viewer > 0 || a.error.contains("unlock")) {
            TextButton({ confirm = true }) { Text(if (a.viewer > 0) "Disconnect" else "Reset account data") }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ui_disconnect_anilist)) },
        text = { Text("Clear this account on this device and discard ${a.queue.size} pending changes. Already submitted changes and local history remain.") },
        confirmButton = { TextButton({ confirm = false; AniListAccount.disconnect(); vm.reset() }) { Text(stringResource(R.string.ui_disconnect)) } },
        dismissButton = { TextButton({ confirm = false; if (a.queue.isNotEmpty()) vm.open(ListPage.Changes) }) {
            Text(if (a.queue.isEmpty()) "Cancel" else "Review first")
        } })
}

@Composable
internal fun AniListIdentity(a: Account, vm: ListViewModel) {
    val colors = MaterialTheme.colorScheme
    val counts = remember(a.entries, a.queue) {
        val rows = (a.entries.keys + a.queue.keys).mapNotNull(a::visible)
        val manga = rows.count { it.media.manga }
        listOf(rows.size - manga, manga)
    }
    KanimeCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.background(Brush.linearGradient(listOf(colors.primary.copy(alpha = .13f),
            colors.tertiary.copy(alpha = .04f)))).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(62.dp).clip(CircleShape).background(colors.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Text(a.name.take(1).uppercase(), color = colors.onPrimaryContainer,
                        style = MaterialTheme.typography.headlineSmall)
                    if (a.avatar.isNotBlank()) AsyncImage(a.avatar, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Column(Modifier.weight(1f)) {
                    Text(a.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.stats, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                IconButton(onClick = AniListAccount::retry, enabled = !a.busy && !a.expired) {
                    Icon(Icons.Rounded.Refresh, "Refresh")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                counts.forEachIndexed { index, count ->
                    val manga = index == 1
                    Surface(onClick = { vm.openLibrary(manga) }, modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium, color = colors.surface.copy(alpha = .78f)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(if (manga) Icons.Rounded.MenuBook else Icons.Rounded.PlayCircle, null,
                                tint = if (manga) colors.tertiary else colors.primary)
                            Column(Modifier.weight(1f)) {
                                Text(if (a.busy && count == 0 && a.refreshed == 0L) "…" else count.toString(),
                                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(if (manga) "Manga" else "Anime", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            if (vm.stack.lastOrNull() != ListPage.Profile) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    KanimeTextButton({ vm.open(ListPage.Library) }) { Text(stringResource(R.string.ui_my_lists)) }
                    KanimeTextButton({ vm.open(ListPage.Profile) }) { Text(stringResource(R.string.ui_profile)) }
                }
            }
        }
    }
}

internal fun statusLabels(manga: Boolean) = linkedMapOf(
    "CURRENT" to if (manga) "Reading" else "Watching", "PLANNING" to "Planning",
    "COMPLETED" to "Completed", "PAUSED" to "Paused", "DROPPED" to "Dropped",
    "REPEATING" to if (manga) "Rereading" else "Rewatching"
)

internal fun Entry.caption() = "${statusLabels(media.manga)[status] ?: "Track"} · $progress/${media.count.takeIf { it > 0 } ?: "?"}" +
    if (score > 0) " · ★ $score" else ""

@Composable
internal fun MediaRow(m: Media, info: String, click: () -> Unit) {
    KanimeCard(Modifier.fillMaxWidth(), onClick = click) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(m.image, null, Modifier.size(56.dp, 82.dp).clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(m.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(m.format, m.season, m.year.takeIf { it > 0 }?.toString().orEmpty())
                    .filter { it.isNotEmpty() }.joinToString(" · ") { it.replace('_', ' ') },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(info, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AniListLibrary(a: Account, vm: ListViewModel, gridState: LazyGridState) {
    val openTitle = LocalOpenListTitle.current
    val manga = vm.manga
    val labels = statusLabels(manga)
    val custom = if (manga) a.mangaLists else a.animeLists
    val rows = remember(a.entries, a.queue, manga, vm.filter, vm.sort, vm.query) {
        (a.entries.keys + a.queue.keys).mapNotNull { a.visible(it) }.filter {
            it.media.manga == manga && (vm.filter == "All" || labels[it.status] == vm.filter ||
                it.custom.any { name -> "★ $name" == vm.filter }) &&
                listOf(it.media.title, it.media.english, it.media.original).any { title -> title.contains(vm.query.trim(), true) }
        }.let { list ->
            when (vm.sort) {
                "Title" -> list.sortedBy { it.media.title.lowercase() }
                "Progress" -> list.sortedByDescending { it.progress }
                "Score" -> list.sortedByDescending { it.score }
                else -> list.sortedByDescending { it.updated }
            }
        }
    }
    val counts = remember(a.entries, a.queue, manga) {
        val all = (a.entries.keys + a.queue.keys).mapNotNull { a.visible(it) }.filter { it.media.manga == manga }
        mapOf("All" to all.size) + labels.map { (status, label) -> label to all.count { it.status == status } } +
            custom.map { name -> "★ $name" to all.count { name in it.custom } }
    }
    val colors = MaterialTheme.colorScheme
    val filtered = vm.filter != "All" || vm.query.isNotBlank()
    var sorting by remember { mutableStateOf(false) }
    val syncLabel = remember(a.refreshed, a.busy) {
        when {
            a.busy -> "Syncing…"
            a.refreshed == 0L -> "Sync incomplete"
            else -> "Last synced · " + java.text.DateFormat.getDateTimeInstance(3, 3).format(java.util.Date(a.refreshed))
        }
    }
    LazyVerticalGrid(columns = GridCells.Adaptive(104.dp), state = gridState,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(syncLabel, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant)
                    IconButton(onClick = AniListAccount::retry, enabled = !a.busy && !a.expired) {
                        Icon(Icons.Rounded.Refresh, "Refresh")
                    }
                }
                KanimeChoiceGroup(
                    options = listOf("Anime", "Manga"), selectedOption = if (manga) "Manga" else "Anime",
                    onSelect = { vm.manga = it == "Manga"; vm.filter = "All" },
                    modifier = Modifier.fillMaxWidth(), equalWidths = true,
                    icon = { if (it == "Anime") Icons.Rounded.PlayCircle else Icons.Rounded.MenuBook },
                    label = { it }
                )
                OutlinedTextField(vm.query, { vm.query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = MaterialTheme.shapes.large, label = { Text(stringResource(R.string.ui_search_my_list)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (vm.query.isNotEmpty()) IconButton({ vm.query = "" }) {
                            Icon(Icons.Rounded.Close, "Clear search")
                        }
                    })
                ListChoices(listOf("All") + labels.values + custom.map { "★ $it" }, vm.filter, counts) { vm.filter = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (rows.size == 1) "1 title" else "${rows.size} titles", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium)
                    Box {
                        KanimeTextButton({ sorting = true }) {
                            Text(vm.sort)
                            Icon(Icons.Rounded.KeyboardArrowDown, "Sort titles")
                        }
                        DropdownMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
                            listOf("Recent", "Title", "Score", "Progress").forEach { order ->
                                DropdownMenuItem(text = { Text(order) },
                                    trailingIcon = { if (vm.sort == order) Icon(Icons.Rounded.Check, "Selected") },
                                    onClick = { vm.sort = order; sorting = false })
                            }
                        }
                    }
                    FilledTonalIconButton({ vm.open(ListPage.Find(Target("", manga, null, null, vm.query))) }) {
                        Icon(Icons.Rounded.Add, "Search all AniList titles")
                    }
                }
            }
        }
        if (!a.busy && rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            KanimeCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(32.dp), tint = colors.primary)
                    Text(when {
                        filtered -> "No matching titles"
                        a.refreshed == 0L -> "Your list hasn't synced yet"
                        manga -> "Your manga list is empty"
                        else -> "Your anime list is empty"
                    }, style = MaterialTheme.typography.titleMedium)
                    if (filtered) KanimeTextButton({ vm.filter = "All"; vm.query = "" }) { Text(stringResource(R.string.ui_clear_filters)) }
                    KanimeTextButton({ vm.open(ListPage.Find(Target("", manga, null, null, vm.query))) }) {
                        Text(stringResource(R.string.ui_search_all_anilist_titles))
                    }
                }
            }
        }
        items(rows, key = { it.media.key }) { row ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SavedPoster(row.media.anime(), 160.dp, { openTitle(row.media) }, null,
                    (if (row.media.key in a.queue) "Pending · " else "") +
                        (row.newReleases().takeIf { it > 0 }?.let { "$it new · " } ?: "") + row.caption())
                if (row.media.count > 0 && row.status != "PLANNING") {
                    LinearProgressIndicator(
                        progress = { (row.progress.toFloat() / row.media.count).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = if (row.status == "COMPLETED") colors.tertiary else colors.primary,
                        trackColor = colors.surfaceContainerHighest
                    )
                }
                a.nextProgress(row.media.key)?.let { next ->
                    val number = next.proposed.progress
                    val last = row.media.count > 0 && number == row.media.count
                    FilledTonalButton(
                        onClick = {
                            if (last) vm.open(ListPage.Edit(row.media, row.media.key in a.queue))
                            else AniListAccount.edit(a.viewer, next)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(if (last) "Finish" else "+1 · ${if (manga) "Ch" else "Ep"} $number", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalReview(a: Account, vm: ListViewModel) {
    val saved by WatchHistoryStore.watchlistFlow.collectAsStateWithLifecycle()
    val history by WatchHistoryStore.historyFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reading by produceState(initialValue = emptyList<Target>()) {
        value = ReadingHistory.entries(context, true, 200).orEmpty().map { it.series.target() }
    }
    val titles = (saved.map { it.target() } + history.map { it.anime.target() } + reading)
        .distinctBy { it.local }.filter { a.match(it)?.key !in a.entries.keys }
    LazyColumn {
        item { Text(stringResource(R.string.ui_choose_one_title_to_review_nothing_is_up)) }
        items(titles) { t ->
            TextButton({ vm.open(ListPage.Find(t)) }) { Text(t.title) }
        }
        if (titles.isEmpty()) item { Text(stringResource(R.string.ui_no_unmatched_local_titles)) }
    }
}

@Composable
private fun PendingPanel(a: Account, vm: ListViewModel) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(AniListAccount::retry) { Text(stringResource(R.string.ui_retry_sync)) } }
        if (a.queue.isEmpty()) item { Text(stringResource(R.string.ui_all_changes_synced)) }
        items(a.queue.values.toList(), key = { it.base.media.key }) { edit ->
            val media = edit.base.media
            MediaRow(media, edit.issue.ifBlank { "Waiting to sync" }) {
                vm.open(ListPage.Edit(media, true))
            }
            Text(if (edit.delete) "Remove from AniList" else edit.proposed.caption())
            Row {
                TextButton({ vm.open(ListPage.Edit(media, true)) }) { Text(stringResource(R.string.ui_review)) }
                TextButton({ AniListAccount.discard(media.key) }) { Text(stringResource(R.string.ui_discard)) }
            }
        }
    }
}
