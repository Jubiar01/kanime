package com.kanime.app.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.kanime.app.MainActivity
import com.kanime.app.R

/**
 * Foreground service that owns episode downloads: keeps them running while the app is
 * backgrounded, shows a progress notification, and (via [PlatformScheduler]) resumes queued
 * downloads after restarts once the network requirements are met again.
 */
@UnstableApi
class KanimeDownloadService : DownloadService(
    DOWNLOAD_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    DOWNLOAD_CHANNEL_ID,
    R.string.downloads_notification_channel,
    0,
) {

    override fun onCreate() {
        isRunning = true
        super.onCreate()
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
        DownloadEngine.onServiceDestroyed()
    }

    override fun getDownloadManager(): DownloadManager = DownloadEngine.manager(this)

    override fun getScheduler(): Scheduler? = PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(downloads: MutableList<Download>, notFinishedCount: Int): Notification =
        buildDownloadNotification(this, downloads, notFinishedCount)

    companion object {
        const val DOWNLOAD_NOTIFICATION_ID = 4020
        const val JOB_ID = 4021
        const val DOWNLOAD_CHANNEL_ID = "kanime_downloads"

        @Volatile
        internal var isRunning: Boolean = false
    }
}

internal fun buildDownloadNotification(
    context: Context,
    downloads: List<Download>,
    notFinishedCount: Int,
): Notification {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(KanimeDownloadService.DOWNLOAD_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    KanimeDownloadService.DOWNLOAD_CHANNEL_ID,
                    context.getString(R.string.downloads_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
    }

    val activeDownloads = downloads.filter { dl ->
        dl.state == Download.STATE_DOWNLOADING ||
            dl.state == Download.STATE_QUEUED ||
            dl.state == Download.STATE_RESTARTING
    }
    val validPercentages = activeDownloads
        .map { it.percentDownloaded }
        .filter { !it.isNaN() && it >= 0f }
    val percent = if (validPercentages.isNotEmpty()) {
        validPercentages.average().toInt().coerceIn(0, 100)
    } else {
        val knownLengths = activeDownloads.filter { it.contentLength > 0L }
        val totalLen = knownLengths.sumOf { it.contentLength }
        if (totalLen > 0L) {
            ((knownLengths.sumOf { it.bytesDownloaded } * 100L) / totalLen).toInt().coerceIn(0, 100)
        } else {
            -1
        }
    }

    val contentIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val statusText = if (percent >= 0 && notFinishedCount > 0) {
        "${context.getString(R.string.downloads_notification_text, notFinishedCount)} · $percent%"
    } else {
        context.getString(R.string.downloads_notification_text, notFinishedCount)
    }
    val builder = NotificationCompat.Builder(context, KanimeDownloadService.DOWNLOAD_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_new_episode)
        .setContentTitle(context.getString(R.string.downloads_notification_title))
        .setContentText(statusText)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(contentIntent)
    if (percent >= 0) {
        builder.setProgress(100, percent, false)
    } else if (notFinishedCount > 0) {
        builder.setProgress(100, 0, true)
    }
    return builder.build()
}
