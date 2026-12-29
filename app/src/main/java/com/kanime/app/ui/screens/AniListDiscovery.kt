package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.data.anilist.*
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.ui.viewmodel.AnimeViewModel

import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryEntry
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.SectionHeader
import com.kanime.app.ui.theme.KanimeSpacing

@Composable
internal fun ListHome(history: List<WatchHistoryEntry>, shelf: ReadingShelf?, pad: androidx.compose.ui.unit.Dp) {
    val vm = LocalLists.current ?: return
    val openTitle = LocalOpenListTitle.current
    val a by vm.account.collectAsStateWithLifecycle()
    if (a.viewer == 0) return
    val sections = remember(a.entries, a.queue, a.matches, history, shelf?.entries) {
        val resume = history.mapNotNull { a.match(it.anime.target())?.key }.toSet() +
            shelf?.entries.orEmpty().mapNotNull { a.match(it.series.target())?.key }
        val rows = (a.entries.keys + a.queue.keys).mapNotNull(a::visible).sortedByDescending { it.updated }
        val watching = rows.filter { it.status == "CURRENT" || it.status == "REPEATING" }
        val now = System.currentTimeMillis() / 1000
        listOf(
            "Next up" to watching.filter { it.media.key !in resume && it.media.release != "NOT_YET_RELEASED" &&
                (it.media.count == 0 || it.progress < it.media.count) &&
                (it.media.next == 0 || it.progress + 1 < it.media.next || now >= it.media.airing) },
            "New episodes" to watching.filter { !it.media.manga && it.media.next > 1 &&
                it.progress + 1 < it.media.next && it.media.airing > now },
            "Planning" to rows.filter { it.status == "PLANNING" }
        )
    }
    Column {
        // Updates that are simply uploading need no action, so only ask about the rest.
        val review = a.queue.values.count { it.issue.isNotEmpty() }
        if (review > 0) KanimeCard(Modifier.fillMaxWidth().padding(horizontal = pad),
            onClick = { vm.open(ListPage.Changes) }) {
            Text(if (review == 1) "1 AniList update needs your review" else "$review AniList updates need your review",
                Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
        }
        if (a.home) sections.forEach { (heading, rows) ->
            if (rows.isNotEmpty()) {
                SectionHeader(
                    title = heading,
                    actionLabel = "See all",
                    onActionClick = {
                        // Open the manga tab only for an all-manga row, filtered to the row's status.
                        vm.openLibrary(rows.all { it.media.manga })
                        vm.filter = statusLabels(vm.manga).getValue(if (heading == "Planning") "PLANNING" else "CURRENT")
                    },
                    modifier = Modifier.padding(horizontal = (pad - KanimeSpacing.lg).coerceAtLeast(0.dp))
                )
                LazyRow(contentPadding = PaddingValues(horizontal = pad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(rows.take(16), key = { it.media.key }) { item ->
                        val m = item.media
                        Box(Modifier.width(116.dp)) {
                            SavedPoster(m.anime(), 116.dp, { openTitle(m) }, null,
                                if (item.status == "PLANNING") m.format else
                                    (if (m.manga) "Chapter " else "Episode ") + (item.progress + 1) +
                                        (item.newReleases().takeIf { it > 0 }?.let { " · $it new" } ?: ""))
                            if (item.status != "PLANNING" && m.count > 0) LinearProgressIndicator(
                                progress = { (item.progress.toFloat() / m.count).coerceIn(0f, 1f) },
                                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MediaPanel(a: Account, vm: ListViewModel, media: Media, anime: AnimeViewModel) {
    val row = a.visible(media.key)
    val m = row?.media ?: media
    val history by WatchHistoryStore.historyFlow.collectAsStateWithLifecycle()
    val resume = history.firstOrNull { a.match(it.anime.target())?.key == m.key }
    var section by remember { mutableStateOf(if (m.manga) "Chapters" else "Relations") }
    val mangaItems = if (m.manga && section == "Chapters") {
        mangaTabItems(m.anime(), false, {}, { vm.reset(); anime.openPlugins(true) }, false,
            pending = null, consume = {}, standalone = m,
            nextChapter = row?.takeIf { it.status == "CURRENT" }?.progress?.plus(1), pause = {})
    } else null
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            MediaRow(m, (row?.caption() ?: "Add to AniList") + if (m.key in a.queue) " · Pending" else "") {
                vm.open(ListPage.Edit(m, m.key in a.queue))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!m.manga && resume != null && !resume.isNearlyFinished) {
                    OutlinedButton({ vm.back(); anime.resumeFromHistory(resume) }) {
                        Text("Resume ${resume.episodeNumber} locally")
                    }
                }
                OutlinedButton({ vm.open(ListPage.Edit(m, m.key in a.queue)) }) {
                    Text(if (row == null) "Add to list" else "Edit entry")
                }
            }
            ListChoices((if (m.manga) listOf("Chapters") else emptyList()) +
                listOf("Relations", "Recommendations", "Characters", "Staff"), section) { section = it }
        }
        if (mangaItems != null) mangaItems()
        else item { DiscoveryResults(a, vm, section, m) }
    }
}

@Composable
internal fun SocialPanel(a: Account, vm: ListViewModel) {
    val section = vm.profileSection
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AniListIdentity(a, vm)
        ListChoices(listOf("Favorites", "Recent", "Following", "Notifications"), section) { vm.profileSection = it }
        DiscoveryResults(a, vm, section, null)
    }
}

private data class DiscoveryRow(val media: Media?, val text: String)

private fun discover(token: String, viewer: Int, section: String, m: Media?): List<DiscoveryRow> {
    val fields = AniListNetwork.mediaFields
    val part = when (section) {
        "Favorites" -> "Viewer { favourites { anime(perPage:12) { nodes { $fields } } manga(perPage:12) { nodes { $fields } } } }"
        "Recent", "Following" -> {
            val who = if (section == "Recent") "userId:$viewer" else "isFollowing:true"
            "Page(perPage:20) { activities($who,sort:ID_DESC) { ... on ListActivity { user { name } status progress media { $fields } } } }"
        }
        "Notifications" -> """Page(perPage:20) { notifications(resetNotificationCount:false) { __typename
            ... on AiringNotification { episode media { $fields } }
            ... on FollowingNotification { user { name } }
            ... on RelatedMediaAdditionNotification { media { $fields } }
        } }"""
        "Relations" -> "Media(id:${m!!.id}) { relations { nodes { $fields } } }"
        "Recommendations" -> "Media(id:${m!!.id}) { recommendations(perPage:12, sort:RATING_DESC) { nodes { mediaRecommendation { $fields } } } }"
        "Characters" -> "Media(id:${m!!.id}) { characters(perPage:15, sort:ROLE) { nodes { name { full } } } }"
        else -> "Media(id:${m!!.id}) { staff(perPage:15) { nodes { name { full } } } }"
    }
    val data = AniListNetwork.request(token, "query { $part }")
    return when (section) {
        "Favorites" -> listOf("anime", "manga").flatMap { kind ->
            data.getJSONObject("Viewer").getJSONObject("favourites").getJSONObject(kind)
                .optJSONArray("nodes").objects().map { DiscoveryRow(Media.parse(it), "Favorite") }
        }
        "Recent", "Following", "Notifications" -> {
            val notifications = section == "Notifications"
            data.getJSONObject("Page").optJSONArray(if (notifications) "notifications" else "activities").objects()
                .mapNotNull { item ->
                    val media = item.optJSONObject("media")?.let(Media::parse)
                    if (media == null && !notifications) return@mapNotNull null
                    val user = item.optJSONObject("user")?.str("name").orEmpty()
                    val label = if (notifications) when (item.str("__typename")) {
                        "AiringNotification" -> "Episode ${item.optInt("episode")} aired"
                        "FollowingNotification" -> "$user followed you"
                        "RelatedMediaAdditionNotification" -> "Related title added"
                        else -> item.str("__typename").removeSuffix("Notification")
                            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                    } else "$user · ${item.str("status")} ${item.str("progress")}"
                    DiscoveryRow(media, label)
                }
        }
        else -> data.getJSONObject("Media").getJSONObject(section.lowercase()).optJSONArray("nodes").objects()
            .mapNotNull { o ->
                when (section) {
                    "Characters", "Staff" -> DiscoveryRow(null, o.getJSONObject("name").str("full"))
                    "Recommendations" -> o.optJSONObject("mediaRecommendation")?.let { DiscoveryRow(Media.parse(it), "Recommended") }
                    else -> DiscoveryRow(Media.parse(o), "Related title")
                }
            }
    }
}

@Composable
private fun DiscoveryResults(a: Account, vm: ListViewModel, section: String, media: Media?) {
    val openTitle = LocalOpenListTitle.current
    var retry by remember { mutableIntStateOf(0) }
    val spoilerFree by CatalogConfig.spoilerFreeFlow.collectAsStateWithLifecycle()
    var reveal by remember(section) { mutableStateOf(false) }
    if (spoilerFree && section in listOf("Following", "Notifications", "Characters", "Relations") && !reveal) {
        OutlinedButton({ reveal = true }) { Text(stringResource(R.string.ui_show_possible_spoilers)) }
        return
    }
    var rows by remember(section) { mutableStateOf<List<DiscoveryRow>?>(null) }
    var failed by remember(section) { mutableStateOf(false) }
    LaunchedEffect(section, retry) {
        failed = false
        try { rows = AniListAccount.read(a.viewer) { discover(it, a.viewer, section, media) } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            failed -> TextButton({ retry++ }) { Text(stringResource(R.string.ui_could_not_load_retry)) }
            rows == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            rows.isNullOrEmpty() -> Text(stringResource(R.string.ui_nothing_here_yet))
            else -> rows.orEmpty().forEach { row ->
                if (row.media == null) Text(row.text, Modifier.padding(vertical = 8.dp))
                else MediaRow(row.media, row.text) { openTitle(row.media) }
            }
        }
    }
}
