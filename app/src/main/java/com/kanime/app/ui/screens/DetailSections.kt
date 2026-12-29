package com.kanime.app.ui.screens

import androidx.compose.runtime.produceState
import com.kanime.app.data.api.TmdbApi
import com.kanime.app.data.api.YouTubePreviewApi
import com.kanime.app.data.anilist.target

import com.kanime.app.ui.theme.liquidPanelGlass
import com.kanime.app.ui.theme.liquidControlColor
import com.kanime.app.ui.theme.GlassTone
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ExtensionOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import androidx.compose.foundation.lazy.rememberLazyListState
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.download.AutoDownloadSubscription
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.SmartDownloadCleanup
import com.kanime.app.data.download.SmartDownloadPreferences
import com.kanime.app.data.download.SmartDownloadRequest
import com.kanime.app.data.download.SmartDownloadWorkerScheduler
import com.kanime.app.data.download.selectNextEpisodesToDownload
import com.kanime.app.data.notify.EpisodeAlertPreferences
import com.kanime.app.data.notify.EpisodeAlerts
import com.kanime.app.ui.components.SmartDownloadSheet
import com.kanime.app.data.download.DownloadIds
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.AnimeExtras
import com.kanime.app.data.model.Episode
import com.kanime.app.data.model.MalCharacter
import com.kanime.app.data.model.MalCharacterDetails
import com.kanime.app.data.model.MalLink
import com.kanime.app.data.model.MalPicture
import com.kanime.app.data.model.MalRecommendation
import com.kanime.app.data.model.MalTheme
import com.kanime.app.data.model.MalVideo
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.extension.EXT_PREFIX
import com.kanime.app.data.extension.extensionTitleCandidates
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.components.AnimeDateFormatter
import com.kanime.app.ui.components.EmptyStateView
import com.kanime.app.ui.components.EpisodeCard
import com.kanime.app.ui.components.EpisodeActionsSheet
import com.kanime.app.ui.components.EpisodeCountdownChip
import com.kanime.app.ui.components.EpisodeCountdownFormatter
import com.kanime.app.ui.components.EpisodeDownloadProgressIndicator
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.KanimeMediaIconButton
import com.kanime.app.ui.components.LocalKanimeSnackbar
import com.kanime.app.ui.components.MoviesSection
import com.kanime.app.ui.components.SeasonsSection
import com.kanime.app.ui.components.ShimmerBox
import com.kanime.app.ui.components.rememberSharedShimmerPhase
import com.kanime.app.ui.components.UpcomingEpisodeCountdownCard
import com.kanime.app.ui.player.InlinePlayerSlots
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowHeightSizeClass
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DetailInfoSection(
    anime: Anime,
    modifier: Modifier = Modifier
) {
    var showTechnicalDetails by remember(anime.id) { mutableStateOf(false) }

    KanimeCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(KanimeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InfoRow("Studio", anime.studio)
            anime.type?.let { InfoRow("Format", it) }
            InfoRow("Season", if (anime.year > 0) "${anime.season} ${anime.year}" else anime.season)
            InfoRow("Episodes", if (anime.episodes > 0) "${anime.episodes}" else "—")
            InfoRow("Duration", anime.duration)
            anime.rank?.let { InfoRow("Rank", "#$it") }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clickable { showTechnicalDetails = !showTechnicalDetails },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.detail_more_details),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (showTechnicalDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = IconTint.INDIGO.color
                )
            }

            AnimatedVisibility(visible = showTechnicalDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    anime.source?.let { InfoRow("Source", it) }
                    anime.aired?.let { InfoRow("Aired", it) }
                    anime.rating?.let { InfoRow("Rating", it) }
                    anime.popularity?.let { InfoRow("Popularity", "#$it") }
                    anime.members?.let { InfoRow("Members", "%,d".format(it)) }
                    anime.malId?.let { InfoRow("MAL", it.toString()) }
                    anime.anilistId?.let { InfoRow("AniList", it.toString()) }
                }
            }
        }
    }
}

