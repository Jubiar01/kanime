package com.kanime.app.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.BuildConfig
import com.kanime.app.R
import com.kanime.app.data.backup.BackupManager
import com.kanime.app.data.backup.BackupParseResult
import com.kanime.app.data.backup.BackupSection
import com.kanime.app.data.backup.BackupSnapshot
import com.kanime.app.data.backup.BackupSummary
import com.kanime.app.data.backup.BackupWarning
import com.kanime.app.data.backup.RestoreMode
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KanimeSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun BackupSection.label() = when (this) {
    BackupSection.ANIME_LIBRARY -> R.string.backup_section_anime
    BackupSection.MANGA_READING -> R.string.backup_section_manga
    BackupSection.SETTINGS -> R.string.backup_section_settings
    BackupSection.WRAPPED_STATS -> R.string.backup_section_stats
}

private val defaultExport = listOf(BackupSection.ANIME_LIBRARY, BackupSection.MANGA_READING, BackupSection.SETTINGS)

@Composable
internal fun BackupRestoreSettings() {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val busy by BackupManager.busy.collectAsStateWithLifecycle()
    var reading by remember { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    // Saved as names so the choice survives the file picker recreating the activity.
    var exportNames by rememberSaveable { mutableStateOf(defaultExport.joinToString(",") { it.name }) }
    val exportSections = BackupSection.entries.filter { it.name in exportNames.split(",") }.toSet()
    var preview by remember { mutableStateOf<BackupSnapshot?>(null) }
    val working = busy || reading

    fun toast(message: String) = Toast.makeText(app, message, Toast.LENGTH_LONG).show()

    fun describe(summary: BackupSummary, title: Int): String {
        val lines = mutableListOf(app.getString(title))
        if (BackupSection.ANIME_LIBRARY in summary.sections) {
            lines += app.getString(R.string.backup_count_anime, summary.watchlist, summary.history)
        }
        if (BackupSection.MANGA_READING in summary.sections) {
            lines += app.getString(R.string.backup_count_manga, summary.mangaEntries)
        }
        if (BackupSection.SETTINGS in summary.sections) {
            lines += app.getString(R.string.backup_count_settings, summary.subscriptions)
        }
        if (BackupSection.WRAPPED_STATS in summary.sections) {
            lines += app.getString(R.string.backup_count_stats, summary.statDays)
        }
        summary.warnings.forEach { warning ->
            lines += when (warning) {
                BackupWarning.AlertsNoPermission -> app.getString(R.string.backup_warning_alerts)
                BackupWarning.StatsUnavailable -> app.getString(R.string.backup_warning_stats)
                is BackupWarning.SectionFailed ->
                    app.getString(R.string.backup_warning_section, app.getString(warning.section.label()))
            }
        }
        return lines.joinToString("\n")
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) scope.launch {
            BackupManager.exportToUri(app, uri, exportSections).fold(
                onSuccess = { toast(describe(it, R.string.backup_exported)) },
                onFailure = { toast(app.getString(R.string.backup_export_failed)) },
            )
        }
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            reading = true
            val result = BackupManager.readPreviewFromUri(app, uri)
            reading = false
            when (result) {
                is BackupParseResult.Success -> preview = result.snapshot
                BackupParseResult.InvalidFormat -> toast(app.getString(R.string.backup_error_invalid))
                BackupParseResult.TooLarge -> toast(app.getString(R.string.backup_error_too_large))
                BackupParseResult.UnsupportedVersion -> toast(app.getString(R.string.backup_error_version))
            }
        }
    }

    SettingsSectionTitle(stringResource(R.string.backup_title))
    SettingsCard {
        val progress: (@Composable () -> Unit) = {
            if (working) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else SettingsChevron()
        }
        SettingsRow(
            icon = Icons.Default.SaveAlt,
            iconTint = IconTint.BLUE,
            title = stringResource(R.string.backup_export),
            subtitle = stringResource(R.string.backup_export_desc),
            onClick = if (working) null else ({ showExport = true }),
            trailing = progress,
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.SettingsBackupRestore,
            iconTint = IconTint.VIOLET,
            title = stringResource(R.string.backup_restore),
            subtitle = stringResource(R.string.backup_restore_desc),
            onClick = if (working) null else ({
                openDocument.launch(arrayOf("application/json", "text/plain", "*/*"))
            }),
            trailing = progress,
        )
    }

    if (showExport) {
        AlertDialog(
            onDismissRequest = { showExport = false },
            title = { Text(stringResource(R.string.backup_export)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    BackupSection.entries
                        .filter { it != BackupSection.WRAPPED_STATS || BuildConfig.WRAPPED }
                        .forEach { section ->
                            CheckRow(stringResource(section.label()), section in exportSections) { checked ->
                                val next = if (checked) exportSections + section else exportSections - section
                                exportNames = next.joinToString(",") { it.name }
                            }
                        }
                    Note(stringResource(R.string.backup_exclusions))
                }
            },
            confirmButton = {
                KanimeTextButton(
                    enabled = exportSections.isNotEmpty() && !working,
                    onClick = {
                        showExport = false
                        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        createDocument.launch("kanime-backup-$day.json")
                    },
                ) { Text(stringResource(R.string.backup_export_action)) }
            },
            dismissButton = {
                KanimeTextButton(onClick = { showExport = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    preview?.let { snapshot ->
        var selected by remember(snapshot) {
            // Statistics stay opt-in on the way back too.
            mutableStateOf(snapshot.sections.filter { it != BackupSection.WRAPPED_STATS }.toSet())
        }
        var mode by remember(snapshot) { mutableStateOf(RestoreMode.MERGE) }
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(R.string.backup_restore)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Note(
                        stringResource(
                            R.string.backup_preview_header,
                            DateFormat.getDateTimeInstance().format(Date(snapshot.createdAtMs)),
                            snapshot.appVersionName,
                            com.kanime.app.data.backup.BACKUP_SCHEMA_VERSION,
                        ),
                    )
                    snapshot.sections.forEach { section ->
                        val count = when (section) {
                            BackupSection.ANIME_LIBRARY -> stringResource(
                                R.string.backup_count_anime,
                                snapshot.animeLibrary!!.watchlist.size,
                                snapshot.animeLibrary.history.size,
                            )
                            BackupSection.MANGA_READING ->
                                stringResource(R.string.backup_count_manga, snapshot.mangaReading!!.readingHistory.size)
                            BackupSection.SETTINGS ->
                                stringResource(R.string.backup_count_settings, snapshot.settings!!.subscriptions.size)
                            BackupSection.WRAPPED_STATS -> stringResource(
                                R.string.backup_count_stats,
                                snapshot.wrappedStats!!.daily.distinctBy { it.day }.size,
                            )
                        }
                        val available = section != BackupSection.WRAPPED_STATS || BuildConfig.WRAPPED
                        if (available) {
                            CheckRow(stringResource(section.label()) + "\n" + count, section in selected) { checked ->
                                selected = if (checked) selected + section else selected - section
                            }
                        }
                    }
                    RestoreMode.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = mode == option, role = Role.RadioButton) { mode = option }
                                .padding(vertical = KanimeSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                        ) {
                            RadioButton(selected = mode == option, onClick = null)
                            Text(
                                stringResource(
                                    if (option == RestoreMode.MERGE) R.string.backup_mode_merge
                                    else R.string.backup_mode_replace,
                                ),
                            )
                        }
                    }
                    if (mode == RestoreMode.REPLACE) {
                        Text(
                            stringResource(R.string.backup_replace_warning),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Note(stringResource(R.string.backup_exclusions))
                }
            },
            confirmButton = {
                KanimeTextButton(
                    enabled = selected.isNotEmpty() && !working,
                    onClick = {
                        preview = null
                        val sections = selected
                        val restoreMode = mode
                        scope.launch {
                            try {
                                val report = BackupManager.restoreSnapshot(app, snapshot, sections, restoreMode)
                                toast(describe(report, R.string.backup_restored))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                toast(app.getString(R.string.backup_restore_failed))
                            }
                        }
                    },
                ) { Text(stringResource(R.string.backup_restore_action)) }
            },
            dismissButton = {
                KanimeTextButton(onClick = { preview = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = KanimeSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label)
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = KanimeSpacing.xs),
    )
}
