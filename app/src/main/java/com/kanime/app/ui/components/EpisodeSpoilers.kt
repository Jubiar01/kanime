package com.kanime.app.ui.components

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore

internal class EpisodeSpoilers(
    private val enabled: Boolean = false,
    private val visibleEpisodes: Set<String> = emptySet(),
    val reveal: (String, Int) -> Unit = { _, _ -> }
) {
    fun hides(animeId: String, episodeNumber: Int): Boolean =
        enabled && WatchHistoryStore.positionKey(animeId, episodeNumber) !in visibleEpisodes
}

internal val LocalEpisodeSpoilers = compositionLocalOf { EpisodeSpoilers() }

@Composable
internal fun ProvideEpisodeSpoilers(content: @Composable () -> Unit) {
    val enabled by CatalogConfig.spoilerFreeFlow.collectAsStateWithLifecycle()
    val watched by WatchHistoryStore.watchedEpisodeKeysFlow.collectAsStateWithLifecycle()
    var revealed by remember(enabled) { mutableStateOf(emptySet<String>()) }
    val spoilers = remember(enabled, watched, revealed) {
        EpisodeSpoilers(enabled, watched + revealed) { animeId, number ->
            revealed = revealed + WatchHistoryStore.positionKey(animeId, number)
        }
    }
    CompositionLocalProvider(LocalEpisodeSpoilers provides spoilers, content = content)
}

@Composable
internal fun RevealEpisodeButton(animeId: String, number: Int, modifier: Modifier = Modifier) {
    val spoilers = LocalEpisodeSpoilers.current
    val label = stringResource(R.string.episode_reveal_details, number)
    TextButton(
        onClick = { spoilers.reveal(animeId, number) },
        modifier = modifier.semantics { contentDescription = label }
    ) {
        Text(stringResource(R.string.episode_reveal))
    }
}
