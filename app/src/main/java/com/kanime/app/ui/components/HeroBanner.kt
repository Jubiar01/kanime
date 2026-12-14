package com.kanime.app.ui.components

import android.app.Activity
import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.model.Anime
import com.kanime.app.data.repository.AnimeRepository
import com.kanime.app.ui.theme.ChristmasCardStyle
import com.kanime.app.ui.theme.ChristmasSeekGradientEnd
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowSize
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalChristmasTheme
import com.kanime.app.ui.theme.LocalClassicTheme
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.glassSheen
import com.kanime.app.ui.theme.rememberBoundedImageRequest
import java.util.Locale
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ImmersiveHeroShape = RoundedCornerShape(0.dp)
private val CardHeroShape = RoundedCornerShape(28.dp)

private val HeroGold = Color(0xFFF5C518)
private val HeroDarkGold = Color(0xFF8A6A00)
private val HeroEspresso = Color(0xFF120D0A)
private val HeroCranberry = Color(0xFF1A0A0F)
private val HeroGlass = Color.Black.copy(alpha = 0.38f)
private val HeroGlassBorder = Color.White.copy(alpha = 0.14f)
private val HeroSynopsisTags = Regex("\\[(Written by|Source)[^\\]]*\\]", RegexOption.IGNORE_CASE)
private val HeroWhitespace = Regex("\\s+")
private val HeroHours = Regex("(\\d+)\\s*h", RegexOption.IGNORE_CASE)
private val HeroMinutes = Regex("(\\d+)\\s*m", RegexOption.IGNORE_CASE)

fun heroBannerIsImmersive(windowSize: KanimeWindowSize, christmas: Boolean): Boolean =
    !christmas && windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact

fun heroBannerExtendsUnderStatusBar(windowSize: KanimeWindowSize, christmas: Boolean): Boolean =
    heroBannerIsImmersive(windowSize, christmas) && !windowSize.useNavigationRail

fun heroBannerHeight(windowSize: KanimeWindowSize): Dp = when {
    windowSize.screenHeightDp < 480 -> 260.dp
    windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Expanded -> 420.dp
    windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Medium -> 400.dp
    else -> (windowSize.screenHeightDp * 0.64f).dp.coerceIn(440.dp, 580.dp)
}

fun heroBannerShape(immersive: Boolean): RoundedCornerShape =
    if (immersive) ImmersiveHeroShape else CardHeroShape

private fun formatHeroDuration(raw: String): String? {
    val text = raw.trim()
    if (text.isBlank() || text.equals("unknown", ignoreCase = true)) return null
    val hours = HeroHours.find(text)?.groupValues?.get(1)
    val minutes = HeroMinutes.find(text)?.groupValues?.get(1)
    return when {
        hours != null && minutes != null -> "${hours}h ${minutes}m"
        hours != null -> "${hours}h"
        minutes != null -> "${minutes}m"
        else -> text
    }
}

@Composable
fun HeroStatusBarIcons(enabled: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val restoreLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    if (enabled) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }
    DisposableEffect(enabled, restoreLight) {
        onDispose {
            if (enabled) {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = restoreLight
                }
            }
        }
    }
}

