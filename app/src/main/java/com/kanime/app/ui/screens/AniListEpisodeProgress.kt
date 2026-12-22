package com.kanime.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.R
import com.kanime.app.data.anilist.Entry
import com.kanime.app.data.anilist.Target
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.model.Episode
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import com.kanime.app.ui.theme.PillShape

internal data class AniListEpisodeProgress(
    val entry: Entry,
    val nextNumber: Int?,
    val episode: Episode?,
    val pending: Boolean = false,
    val expired: Boolean = false
) {
    // Prefer newer local playback when sync is behind. The card still offers the AniList episode.
    fun playTarget(local: ResumeTarget?, progress: Map<Int, EpisodeProgress>): ResumeTarget? {
        val next = episode ?: return local
        if (entry.status != "REPEATING" && local != null && !local.episode.isSpecial &&
            local.episode.episodeNumber > next.episodeNumber
        ) return local
        return ResumeTarget(next, entry.progress > 0 || progress[next.episodeNumber]?.isInProgress == true)
    }
}

internal fun Entry.episodeProgress(episodes: List<Episode>): AniListEpisodeProgress {
    val number = (progress + 1).takeIf {
        !media.manga && it > 0 && status in setOf("CURRENT", "REPEATING", "PAUSED", "PLANNING") &&
            (media.count <= 0 || it <= media.count)
    }
    // Plugins can include fractional specials, gaps or duplicate episode numbers.
    val next = number?.let { n -> episodes.singleOrNull { !it.isSpecial && it.episodeNumber == n } }
    return AniListEpisodeProgress(this, number, next)
}

@Composable
internal fun rememberAniListProgress(target: Target, episodes: List<Episode>): AniListEpisodeProgress? {
    val vm = LocalLists.current ?: return null
    val account by vm.account.collectAsStateWithLifecycle()
    if (account.viewer == 0) return null
    val media = remember(account.entries, account.matches, account.queue, target) {
        account.match(target)
    } ?: vm.openedMedia(target) ?: return null
    val pending = account.queue[media.key]
    if (pending?.delete == true) return null
    // Unconfirmed progress and conflicted changes must not silently advance the play button.
    val entry = account.visible(media.key) ?: return null
    return remember(entry, episodes, pending, account.expired) {
        entry.episodeProgress(episodes).copy(pending = pending != null, expired = account.expired)
    }
}

@Composable
internal fun AniListProgressCard(
    tracking: AniListEpisodeProgress,
    checking: Boolean,
    offline: Boolean,
    playing: Int?,
    onPlay: (Episode) -> Unit,
    onEdit: () -> Unit,
    onExtras: () -> Unit,
    onRematch: () -> Unit,
    onChangeSource: () -> Unit,
    modifier: Modifier = Modifier
) {
    val entry = tracking.entry
    val count = entry.media.count
    val colors = MaterialTheme.colorScheme
    var menu by remember(entry.media.key) { mutableStateOf(false) }
    KanimeCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val status = statusLabels(false)[entry.status]
                    Text(listOfNotNull("AniList", status).joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium, color = colors.primary)
                    val progress = if (count > 0) stringResource(R.string.anilist_episode_count, entry.progress, count)
                        else stringResource(R.string.anilist_watched_count, entry.progress)
                    Text(if (entry.score > 0) "$progress · ★ ${entry.score}" else progress,
                        style = MaterialTheme.typography.bodyMedium)
                    if (tracking.pending || tracking.expired) {
                        Text(stringResource(if (tracking.expired) R.string.anilist_cached else R.string.anilist_pending),
                            style = MaterialTheme.typography.labelMedium, color = colors.tertiary)
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, stringResource(if (tracking.pending) R.string.anilist_review else R.string.anilist_edit))
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.anilist_options))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.anilist_extras)) },
                            onClick = { menu = false; onExtras() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.anilist_rematch)) },
                            onClick = { menu = false; onRematch() })
                    }
                }
            }
            if (count > 0) {
                LinearProgressIndicator(
                    progress = { (entry.progress.toFloat() / count).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(PillShape),
                    trackColor = colors.surfaceContainerHighest
                )
            }
            val number = tracking.nextNumber
            val episode = tracking.episode
            when {
                number == null -> Unit
                playing == number -> Text(stringResource(R.string.anilist_playing, number))
                checking -> Text(stringResource(R.string.anilist_checking, number))
                episode != null -> KanimeTonalButton(onClick = { onPlay(episode) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (entry.progress == 0) R.string.detail_play_ep
                        else R.string.anilist_continue, number))
                }
                entry.media.release == "NOT_YET_RELEASED" || (entry.media.next in 1..number &&
                    entry.media.airing > System.currentTimeMillis() / 1000L) ->
                    Text(stringResource(R.string.anilist_upcoming, number), color = colors.onSurfaceVariant)
                else -> {
                    Text(stringResource(if (offline) R.string.anilist_not_downloaded
                        else R.string.anilist_unavailable, number), color = colors.onSurfaceVariant)
                    KanimeTextButton(onClick = onChangeSource) {
                        Text(stringResource(if (offline) R.string.anilist_view_all else R.string.anilist_choose_source))
                    }
                }
            }
        }
    }
}
