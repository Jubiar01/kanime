package com.kanime.app.ui.player

import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import com.kanime.app.data.plugin.PluginSubtitle
import com.kanime.app.ui.screens.detectStreamMimeType

internal class ExtensionAudioSourceFactory(
    private val base: MediaSource.Factory,
    private val streamUrl: String,
    private val audio: List<PluginSubtitle>
) : MediaSource.Factory by base {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val video = base.createMediaSource(mediaItem)
        val configuration = mediaItem.localConfiguration
        if (audio.isEmpty() || configuration?.uri?.toString() != streamUrl) return video
        val fallback = configuration.mimeType.takeIf { it == MimeTypes.APPLICATION_M3U8 }
        val extra = audio.take(4).map {
            base.createMediaSource(MediaItem.Builder().setUri(it.url)
                .setMimeType(detectStreamMimeType(it.url, null) ?: fallback).build())
        }
        return MergingMediaSource(true, video, *extra.toTypedArray())
    }
}