@Composable
fun HeroBannerCarousel(
    animes: List<Anime>,
    watchlistIds: Set<String>,
    onWatchClick: (Anime) -> Unit,
    onToggleWatchlist: (String) -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    statusBarInset: Dp = 0.dp
) {
    if (animes.isEmpty()) return

    val windowSize = LocalWindowSizeClass.current
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val christmas = LocalChristmasTheme.current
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

    val immersive = heroBannerIsImmersive(windowSize, christmas)
    val topInset = if (immersive) statusBarInset else 0.dp
    val bannerHeight = heroBannerHeight(windowSize) + topInset
    val horizontalPadding = if (immersive) 0.dp else windowSize.horizontalPadding
    val pageSize = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> PageSize.Fill
        KanimeWindowWidthSizeClass.Medium -> PageSize.Fixed((windowSize.screenWidthDp * 0.76f).dp.coerceIn(400.dp, 560.dp))
        KanimeWindowWidthSizeClass.Expanded -> PageSize.Fixed(560.dp)
    }
    val showDots = items.size > 1
    val dotColors = MaterialTheme.colorScheme
    val dotsOnLight = dotColors.background.luminance() > 0.5f
    val dotActive = if (dotsOnLight) dotColors.primary else heroAccentColor(christmas)
    val dotInactive = if (dotsOnLight) dotColors.onSurface.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.42f)

    Box(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSize = pageSize,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            pageSpacing = if (immersive) 0.dp else KanimeSpacing.md,
            beyondViewportPageCount = if (LocalLowPowerDevice.current) 0 else 1,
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
                immersive = immersive,
                bannerHeight = bannerHeight,
                topInset = topInset,
                bottomInset = if (showDots) 30.dp else 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!reducedMotion && !immersive) {
                        Modifier.graphicsLayer {
                            val rawOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = rawOffset.absoluteValue.coerceIn(0f, 1f)
                            val scale = lerp(0.96f, 1.0f, 1f - absOffset)
                            scaleX = scale
                            scaleY = scale
                            alpha = lerp(0.80f, 1.0f, 1f - absOffset)
                        }
                    } else Modifier)
            )
        }

        if (showDots) {
            HeroPagerDots(
                pagerState = pagerState,
                count = items.size,
                activeColor = dotActive,
                inactiveColor = dotInactive,
                onSelect = { idx ->
                    coroutineScope.launch {
                        if (reducedMotion) {
                            pagerState.scrollToPage(idx)
                            return@launch
                        }
                        pagerState.animateScrollToPage(
                            page = idx,
                            animationSpec = tween(
                                durationMillis = KanimeMotion.Medium3,
                                easing = KanimeMotion.Emphasized
                            )
                        )
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            )
        }
    }
}

@Composable
private fun heroAccentColor(christmas: Boolean): Color {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    return when {
        christmas -> ChristmasSeekGradientEnd
        isDark -> colorScheme.primary
        else -> colorScheme.primaryContainer
    }
}

@Composable
private fun heroOnAccentColor(christmas: Boolean): Color {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    return when {
        christmas -> HeroCranberry
        isDark -> colorScheme.onPrimary
        else -> colorScheme.onPrimaryContainer
    }
}

