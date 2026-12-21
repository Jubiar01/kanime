package com.kanime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.kanime.app.R
import com.kanime.app.data.manga.*
import java.io.IOException
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal data class ReaderTarget(val chapter: Chapter, val order: List<Chapter>, val page: Int, val catalog: ChapterCatalog)

@Composable
internal fun MangaReader(
    bridges: Map<String, MangaBridge>, series: ReadingSeries, source: String,
    initial: ReaderTarget, mode: ReadingMode, setMode: (ReadingMode) -> Unit,
    marks: List<PageBookmark>, toggleBookmark: (PageBookmark) -> Unit,
    onNavigate: (Chapter, Int) -> Unit, onClose: () -> Unit, onRendered: () -> Unit = {}
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false
    )) {
        val context = LocalContext.current
        val store = remember(context) { MangaStore(context) }
        var readKeys by remember(series.key) { mutableStateOf(store.readChapters(series)) }
        val target = initial
        var controls by remember { mutableStateOf(true) }
        val requested = target.chapter
        val index = remember(target) {
            target.order.indexOfFirst { it.id == requested.id && it.sourceId == requested.sourceId }
        }
        val previous = target.order.getOrNull(index - 1)
        val next = if (index >= 0) target.order.getOrNull(index + 1) else null
        fun move(to: Chapter?) {
            if (to != null) onNavigate(to, 0)
        }

        var reopen by remember { mutableIntStateOf(0) }
        key(requested.sourceId, requested.id, reopen) {
            val backup = remember(target) { target.catalog.alternateFor(requested) }
            var useBackup by remember { mutableStateOf(false) }
            var result by remember { mutableStateOf<ResolvedChapter?>(null) }
            val chapter = result?.chapter ?: requested
            val urls = result?.pages?.urls.orEmpty()
            var refresh by remember { mutableIntStateOf(0) }
            var failure by remember { mutableStateOf<String?>(null) }
            var loading by remember { mutableStateOf(true) }
            var autoRefreshed by remember { mutableStateOf(false) }
            var pageIndex by remember { mutableIntStateOf(target.page) }
            var moved by remember { mutableStateOf(false) }
            var jump by remember { mutableIntStateOf(0) }
            var sliderPage by remember { mutableStateOf<Int?>(null) }
            var showMode by remember { mutableStateOf(false) }
            var showLibrary by remember { mutableStateOf(false) }
            var showEditions by remember { mutableStateOf(false) }
            val slot = remember(chapter, target.catalog) {
                target.catalog.slotOf(chapter)
            }
            val bookmark = PageBookmark.at(chapter, pageIndex)
            val marked = marks.any { it.matches(chapter) && it.page == pageIndex }

            fun open(at: Chapter, page: Int) {
                if (at == chapter && urls.isNotEmpty()) {
                    if (page != pageIndex) moved = true
                    pageIndex = page.coerceIn(urls.indices)
                    jump++
                } else {
                    if (at == requested) reopen++
                    onNavigate(at, page)
                }
            }

            if (showMode) ReadingModeMenu(mode, { showMode = false }) {
                setMode(it)
                showMode = false
            }
            if (showLibrary) {
                val order = remember(chapter, target) {
                    if (chapter == requested) target.order else target.catalog.readingOrder(chapter)
                }
                ReaderLibrary(target.catalog, order, chapter, marks, toggleBookmark, readKeys = readKeys,
                    dismiss = { showLibrary = false },
                    open = { item, page -> showLibrary = false; open(item, page) })
            }
            if (showEditions && slot != null) {
                EditionPicker(slot, chapter.language, { showEditions = false }, selected = chapter) {
                    showEditions = false
                    if (it != chapter) open(it, pageIndex)
                }
            }
            // A Home resume can start before its backup listing arrives.
            var triedBackup by remember { mutableStateOf(false) }
            LaunchedEffect(backup, failure) {
                if (backup != null && failure != null && !useBackup && !triedBackup && result == null) {
                    useBackup = true
                    refresh++
                }
            }
            LaunchedEffect(refresh) {
                loading = true
                failure = null
                try {
                    val primary = if (useBackup && backup != null) backup else requested
                    triedBackup = backup != null
                    val resolved = resolveChapter(primary, backup?.takeUnless { it == primary }) { candidate ->
                        val bridge = bridges[candidate.sourceId] ?: throw IOException("Chapter source unavailable.")
                        bridge.pages(candidate)
                    }
                    if (resolved.chapter != requested) {
                        useBackup = true
                        controls = true
                    }
                    pageIndex = pageIndex.coerceIn(resolved.pages.urls.indices)
                    result = resolved
                } catch (e: IOException) {
                    failure = e.message
                    controls = true
                } finally {
                    loading = false
                }
            }
            val loaded = remember(result) { mutableStateMapOf<Int, Boolean>() }
            if (pageIndex in urls.indices && loaded[pageIndex] == true && slot != null) {
                LaunchedEffect(chapter) { onRendered() }
                RecordReading(series, chapter, slot.key, pageIndex, urls.size, next, store, moved || target.page == 0) {
                    readKeys = it
                }
            }
            Box(Modifier.fillMaxSize().background(Color.Black).clipToBounds()) {
                if (urls.isNotEmpty()) {
                    key(mode, chapter.sourceId, chapter.id, urls.size, jump) {
                        ReaderViewport(
                            mode = mode, start = pageIndex.coerceIn(urls.indices), pages = urls.size,
                            toggleControls = { controls = !controls }, onPage = {
                                if (it != pageIndex) moved = true
                                pageIndex = it
                            }
                        ) { i ->
                            val attempt = refresh
                            ReaderPage(urls[i], result?.pages?.referer, i, attempt, loading,
                                paged = mode != ReadingMode.SCROLL, onLoaded = { loaded[i] = true },
                                onFailure = {
                                    if (!loading && failure == null && attempt == refresh) {
                                        if (!autoRefreshed) {
                                            autoRefreshed = true
                                            refresh++
                                        } else if (!useBackup && backup != null) {
                                            useBackup = true
                                            refresh++
                                        }
                                    }
                                }, retry = { refresh++ })
                        }
                    }
                }
                if (loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
                failure?.let { message ->
                    Surface(Modifier.align(Alignment.Center).padding(24.dp), shape = MaterialTheme.shapes.large) {
                        Column(Modifier.padding(16.dp)) {
                            Text(message)
                            TextButton(onClick = { refresh++ }) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
                if (controls || urls.isEmpty()) {
                    Surface(Modifier.align(Alignment.TopCenter).fillMaxWidth(), color = Color.Black.copy(alpha = 0.88f),
                        contentColor = Color.White) {
                        Row(Modifier.statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) }
                            Column(Modifier.weight(1f)) {
                                Text(series.manga.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                Text(chapter.label, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                Text(listOf(chapter.sourceLabel(source), mangaLanguageName(chapter.language), chapter.group).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { toggleBookmark(bookmark) }, enabled = pageIndex in urls.indices) {
                                Icon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    if (marked) "Remove page bookmark" else "Bookmark page")
                            }
                            IconButton(onClick = { showMode = true }) {
                                Icon(Icons.Rounded.Settings, "Reading mode · ${mode.label}")
                            }
                        }
                    }
                    Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        Column(Modifier.navigationBarsPadding().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (urls.size > 1) {
                                Slider(
                                    value = (sliderPage ?: pageIndex).coerceIn(urls.indices).toFloat(),
                                    onValueChange = { sliderPage = it.roundToInt() },
                                    valueRange = 0f..urls.lastIndex.toFloat(),
                                    onValueChangeFinished = {
                                        sliderPage?.let { value ->
                                            open(chapter, value)
                                        }
                                        sliderPage = null
                                    },
                                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Go to page" }
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                IconButton(onClick = { move(previous) }, enabled = previous != null) {
                                    Icon(Icons.Rounded.SkipPrevious, previous?.let { "Previous chapter, ${it.label}" } ?: "Previous chapter")
                                }
                                IconButton(onClick = { showLibrary = true }) {
                                    Icon(Icons.Rounded.MenuBook, "Chapters and bookmarks")
                                }
                                if (urls.isNotEmpty()) Text("${(sliderPage ?: pageIndex) + 1} / ${urls.size}",
                                    style = MaterialTheme.typography.labelMedium)
                                if (slot != null && slot.readable.size > 1) {
                                    IconButton(onClick = { showEditions = true }) {
                                        Icon(Icons.Rounded.SwapHoriz, "Switch source or translation")
                                    }
                                }
                                IconButton(onClick = { move(next) }, enabled = next != null) {
                                    Icon(Icons.Rounded.SkipNext, next?.let { "Next chapter, ${it.label}" } ?: "Next chapter")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Save settled, successfully rendered pages. Flush an outstanding position when the
// chapter changes or the reader closes, without rewriting history on every swipe.
@Composable
private fun RecordReading(
    series: ReadingSeries, chapter: Chapter, slotKey: String, page: Int, pages: Int, next: Chapter?,
    store: MangaStore, fresh: Boolean, onRead: (Set<String>) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val entry = remember(series, chapter, page, pages, next) { ReadingEntry(series, chapter, page, pages, next) }
    val latest by rememberUpdatedState(entry)
    val committed = remember(chapter) { arrayOfNulls<ReadingEntry>(1) }
    fun flush() {
        val value = latest
        if (committed[0] === value) return
        committed[0] = value
        store.save(series.primary, series.manga.id, chapter.language,
            ReadingProgress(chapter.id, chapter.label, value.page, 0, false))
        ReadingHistory.save(context, value)
        if (value.finished) onRead(store.setRead(series, slotKey, true))
    }
    LaunchedEffect(entry, fresh) {
        if (!entry.finished) delay(400)
        flush()
        if (entry.finished && fresh) {
            delay(400)
            com.kanime.app.data.stats.ActivityRepository.chapter(series, slotKey)
        }
    }
    DisposableEffect(chapter) { onDispose { flush() } }
}

@Composable
internal fun ReaderViewport(
    mode: ReadingMode, start: Int, pages: Int, toggleControls: () -> Unit,
    onPage: (Int) -> Unit, image: @Composable (Int) -> Unit
) {
    val paged = mode != ReadingMode.SCROLL
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val pager = rememberPagerState(initialPage = start, pageCount = { pages })
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(list, pager, paged) {
        snapshotFlow {
            when {
                paged -> pager.settledPage
                list.canScrollBackward && !list.canScrollForward -> pages - 1
                else -> list.firstVisibleItemIndex
            }
        }.collect { onPage(it) }
    }
    val gestures = Modifier
        .semantics {
            onClick("Toggle reader controls") { toggleControls(); true }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { toggleControls() },
                onDoubleTap = { zoom = if (zoom > 1f) 1f else 2f; pan = Offset.Zero }
            )
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2 || zoom > 1f) {
                        val old = zoom
                        zoom = (old * event.calculateZoom()).coerceIn(1f, 4f)
                        val center = event.calculateCentroid(useCurrent = false)
                        val focus = if (center == Offset.Unspecified) Offset.Zero
                            else center - Offset(size.width / 2f, size.height / 2f)
                        val shifted = pan + event.calculatePan() + (pan - focus) * (zoom / old - 1f)
                        val boundX = size.width * (zoom - 1f) / 2f
                        val boundY = size.height * (zoom - 1f) / 2f
                        pan = Offset(shifted.x.coerceIn(-boundX, boundX), shifted.y.coerceIn(-boundY, boundY))
                        if (!paged && zoom > 1f && event.changes.size == 1 && shifted.y != pan.y) {
                            list.dispatchRawDelta((pan.y - shifted.y) / zoom)
                        }
                        event.changes.forEach { if (it.pressed && it.previousPressed) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    val viewport = Modifier.fillMaxSize().graphicsLayer {
        scaleX = zoom
        scaleY = zoom
        translationX = pan.x
        translationY = pan.y
    }
    Box(Modifier.fillMaxSize().then(gestures)) {
        if (!paged) {
            LazyColumn(
                state = list, modifier = viewport, userScrollEnabled = zoom == 1f,
                contentPadding = PaddingValues(top = 96.dp, bottom = 136.dp)
            ) {
                items(pages) { i -> image(i) }
            }
        } else {
            // Keep page numbers in source order regardless of the device's layout direction.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                HorizontalPager(
                    state = pager, modifier = viewport, userScrollEnabled = zoom == 1f,
                    reverseLayout = mode == ReadingMode.RIGHT_TO_LEFT
                ) { i -> image(i) }
            }
        }
    }
}

private val mangaPillReferrer = Regex("""https://mangapill\.com/(?:manga|chapters)/[0-9-]+/[a-zA-Z0-9._~-]+""")

@Composable
internal fun mangaImageModel(url: String, referer: String?): Any {
    val context = LocalContext.current
    return remember(context, url, referer) {
        val sourceImage = url.startsWith("https://cdn.readdetectiveconan.com/") || url.startsWith("https://mangapill.com/")
        if (referer == null || !sourceImage || !mangaPillReferrer.matches(referer)) {
            url
        } else {
            ImageRequest.Builder(context).data(url)
                .httpHeaders(NetworkHeaders.Builder().set("Referer", referer)
                    .set("User-Agent", "KAnime-Manga/1.0.0 (Android)").build())
                .build()
        }
    }
}

@Composable
private fun ReaderPage(
    url: String, referer: String?, index: Int, refresh: Int, loading: Boolean, paged: Boolean, onLoaded: () -> Unit, onFailure: () -> Unit, retry: () -> Unit
) {
    val model = mangaImageModel(url, referer)
    var ratio by remember(url) { mutableFloatStateOf(0.7f) }
    key(refresh, url) {
        var failed by remember { mutableStateOf(false) }
        var loaded by remember { mutableStateOf(false) }
        val bounds = if (paged) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(ratio)
        Box(bounds, contentAlignment = Alignment.Center) {
            if (!loading) {
                AsyncImage(
                    model = model, contentDescription = "Page ${index + 1}", modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    onSuccess = {
                        val image = it.result.image
                        if (image.width > 0 && image.height > 0) ratio = image.width.toFloat() / image.height
                        loaded = true
                        onLoaded()
                    },
                    onError = { failed = true; onFailure() }
                )
            }
            if (failed) {
                FilledTonalButton(onClick = retry) { Text("Retry page ${index + 1}") }
            } else if (!loaded && !loading) {
                CircularProgressIndicator()
            }
        }
    }
}
