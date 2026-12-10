package com.kanime.app.data.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.kanime.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Global uncaught-exception handler that stores crash reports as readable text files inside the
 * app's private storage, so crashes can be reviewed and copied directly from Settings →
 * Diagnostics without connecting adb.
 *
 * The previous handler is always invoked last, so the system crash flow (dialog, process death)
 * behaves exactly as before. Only the newest [MAX_REPORTS] reports are kept.
 */
object CrashHandler {
    private const val TAG = "CrashHandler"
    private const val DIR_NAME = "crash_reports"
    private const val PREFS_NAME = "kanime_crash_prefs"
    private const val KEY_LAST_SEEN = "last_seen_report"
    private const val REPORT_PREFIX = "crash_"
    private const val MAX_REPORTS = 5
    private const val LOGCAT_LINES = 400
    private val timestampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    private val displayFormat = SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.getDefault())

    fun install(context: Context) {
        val application = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeReport(application, thread, throwable) }
                .onFailure { Log.e(TAG, "Could not write crash report", it) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun reportsDir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME)

    /** Stored reports, newest first. */
    fun reportFiles(context: Context): List<File> =
        reportsDir(context).listFiles { file -> file.name.startsWith("crash_") && file.extension == "txt" }
            ?.sortedByDescending { it.name }
            .orEmpty()

    fun latestReport(context: Context): File? = reportFiles(context).firstOrNull()

    /** The newest report that was not acknowledged in the app yet, or null. */
    fun latestUnseenReport(context: Context): File? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getString(KEY_LAST_SEEN, null)
        val files = reportFiles(context)
        if (files.isEmpty()) return null
        val newest = files.first()
        return if (newest.name != lastSeen) newest else null
    }

    fun markSeen(context: Context) {
        latestReport(context)?.let { newest ->
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_SEEN, newest.name)
                .apply()
        }
    }

    fun deleteReports(context: Context) {
        reportFiles(context).forEach { it.delete() }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_SEEN, null)
            .apply()
    }

    /** One-line summary for the settings row: exception type + first KAnime frame. */
    fun reportSummary(file: File): String {
        val text = runCatching { file.readText() }.getOrDefault("")
        val exceptionLine = text.lineSequence().firstOrNull { line ->
            line.isNotBlank() && !line.startsWith("KAnime") && !line.startsWith("Reported")
        }?.trim().orEmpty()
        val appFrame = text.lineSequence().firstOrNull { "com.kanime.app" in it }?.trim().orEmpty()
        return listOf(exceptionLine, appFrame)
            .filter { it.isNotBlank() }
            .joinToString("  •  ")
            .ifBlank { "Unknown crash" }
    }

    fun reportTimestamp(file: File): String {
        val text = runCatching { file.readText() }.getOrDefault("")
        return text.lineSequence().firstOrNull { it.startsWith("Reported: ") }
            ?.removePrefix("Reported: ")
            .orEmpty()
    }

    fun fullReportText(file: File): String = runCatching { file.readText() }.getOrDefault("")

    /**
     * Writes a clearly-labelled sample report through the exact same pipeline as a real crash,
     * so the popup + copy flow can be verified any time without waiting for a real crash.
     */
    fun writeTestReport(context: Context) {
        val synthetic = RuntimeException(
            "Test crash report — triggered manually from Settings → Diagnostics"
        ).apply {
            stackTrace = arrayOf(
                StackTraceElement("com.kanime.app.MainActivity", "onCreate", "MainActivity.kt", 163),
                StackTraceElement("android.app.Activity", "performCreate", "Activity.java", 4100),
            )
        }
        runCatching { writeReport(context.applicationContext, Thread.currentThread(), synthetic) }
            .onFailure { Log.e(TAG, "Could not write test crash report", it) }
    }

    fun shareIntent(context: Context, file: File): Intent =
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "KAnime crash report — ${file.name}")
                putExtra(Intent.EXTRA_TEXT, fullReportText(file))
            },
            "Share crash report"
        )

    fun copyToClipboard(context: Context, file: File): Boolean = runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText("KAnime crash report", fullReportText(file))
        )
        true
    }.getOrDefault(false)

    private fun writeReport(context: Context, thread: Thread, throwable: Throwable) {
        val directory = reportsDir(context)
        directory.mkdirs()
        val report = buildString {
            appendLine("KAnime crash report")
            appendLine("Reported: ${displayFormat.format(Date())}")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine(stackTraceOf(throwable))
            val logcat = recentLogcat()
            if (logcat.isNotBlank()) {
                appendLine()
                appendLine("--- Recent logcat (this process) ---")
                appendLine(logcat)
            }
        }
        File(directory, "${REPORT_PREFIX}${timestampFormat.format(Date())}.txt").writeText(report)
        trimOldReports(directory)
    }

    private fun stackTraceOf(throwable: Throwable): String {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return writer.toString()
    }

    /** Bounded best-effort logcat tail for this process; failures never block the crash flow. */
    private fun recentLogcat(): String = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-t", LOGCAT_LINES.toString(), "--pid=${android.os.Process.myPid()}")
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        output
    }.getOrDefault("")

    private fun trimOldReports(directory: File) {
        directory.listFiles { file -> file.name.startsWith(REPORT_PREFIX) }
            ?.sortedByDescending { it.name }
            ?.drop(MAX_REPORTS)
            ?.forEach { it.delete() }
    }
}
