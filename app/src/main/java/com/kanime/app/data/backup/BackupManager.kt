package com.kanime.app.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import com.kanime.app.BuildConfig
import com.kanime.app.data.api.AnimePlaybackPrefsStore
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.SmartDownloadPreferences
import com.kanime.app.data.download.SmartDownloadWorkerScheduler
import com.kanime.app.data.manga.ContinuationStore
import com.kanime.app.data.manga.MangaStore
import com.kanime.app.data.manga.ReaderOptions
import com.kanime.app.data.manga.ReadingHistory
import com.kanime.app.data.notify.EpisodeAlertPreferences
import com.kanime.app.data.notify.EpisodeAlerts
import com.kanime.app.data.stats.ActivityRepository
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.ThemeStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

internal object BackupManager {
    private const val TAG = "KAnimeBackup"

    // Outlives the Settings screen, so leaving it never stops a restore halfway.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val working = MutableStateFlow(false)
    val busy = working.asStateFlow()

    private fun initStores(context: Context) {
        WatchHistoryStore.init(context)
        AnimePlaybackPrefsStore.init(context)
        CatalogConfig.init(context)
        ThemePreferences.init(context)
        SmartDownloadPreferences.init(context)
        EpisodeAlertPreferences.init(context)
        ActivityRepository.init(context)
    }

    private fun <T> launchExclusive(block: suspend () -> T): Deferred<T> {
        check(working.compareAndSet(expect = false, update = true)) { "Backup already running" }
        return scope.async {
            try {
                block()
            } finally {
                working.value = false
            }
        }
    }

    suspend fun exportToUri(context: Context, uri: Uri, sections: Set<BackupSection>): Result<BackupSummary> {
        val app = context.applicationContext
        return try {
            launchExclusive { Result.success(export(app, uri, sections)) }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Export failed", e)
            Result.failure(e)
        }
    }

    private suspend fun export(context: Context, uri: Uri, sections: Set<BackupSection>): BackupSummary {
        initStores(context)
        val warnings = mutableListOf<BackupWarning>()
        val stats = if (BackupSection.WRAPPED_STATS in sections) {
            ActivityRepository.exportBackupPayload().also {
                if (it == null) warnings += BackupWarning.StatsUnavailable
            }
        } else {
            null
        }
        val snapshot = BackupSnapshot(
            appVersionName = BuildConfig.VERSION_NAME,
            createdAtMs = System.currentTimeMillis(),
            animeLibrary = if (BackupSection.ANIME_LIBRARY in sections) {
                WatchHistoryStore.exportSnapshot().copy(playbackPrefs = AnimePlaybackPrefsStore.exportEntries())
            } else {
                null
            },
            mangaReading = if (BackupSection.MANGA_READING in sections) {
                MangaReadingPayload(
                    readingHistory = ReadingHistory.exportAll(context),
                    prefs = MangaStore(context).exportPrefs(),
                    readerOptions = ReaderOptions.load(context),
                    continuations = ContinuationStore(context).exportRaw(),
                )
            } else {
                null
            },
            settings = if (BackupSection.SETTINGS in sections) exportSettings() else null,
            wrappedStats = stats,
        )
        check(snapshot.sections.isNotEmpty()) { "Nothing to export" }
        val bytes = BackupCodec.encode(snapshot).toByteArray()
        // Never write a file that restore would refuse.
        check(bytes.size <= BACKUP_MAX_BYTES) { "Backup exceeds size limit" }
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open file")
        output.use { it.write(bytes) }
        return summarize(snapshot, snapshot.sections, warnings)
    }

    private fun exportSettings() = SettingsPayload(
        theme = mapOf(
            "mode" to ThemePreferences.themeModeFlow.value.id,
            "style" to ThemePreferences.themeStyleFlow.value.id,
            "dynamicColor" to ThemePreferences.dynamicColorFlow.value,
        ),
        catalog = CatalogConfig.exportSettings(),
        defaultNextCount = SmartDownloadPreferences.defaultNextCount,
        subscriptions = SmartDownloadPreferences.subscriptionsFlow.value.values.toList(),
        episodeAlertsEnabled = EpisodeAlertPreferences.isEnabled(),
    )

