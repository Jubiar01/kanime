package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.ErrorOutline
import com.kanime.app.ui.components.EmptyStateView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kanime.app.R
import com.kanime.app.data.stats.YearStats
import com.kanime.app.data.stats.caption
import com.kanime.app.data.stats.hours
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.LocalGlassTheme
import java.text.NumberFormat

@Composable
internal fun wrappedAccent(): Color =
    if (LocalGlassTheme.current) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

@Composable
internal fun WrappedDashboard(
    year: Int,
    currentYear: Int,
    currentMonth: Int,
    data: YearStats?,
    tracking: Boolean,
    error: String?,
    loadFailed: Boolean,
    onYearSelected: (Int) -> Unit,
    onRetry: () -> Unit,
    onShare: (YearStats) -> Unit,
    onBack: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accent = wrappedAccent()
    var choosingYear by rememberSaveable { mutableStateOf(false) }
    if (choosingYear) {
        YearChooser(year, currentYear, onDismiss = { choosingYear = false }) {
            choosingYear = false
            onYearSelected(it)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(verticalArrangement = Arrangement.spacedBy((-28).dp)) {
            WrappedHero(year, data?.hours, onBack, onYear = { choosingYear = true })
            if (data != null) {
                KanimeCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val numbers = remember { NumberFormat.getIntegerInstance() }
                        Metric(Icons.Outlined.PlayArrow, numbers.format(data.episodes), "Episodes")
                        VerticalDivider(Modifier.fillMaxHeight(0.8f))
                        Metric(Icons.Outlined.MenuBook, numbers.format(data.chapters), "Chapters")
                        VerticalDivider(Modifier.fillMaxHeight(0.8f))
                        Metric(Icons.Outlined.LocalFireDepartment, dayCount(data.longest), "Best streak")
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (error != null) Text(error, color = colors.error)
            if (!tracking) Text(stringResource(R.string.ui_tracking_is_off_turn_it_on_in_settings_t))
            if (data == null) {
                if (loadFailed) {
                    EmptyStateView(Icons.Filled.ErrorOutline, "Could not load statistics.", actionLabel = "Retry", onAction = onRetry)
                } else LinearProgressIndicator(Modifier.fillMaxWidth())
            } else key(year) {
                if (data.days.isEmpty()) {
                    Text("No activity recorded for $year. Play an episode or finish a chapter to start your recap.")
                    KanimeTextButton(onBack) { Text(stringResource(R.string.ui_back_to_library)) }
                }
                WrappedCalendar(data, initialMonth = if (year == currentYear) currentMonth else 11)
                if (data.genres.isNotEmpty() || data.studios.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (data.genres.isNotEmpty()) {
                            Ranking("Top genre", "Genres", data.genres, R.drawable.wrapped_mountains, accent)
                        }
                        if (data.studios.isNotEmpty()) {
                            Ranking("Top studio", "Studios", data.studios, R.drawable.wrapped_film, colors.secondary)
                        }
                    }
                }
                KanimeFilledButton(
                    onClick = { onShare(data) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = if (LocalGlassTheme.current) colors.onTertiary else colors.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(21.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.ui_share_my_wrapped), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${data.caption}  ·  ${data.ms / 60000} minutes watched", style = MaterialTheme.typography.labelLarge)
                    Text("Current streak · ${dayCount(data.current)}. Watch 5 minutes to count a day.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    data.since?.let { Text("Tracking since $it", style = MaterialTheme.typography.bodySmall) }
                    Text(stringResource(R.string.ui_episodes_and_chapters_count_once_per_yea),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

private fun dayCount(days: Int) = if (days == 1) "1 day" else "$days days"

@Composable
private fun WrappedHero(year: Int, hours: String?, onBack: () -> Unit, onYear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rim = BorderStroke(1.dp, Color.White.copy(alpha = 0.38f))
    val smoke = Color.Black.copy(alpha = 0.38f)
    BoxWithConstraints(Modifier.fillMaxWidth().background(Color.Black)) {
        val height = (maxWidth * 0.66f).coerceIn(246.dp, 360.dp)
        val wideHeader = maxWidth >= 380.dp && LocalDensity.current.fontScale <= 1.1f
        val hoursSize = when {
            LocalDensity.current.fontScale > 1.25f -> 39.sp
            maxWidth < 360.dp || (hours?.length ?: 0) > 5 -> 52.sp
            else -> 64.sp
        }
        AsyncImage(
            model = R.drawable.wrapped_twilight,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.matchParentSize()
        )
        Box(
            Modifier.matchParentSize()
                .background(colors.primary.copy(alpha = 0.07f))
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent)))
                .background(Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.45f), 0.34f to Color.Transparent,
                    0.78f to Color.Transparent, 1f to colors.background
                ))
        )
        Column(Modifier.fillMaxWidth().heightIn(min = height).padding(top = 6.dp, bottom = 48.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.widthIn(min = if (wideHeader) 74.dp else 42.dp)) {
                    Surface(onClick = onBack, shape = CircleShape, color = smoke, border = rim, modifier = Modifier.size(42.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to library", tint = Color.White)
                        }
                    }
                }
                Text(
                    stringResource(R.string.ui_animekiri_wrapped),
                    Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, color = Color.White,
                    fontSize = if (wideHeader) 18.sp else 16.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
                Surface(onClick = onYear, shape = CircleShape, color = smoke, border = rim) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$year", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Rounded.KeyboardArrowDown, "Choose year", Modifier.size(18.dp), tint = Color.White)
                    }
                }
            }
            Column(Modifier.padding(start = 22.dp, top = if (height > 280.dp) 48.dp else 24.dp, end = 16.dp)) {
                Text(stringResource(R.string.ui_your_year_in_anime), color = Color.White, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall, letterSpacing = 1.8.sp)
                Text(hours ?: "—", style = MaterialTheme.typography.displayLarge, fontSize = hoursSize,
                    lineHeight = hoursSize * 1.1f, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(stringResource(R.string.ui_hours_watched), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = Color.White)
            }
        }
    }
}

@Composable
private fun RowScope.Metric(icon: ImageVector, value: String, label: String) {
    Column(
        Modifier.weight(1f).padding(horizontal = 3.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = wrappedAccent())
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun RowScope.Ranking(label: String, title: String, ranks: List<String>, artwork: Int, tint: Color) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    KanimeCard(modifier = Modifier.weight(1f).fillMaxHeight(), onClick = { expanded = true }) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 88.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.15f))))
        ) {
            Icon(painterResource(artwork), null, tint = tint.copy(alpha = 0.58f),
                modifier = Modifier.align(Alignment.BottomEnd).size(94.dp, 70.dp))
            Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(ranks.first(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text("$title by time watched") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ranks.take(5).forEachIndexed { index, rank ->
                        Row {
                            Text("${index + 1}", Modifier.width(28.dp), color = wrappedAccent(), fontWeight = FontWeight.Bold)
                            Text(rank)
                        }
                    }
                    Text(stringResource(R.string.ui_each_genre_and_studio_gets_the_full_play), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { KanimeTextButton({ expanded = false }) { Text(stringResource(R.string.action_done)) } }
        )
    }
}

@Composable
private fun YearChooser(selected: Int, current: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ui_choose_year)) },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                state = rememberLazyListState(initialFirstVisibleItemIndex = (current - selected - 2).coerceAtLeast(0))
            ) {
                items(current - 1900 + 1) { offset ->
                    val year = current - offset
                    Surface(
                        onClick = { onSelect(year) },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (year == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text("$year", Modifier.padding(14.dp), textAlign = TextAlign.Center,
                            fontWeight = if (year == selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        },
        confirmButton = { KanimeTextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
