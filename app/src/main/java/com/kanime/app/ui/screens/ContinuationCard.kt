package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.BuildConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.api.AniListApi
import com.kanime.app.data.manga.*
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode

@Composable
internal fun storyItems(
    anime: Anime, episodes: List<Episode>, tab: Int, requested: String?,
    request: (String?) -> Unit, select: (Int) -> Unit, allowContinuation: Boolean,
    manga: @Composable (Continuation?) -> (LazyListScope.() -> Unit)
): LazyListScope.() -> Unit {
    if (!BuildConfig.MANGA_CONTINUATIONS || tab !in 0..1) return if (tab == 1) manga(null) else ({})
    val context = LocalContext.current
    val store = remember(context) { ContinuationStore(context) }
    val revision by ContinuationStore.revision.collectAsStateWithLifecycle()
    val watched by WatchHistoryStore.watchedEpisodeKeysFlow.collectAsStateWithLifecycle()
    val hidden = remember(revision, anime.id) { store.hidden(anime.id) }
    val saved = remember(revision, anime.id) { store.contains(anime.id) }
    val eligible = remember(anime, episodes, watched) { ContinuationResolver.eligible(anime, episodes, watched) }
    val mapping = remember(anime, eligible, requested) {
        if (eligible || requested != null) ContinuationResolver.resolve(anime,store.records) else null
    }
    val pending = mapping?.takeIf { allowContinuation &&
        (requested == it.chapter || requested == it.earlier && it.earlier.isNotEmpty()) }
        ?.let { if (requested == it.chapter) it else it.copy(chapter = it.earlier, earlier = "") }
    val content = if (tab == 1) manga(pending) else null
    val browse = eligible && mapping == null && (anime.source?.lowercase() in setOf("manga", "web manga", "4-koma manga") ||
        AniListApi.hasCachedMangaRelation(anime.anilistId, anime.malId)) &&
        store.records.none { it.anime == anime.anilistId || it.mal == anime.malId }
    fun open(chapter: String?) {
        request(chapter)
        select(1)
    }
    return {
        if (tab == 1) {
            if (hidden) item("restore_story") {
                TextButton({ store.hide(anime.id,false) }) { Text(stringResource(R.string.ui_show_continue_the_story_again)) }
            }
            if (requested != null) item("cancel_story") {
                TextButton({ request(null) }) {
                    Text(when {
                        !allowContinuation -> "Close playback to continue · Cancel"
                        pending == null -> "Recommendation changed · Cancel"
                        else -> "Chapter $requested requested · Cancel"
                    })
                }
            }
            content?.invoke(this)
        } else if (allowContinuation && eligible && !hidden && (mapping != null || browse)) {
            item("continue_story") {
                Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.ui_continue_the_story), style = MaterialTheme.typography.titleLarge)
                        if (mapping != null) {
                            Text(mapping.label)
                            if (mapping.note.isNotBlank()) Text(mapping.note)
                            Button({ open(mapping.chapter) }) { Text(stringResource(R.string.ui_read_manga)) }
                            if (mapping.earlier.isNotBlank()) TextButton({ open(mapping.earlier) }) {
                                Text("Start at Chapter ${mapping.earlier} for skipped material")
                            }
                            OutlinedButton({ store.save(anime,mapping) }, enabled = !saved) {
                                Text(if (saved) "Saved for later" else "Save Later")
                            }
                        } else Button({ open(null) }) { Text(stringResource(R.string.ui_browse_related_manga)) }
                        TextButton({ store.hide(anime.id,true) }) { Text(stringResource(R.string.watch_together_episode_request_dismiss)) }
                    }
                }
            }
        }
    }
}
