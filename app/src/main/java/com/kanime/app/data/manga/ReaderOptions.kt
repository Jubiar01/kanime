package com.kanime.app.data.manga

import android.content.Context

internal enum class ReaderBackground(val label: String, val argb: Long) {
    BLACK("Black", 0xFF000000), GRAY("Gray", 0xFF303030), WHITE("White", 0xFFFFFFFF)
}

internal data class ReaderOptions(
    val keepScreenOn: Boolean = true,
    val tapToTurn: Boolean = true,
    val volumeKeys: Boolean = false,
    val preload: Boolean = true,
    val brightness: Float = 1f,
    val background: ReaderBackground = ReaderBackground.BLACK,
    val scrollSpeed: Float = 60f // dp per second
) {
    fun save(context: Context) {
        prefs(context).edit()
            .putBoolean("keepScreenOn", keepScreenOn).putBoolean("tapToTurn", tapToTurn)
            .putBoolean("volumeKeys", volumeKeys).putBoolean("preload", preload)
            .putFloat("brightness", brightness).putString("background", background.name)
            .putFloat("scrollSpeed", scrollSpeed).apply()
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("reader_options", Context.MODE_PRIVATE)

        fun load(context: Context): ReaderOptions {
            val p = prefs(context)
            return ReaderOptions(
                p.getBoolean("keepScreenOn", true), p.getBoolean("tapToTurn", true),
                p.getBoolean("volumeKeys", false), p.getBoolean("preload", true),
                p.getFloat("brightness", 1f),
                ReaderBackground.entries.firstOrNull { it.name == p.getString("background", null) }
                    ?: ReaderBackground.BLACK,
                p.getFloat("scrollSpeed", 60f)
            )
        }
    }
}
