package com.kanime.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.Episode
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.theme.KAnimeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class EpisodeSpoilersUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun revealShowsOnlyOneEpisodeAndCompletionUnlocksTheOther() {
        val anime = AnimeRepository.sampleAnimes.first().copy(id = "spoiler-ui-test")
        val first = Episode("e1", 1, "First secret title", "24m", "", summary = "First secret summary")
        val second = first.copy(id = "e2", episodeNumber = 2, title = "Second secret title", summary = "Second secret summary")
        CatalogConfig.init(ApplicationProvider.getApplicationContext())
        WatchHistoryStore.init(ApplicationProvider.getApplicationContext())
        CatalogConfig.setSpoilerFree(true)
        compose.setContent {
            KAnimeTheme {
                ProvideEpisodeSpoilers {
                    Column {
                        for (ep in listOf(first, second)) {
                            EpisodeCard(ep, onClick = { error("Reveal started playback") }, animeId = anime.id)
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Episode 1").assertExists()
        compose.onNodeWithText(first.title).assertDoesNotExist()
        compose.onNodeWithText(first.summary!!).assertDoesNotExist()
        compose.onNodeWithContentDescription("Reveal episode 1 details").performClick()
        compose.onNodeWithText(first.title).assertExists()
        compose.onNodeWithText(first.summary).assertExists()
        compose.onNodeWithText(second.title).assertDoesNotExist()
        compose.onNodeWithText(second.summary!!).assertDoesNotExist()
        compose.runOnIdle { WatchHistoryStore.recordProgress(anime, second, 1_440_000, 1_440_000) }
        compose.onNodeWithText(second.title).assertExists()
        compose.onNodeWithText(second.summary).assertExists()

        compose.runOnIdle { CatalogConfig.setSpoilerFree(false) }
        compose.waitForIdle()
        compose.runOnIdle { CatalogConfig.setSpoilerFree(true) }
        compose.onNodeWithText(first.title).assertDoesNotExist()
        compose.onNodeWithContentDescription("Reveal episode 1 details").assertExists()
        compose.onNodeWithText(second.title).assertExists()
    }
}