    suspend fun readPreviewFromUri(context: Context, uri: Uri): BackupParseResult = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext BackupParseResult.InvalidFormat
            input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    if (output.size() > BACKUP_MAX_BYTES) return@withContext BackupParseResult.TooLarge
                }
                BackupCodec.decode(output.toString("UTF-8"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read backup", e)
            BackupParseResult.InvalidFormat
        }
    }

    suspend fun restoreSnapshot(
        context: Context,
        snapshot: BackupSnapshot,
        sections: Set<BackupSection>,
        mode: RestoreMode,
    ): BackupRestoreReport {
        val app = context.applicationContext
        return launchExclusive { restore(app, snapshot, sections.intersect(snapshot.sections), mode) }.await()
    }

    private suspend fun restore(
        context: Context,
        snapshot: BackupSnapshot,
        sections: Set<BackupSection>,
        mode: RestoreMode,
    ): BackupRestoreReport {
        initStores(context)
        val warnings = mutableListOf<BackupWarning>()
        val restored = mutableSetOf<BackupSection>()

        suspend fun apply(section: BackupSection, block: suspend () -> Unit) {
            if (section !in sections) return
            try {
                block()
                restored += section
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not restore $section", e)
                warnings += BackupWarning.SectionFailed(section)
            }
        }

        apply(BackupSection.ANIME_LIBRARY) {
            val library = snapshot.animeLibrary!!
            WatchHistoryStore.applySnapshot(
                library.watchlist, library.history, library.episodePositions, library.watchedKeys, mode,
            )
            AnimePlaybackPrefsStore.applyEntries(library.playbackPrefs, mode)
        }
        apply(BackupSection.MANGA_READING) {
            val manga = snapshot.mangaReading!!
            ReadingHistory.applyEntries(context, manga.readingHistory, mode)
            MangaStore(context).applyPrefs(manga.prefs, mode)
            manga.readerOptions?.save(context)
            ContinuationStore(context).applyRaw(manga.continuations, mode)
        }
        apply(BackupSection.SETTINGS) {
            warnings += applySettings(context, snapshot.settings!!, mode)
        }
        apply(BackupSection.WRAPPED_STATS) {
            if (!ActivityRepository.importBackupPayload(snapshot.wrappedStats!!, mode)) {
                throw IllegalStateException("Statistics unavailable")
            }
        }
        return summarize(snapshot, restored, warnings)
    }

    private suspend fun applySettings(
        context: Context,
        settings: SettingsPayload,
        mode: RestoreMode,
    ): List<BackupWarning> = withContext(Dispatchers.Main) {
        val warnings = mutableListOf<BackupWarning>()
        (settings.theme["mode"] as? String)?.let { ThemePreferences.setThemeMode(context, ThemeMode.fromId(it)) }
        (settings.theme["style"] as? String)?.let { ThemePreferences.setThemeStyle(context, ThemeStyle.fromId(it)) }
        (settings.theme["dynamicColor"] as? Boolean)?.let { ThemePreferences.setDynamicColor(context, it) }
        CatalogConfig.applySettings(settings.catalog, mode)

        settings.defaultNextCount?.let(SmartDownloadPreferences::setDefaultNextCount)
        val subscriptions = if (mode == RestoreMode.REPLACE) {
            settings.subscriptions
        } else {
            BackupCodec.mergeSubscriptions(
                SmartDownloadPreferences.subscriptionsFlow.value.values.toList(), settings.subscriptions,
            )
        }
        SmartDownloadPreferences.replaceSubscriptions(subscriptions)

        settings.episodeAlertsEnabled?.let { wanted ->
            val allowed = !wanted || EpisodeAlerts.hasNotificationPermission(context)
            if (!allowed) warnings += BackupWarning.AlertsNoPermission
            EpisodeAlertPreferences.setEnabled(wanted && allowed)
        }
        // Start from now, so restoring never announces or downloads a backlog.
        EpisodeAlertPreferences.setLastCheckSec(System.currentTimeMillis() / 1000L)

        // The settings are already saved; a scheduler hiccup must not report them as failed.
        runCatching {
            if (EpisodeAlertPreferences.isEnabled() || subscriptions.isNotEmpty()) {
                EpisodeAlerts.schedule(context)
            } else {
                EpisodeAlerts.cancelIfUnused(context)
            }
            DownloadEngine.applyWifiOnlyRequirement(context, CatalogConfig.downloadWifiOnly)
            SmartDownloadWorkerScheduler.rescheduleForWifiPreference(context)
        }.onFailure { Log.w(TAG, "Could not reschedule background work", it) }
        warnings
    }

    private fun summarize(snapshot: BackupSnapshot, sections: Set<BackupSection>, warnings: List<BackupWarning>) =
        BackupSummary(
            watchlist = snapshot.animeLibrary?.takeIf { BackupSection.ANIME_LIBRARY in sections }?.watchlist?.size ?: 0,
            history = snapshot.animeLibrary?.takeIf { BackupSection.ANIME_LIBRARY in sections }?.history?.size ?: 0,
            mangaEntries = snapshot.mangaReading?.takeIf { BackupSection.MANGA_READING in sections }?.readingHistory?.size ?: 0,
            subscriptions = snapshot.settings?.takeIf { BackupSection.SETTINGS in sections }?.subscriptions?.size ?: 0,
            statDays = snapshot.wrappedStats?.takeIf { BackupSection.WRAPPED_STATS in sections }
                ?.daily?.distinctBy { it.day }?.size ?: 0,
            sections = sections,
            warnings = warnings.toList(),
        )
}
