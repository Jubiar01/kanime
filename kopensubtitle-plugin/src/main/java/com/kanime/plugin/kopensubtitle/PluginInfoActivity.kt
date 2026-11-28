package com.kanime.plugin.kopensubtitle

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Minimal info screen (not shown in launcher) for transparency and dynamic discovery.
 */
class PluginInfoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64)
            setBackgroundColor(0xFF17120F.toInt())
        }
        val title = TextView(this).apply {
            text = "KOpenSubtitle Plugin for Kanime"
            textSize = 20f
            setTextColor(0xFFEDE0DA.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "\nProvides online OpenSubtitles captions for sources without built-in subtitles.\nOpen Kanime to enable or manage this plugin."
            textSize = 14f
            setTextColor(0xFFD6C3B8.toInt())
            gravity = Gravity.CENTER
        }
        layout.addView(title)
        layout.addView(subtitle)
        setContentView(layout)
    }
}
