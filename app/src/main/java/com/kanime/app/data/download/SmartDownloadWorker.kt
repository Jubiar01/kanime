package com.kanime.app.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kanime.app.MainActivity
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import com.kanime.app.data.notify.EpisodeAlerts
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.plugin.PluginManager
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that resolves and queues newly aired episodes for series with per-series
 * auto-download enabled, honoring Wi-Fi-only settings, per-series backlog caps, and storage caps.
 */
@OptIn(UnstableApi::class)
class SmartDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        CatalogConfig.init(ctx)
        WatchHistoryStore.init(ctx)
        SmartDownloadCleanup.init(ctx)
        DownloadEngine.manager(ctx)

        val nowMs = System.currentTimeMillis()
        val initialPending = SmartDownloadPreferences.pendingAutoFlow.value
        if (initialPending.isEmpty()) {
            SmartDownloadWorkerScheduler.cancelPeriodicRetry(ctx)
            return Result.success()
        }

        if (PluginManager.sources.value.isEmpty()) {
            runCatching { PluginManager.checkPluginStatusAsync(ctx) }
        }
        val pluginsById = PluginManager.sources.value
            .filter { it.isVideoPlugin && it.isInstalled && it.isEnabled }
            .associateBy { it.id }

        val subscriptions = SmartDownloadPreferences.subscriptionsFlow.value
        val watchedKeys = WatchHistoryStore.watchedEpisodeKeysFlow.value
        val downloadsMap = DownloadEngine.downloads.value
        val pendingIds = DownloadEngine.pendingEpisodeIds.value
        val perSeriesLimit = CatalogConfig.autoDownloadLimitPerSeries

        val remaining = mutableListOf<PendingAutoDownload>()
        var notifiedCap = false

        for (item in initialPending) {
            if (item.isExpired(nowMs)) continue
            val sub = subscriptions[item.animeId] ?: continue
            val epKey = "${item.animeId}:${item.episodeNumber}"
            if (epKey in watchedKeys) continue

            val alreadyPresent = downloadsMap.values.any { dl ->
                DownloadIds.parse(dl.request.id)?.let {
                    it.animeId == item.animeId && it.episodeNumber == item.episodeNumber
                } == true && dl.state in intArrayOf(
                    Download.STATE_COMPLETED,
                    Download.STATE_DOWNLOADING,
                    Download.STATE_QUEUED,
                    Download.STATE_RESTARTING,
                )
            } || pendingIds.any { id ->
                DownloadIds.parse(id)?.let {
                    it.animeId == item.animeId && it.episodeNumber == item.episodeNumber
                } == true
            }
            if (alreadyPresent) continue

            val plugin = pluginsById[sub.pluginId] ?: continue

            val seriesActiveOrCompletedCount = buildSet {
                downloadsMap.forEach { (id, dl) ->
                    val parsed = DownloadIds.parse(id) ?: return@forEach
                    if (parsed.animeId == item.animeId && dl.state in intArrayOf(
                            Download.STATE_COMPLETED,
                            Download.STATE_DOWNLOADING,
                            Download.STATE_QUEUED,
                            Download.STATE_RESTARTING,
                        )
                    ) {
                        add(parsed.episodeNumber)
                    }
                }
                pendingIds.forEach { id ->
                    val parsed = DownloadIds.parse(id) ?: return@forEach
                    if (parsed.animeId == item.animeId) add(parsed.episodeNumber)
                }
            }.size
            if (seriesActiveOrCompletedCount >= perSeriesLimit) {
                // Keep queued without incrementing failure attempts until user watches/removes older eps.
                remaining.add(item)
                continue
            }

            val estimatedBytes = SmartDownloadCleanup.estimateNextEpisodeBytes()
            val hasSpace = SmartDownloadCleanup.reclaimSpaceForAutoDownload(
                context = ctx,
                neededBytes = estimatedBytes,
                activePlaybackKey = null,
            )
            if (!hasSpace) {
                remaining.add(item)
                if (!notifiedCap) {
                    notifiedCap = true
                    SmartDownloadWorkerScheduler.notifyStorageCapReached(ctx)
                }
                continue
            }

            PluginBridge.acquireOwnerLease(ctx, PluginBridge.LEASE_OWNER_DOWNLOAD, plugin.providerAuthority)
            val resolvedEpisode = runCatching {
                val pluginEps = PluginBridge.resolvePluginEpisodesWithRetry(
                    titleCandidates = listOf(item.title),
                    findSlug = { title -> PluginBridge.findSlug(ctx, title, authority = plugin.providerAuthority) },
                    getEpisodes = { slug -> PluginBridge.getEpisodes(ctx, slug, authority = plugin.providerAuthority) },
                    warmUp = { PluginBridge.ping(ctx, authority = plugin.providerAuthority) },
                )
                pluginEps.firstOrNull { it.num.toInt() == item.episodeNumber }
            }.getOrElse { err ->
                Log.w(TAG, "Auto-download lookup failed for ${item.key}: ${err.message}")
                null
            }

            if (resolvedEpisode == null) {
                val next = item.copy(attempts = item.attempts + 1)
                if (!next.isExpired(nowMs)) remaining.add(next)
                continue
            }

            val anime = Anime(
                id = item.animeId,
                title = item.title,
                japaneseTitle = "",
                synopsis = "",
                score = 0.0,
                episodes = item.episodeNumber,
                duration = "",
                status = "RELEASING",
                season = "",
                year = 0,
                genres = emptyList(),
                studio = "",
                coverUrl = item.coverUrl,
                bannerUrl = item.coverUrl,
                malId = item.malId,
            )
            val episode = Episode(
                id = resolvedEpisode.id,
                episodeNumber = item.episodeNumber,
                title = resolvedEpisode.title.ifBlank { "Episode ${item.episodeNumber}" },
                duration = "",
                thumbnail = item.coverUrl,
            )
            val queued = DownloadEngine.enqueueEpisodes(ctx, plugin, anime, listOf(episode))
            if (queued == 0) {
                val next = item.copy(attempts = item.attempts + 1)
                if (!next.isExpired(nowMs)) remaining.add(next)
            }
        }

        SmartDownloadPreferences.replacePendingAuto(remaining)
        if (remaining.isNotEmpty()) {
            SmartDownloadWorkerScheduler.schedulePeriodicRetry(ctx)
        } else {
            SmartDownloadWorkerScheduler.cancelPeriodicRetry(ctx)
        }
        return Result.success()
    }

    companion object {
        private const val TAG = "SmartDownloadWorker"
    }
}

