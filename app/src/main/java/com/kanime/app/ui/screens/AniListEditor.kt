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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.data.anilist.*
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.manga.ReadingHistory
import com.kanime.app.data.anilist.Target
import org.json.JSONArray

@Composable
internal fun AniListChip(target: Target, modifier: Modifier = Modifier) {
    val vm = LocalLists.current ?: return
    val a by vm.account.collectAsStateWithLifecycle()
    if (a.viewer == 0) return
    val m = remember(a.entries, a.matches, a.queue, target) { a.match(target) } ?: vm.openedMedia(target)
    val row = m?.let { a.visible(it.key) }
    val pending = m?.let { a.queue[it.key] }
    Row(modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton({
            vm.open(if (m == null) ListPage.Find(target) else ListPage.Edit(m, pending != null))
        }) {
            Text("AniList · " + (row?.caption() ?: "Add") + if (pending != null) " · Pending" else "")
        }
        if (m != null && !m.manga) TextButton({ vm.open(ListPage.Detail(m)) }) {
            Text(stringResource(R.string.anilist_extras))
        }
        if (m != null) TextButton({ vm.open(ListPage.Find(target.copy(id = null, mal = null))) }) {
            Text(stringResource(R.string.anilist_rematch))
        }
    }
}

@Composable
internal fun FindMatch(a: Account, vm: ListViewModel, target: Target) {
    val openTitle = LocalOpenListTitle.current
    var text by remember { mutableStateOf(target.title) }
    var request by remember { mutableStateOf(target) }
    var attempt by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf(emptyList<Media>()) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(request, attempt) {
        if (request.id == null && request.mal == null && request.title.isBlank()) return@LaunchedEffect
        message = "Searching…"
        results = emptyList()
        try {
            results = AniListAccount.read(a.viewer) { AniListNetwork.find(it, request) }
            message = if (results.isEmpty()) "No matches. Try another title." else "Check the format, season and year."
        } catch (_: java.io.IOException) { message = "Unable to search AniList. Try again." }
        catch (_: IllegalStateException) { message = "Reconnect to search." }
        catch (_: org.json.JSONException) { message = "AniList returned incomplete results." }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(if (target.manga) "Manga title" else "Anime title") })
            Button({ request = target.copy(title = text.trim(), id = null, mal = null); attempt++ },
                enabled = text.isNotBlank()) { Text(stringResource(R.string.ui_search)) }
            Text(message)
        }
        items(results) { m ->
            MediaRow(m, if (target.local.isEmpty()) "View details" else "Link to ${target.title}") {
                if (target.local.isEmpty()) {
                    if (request != target) {
                        vm.back()
                        vm.open(ListPage.Find(request))
                    }
                    openTitle(m)
                } else {
                    AniListAccount.link(target, m)
                    vm.back()
                    vm.open(if (m.manga) ListPage.Detail(m) else ListPage.Edit(m, m.key in a.queue))
                }
            }
        }
    }
}

private fun validDate(s: String): Boolean {
    if (s.isEmpty()) return true
    if (!s.matches(Regex("[0-9]{4}(-[0-9]{1,2}(-[0-9]{1,2})?)?"))) return false
    val parts = s.split("-").map(String::toInt)
    return runCatching {
        java.util.GregorianCalendar(parts[0], (parts.getOrNull(1) ?: 1) - 1, parts.getOrNull(2) ?: 1)
            .apply { isLenient = false }.time
    }.isSuccess
}

