package com.kanime.app.data.stats

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import java.io.File
import java.util.Locale

internal val YearStats.hours get() = String.format(Locale.getDefault(), "%.1f", ms / 3600000.0)
internal val YearStats.caption get() = if (year.toString() == dayAt().take(4)) "$year · Year to date" else "$year"

internal fun YearStats.recap(): Bitmap {
    val bitmap = Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val mint = 0xff85f9d1.toInt()
    val lilac = 0xffc6b5ff.toInt()
    canvas.drawColor(0xff121027.toInt())
    paint.color = 0xff302659.toInt()
    canvas.drawCircle(950f,230f,465f,paint)
    paint.color = 0xff493879.toInt()
    canvas.drawCircle(950f,230f,310f,paint)
    paint.color = mint
    canvas.drawPath(Path().apply {
        moveTo(824f,142f); lineTo(960f,220f); lineTo(824f,298f); close()
    },paint)
    fun line(value: String, y: Int, size: Int, color: Int = Color.WHITE, max: Int = 904, x: Int = 88) {
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = color
        paint.textSize = size.toFloat()
        val clean = value.replace('\n',' ')
        paint.textSize *= minOf(1f, max / paint.measureText(clean).coerceAtLeast(1f))
        canvas.drawText(clean,x.toFloat(),y.toFloat(),paint)
    }
    line("AnimeKiri",170,64,mint)
    line("WRAPPED",258,80)
    line(caption,350,46,lilac,620)
    line(hours,686,244)
    line("hours watched",770,64,mint)
    line("$episodes",986,96,max=415)
    line("$chapters",986,96,max=415,x=560)
    line("episodes",1054,46,lilac)
    line("chapters",1054,46,lilac,x=560)
    var y = 1210
    fun metric(label: String, value: String) {
        line(label,y,38,mint)
        line(value,y+80,66)
        y += 194
    }
    metric("Longest streak","$longest days")
    genres.firstOrNull()?.let { metric("Top genre",it) }
    studios.firstOrNull()?.let { metric("Top studio",it) }
    since?.let { line("Tracking since $it",1830,36,lilac) }
    return bitmap
}

class RecapProvider : FileProvider()

class RecapCleanupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = try {
        expireRecaps(applicationContext)
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}

private fun directory(context: Context) = File(context.cacheDir, "wrapped")

internal fun expireRecaps(context: Context, all: Boolean = false) {
    directory(context).listFiles()?.forEach {
        if (all || it.lastModified() <= System.currentTimeMillis() - 86400000L) {
            check(it.delete() || !it.exists())
        }
    }
}

internal fun shareRecap(context: Context, bitmap: Bitmap): Intent {
    runCatching { expireRecaps(context) }
    val file = File.createTempFile("AnimeKiri-", ".png", directory(context).apply { mkdirs() })
    val uri = try {
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        FileProvider.getUriForFile(context, "${context.packageName}.recaps", file)
    } catch (e: Exception) {
        file.delete()
        throw e
    }
    // Startup and the next share also clean up if background work is unavailable.
    runCatching {
        WorkManager.getInstance(context).enqueue(
            OneTimeWorkRequestBuilder<RecapCleanupWorker>().setInitialDelay(24, TimeUnit.HOURS).build()
        )
    }
    return Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("AnimeKiri Wrapped", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }, null)
}