object SmartDownloadWorkerScheduler {
    private const val UNIQUE_ONE_TIME = "kanime_smart_download_now"
    private const val UNIQUE_PERIODIC_RETRY = "kanime_smart_download_retry"
    private const val CHANNEL_ID = "kanime_smart_downloads"
    private const val CAP_NOTIFICATION_ID = 4030
    private const val RETRY_INTERVAL_MINUTES = 60L

    private fun networkConstraints(wifiOnly: Boolean): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

    fun scheduleImmediate(context: Context) {
        val app = context.applicationContext
        val request = OneTimeWorkRequestBuilder<SmartDownloadWorker>()
            .setConstraints(networkConstraints(CatalogConfig.downloadWifiOnly))
            .build()
        WorkManager.getInstance(app).enqueueUniqueWork(
            UNIQUE_ONE_TIME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
        schedulePeriodicRetry(app)
    }

    fun schedulePeriodicRetry(context: Context) {
        val app = context.applicationContext
        val request = PeriodicWorkRequestBuilder<SmartDownloadWorker>(RETRY_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setConstraints(networkConstraints(CatalogConfig.downloadWifiOnly))
            .build()
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_RETRY,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun cancelPeriodicRetry(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_PERIODIC_RETRY)
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.cancelUniqueWork(UNIQUE_ONE_TIME)
        wm.cancelUniqueWork(UNIQUE_PERIODIC_RETRY)
    }

    /** Re-applies the network constraint when `downloadWifiOnly` changes in Settings. */
    fun rescheduleForWifiPreference(context: Context) {
        val app = context.applicationContext
        if (SmartDownloadPreferences.pendingAutoFlow.value.isEmpty()) return
        val periodic = PeriodicWorkRequestBuilder<SmartDownloadWorker>(RETRY_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setConstraints(networkConstraints(CatalogConfig.downloadWifiOnly))
            .build()
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_RETRY,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic,
        )
    }

    internal fun notifyStorageCapReached(context: Context) {
        if (!EpisodeAlerts.hasNotificationPermission(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.smart_download_channel_name),
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        description = context.getString(R.string.smart_download_channel_desc)
                    }
                )
            }
        }
        val capMb = CatalogConfig.downloadMaxStorageMb
        if (capMb <= 0) return
        val capText = formatDownloadBytes(capMb.toLong() * 1024L * 1024L)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            CAP_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_new_episode)
            .setContentTitle(context.getString(R.string.smart_download_cap_notification_title))
            .setContentText(context.getString(R.string.smart_download_cap_notification_body, capText))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(CAP_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked after check.
        }
    }
}
