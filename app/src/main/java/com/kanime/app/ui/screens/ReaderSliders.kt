package com.kanime.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.kanime.app.data.manga.*
import com.kanime.app.ui.components.KanimeSlider
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** A thick themed track drawn under an invisible slider, which still handles touch and accessibility. */
@Composable
private fun TrackSlider(
    value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit,
    modifier: Modifier = Modifier, dragging: Boolean, finished: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val rtl = layoutDirection == LayoutDirection.Rtl
            val inset = 2.dp.toPx()
            val bar = 14.dp.toPx()
            val top = (size.height - bar) / 2f
            val travel = size.width - inset * 2
            val x = inset + travel * (if (rtl) 1f - fraction else fraction)
            val round = CornerRadius(bar / 2f)
            drawRoundRect(colors.surfaceContainerHighest, Offset(0f, top), Size(size.width, bar), round)
            drawRoundRect(colors.primary, Offset(if (rtl) x else 0f, top),
                Size(if (rtl) size.width - x else x, bar), round)
            val wide = (if (dragging) 10.dp else 6.dp).toPx()
            val tall = (if (dragging) 36.dp else 28.dp).toPx()
            val left = (x - wide / 2f).coerceIn(0f, size.width - wide)
            drawRoundRect(colors.onSurface, Offset(left, (size.height - tall) / 2f), Size(wide, tall),
                CornerRadius(wide / 2f))
        }
        KanimeSlider(
            value = value, onValueChange = change, valueRange = range, onValueChangeFinished = finished,
            modifier = modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = Color.Transparent, activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent
            )
        )
    }
}

/** Settings slider with a live value, a plain-words description and range labels. */
@Composable
internal fun DetailSlider(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>,
    readout: String, detail: String, low: String, high: String, change: (Float) -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(16.dp, 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (dragging) colors.primary else colors.primaryContainer,
                contentColor = if (dragging) colors.onPrimary else colors.onPrimaryContainer
            ) {
                Text(readout, Modifier.padding(12.dp, 6.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        TrackSlider(
            value, range, { dragging = true; change(it) },
            Modifier.semantics { contentDescription = title; stateDescription = readout },
            dragging, { dragging = false }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(low, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Text(high, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

/** Page slider for the reader. While dragging it previews the target page. */
@Composable
internal fun PageScrubber(
    pages: List<ReaderImage>, current: Int, target: Int?, rightToLeft: Boolean,
    drag: (Int) -> Unit, finished: () -> Unit
) {
    val shown = (target ?: current).coerceIn(pages.indices)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        AnimatedVisibility(target != null) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PageThumbnail(pages[shown])
                Column {
                    Text("Page ${shown + 1} of ${pages.size}", style = MaterialTheme.typography.titleMedium)
                    val left = pages.lastIndex - shown
                    val jump = shown - current
                    Text(
                        "${(shown + 1) * 100 / pages.size}% · " +
                            (if (left == 0) "Last page" else "$left left") +
                            (if (jump == 0) "" else " · ${if (jump > 0) "+" else ""}$jump from here"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        // Right-to-left reading also fills the slider from the right.
        CompositionLocalProvider(
            LocalLayoutDirection provides if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
            TrackSlider(
                shown.toFloat(), 0f..pages.lastIndex.toFloat(), { drag(it.roundToInt()) },
                Modifier.semantics { contentDescription = "Go to page" }, target != null, finished
            )
        }
    }
}

@Composable
private fun PageThumbnail(page: ReaderImage) {
    val context = LocalContext.current
    // Wait for the drag to pause so passing pages are not all downloaded.
    var settled by remember { mutableStateOf<ReaderImage?>(null) }
    LaunchedEffect(page) {
        delay(250)
        settled = page
    }
    Surface(
        Modifier.size(56.dp, 80.dp).clip(MaterialTheme.shapes.small),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        settled?.takeIf { it == page }?.let {
            val model: Any = when (it) {
                is RemotePage -> mangaImageModel(it.url, it.referer)
                // Its own memory key keeps the small copy apart from the full page.
                is ExtensionPage -> remember(context, it) {
                    it.imageRequest(context).newBuilder()
                        .memoryCacheKey("thumb:${it.sourceId}:${it.batch}:${it.index}").build()
                }
            }
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop)
        }
    }
}