@Composable
internal fun CharacterRowCard(
    character: MalCharacter,
    onClick: () -> Unit
) {
    val jpVa = character.voiceActors.firstOrNull { it.language.equals("Japanese", ignoreCase = true) }
        ?: character.voiceActors.firstOrNull()

    KanimeCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val charImgRequest = rememberBoundedImageRequest(
                    url = character.image,
                    widthDp = 48.dp,
                    heightDp = 48.dp
                )
                AsyncImage(
                    model = charImgRequest,
                    contentDescription = character.name,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    character.role?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (jpVa != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = jpVa.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp)
                        )
                        jpVa.language?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!jpVa.image.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val vaImgRequest = rememberBoundedImageRequest(
                            url = jpVa.image,
                            widthDp = 38.dp,
                            heightDp = 38.dp
                        )
                        AsyncImage(
                            model = vaImgRequest,
                            contentDescription = jpVa.name,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CharacterDetailsSheetBody(
    isLoading: Boolean,
    character: MalCharacterDetails?,
    pictures: List<MalPicture>,
    onDismiss: () -> Unit,
    onOpenAnime: (Int, String, String?) -> Unit
) {
    var showSpoilers by remember(character?.characterId) { mutableStateOf(false) }

    val maxCharacterHeight = (LocalConfiguration.current.screenHeightDp.coerceAtLeast(320) * 0.82f).dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxCharacterHeight)
    ) {
        KanimeBottomSheetHeader(
            title = character?.name ?: stringResource(R.string.detail_character_title),
            subtitle = character?.nameKanji?.takeIf { it.isNotBlank() },
            icon = Icons.Default.Person,
            onCloseClick = onDismiss,
            modifier = Modifier.padding(horizontal = KanimeSpacing.lg)
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))

        if (isLoading || character == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(KanimeSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        if (!character.image.isNullOrBlank()) {
                            val portraitRequest = rememberBoundedImageRequest(
                                url = character.image,
                                widthDp = 72.dp,
                                heightDp = 72.dp
                            )
                            AsyncImage(
                                model = portraitRequest,
                                contentDescription = character.name,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentScale = ContentScale.Crop
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            character.nameKanji?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            character.favorites?.let {
                                Text(
                                    text = "%,d favorites".format(it),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (!character.about.isNullOrBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_biography),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = character.about,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (character.spoilers.isNotEmpty()) {
                    item {
                        KanimeButton(
                            text = if (showSpoilers) {
                                stringResource(R.string.detail_spoilers_hide)
                            } else {
                                stringResource(R.string.detail_spoilers_show, character.spoilers.size)
                            },
                            icon = if (showSpoilers) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            style = KanimeButtonStyle.Tonal,
                            onClick = { showSpoilers = !showSpoilers }
                        )
                        if (showSpoilers) {
                            Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                            character.spoilers.forEach { spoiler ->
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .christmasCardFrame(MaterialTheme.shapes.small)
                                ) {
                                    Text(
                                        text = spoiler,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (pictures.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_gallery),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                            items(pictures, key = { it.image }) { pic ->
                                val picRequest = rememberBoundedImageRequest(
                                    url = pic.image,
                                    widthDp = 92.dp,
                                    heightDp = 138.dp
                                )
                                AsyncImage(
                                    model = picRequest,
                                    contentDescription = character.name,
                                    modifier = Modifier
                                        .width(92.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(MaterialTheme.shapes.small)
                                        .christmasCardFrame(MaterialTheme.shapes.small, ChristmasCardStyle.Poster)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }

                if (character.voiceActors.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_voice_actors),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            character.voiceActors.take(10).forEach { va ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                        .christmasCardFrame(MaterialTheme.shapes.small)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!va.image.isNullOrBlank()) {
                                            val vaRequest = rememberBoundedImageRequest(
                                                url = va.image,
                                                widthDp = 36.dp,
                                                heightDp = 36.dp
                                            )
                                            AsyncImage(
                                                model = vaRequest,
                                                contentDescription = va.name,
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                        Column {
                                            Text(va.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                            va.language?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (character.animeography.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.detail_animeography),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            character.animeography.take(12).forEach { entry ->
                                Surface(
                                    onClick = {
                                        entry.animeId?.let { onOpenAnime(it, entry.title, entry.image) }
                                    },
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                        .christmasCardFrame(MaterialTheme.shapes.small)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!entry.image.isNullOrBlank()) {
                                            val entryRequest = rememberBoundedImageRequest(
                                                url = entry.image,
                                                widthDp = 38.dp,
                                                heightDp = 57.dp
                                            )
                                            AsyncImage(
                                                model = entryRequest,
                                                contentDescription = entry.title,
                                                modifier = Modifier
                                                    .width(38.dp)
                                                    .aspectRatio(2f / 3f)
                                                    .clip(MaterialTheme.shapes.extraSmall),
                                                contentScale = ContentScale.Crop
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            entry.role?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = null,
                                            tint = IconTint.GREEN.color
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ThemeSongCard(
    prefix: String,
    theme: MalTheme,
    onSpotifyClick: (String) -> Unit
) {
    KanimeCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$prefix · ${theme.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (theme.artist.isNotBlank()) {
                    Text(
                        text = theme.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!theme.spotifyUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                KanimeIconButton(onClick = { onSpotifyClick(theme.spotifyUrl) }) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "Listen",
                        tint = IconTint.VIOLET.color
                    )
                }
            }
        }
    }
}

@Composable
internal fun VideoCard(
    video: MalVideo,
    onClick: () -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val cardWidth = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> if (windowSize.isCompactWidth) 180.dp else 208.dp
        KanimeWindowWidthSizeClass.Medium -> 228.dp
        KanimeWindowWidthSizeClass.Expanded -> 248.dp
    }
    val containerShape = remember {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    }
    val thumbUrl = video.youtubeId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
    val thumbRequest = rememberBoundedImageRequest(
        url = thumbUrl,
        widthDp = cardWidth,
        heightDp = cardWidth * (9f / 16f)
    )
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(containerShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(MaterialTheme.shapes.medium)
                .christmasCardFrame(MaterialTheme.shapes.medium, ChristmasCardStyle.Poster)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (thumbUrl != null) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = video.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        tint = IconTint.CORAL.color,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        Text(
            text = video.songTitle ?: video.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 6.dp)
        )
    }
}

@Composable
internal fun LinkChipSection(
    title: String,
    links: List<MalLink>,
    onLinkClick: (MalLink) -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = KanimeSpacing.sm)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = horizontalPadding)
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding)
        ) {
            links.forEach { link ->
                KanimeFilterChip(
                    label = link.name,
                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                    selected = false,
                    onClick = { onLinkClick(link) }
                )
            }
        }
    }
}

@Composable
internal fun RecommendationCard(
    rec: MalRecommendation,
    onClick: () -> Unit
) {
    val windowSize = LocalWindowSizeClass.current
    val cardWidth = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> if (windowSize.isCompactWidth) 118.dp else 132.dp
        KanimeWindowWidthSizeClass.Medium -> 146.dp
        KanimeWindowWidthSizeClass.Expanded -> 160.dp
    }
    val containerShape = remember {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
    }
    val recRequest = rememberBoundedImageRequest(
        url = rec.image,
        widthDp = cardWidth,
        heightDp = cardWidth * 1.5f
    )
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(containerShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.medium)
                .christmasCardFrame(MaterialTheme.shapes.medium, ChristmasCardStyle.Poster)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = recRequest,
                contentDescription = rec.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        Text(
            text = rec.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
