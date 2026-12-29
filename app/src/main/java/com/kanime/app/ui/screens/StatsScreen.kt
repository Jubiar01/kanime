package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kanime.app.data.stats.*
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.glassBackdrop
import kotlinx.coroutines.*
import java.util.Calendar
import java.util.GregorianCalendar

@Composable
internal fun StatisticsSettings() {
    val enabled by ActivityRepository.enabled.collectAsStateWithLifecycle()
    val resetting by ActivityRepository.resetting.collectAsStateWithLifecycle()
    val failure by ActivityRepository.failure.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ui_track_animekiri_wrapped), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(enabled, ActivityRepository::enable, enabled = !resetting)
        }
        Text(stringResource(R.string.ui_playback_time_and_completions_stay_on_th))
        failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = { confirm = true }, enabled = !resetting) {
            Text(if (resetting) "Deleting statistics…" else "Delete statistics")
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ui_delete_statistics)) },
        text = { Text(stringResource(R.string.ui_this_stops_tracking_and_permanently_dele)) },
        confirmButton = { TextButton(onClick = { ActivityRepository.delete(); confirm = false }) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } })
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
    WrappedDialog(close) {
        WrappedDashboard(
            year = selected,
            currentYear = year,
            currentMonth = now.get(Calendar.MONTH),
            data = summary?.takeIf { it.year == selected },
            tracking = enabled,
            error = failure,
            loadFailed = loadFailed,
            onYearSelected = { model.year.value = it },
            onRetry = model::retry,
            onShare = { preview = it },
            onBack = close
        )
    }
    preview?.let { RecapPreview(it) { preview = null } }
}

@Composable
private fun WrappedDialog(close: () -> Unit, content: @Composable () -> Unit) {
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().glassBackdrop().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 680.dp).fillMaxSize()) { content() }
            }
        }
    }
}

@Composable
private fun RecapPreview(data: YearStats, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val palette = RecapPalette(
        background = scheme.background.toArgb(),
        text = scheme.onBackground.toArgb(),
        accent = wrappedAccent().toArgb(),
        secondary = scheme.onSurfaceVariant.toArgb(),
        panel = scheme.surfaceContainerHigh.toArgb(),
        outline = scheme.outlineVariant.toArgb(),
        decoration = scheme.secondary.toArgb()
    )
    var failed by remember(data, palette) { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, data, palette) {
        value = null
        try {
            value = withContext(Dispatchers.Default) {
                data.recap(palette, context.resources)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: OutOfMemoryError) {
            failed = true
        } catch (_: Exception) {
            failed = true
        }
    }
    WrappedDialog(close) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            if (failed) {
                Text(stringResource(R.string.ui_unable_to_create_this_recap_close_other))
                KanimeTextButton(close) { Text(stringResource(R.string.settings_back)) }
            } else bitmap?.let { image ->
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    KanimeCard(Modifier.aspectRatio(image.width.toFloat() / image.height)) {
                        Image(image.asImageBitmap(), "AnimeKiri Wrapped ${data.caption}", Modifier.fillMaxSize())
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    KanimeTextButton(close) { Text(stringResource(R.string.settings_back)) }
                    KanimeFilledButton(enabled = !sharing, onClick = {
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
                    }) { Text(stringResource(R.string.ui_share_png)) }
                }
            } ?: CircularProgressIndicator()
        }
    }
}
