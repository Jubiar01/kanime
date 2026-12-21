package com.kanime.app.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kanime.app.data.stats.*
import kotlinx.coroutines.*
import java.text.DateFormatSymbols
import java.util.*

@Composable
internal fun StatisticsSettings() {
    val enabled by ActivityRepository.enabled.collectAsStateWithLifecycle()
    val resetting by ActivityRepository.resetting.collectAsStateWithLifecycle()
    val failure by ActivityRepository.failure.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Track AnimeKiri Wrapped", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(enabled, ActivityRepository::enable, enabled = !resetting)
        }
        Text("Playback time and completions stay on this device. Turning tracking off keeps existing statistics.")
        failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = { confirm = true }, enabled = !resetting) {
            Text(if (resetting) "Deleting statistics…" else "Delete statistics")
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Delete statistics?") },
        text = { Text("This stops tracking and permanently deletes all years. Watch and reading history stay intact.") },
        confirmButton = { TextButton(onClick = { ActivityRepository.delete(); confirm = false }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
internal fun StatsScreen(close: () -> Unit) {
    val model: StatsViewModel = viewModel()
    val selected by model.year.collectAsStateWithLifecycle()
    val summary by model.summary.collectAsStateWithLifecycle()
    val loadFailed by model.loadFailed.collectAsStateWithLifecycle()
    val enabled by ActivityRepository.enabled.collectAsStateWithLifecycle()
    val failure by ActivityRepository.failure.collectAsStateWithLifecycle()
    val now = GregorianCalendar()
    val year = now.get(Calendar.YEAR)
    var preview by remember { mutableStateOf<YearStats?>(null) }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your stats", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    TextButton(close) { Text("Library") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ model.year.value-- }, enabled = selected > 1900) { Text("Previous") }
                    Text("$selected", style = MaterialTheme.typography.titleLarge)
                    TextButton({ model.year.value++ }, enabled = selected < year) { Text("Next") }
                }
                failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!enabled) Text("Tracking is off. Turn it on in Settings to record new activity.")
                val data = summary?.takeIf { it.year == selected }
                if (data == null) {
                    if (loadFailed) {
                        Text("Could not load statistics.", color = MaterialTheme.colorScheme.error)
                        OutlinedButton(model::retry) { Text("Retry") }
                    } else LinearProgressIndicator()
                } else key(selected) {
                    data.since?.let { Text("Tracking since $it") }
                    if (data.days.isEmpty()) {
                        Text("No activity recorded for $selected. Play an episode or finish a chapter to start your recap.")
                        OutlinedButton(close) { Text("Back to library") }
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${data.hours} hours watched", style = MaterialTheme.typography.headlineSmall)
                            Text("${data.ms / 60000} minutes · ${data.episodes} episodes · ${data.chapters} chapters")
                            Text("Current streak · ${data.current} days")
                            Text("Longest in $selected · ${data.longest} days")
                            Text("Watch 5 minutes to count a day.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Button({ preview = data }) { Text("Preview Wrapped · ${data.caption}") }
                    ActivityCalendar(data, if (selected == year) now.get(Calendar.MONTH) else 11)
                    listOf("Genres" to data.genres, "Studios" to data.studios).forEach { (label, ranks) ->
                        if (ranks.isNotEmpty()) {
                            Text("$label by time watched", style = MaterialTheme.typography.titleMedium)
                            ranks.take(5).forEachIndexed { i, name -> Text("${i+1}.  $name") }
                        }
                    }
                }
                Text("Each genre and studio gets the full playing time. Manual edits don’t change Wrapped. Episodes and chapters count once per year.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    preview?.let { RecapPreview(it) { preview = null } }
}

@Composable
private fun ActivityCalendar(data: YearStats, initial: Int) {
    var month by rememberSaveable { mutableIntStateOf(initial) }
    var selected by rememberSaveable(month) { mutableStateOf<String?>(null) }
    val calendar = GregorianCalendar(data.year, month, 1)
    val first = calendar.get(Calendar.DAY_OF_WEEK) - 1
    val count = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val palette = MaterialTheme.colorScheme
    val colors = listOf(palette.surfaceVariant, palette.primary.copy(alpha=.2f),
        palette.primary.copy(alpha=.4f),palette.primary.copy(alpha=.75f),palette.primary)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        TextButton({ month-- }, enabled = month > 0) { Text("Prev") }
        Text(DateFormatSymbols.getInstance().months[month], style = MaterialTheme.typography.titleMedium)
        TextButton({ month++ }, enabled = month < 11) { Text("Next") }
    }
    fun describe(date: String): String {
        val day = data.days[date] ?: ActivityDay()
        val time = if (day.ms in 1L..59999L) "Under 1 minute" else "${day.ms / 60000} minutes"
        return "$date · $time · ${day.episodes} episodes · ${day.chapters} chapters"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            DateFormatSymbols.getInstance().shortWeekdays.drop(1).forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
        }
        repeat((first + count + 6) / 7) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { column ->
                    val day = row * 7 + column - first + 1
                    if (day !in 1..count) Spacer(Modifier.weight(1f))
                    else {
                        val date = String.format(Locale.US,"%04d-%02d-%02d",data.year,month+1,day)
                        val entry = data.days[date] ?: ActivityDay()
                        val band = when (entry.ms / 60000) {
                            0L -> 0
                            in 1L..29L -> 1
                            in 30L..59L -> 2
                            in 60L..119L -> 3
                            else -> 4
                        }
                        Surface(Modifier.weight(1f).heightIn(min=42.dp)
                            .semantics { contentDescription = describe(date) }.clickable { selected = date },
                            color = colors[band], shape = MaterialTheme.shapes.small,
                            contentColor = if (band >= 3) palette.onPrimary else palette.onSurface) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(if (entry.chapters > 0) "$day•" else "$day", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
    Text("Minutes watched", style = MaterialTheme.typography.labelMedium)
    Row(Modifier.fillMaxWidth()) {
        listOf("0", "1–29", "30–59", "60–119", "120+").forEachIndexed { i, label ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(Modifier.fillMaxWidth().height(8.dp), color = colors[i]) {}
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    Text("• Chapter read", style = MaterialTheme.typography.bodySmall)
    Text(selected?.let(::describe) ?: "Tap a day for details")
}

@Composable
private fun RecapPreview(data: YearStats, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(data) { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, data) {
        try {
            value = withContext(Dispatchers.Default) { data.recap() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: OutOfMemoryError) {
            failed = true
        } catch (_: Exception) {
            failed = true
        }
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (failed) {
                    Text("Unable to create this recap. Close other apps and try again.")
                    TextButton(close) { Text("Back") }
                } else bitmap?.let { image ->
                    Image(image.asImageBitmap(), "AnimeKiri Wrapped ${data.caption}", Modifier.weight(1f))
                    Row {
                        TextButton(close) { Text("Back") }
                        Button(enabled = !sharing, onClick = {
                            sharing = true
                            scope.launch {
                                try {
                                    context.startActivity(withContext(Dispatchers.IO) { shareRecap(context, image) })
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    Toast.makeText(context, "Could not share recap", Toast.LENGTH_SHORT).show()
                                } finally {
                                    sharing = false
                                }
                            }
                        }) { Text("Share PNG") }
                    }
                } ?: CircularProgressIndicator()
            }
        }
    }
}
