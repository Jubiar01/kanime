package com.kanime.app.ui.screens

import androidx.compose.material.icons.filled.ErrorOutline
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.data.anilist.target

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
import androidx.compose.ui.layout.onSizeChanged
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.size.Dimension
import coil3.size.Size
import android.content.Context
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.transformations
import com.kanime.app.R
import com.kanime.app.data.manga.*
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
        var colorModel by remember {
            if (MangaColorizer.consumeCrash(context)) store.colorModel = ColorModel.FAST
            mutableStateOf(store.colorModel)
        }
        var colorize by remember { mutableStateOf(store.colorize && MangaColorizer.isReady(context, colorModel)) }
        var downloading by remember { mutableStateOf<ColorModel?>(null) }
        var percent by remember { mutableIntStateOf(0) }
        var colorError by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        // Free the model's memory when the reader closes.
        DisposableEffect(Unit) { onDispose { MainScope().launch { MangaColorizer.release() } } }
        fun setColor(on: Boolean) {
            colorize = on
            store.colorize = on
        }
        // Selects a model, downloading it first if needed, and turns color on.
        fun useModel(model: ColorModel) {
            if (downloading != null) return
            colorError = null
            if (MangaColorizer.isReady(context, model)) {
                colorModel = model
                store.colorModel = model
                setColor(true)
                return
            }
            downloading = model
            percent = 0
            scope.launch {
                try {
                    MangaColorizer.download(context, model) { percent = it }
                    colorModel = model
                    store.colorModel = model
                    setColor(true)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    colorError = "Download failed. Check your connection and tap again."
                } finally {
                    downloading = null
                }
            }
        }
        fun deleteModel(model: ColorModel) {
            if (model == colorModel) setColor(false)
            scope.launch {
                MangaColorizer.delete(context, model)
                percent++ // Redraws the sheet so the card shows as not downloaded.
            }
        }
        var controls by remember { mutableStateOf(true) }
        var options by remember { mutableStateOf(ReaderOptions.load(context)) }
        var autoScroll by remember { mutableStateOf(false) }
        fun changeOptions(value: ReaderOptions) {
            options = value
            value.save(context)
        }
        val view = LocalView.current
        DisposableEffect(view, options.keepScreenOn) {
            view.keepScreenOn = options.keepScreenOn
            onDispose { view.keepScreenOn = false }
        }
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
            val images = result?.pages?.images.orEmpty()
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
                if (at == chapter && images.isNotEmpty()) {
                    if (page != pageIndex) moved = true
                    pageIndex = page.coerceIn(images.indices)
                    jump++
                } else {
                    if (at == requested) reopen++
                    onNavigate(at, page)
                }
            }

            if (showMode) ReaderSettingsSheet(
                mode, ColorSettings(colorize, colorModel, downloading, percent, colorError),
                dismiss = { showMode = false }, selectMode = setMode,
                toggleColor = { if (it) useModel(colorModel) else setColor(false) },
                selectModel = ::useModel, deleteModel = ::deleteModel,
                options = options, changeOptions = ::changeOptions,
                autoScroll = autoScroll, setAutoScroll = { autoScroll = it }
            )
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
                    pageIndex = pageIndex.coerceIn(resolved.pages.images.indices)
                    result = resolved
                } catch (e: IOException) {
                    failure = e.message
                    controls = true
                } finally {
                    loading = false
                }
            }
            val loaded = remember(result) { mutableStateMapOf<Int, Boolean>() }
            if (pageIndex in images.indices && loaded[pageIndex] == true && slot != null) {
                LaunchedEffect(chapter) { onRendered() }
                val uniqueNumber = remember(slot, target.catalog) {
                    com.kanime.app.data.anilist.accountsEnabled && slot.numeric != null &&
                        target.catalog.slots.count { it.numeric?.compareTo(slot.numeric) == 0 } == 1 &&
                        slot.releases.map { it.volume }.filter { it.isNotBlank() }.distinct().size <= 1
                }
                RecordReading(series, chapter, slot.key, pageIndex, images.size, next, store, moved || target.page == 0,
                    uniqueNumber && slot.key !in readKeys) {
                    readKeys = it
                }
            }
            // Load the next pages early, after the visible one is ready.
            val screenWidth = context.resources.displayMetrics.widthPixels
            val activeColor = colorModel.takeIf { colorize }
            if (options.preload && loaded[pageIndex] == true) {
                LaunchedEffect(result, pageIndex, activeColor) {
                    val loader = SingletonImageLoader.get(context)
                    val ahead = if (activeColor == null) 2 else 1
                    for (i in pageIndex + 1..pageIndex + ahead) {
                        val page = images.getOrNull(i) ?: break
                        val plain = when (page) {
                            is RemotePage -> remoteImageModel(context, page.url, page.referer)
                            is ExtensionPage -> page.imageRequest(context)
                        }
                        val model = pageModel(context, page, plain, activeColor)
                        val builder = (model as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(context).data(model)
                        loader.execute(builder.size(Size(screenWidth, Dimension.Undefined)).build())
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(Color(options.background.argb)).clipToBounds()) {
                if (images.isNotEmpty()) {
                    key(mode, chapter.sourceId, chapter.id, images.size, jump) {
                        ReaderViewport(
                            mode = mode, start = pageIndex.coerceIn(images.indices), pages = images.size,
                            toggleControls = { controls = !controls }, onPage = {
                                if (it != pageIndex) moved = true
                                pageIndex = it
                            },
                            tapToTurn = options.tapToTurn, volumeKeys = options.volumeKeys,
                            scrollSpeed = if (autoScroll && !controls && !showMode && !showLibrary) options.scrollSpeed else 0f
                        ) { i ->
                            val attempt = refresh
                            ReaderPage(images[i], i, attempt, loading, colorModel.takeIf { colorize },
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
                // Dims the page only; the controls stay at full brightness.
                if (options.brightness < 1f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - options.brightness)))
                }
                if (loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
                failure?.let { message ->
                    Surface(Modifier.align(Alignment.Center).padding(24.dp), shape = MaterialTheme.shapes.large) {
                        EmptyStateView(Icons.Filled.ErrorOutline, message, actionLabel = stringResource(R.string.action_retry), onAction = { refresh++ })
                    }
                }
                if (controls || images.isEmpty()) {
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
                            IconButton(onClick = { toggleBookmark(bookmark) }, enabled = pageIndex in images.indices) {
                                Icon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    if (marked) "Remove page bookmark" else "Bookmark page")
                            }
                            IconButton(onClick = { showMode = true }) {
                                Icon(Icons.Rounded.Settings, "Reader settings")
                            }
                        }
                    }
                    Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        Column(Modifier.navigationBarsPadding().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (images.size > 1) {
                                PageScrubber(
                                    images, pageIndex, sliderPage, mode == ReadingMode.RIGHT_TO_LEFT,
                                    drag = { sliderPage = it },
                                    finished = {
                                        sliderPage?.let { value -> open(chapter, value) }
                                        sliderPage = null
                                    }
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
                                if (images.isNotEmpty()) Text("${(sliderPage ?: pageIndex) + 1} / ${images.size}",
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
    store: MangaStore, fresh: Boolean, firstRead: Boolean, onRead: (Set<String>) -> Unit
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
        if (value.finished) {
            if (fresh && firstRead && !series.manga.derivative && slotKey !in store.readChapters(series) &&
                !Regex("""(?i)\b(extra|special|bonus|omake)\b""").containsMatchIn(chapter.title)) {
                chapter.number.toIntOrNull()?.let {
                    com.kanime.app.data.anilist.AniListAccount.completed(series.target(), it)
                }
            }
            onRead(store.setRead(series, slotKey, true))
        }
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
    onPage: (Int) -> Unit, tapToTurn: Boolean = false, volumeKeys: Boolean = false,
    scrollSpeed: Float = 0f, image: @Composable (Int) -> Unit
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
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(0) }
    fun step(delta: Int) {
        scope.launch {
            if (paged) pager.animateScrollToPage((pager.currentPage + delta).coerceIn(0, pages - 1))
            else list.animateScrollBy(delta * height * 0.8f)
        }
    }
    val tap by rememberUpdatedState { x: Float, width: Int ->
        when {
            !tapToTurn || zoom > 1f || (x > width * 0.3f && x < width * 0.7f) -> toggleControls()
            else -> step(if ((x > width / 2f) != (mode == ReadingMode.RIGHT_TO_LEFT)) 1 else -1)
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(volumeKeys) { if (volumeKeys) focus.requestFocus() }
    val density = LocalDensity.current.density
    LaunchedEffect(scrollSpeed, paged) {
        if (paged || scrollSpeed <= 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            // A raw delta is not cancelled when the reader is touched.
            list.dispatchRawDelta(scrollSpeed * density * (now - last) / 1e9f)
            last = now
        }
    }
    val gestures = Modifier
        .semantics {
            onClick("Toggle reader controls") { toggleControls(); true }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    height = size.height
                    tap(it.x, size.width)
                },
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
    val keys = Modifier.focusRequester(focus).onKeyEvent {
        if (!volumeKeys || (it.key != Key.VolumeUp && it.key != Key.VolumeDown)) return@onKeyEvent false
        if (it.type == KeyEventType.KeyDown) step(if (it.key == Key.VolumeDown) 1 else -1)
        true
    }.focusable()
    LaunchedEffect(Unit) { snapshotFlow { list.layoutInfo.viewportSize.height }.collect { if (it > 0) height = it } }
    Box(Modifier.fillMaxSize().then(keys).then(gestures).onSizeChanged { height = it.height }) {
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
    return remember(context, url, referer) { remoteImageModel(context, url, referer) }
}

private fun remoteImageModel(context: Context, url: String, referer: String?): Any {
        val sourceImage = url.startsWith("https://cdn.readdetectiveconan.com/") || url.startsWith("https://mangapill.com/")
        val useReferer = when (referer) {
            null -> false
            MANGA_FIRE_ORIGIN -> url.startsWith("https://")
            else -> sourceImage && mangaPillReferrer.matches(referer)
        }
        return if (!useReferer || referer == null) {
            url
        } else {
            ImageRequest.Builder(context).data(url)
                .httpHeaders(NetworkHeaders.Builder().set("Referer", referer)
                    .set("User-Agent", "KAnime-Manga/1.0.0 (Android)").build())
                .build()
        }
}

private fun pageModel(context: Context, page: ReaderImage, plain: Any, colorModel: ColorModel?): Any {
    if (colorModel == null) return plain
    val builder = (plain as? ImageRequest)?.newBuilder() ?: ImageRequest.Builder(context).data(plain)
    // A fixed key lets a preloaded colored page be reused.
    val id = when (page) {
        is RemotePage -> page.url
        is ExtensionPage -> "${page.sourceId}:${page.batch}:${page.index}"
    }
    return builder.memoryCacheKey("manga:$id:color:${colorModel.name}")
        .transformations(ColorizeTransformation(context, colorModel)).build()
}

@Composable
private fun ReaderPage(
    page: ReaderImage, index: Int, refresh: Int, loading: Boolean, colorModel: ColorModel?, paged: Boolean, onLoaded: () -> Unit, onFailure: () -> Unit, retry: () -> Unit
) {
    val context = LocalContext.current
    val plain = when (page) {
        is RemotePage -> mangaImageModel(page.url, page.referer)
        is ExtensionPage -> remember(context, page) { page.imageRequest(context) }
    }
    val model = remember(plain, colorModel) { pageModel(context, page, plain, colorModel) }
    var ratio by remember(page) { mutableFloatStateOf(0.7f) }
    key(refresh, page, colorModel) {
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
                    onError = {
                        if (page is ExtensionPage) {
                            android.util.Log.w("KAnimeExtensions",
                                "Reader page ${index + 1} failed: ${it.result.throwable.javaClass.simpleName}")
                        }
                        failed = true
                        onFailure()
                    }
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
