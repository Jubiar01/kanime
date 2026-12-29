package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanime.app.data.stats.ActivityDay
import com.kanime.app.data.stats.YearStats
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeIconButton
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

private fun ActivityDay.band(): Int = when (ms / 60_000) {
    0L -> 0
    in 1L..29L -> 1
    in 30L..59L -> 2
    in 60L..119L -> 3
    else -> 4
}

private fun ActivityDay.description(date: String): String {
    val time = if (ms in 1L..59999L) "Under 1 minute" else "${ms / 60000} minutes"
    return "$date · $time · $episodes episodes · $chapters chapters"
}

@Composable
internal fun WrappedCalendar(data: YearStats, initialMonth: Int) {
    var month by rememberSaveable(data.year) { mutableIntStateOf(initialMonth) }
    var selected by rememberSaveable(data.year, month) { mutableStateOf<String?>(null) }
    var explain by rememberSaveable { mutableStateOf(false) }
    val dates = remember(data.year, month) {
        val calendar = GregorianCalendar(data.year, month, 1)
        val offset = calendar.get(Calendar.DAY_OF_WEEK) - 1
        val count = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        List((offset + count + 6) / 7 * 7) { index ->
            val day = index - offset + 1
            if (day in 1..count) String.format(Locale.US, "%04d-%02d-%02d", data.year, month + 1, day) else null
        }.chunked(7)
    }
    val symbols = remember(Locale.getDefault()) { DateFormatSymbols.getInstance() }
    val scheme = MaterialTheme.colorScheme
    val accent = wrappedAccent()
    val bands = remember(scheme.surfaceVariant, accent) {
        listOf(0f, 0.24f, 0.48f, 0.74f, 1f).map { lerp(scheme.surfaceVariant, accent, it) }
    }
    val cellShape = RoundedCornerShape(6.dp)
    KanimeCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 290.dp || LocalDensity.current.fontScale > 1.25f
                Column {
                    if (stacked) Text(stringResource(R.string.ui_activity), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (!stacked) {
                            Text(stringResource(R.string.ui_activity), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold)
                        }
                        KanimeIconButton({ month-- }, enabled = month > 0) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month")
                        }
                        Box(if (stacked) Modifier.weight(1f) else Modifier, contentAlignment = Alignment.Center) {
                            Text(symbols.months[month], style = MaterialTheme.typography.titleSmall)
                        }
                        KanimeIconButton({ month++ }, enabled = month < 11) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month")
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                symbols.shortWeekdays.drop(1).forEach { name ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(name.take(1), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
            dates.forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(Modifier.weight(1f).height(32.dp).background(bands.first().copy(alpha = 0.45f), cellShape))
                        } else {
                            val entry = data.days[date] ?: ActivityDay()
                            val fill = bands[entry.band()]
                            val ink = if (fill.luminance() > 0.18f) Color.Black else Color.White
                            val description = entry.description(date)
                            Surface(
                                modifier = Modifier.weight(1f).heightIn(min = 32.dp)
                                    .semantics { contentDescription = description }
                                    .clickable { selected = if (selected == date) null else date },
                                shape = cellShape,
                                color = fill,
                                contentColor = ink,
                                border = if (selected == date) BorderStroke(2.dp, ink) else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    val day = date.takeLast(2).toInt()
                                    Text(if (entry.chapters > 0) "$day•" else "$day", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.align(Alignment.CenterHorizontally).clickable { explain = !explain }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(stringResource(R.string.detail_less), style = MaterialTheme.typography.labelMedium)
                bands.forEach { Box(Modifier.size(16.dp).background(it, RoundedCornerShape(4.dp))) }
                Text(stringResource(R.string.detail_tab_more_info), style = MaterialTheme.typography.labelMedium)
            }
            if (explain) {
                Text("Minutes watched · 0, 1–29, 30–59, 60–119, 120+\n• Chapter read",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            selected?.let { date ->
                Text((data.days[date] ?: ActivityDay()).description(date),
                    Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
