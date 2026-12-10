package com.kanime.app.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.LocalChristmasTheme
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.data.model.Anime
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.absoluteValue

/**
 * Adaptive Material 3 Hero Carousel with GPU-only scroll parallax and clean tonal scrims.
 */
@Composable
fun HeroBannerCarousel(
    animes: List<Anime>,
    watchlistIds: Set<String>,
    onWatchClick: (Anime) -> Unit,
    onToggleWatchlist: (String) -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true
) {
    if (animes.isEmpty()) return

    val windowSize = LocalWindowSizeClass.current
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val items = remember(animes) { animes.take(10) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size })
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(items.size, isDragged, reducedMotion, isActive) {
        if (!isActive || items.size <= 1 || isDragged || reducedMotion) return@LaunchedEffect
        while (true) {
            delay(6_000L)
            if (!pagerState.isScrollInProgress && items.size > 1) {
                val nextPage = (pagerState.currentPage + 1) % items.size
                pagerState.animateScrollToPage(
                    page = nextPage,
                    animationSpec = tween(
                        durationMillis = 520,
                        easing = KanimeMotion.Emphasized
                    )
                )
            }
        }
    }

    val horizontalPadding = windowSize.horizontalPadding
    val pageSize = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> PageSize.Fill
        KanimeWindowWidthSizeClass.Medium -> PageSize.Fixed((windowSize.screenWidthDp * 0.76f).dp.coerceIn(400.dp, 560.dp))
        KanimeWindowWidthSizeClass.Expanded -> PageSize.Fixed(560.dp)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalPager(
            state = pagerState,
            pageSize = pageSize,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            pageSpacing = KanimeSpacing.md,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapPositionalThreshold = 0.35f
            ),
            key = { index -> items[index].id },
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val anime = items[page]
            HeroBanner(
                anime = anime,
                rank = page + 1,
                isInWatchlist = watchlistIds.contains(anime.id),
                onWatchClick = { onWatchClick(anime) },
                onToggleWatchlist = { onToggleWatchlist(anime.id) },
                pageOffsetProvider = {
                    (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        if (!reducedMotion) {
                            val rawOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = rawOffset.absoluteValue.coerceIn(0f, 1f)
                            val scale = lerp(0.96f, 1.0f, 1f - absOffset)
                            scaleX = scale
                            scaleY = scale
                            alpha = lerp(0.80f, 1.0f, 1f - absOffset)
                        }
                    }
            )
        }

        if (items.size > 1) {
            val activePage by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
            Spacer(modifier = Modifier.height(KanimeSpacing.md))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(items.size) { idx ->
                    val isSelected = activePage == idx
                    val dotWidth by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 6.dp,
                        animationSpec = KanimeMotion.dotSpring(),
                        label = "HeroDot"
                    )
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                            .clickable {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(
                                        page = idx,
                                        animationSpec = tween(
                                            durationMillis = KanimeMotion.Medium3,
                                            easing = KanimeMotion.Emphasized
                                        )
                                    )
                                }
                            }
                    )
                }
            }
        }
    }
}

@Composable
fun HeroBanner(
    anime: Anime,
    isInWatchlist: Boolean,
    onWatchClick: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    pageOffsetProvider: (() -> Float)? = null
) {
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) { configuration.locales[0] ?: Locale.getDefault() }
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val colorScheme = MaterialTheme.colorScheme
    val windowSize = LocalWindowSizeClass.current
    val cardShape = MaterialTheme.shapes.extraLarge
    val christmas = LocalChristmasTheme.current

    val bannerHeight = when {
        windowSize.screenHeightDp < 480 -> 240.dp
        windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Expanded -> 330.dp
        else -> 296.dp
    }

    val bannerModel = rememberBoundedImageRequest(
        url = anime.bannerUrl.ifBlank { anime.coverUrl },
        widthDp = windowSize.screenWidthDp.dp.coerceAtMost(640.dp),
        heightDp = bannerHeight
    )
    val formattedScore = remember(anime.score, locale) {
        if (anime.score > 0.0) String.format(locale, "%.1f", anime.score) else null
    }

    val bottomScrim = remember(colorScheme.surfaceContainerLow) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.40f to Color.Transparent,
            0.70f to colorScheme.surfaceContainerLow.copy(alpha = 0.78f),
            0.90f to colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
            1.0f to colorScheme.surfaceContainerLow
        )
    }

    val badgeBg = colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(bannerHeight)
            .clip(cardShape)
            .background(colorScheme.surfaceContainerLow)
            .clickable(onClick = onWatchClick)
    ) {
        AsyncImage(
            model = bannerModel,
            contentDescription = anime.title,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!reducedMotion && pageOffsetProvider != null) {
                        val offset = pageOffsetProvider()
                        scaleX = 1.06f
                        scaleY = 1.06f
                        translationX = (-offset * 28.dp.toPx()).coerceIn(-40f, 40f)
                    }
                },
            contentScale = ContentScale.Crop
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .christmasCardFrame(cardShape, ChristmasCardStyle.Hero)
                .background(bottomScrim)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(KanimeSpacing.lg)
                .padding(start = if (christmas && rank != null) 42.dp else 0.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (rank != null) {
                Surface(
                    shape = PillShape,
                    color = badgeBg
                ) {
                    Text(
                        text = "#$rank",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            if (formattedScore != null) {
                Surface(
                    shape = PillShape,
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = colorScheme.tertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = formattedScore,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(KanimeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
        ) {
            Text(
                text = anime.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier
                    .padding(end = if (christmas && !windowSize.isCompactWidth) 32.dp else 0.dp)
                    .widthIn(max = 360.dp),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanimeButton(
                    text = stringResource(R.string.hero_play),
                    icon = Icons.Default.PlayArrow,
                    style = KanimeButtonStyle.Primary,
                    onClick = onWatchClick,
                    modifier = Modifier.weight(1f)
                )

                KanimeButton(
                    text = stringResource(if (isInWatchlist) R.string.hero_saved else R.string.hero_save),
                    icon = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    style = KanimeButtonStyle.Tonal,
                    onClick = onToggleWatchlist
                )
            }
        }
    }
}

@Preview(name = "HeroBanner Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "HeroBanner Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "HeroBanner Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Composable
private fun HeroBannerPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp)) {
                HeroBanner(
                    anime = AnimeRepository.sampleAnimes.first(),
                    rank = 1,
                    isInWatchlist = false,
                    onWatchClick = {},
                    onToggleWatchlist = {}
                )
            }
        }
    }
}