@Composable
internal fun EntryEditor(a: Account, vm: ListViewModel, m: Media, review: Boolean) {
    // Keep the version that was visible when editing started for optimistic concurrency checks.
    val original = remember { a.entries[m.key] ?: Entry(m) }
    val queued = remember { a.queue[m.key] }
    val base = remember { if (review && queued?.issue?.startsWith("Changed") == true) original else queued?.base ?: original }
    val values = remember { mutableStateMapOf<String, String>().apply {
        putAll(base.fields)
        if (base.entryId == 0) put("status", "PLANNING")
        if (queued != null) putAll(queued.changes)
    } }
    var removing by remember { mutableStateOf(false) }
    val labels = statusLabels(m.manga)
    val maxScore = when (a.scale) {
        "POINT_100" -> 100
        "POINT_5" -> 5
        "POINT_3" -> 3
        else -> 10
    }
    val fields = linkedMapOf("progress" to if (m.manga) "Chapters read" else "Episodes watched",
        "score" to "Score out of $maxScore", "repeat" to if (m.manga) "Rereads" else "Rewatches")
    if (m.manga) fields["progressVolumes"] = "Volumes read"
    val changes = values.filter { (k, v) -> base.fields[k] != v }.toMutableMap()
    val score = values["score"]?.toDoubleOrNull() ?: if ("score" in values) -1.0 else 0.0
    if ("score" in changes) {
        if (score == base.score) changes.remove("score") else changes["score"] = score.toString()
    }
    val scoreValid = score in 0.0..maxScore.toDouble() && if (a.scale == "POINT_10_DECIMAL")
        score * 10 % 1.0 == 0.0 else score % 1.0 == 0.0
    val valid = scoreValid && fields.keys.filter { it != "score" }.all {
        it !in values || (values[it]?.toIntOrNull() ?: -1) >= 0
    } && (m.count == 0 || (values["progress"]?.toIntOrNull() ?: 0) <= m.count) &&
        listOf("startedAt","completedAt").all { it !in changes || validDate(values[it].orEmpty()) }
    val history by WatchHistoryStore.historyFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val local by produceState<String?>(null, history) {
        value = if (m.manga) ReadingHistory.entries(context, true, 200).orEmpty()
            .firstOrNull { a.match(it.series.target())?.key == m.key }
            ?.let { "Chapter ${it.chapter.number} · Page ${it.page + 1}" }
        else history.firstOrNull { a.match(it.anime.target())?.key == m.key }?.let { "Episode ${it.episodeNumber}" }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(m.title, style = MaterialTheme.typography.titleLarge)
        Text("AniList · " + if (original.entryId == 0) "Not listed" else original.caption())
        local?.let { Text("On this device · $it") }
        if (queued != null) {
            Text(queued.issue.ifBlank { "Waiting to sync" }, color = MaterialTheme.colorScheme.primary)
            queued.changes.forEach { (k, v) -> Text("$k · ${original.fields[k] ?: "—"} → $v") }
        }
        ListChoices(labels.values.toList(), labels[values["status"]].orEmpty()) { choice ->
            values["status"] = labels.entries.first { it.value == choice }.key
        }
        fields.forEach { (k, label) ->
            val v = values[k].orEmpty()
            OutlinedTextField(if (k == "score" && a.scale != "POINT_10_DECIMAL") v.removeSuffix(".0") else v,
                { input -> values[k] = input }, Modifier.fillMaxWidth(), label = { Text(label) },
                singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = if (k == "score") androidx.compose.ui.text.input.KeyboardType.Decimal
                    else androidx.compose.ui.text.input.KeyboardType.Number))
        }
        if (a.scale == "POINT_3") Text(stringResource(R.string.ui_1_disliked_2_neutral_3_liked))
        listOf("startedAt" to "Started", "completedAt" to "Finished").forEach { (k, label) ->
            OutlinedTextField(values[k].orEmpty(), { values[k] = it }, Modifier.fillMaxWidth(),
                label = { Text("$label · YYYY-MM-DD") }, singleLine = true)
        }
        OutlinedTextField(values["notes"].orEmpty(), { values["notes"] = it }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ui_notes)) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(values["private"].toBoolean(), { values["private"] = it.toString() })
            Text(stringResource(R.string.ui_private_entry))
        }
        val memberships = values["customLists"]?.let { JSONArray(it).strings() }.orEmpty()
        (if (m.manga) a.mangaLists else a.animeLists).forEach { name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(name in memberships, { enabled ->
                    values["customLists"] = JSONArray((if (enabled) memberships + name else memberships - name).sorted()).toString()
                })
                Text(name)
            }
        }
        TrackingMode(a, m.key, "Tracking for this title", inherit = true)
        if (!valid) Text(stringResource(R.string.ui_check_progress_score_and_dates), color = MaterialTheme.colorScheme.error)
        Button({
            AniListAccount.edit(a.viewer, Pending(base, changes, scale = a.scale))
            vm.back()
        }, enabled = valid && changes.isNotEmpty() && a.queue[m.key] == queued) {
            Text(if (original.entryId == 0) "Add to AniList" else "Save to AniList")
        }
        if (original.entryId != 0) TextButton({ removing = true }) { Text(stringResource(R.string.ui_remove_from_anilist)) }
    }
    if (removing) AlertDialog(onDismissRequest = { removing = false },
        title = { Text("Remove ${m.title} from AniList?") },
        text = { Text(stringResource(R.string.ui_your_local_bookmark_and_history_will_rem)) },
        confirmButton = { TextButton({
            AniListAccount.edit(a.viewer, Pending(original, emptyMap(), delete = true))
            vm.back()
        }) { Text(stringResource(R.string.explore_remove_recent)) } }, dismissButton = { TextButton({ removing = false }) { Text(stringResource(R.string.action_cancel)) } })
}
