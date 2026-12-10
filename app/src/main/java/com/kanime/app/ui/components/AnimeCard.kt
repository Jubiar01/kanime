package com.kanime.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.model.Anime
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalChristmasTheme
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import java.util.Locale

/**
 * Minimalist Material 3 poster card with bounded image decoding, tonal badges,
 * 2-line aligned title, and merged semantics.
 */
@Composable
fun AnimeCard(
    anime: Anime,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) {
        configuration.locales[0] ?: Locale.getDefault()
    }
    val windowSize = LocalWindowSizeClass.current
    val fontScale = LocalDensity.current.fontScale
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f

    val isLargeFont = fontScale >= 1.35f
    val cardContainerShape = remember {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    }
    val titleStyle = remember(windowSize.widthSizeClass, windowSize.isCompactWidth) {
        when {
            windowSize.isCompactWidth -> Pair(13.sp, 18.sp)
            windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact -> Pair(13.5.sp, 19.sp)
            else -> Pair(14.5.sp, 20.sp)
        }
    }

    val formattedScore = remember(anime.score, locale) {
        if (anime.score > 0.0) String.format(locale, "%.1f", anime.score) else null
    }
    val isAiring = remember(anime.status) { AnimeDateFormatter.isAiringStatus(anime.status) }

    val pillBg = if (isDark) {
        colorScheme.surfaceContainerLowest.copy(alpha = 0.86f)
    } else {
        colorScheme.inverseSurface.copy(alpha = 0.84f)
    }
    val pillFg = if (isDark) colorScheme.onSurface else colorScheme.inverseOnSurface
    val starTint = when {
        LocalChristmasTheme.current -> Color(0xFFFFD06E)
        isDark -> colorScheme.tertiary
        else -> colorScheme.inversePrimary
    }

    val scoreCd = formattedScore?.let { stringResource(R.string.card_cd_score, it) }
    val episodesCd = if (anime.episodes > 0) stringResource(R.string.card_cd_episodes, anime.episodes) else null
    val airingCd = if (isAiring) stringResource(R.string.card_cd_airing) else null
    val cardSemantics = remember(anime.title, scoreCd, episodesCd, airingCd) {
        listOfNotNull(anime.title, airingCd, scoreCd, episodesCd).joinToString(", ")
    }

    val coverRequest = rememberBoundedImageRequest(
        url = anime.coverUrl,
        widthDp = 176.dp,
        heightDp = 264.dp
    )

    Column(
        modifier = modifier
            .clip(cardContainerShape)
            .semantics(mergeDescendants = true) {
                contentDescription = cardSemantics
            }
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.large)
                .christmasCardFrame(MaterialTheme.shapes.large, ChristmasCardStyle.Poster)
                .background(colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = coverRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            if (formattedScore != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(KanimeSpacing.sm)
                        .clip(PillShape)
                        .background(pillBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = starTint,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = formattedScore,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = pillFg
                    )
                }
            }

            if (anime.episodes > 0 || isAiring) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(KanimeSpacing.sm)
                        .clip(PillShape)
                        .background(pillBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isAiring) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isDark) colorScheme.primary else colorScheme.inversePrimary)
                        )
                    }
                    if (anime.episodes > 0) {
                        Text(
                            text = stringResource(R.string.card_ep_count, anime.episodes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = pillFg
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(KanimeSpacing.sm))

        Text(
            text = anime.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = titleStyle.first,
                lineHeight = titleStyle.second,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.1).sp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Proportional,
                    trim = LineHeightStyle.Trim.None
                )
            ),
            color = colorScheme.onSurface,
            minLines = 2,
            maxLines = if (isLargeFont) 3 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
        )
    }
}

@Preview(name = "AnimeCard Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "AnimeCard Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "AnimeCard Font 2.0x Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, fontScale = 2.0f, device = Devices.PHONE)
@Composable
private fun AnimeCardVariantsPreview() {
    val base = AnimeRepository.sampleAnimes.first()
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimeCard(
                    anime = base.copy(id = "short", title = "Frieren", status = "Completed"),
                    modifier = Modifier.width(148.dp),
                    onClick = {}
                )
                AnimeCard(
                    anime = base.copy(
                        id = "airing",
                        title = "That Time I Got Reincarnated as a Slime: Visions of Coleus",
                        status = "Airing"
                    ),
                    modifier = Modifier.width(148.dp),
                    onClick = {}
                )
            }
        }
    }
}
