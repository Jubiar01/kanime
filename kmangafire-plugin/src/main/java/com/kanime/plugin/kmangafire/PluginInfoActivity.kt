package com.kanime.plugin.kmangafire

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class PluginInfoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "KMangaFire · MangaFire reader for KAnime\n\nOpen KAnime → Settings → Plugins → Manga to configure this source."
            textSize = 18f
            setPadding(48, 64, 48, 48)
        })
    }
}
