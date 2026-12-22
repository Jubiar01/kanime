package com.kanime.app.data.stats

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.*
import androidx.core.content.FileProvider
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.kanime.app.R
import java.io.File
import java.text.DateFormatSymbols
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

internal val YearStats.hours get() = String.format(Locale.getDefault(), "%.1f", ms / 3600000.0)
internal val YearStats.caption get() = if (year.toString() == dayAt().take(4)) "$year · Year to date" else "$year"

internal data class RecapPalette(
    val background: Int, val text: Int, val accent: Int, val secondary: Int,
    val panel: Int, val outline: Int, val decoration: Int
)

/** Only aggregate by month for the shared image. The dashboard keeps individual dates private. */
internal fun YearStats.monthlyWatchMs(): List<Long> {
    val totals = LongArray(12)
    days.forEach { (date, activity) ->
        val month = date.substring(5, 7).toInt()
        totals[month - 1] += activity.ms
    }
    return totals.toList()
}

internal fun YearStats.recap(palette: RecapPalette, resources: Resources): Bitmap {
    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawColor(palette.background)

    fun line(
        value: String, x: Int, y: Int, size: Int,
        color: Int = palette.text, max: Int = 944, centered: Boolean = false, bold: Boolean = true
    ) {
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        paint.color = color
        paint.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
        paint.textSize = size.toFloat()
        val clean = value.replace('\n', ' ')
        paint.textSize *= minOf(1f, max / paint.measureText(clean).coerceAtLeast(1f))
        canvas.drawText(clean, x.toFloat(), y.toFloat(), paint)
    }

    fun panel(left: Int, top: Int, right: Int, bottom: Int) {
        val rect = RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
        paint.color = palette.panel
        canvas.drawRoundRect(rect, 42f, 42f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = palette.outline
        canvas.drawRoundRect(rect, 42f, 42f, paint)
        paint.style = Paint.Style.FILL
    }

    val hero = BitmapFactory.decodeResource(resources, R.drawable.wrapped_twilight)
    if (hero != null) {
        val scale = maxOf(1080f / hero.width, 760f / hero.height)
        canvas.drawBitmap(hero, null, RectF(1080f - scale * hero.width, 0f, 1080f, scale * hero.height), paint)
        hero.recycle()
    } else {
        paint.color = Color.BLACK
        canvas.drawRect(0f, 0f, 1080f, 760f, paint)
    }
    paint.shader = LinearGradient(0f, 0f, 1080f, 0f, 0x99000000.toInt(), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, 1080f, 760f, paint)
    paint.shader = LinearGradient(0f, 580f, 0f, 760f, Color.TRANSPARENT, palette.background, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 580f, 1080f, 760f, paint)
    paint.shader = null
    line("AnimeKiri Wrapped", 64, 104, 56, Color.WHITE)
    line("YOUR YEAR IN ANIME", 64, 258, 34, Color.WHITE)
    line(hours, 54, 454, 198, Color.WHITE, max = 660)
    line("hours watched", 64, 536, 64, Color.WHITE)
    line(caption, 64, 600, 36, Color.WHITE, bold = false)

    panel(36, 682, 1044, 930)
    val numbers = NumberFormat.getIntegerInstance()
    fun metric(x: Int, value: String, label: String) {
        line(value, x, 806, 64, palette.accent, max = 302, centered = true)
        line(label, x, 862, 36, palette.text, max = 296, centered = true, bold = false)
    }
    metric(204, numbers.format(episodes), "Episodes")
    metric(540, numbers.format(chapters), "Chapters")
    metric(876, if (longest == 1) "1 day" else "$longest days", "Best streak")
    paint.color = palette.outline
    for (x in listOf(372f, 708f)) canvas.drawLine(x, 748f, x, 864f, paint)

    panel(36, 968, 1044, 1440)
    line("Activity", 80, 1054, 52)
    line("Hours watched by month", 80, 1110, 34, palette.secondary, bold = false)
    val months = monthlyWatchMs()
    val peak = months.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val names = DateFormatSymbols.getInstance().shortMonths
    months.forEachIndexed { index, ms ->
        val x = 122 + index * 76
        val height = if (ms == 0L) 8f else (ms.toFloat() / peak * 198f).coerceAtLeast(14f)
        paint.color = if (ms == 0L) palette.outline else palette.accent
        canvas.drawRoundRect(x - 23f, 1346f - height, x + 23f, 1346f, 10f, 10f, paint)
        line(names[index].take(1), x, 1400, 32, palette.secondary, max = 60, centered = true)
    }

    fun highlight(left: Int, right: Int, label: String, value: String, art: Int, tint: Int) {
        panel(left, 1478, right, 1738)
        val motif = resources.getDrawable(art, null).mutate()
        motif.setTint(tint)
        motif.alpha = 115
        motif.setBounds(right - 272, 1532, right - 6, 1729)
        motif.draw(canvas)
        line(label, left + 36, 1565, 36, palette.secondary, bold = false)
        line(value, left + 36, 1645, 58, max = right - left - 72)
    }
    val genre = genres.firstOrNull()
    val studio = studios.firstOrNull()
    if (genre != null) highlight(36, if (studio == null) 1044 else 524, "Top genre", genre,
        R.drawable.wrapped_mountains, palette.accent)
    if (studio != null) highlight(if (genre == null) 36 else 556, 1044, "Top studio", studio,
        R.drawable.wrapped_film, palette.decoration)
    if (genre == null && studio == null) {
        line("AnimeKiri", 540, 1630, 70, palette.accent, centered = true)
    }
    line(since?.let { "Tracking since $it" } ?: "${numbers.format(ms / 60000)} minutes watched", 540, 1840, 38,
        palette.secondary, centered = true, bold = false)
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