@Composable
private fun HeroPagerDots(
    pagerState: PagerState,
    count: Int,
    activeColor: Color,
    inactiveColor: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val staticDots = LocalLowPowerDevice.current || LocalReducedMotion.current
    val activePage by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { idx ->
            val isSelected = activePage == idx
            val targetWidth = if (isSelected) 28.dp else 8.dp
            val dotWidth = if (staticDots) targetWidth else animateDpAsState(
                targetValue = targetWidth,
                animationSpec = KanimeMotion.dotSpring(),
                label = "HeroDotWidth"
            ).value
            val dotColor = kanimeStateColor(
                targetValue = if (isSelected) activeColor else inactiveColor,
                label = "HeroDotColor"
            )
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(idx) }
                    )
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(dotWidth)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HeroBanner(
    anime: Anime,
    isInWatchlist: Boolean,
    onWatchClick: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    pageOffsetProvider: (() -> Float)? = null,
    immersive: Boolean = false,
    bannerHeight: Dp? = null,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp
) {
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) { configuration.locales[0] ?: Locale.getDefault() }
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val colorScheme = MaterialTheme.colorScheme
    val windowSize = LocalWindowSizeClass.current
    val christmas = LocalChristmasTheme.current

    val height = bannerHeight ?: heroBannerHeight(windowSize)
    val shape = heroBannerShape(immersive)
    val classic = LocalClassicTheme.current
    val glass = LocalGlassTheme.current
    val fontScale = LocalDensity.current.fontScale
    val isShort = height - topInset < 340.dp
    val compactCaption = (!classic && isShort) || fontScale > 1.25f
    val sidePad = when {
        christmas -> 58.dp
        windowSize.isCompactWidth -> 20.dp
        else -> 28.dp
    }

    val usePortrait = windowSize.widthSizeClass == KanimeWindowWidthSizeClass.Compact
    val imageUrl = if (usePortrait) {
        anime.coverUrl.ifBlank { anime.bannerUrl }
    } else {
        anime.bannerUrl.ifBlank { anime.coverUrl }
    }
    val bannerModel = rememberBoundedImageRequest(
        url = imageUrl,
        widthDp = windowSize.screenWidthDp.dp.coerceAtMost(720.dp),
        heightDp = height
    )

    val formattedScore = remember(anime.score, locale) {
        if (anime.score > 0.0) String.format(locale, "%.1f", anime.score) else null
    }
    val ageRating = remember(anime.rating) {
        anime.rating?.substringBefore(" - ")?.trim()?.takeIf { it.isNotBlank() }
    }
    val statusLabel = remember(anime.status, locale) {
        anime.status.trim().takeIf { it.isNotBlank() }?.uppercase(locale)
    }
    val metaParts = remember(anime, windowSize.isCompactWidth) {
        buildList {
            anime.type?.trim()?.takeIf { it.isNotBlank() }?.let(::add)
            anime.genres.take(if (windowSize.isCompactWidth) 1 else 2)
                .takeIf { it.isNotEmpty() }
                ?.let { add(it.joinToString(", ")) }
            formatHeroDuration(anime.duration)?.let(::add)
            if (anime.year > 0) add(anime.year.toString())
        }
    }
    val accent = heroAccentColor(christmas)
    val onAccent = heroOnAccentColor(christmas)
    val isLight = colorScheme.background.luminance() > 0.5f
    val contentColor = if (isLight) colorScheme.onSurface else Color.White
    val textAccent = if (isLight) colorScheme.primary else accent
    val scoreColor = if (isLight) HeroDarkGold else HeroGold
    val metaText = remember(metaParts, textAccent) {
        buildAnnotatedString {
            metaParts.forEachIndexed { index, part ->
                if (index > 0) {
                    withStyle(SpanStyle(color = textAccent.copy(alpha = 0.85f))) { append("  •  ") }
                }
                append(part)
            }
        }
    }
    val synopsis = remember(anime.synopsis) {
        anime.synopsis.replace(HeroSynopsisTags, "").replace(HeroWhitespace, " ").trim()
    }

    val scrimBase = colorScheme.background
    val scrim = remember(scrimBase, isLight, glass, classic) {
        if (glass) return@remember Brush.verticalGradient(
            0.25f to Color.Transparent,
            0.84f to scrimBase.copy(alpha = 0.45f),
            1f to scrimBase
        )
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            (if (classic) 0.28f else 0.22f) to Color.Transparent,
            (if (classic) 0.52f else 0.48f) to scrimBase.copy(alpha = when {
                classic -> if (isLight) 0.70f else 0.60f
                else -> if (isLight) 0.82f else 0.74f
            }),
            0.74f to scrimBase.copy(alpha = 0.95f),
            1.00f to scrimBase
        )
    }
    val topScrim = remember {
        Brush.verticalGradient(
            0f to HeroEspresso.copy(alpha = 0.60f),
            1f to Color.Transparent
        )
    }

    var logoFailed by remember(anime.id) { mutableStateOf(false) }
    val logoUrl = anime.logoUrl?.takeIf { it.isNotBlank() && !logoFailed && !isLight }
    val logoMaxHeight = when (windowSize.widthSizeClass) {
        KanimeWindowWidthSizeClass.Compact -> if (isShort) 56.dp else 80.dp
        KanimeWindowWidthSizeClass.Medium -> 84.dp
        KanimeWindowWidthSizeClass.Expanded -> 92.dp
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(colorScheme.surfaceContainerLow)
            .clickable(role = Role.Button, onClick = onWatchClick)
    ) {
        AsyncImage(
            model = bannerModel,
            contentDescription = anime.title,
            modifier = Modifier
                .fillMaxSize()
                .then(if (!reducedMotion && pageOffsetProvider != null) {
                    Modifier.graphicsLayer {
                        val offset = pageOffsetProvider()
                        scaleX = 1.06f
                        scaleY = 1.06f
                        translationX = (-offset * 28.dp.toPx()).coerceIn(-40f, 40f)
                    }
                } else Modifier),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize().background(scrim))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(topInset + 96.dp)
                .align(Alignment.TopCenter)
                .background(topScrim)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = topInset + KanimeSpacing.md, end = KanimeSpacing.md)
                .padding(start = if (christmas) 70.dp else KanimeSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (rank != null) {
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(HeroGlass)
                        .border(1.dp, HeroGlassBorder, PillShape)
                        .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(PillShape)
                            .background(accent)
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "#$rank",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = onAccent
                        )
                    }
                    Text(
                        text = stringResource(R.string.hero_top_ten),
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            if (classic) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(1.dp, HeroGlassBorder, CircleShape)
                        .clickable(role = Role.Button, onClick = onToggleWatchlist),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(if (isInWatchlist) R.string.hero_saved else R.string.hero_save),
                        tint = if (isInWatchlist) IconTint.AMBER.onVideo else IconTint.TEAL.onVideo,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        val captionShape = MaterialTheme.shapes.extraLarge
        val caption = if (glass) {
            val inset = sidePad / 2
            Modifier
                .padding(horizontal = inset)
                .padding(bottom = bottomInset + KanimeSpacing.sm)
                .glassSheen(captionShape)
                .background(colorScheme.surface.copy(alpha = 0.88f), captionShape)
                .border(glassBorder(), captionShape)
                .padding(horizontal = inset, vertical = if (isShort) 8.dp else 14.dp)
        } else {
            Modifier.padding(start = sidePad, end = sidePad, bottom = bottomInset + KanimeSpacing.lg)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .then(if (!reducedMotion && pageOffsetProvider != null) {
                    Modifier.graphicsLayer {
                        alpha = (1f - pageOffsetProvider().absoluteValue * 1.3f).coerceIn(0f, 1f)
                    }
                } else Modifier)
                .then(caption),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactCaption) 6.dp else 10.dp)
        ) {
            if (logoUrl != null) {
                AsyncImage(
                    model = rememberBoundedImageRequest(
                        url = logoUrl,
                        widthDp = 320.dp,
                        heightDp = logoMaxHeight
                    ),
                    contentDescription = anime.title,
                    onError = { logoFailed = true },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.74f)
                        .heightIn(max = logoMaxHeight)
                )
            } else {
                Text(
                    text = anime.title,
                    style = when {
                        classic && (windowSize.isCompactWidth || isShort) -> MaterialTheme.typography.headlineSmall
                        classic -> MaterialTheme.typography.headlineMedium
                        windowSize.isCompactWidth || isShort -> MaterialTheme.typography.headlineSmallEmphasized
                        else -> MaterialTheme.typography.headlineLargeEmphasized
                    },
                    fontWeight = if (classic) FontWeight.Black else null,
                    color = contentColor,
                    textAlign = TextAlign.Center,
                    maxLines = if (isShort && !classic) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (metaParts.isNotEmpty() && !(isShort && fontScale > 1.25f)) {
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor.copy(alpha = 0.94f),
                    textAlign = TextAlign.Center,
                    maxLines = if (classic) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!compactCaption && (ageRating != null || statusLabel != null || formattedScore != null)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    if (ageRating != null || statusLabel != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(contentColor.copy(alpha = 0.08f))
                                .border(1.dp, contentColor.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (ageRating != null) {
                                Text(
                                    text = ageRating,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = contentColor
                                )
                            }
                            if (ageRating != null && statusLabel != null) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(14.dp)
                                        .background(contentColor.copy(alpha = 0.4f))
                                )
                            }
                            if (statusLabel != null) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.6.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = contentColor
                                )
                            }
                        }
                    }
                    if (formattedScore != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (ageRating != null || statusLabel != null) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(textAccent.copy(alpha = 0.85f))
                                )
                            }
                            Surface(shape = RoundedCornerShape(4.dp), color = HeroGold) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = IconTint.AMBER.on(HeroGold),
                                    modifier = Modifier
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                        .size(14.dp)
                                )
                            }
                            Text(
                                text = formattedScore,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scoreColor
                            )
                        }
                    }
                }
            }

            if (!isShort && !compactCaption && (classic || height - topInset >= 490.dp) && synopsis.isNotBlank()) {
                Text(
                    text = synopsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.74f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!classic) {
                Row(
                    modifier = Modifier.widthIn(max = 252.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                ) {
                    KanimeFilledButton(
                        onClick = onWatchClick,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)
                    ) {
                        if (fontScale <= 1.3f) {
                            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(KanimeSpacing.sm))
                        }
                        Text(
                            text = stringResource(R.string.action_details),
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalIconToggleButton(
                        checked = isInWatchlist,
                        onCheckedChange = { onToggleWatchlist() },
                        modifier = Modifier.size(48.dp),
                        shape = if (isInWatchlist) MaterialTheme.shapes.medium else CircleShape
                    ) {
                        Icon(
                            imageVector = if (isInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = stringResource(if (isInWatchlist) R.string.hero_saved else R.string.hero_save)
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .christmasCardFrame(shape, ChristmasCardStyle.Hero)
        )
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
                    onToggleWatchlist = {},
                    immersive = true,
                    bottomInset = 30.dp
                )
            }
        }
    }
}
