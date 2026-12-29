package com.kanime.app.ui.player

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.text.font.Font
import com.kanime.app.ui.screens.SourceIcon
import androidx.compose.foundation.lazy.itemsIndexed
import com.kanime.app.ui.screens.SourceGroupHeader
import com.kanime.app.ui.screens.ExtensionOptionRow
import com.kanime.app.ui.screens.isExtension
import com.kanime.app.ui.screens.searchRank
import com.kanime.app.ui.components.KanimeChoiceChip
import com.kanime.app.ui.components.chipRowScroll
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import com.kanime.app.ui.components.KanimeTonalIconButton
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ExtensionOff
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SettingsOverscan
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.kanime.app.R
import com.kanime.app.data.model.Episode
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.plugin.PluginServer
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeSlider
import com.kanime.app.ui.components.UpcomingEpisodeCountdownCard
import com.kanime.app.ui.player.anime.AnimeColorProfile
import com.kanime.app.ui.player.anime.AnimeEnhancementStatus
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.screens.formatShortSubtitleLabel
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.LocalPlayerGlass
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.playerGlassSheetBorder
import com.kanime.app.ui.theme.playerGlassSheetColor
import java.util.Locale
import kotlin.math.abs

@UnstableApi
internal enum class VideoPictureMode(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
    val toastLabel: String,
    val exoResizeMode: Int
) {
    FIT(
        shortLabel = "Fit",
        title = "Fit (Original 16:9)",
        subtitle = "Keep original video ratio with no cropping",
        toastLabel = "Picture: Fit (Original)",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    ),
    COVER(
        shortLabel = "Cover",
        title = "Cover (Zoom to Fill)",
        subtitle = "Crop edges to fill wide displays without black bars",
        toastLabel = "Picture: Cover (Fill)",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    ),
    STRETCH(
        shortLabel = "Stretch",
        title = "Stretch (Full Screen)",
        subtitle = "Stretch frame to fill entire viewport",
        toastLabel = "Picture: Stretch (Full)",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
    ),
    CLASSIC_4_3(
        shortLabel = "4:3",
        title = "Classic 4:3",
        subtitle = "Retro 4:3 framing for classic anime",
        toastLabel = "Picture: Classic 4:3",
        exoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
    );

    companion object {
        fun fromName(name: String?): VideoPictureMode =
            entries.firstOrNull { it.name == name } ?: FIT
    }
}

internal data class SheetEmbeddedAudioTrack(
    val key: String,
    val displayName: String,
    val detail: String,
    val isSelected: Boolean
)

internal data class SheetServerAudioOption(
    val typeKey: String,
    val displayName: String,
    val serverCount: Int,
    val activeTrackDetail: String,
    val isSelected: Boolean
)

@Composable
internal fun PlayerModalSheetShell(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    isLandscape: Boolean = false,
    maxWidth: Dp = if (isLandscape) 720.dp else 580.dp,
    maxHeightFraction: Float = if (isLandscape) 0.90f else 0.78f,
    fillMaxFractionHeight: Boolean = false,
    compactForKeyboard: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(isWide: Boolean) -> Unit
) {
    val fallbackHeightDp = (LocalConfiguration.current.screenHeightDp.coerceAtLeast(320) * maxHeightFraction).dp
    val colorScheme = MaterialTheme.colorScheme

    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        // `this.maxWidth` is the measured width; the bare `maxWidth` would resolve to the function
        // parameter (the 580dp cap) and make every portrait sheet "wide".
        val isWide = this.maxWidth >= 560.dp || (isLandscape && this.maxWidth >= 480.dp)
        val boundedMaxHeight = if (constraints.hasBoundedHeight) {
            (this.maxHeight * maxHeightFraction).coerceAtMost(this.maxHeight).coerceAtLeast(180.dp)
        } else {
            fallbackHeightDp.coerceAtLeast(240.dp)
        }
        val heightModifier = if (fillMaxFractionHeight) {
            Modifier.height(boundedMaxHeight)
        } else {
            Modifier.heightIn(max = boundedMaxHeight)
        }

        val glass = LocalPlayerGlass.current && LocalLiquidGlass.current
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(heightModifier)
                .pointerInput(Unit) { detectTapGestures { } },
            color = if (glass) playerGlassSheetColor() else colorScheme.surfaceContainerHigh,
            shape = sheetShape,
            border = if (glass) playerGlassSheetBorder() else BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
            tonalElevation = if (glass) 0.dp else 4.dp,
            shadowElevation = if (glass) 0.dp else 20.dp
        ) {
            Column(
                modifier = Modifier
                    .then(if (fillMaxFractionHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 14.dp)
            ) {
                if (!compactForKeyboard) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 2.dp, bottom = 10.dp)
                            .size(width = 40.dp, height = 4.dp)
                            .clip(PillShape)
                            .background(colorScheme.onSurfaceVariant.copy(alpha = 0.36f))
                    )

                    KanimeBottomSheetHeader(
                        title = title,
                        subtitle = subtitle,
                        icon = icon,
                        onCloseClick = onDismiss,
                        trailingAction = trailingAction
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.28f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fillMaxFractionHeight) Modifier.weight(1f) else Modifier),
                    content = { content(isWide) }
                )
            }
        }
    }
}

@Composable
internal fun PlayerCountdownModalCard(
    playerNextEp: Int,
    playerNextAtSec: Long,
    animeTitle: String,
    thumbnailUrl: String?,
    coverUrl: String,
    metaEpisode: Episode?,
    totalEpisodes: Int?,
    duration: String,
    studio: String,
    isUpcomingSeries: Boolean,
    onCountdownElapsed: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val glass = LocalPlayerGlass.current && LocalLiquidGlass.current
    Surface(
        modifier = modifier
            .widthIn(max = 620.dp)
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .christmasCardFrame(RoundedCornerShape(28.dp)),
        color = if (glass) playerGlassSheetColor() else colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(28.dp),
        border = if (glass) playerGlassSheetBorder() else BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
        tonalElevation = if (glass) 0.dp else 4.dp,
        shadowElevation = if (glass) 0.dp else 20.dp
    ) {
        Column(
            modifier = Modifier
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KanimeBottomSheetHeader(
                title = stringResource(R.string.detail_upcoming_badge),
                subtitle = animeTitle,
                icon = Icons.Rounded.Schedule,
                onCloseClick = onDismiss
            )
            UpcomingEpisodeCountdownCard(
                episodeNumber = playerNextEp,
                airingAtSec = playerNextAtSec,
                animeTitle = animeTitle,
                thumbnailUrl = thumbnailUrl.orEmpty(),
                coverUrl = coverUrl,
                episodeTitle = metaEpisode?.title,
                episodeSummary = metaEpisode?.summary,
                totalEpisodes = totalEpisodes,
                duration = duration,
                studio = studio,
                isUpcomingSeries = isUpcomingSeries,
                onCountdownElapsed = onCountdownElapsed
            )
        }
    }
}

@Composable
internal fun PlayerSettingsHubSheetContent(
    isWide: Boolean,
    isVideoEnhanced: Boolean,
    qualityBadgeText: String,
    activeAudioShortLabel: String,
    activePluginLabel: String,
    picturePillLabel: String,
    autoPlayNext: Boolean,
    autoSkipIntroOutro: Boolean,
    matchDisplayFrameRate: Boolean,
    smoothMotion60Fps: Boolean = false,
    onOpenEnhance: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSource: () -> Unit,
    onOpenPicture: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleAutoSkipIntroOutro: (Boolean) -> Unit,
    onToggleMatchFrameRate: (Boolean) -> Unit,
    onToggleSmoothMotion60Fps: (Boolean) -> Unit = {},
    watchTogetherSubtitle: String = "Watch in sync with friends",
    isWatchTogetherActive: Boolean = false,
    onOpenWatchTogether: () -> Unit = {}
) {
    val audioTitle = stringResource(R.string.player_audio)
    val audioSubtitle = stringResource(R.string.player_audio_options, activeAudioShortLabel)
    val navItems = listOf(
        Triple(Icons.Rounded.Group, stringResource(R.string.watch_together_title), watchTogetherSubtitle) to Pair(isWatchTogetherActive, onOpenWatchTogether),
        Triple(Icons.Default.AutoAwesome, "Anime4K Shaders", if (isVideoEnhanced) qualityBadgeText else "Off") to Pair(isVideoEnhanced, onOpenEnhance),
        Triple(Icons.Default.Headphones, audioTitle, audioSubtitle) to Pair(false, onOpenAudio),
        Triple(Icons.Default.Extension, "Source Plugin", activePluginLabel) to Pair(false, onOpenSource),
        Triple(Icons.Default.AspectRatio, "Picture & Aspect Ratio", picturePillLabel) to Pair(false, onOpenPicture),
        Triple(Icons.Default.PictureInPicture, "Picture-in-Picture", "Floating mini window") to Pair(false, onEnterPip)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isWide) {
            SheetSectionLabel("QUICK PANELS")
            navItems.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { (meta, action) ->
                        Box(modifier = Modifier.weight(1f)) {
                            PlayerSheetNavRow(
                                icon = meta.first,
                                title = meta.second,
                                subtitle = meta.third,
                                highlighted = action.first,
                                onClick = action.second
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            SheetSectionLabel("PLAYBACK AUTOMATION")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PlayerSheetSwitchRow(
                        icon = Icons.Default.SkipNext,
                        title = "Auto-Play Next Episode",
                        subtitle = if (autoPlayNext) "Enabled" else "Disabled",
                        checked = autoPlayNext,
                        onCheckedChange = onToggleAutoPlayNext
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    PlayerSheetSwitchRow(
                        icon = Icons.Default.FastForward,
                        title = "Auto-Skip Intro / Outro",
                        subtitle = if (autoSkipIntroOutro) "Auto-skips with Undo option" else "Tap button to skip",
                        checked = autoSkipIntroOutro,
                        onCheckedChange = onToggleAutoSkipIntroOutro
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    PlayerSheetSwitchRow(
                        icon = Icons.Default.Speed,
                        title = "Match Display Refresh Rate",
                        subtitle = when {
                            !matchDisplayFrameRate -> "Use system refresh rate"
                            smoothMotion60Fps -> "Syncs 60fps output"
                            else -> "Syncs 24fps on Android 11+"
                        },
                        checked = matchDisplayFrameRate,
                        onCheckedChange = onToggleMatchFrameRate
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    PlayerSheetSwitchRow(
                        icon = Icons.Default.PlayCircle,
                        title = "Smooth 60fps Motion",
                        subtitle = if (smoothMotion60Fps) "GPU optical flow ON" else "Native 24fps cadence",
                        checked = smoothMotion60Fps,
                        onCheckedChange = onToggleSmoothMotion60Fps
                    )
                }
            }
        } else {
            navItems.forEach { (meta, action) ->
                PlayerSheetNavRow(
                    icon = meta.first,
                    title = meta.second,
                    subtitle = meta.third,
                    highlighted = action.first,
                    onClick = action.second
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            SheetSectionLabel("PLAYBACK AUTOMATION")
            PlayerSheetSwitchRow(
                icon = Icons.Default.SkipNext,
                title = "Auto-Play Next Episode",
                subtitle = if (autoPlayNext) "Enabled" else "Disabled",
                checked = autoPlayNext,
                onCheckedChange = onToggleAutoPlayNext
            )
            PlayerSheetSwitchRow(
                icon = Icons.Default.FastForward,
                title = "Auto-Skip Intro / Outro",
                subtitle = if (autoSkipIntroOutro) "Auto-skips with Undo option" else "Tap button to skip",
                checked = autoSkipIntroOutro,
                onCheckedChange = onToggleAutoSkipIntroOutro
            )
            PlayerSheetSwitchRow(
                icon = Icons.Default.PlayCircle,
                title = "Smooth 60fps Motion",
                subtitle = if (smoothMotion60Fps) "GPU optical flow ON" else "Native 24fps cadence",
                checked = smoothMotion60Fps,
                onCheckedChange = onToggleSmoothMotion60Fps
            )
            PlayerSheetSwitchRow(
                icon = Icons.Default.Speed,
                title = "Match Display Refresh Rate",
                subtitle = when {
                    !matchDisplayFrameRate -> "Use system refresh rate"
                    smoothMotion60Fps -> "Syncs 60fps output"
                    else -> "Syncs 24fps on Android 11+"
                },
                checked = matchDisplayFrameRate,
                onCheckedChange = onToggleMatchFrameRate
            )
        }
    }
}

@Composable
internal fun PlayerStreamsSheetContent(
    autoSelectStream: Boolean,
    onAutoSelectStreamChange: (Boolean) -> Unit,
    availableServers: List<PluginServer>,
    selectedServer: PluginServer?,
    selectedAudioType: String,
    activeVideoShortLabel: String?,
    videoQualityOptions: List<VideoQualityOption> = emptyList(),
    isAutoMaxQuality: Boolean = false,
    onSelectAutoMaxQuality: (() -> Unit)? = null,
    onSelectVideoQuality: ((String) -> Unit)? = null,
    onSelectServer: (PluginServer) -> Unit,
    isOfflinePlayback: Boolean = false
) {
    val grouped = remember(availableServers, isOfflinePlayback) {
        when {
            isOfflinePlayback -> emptyMap()
            availableServers.isNotEmpty() -> availableServers.groupBy { it.name }
            else -> {
                mapOf(
                    "HD-1" to listOf(
                        PluginServer("HD-1", "hd1-sub", "sub"),
                        PluginServer("HD-1", "hd1-dub", "dub")
                    ),
                    "Vidstream-2" to listOf(
                        PluginServer("Vidstream-2", "vid2-sub", "sub"),
                        PluginServer("Vidstream-2", "vid2-dub", "dub")
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isOfflinePlayback) {
            PlayerSheetSwitchRow(
                icon = Icons.Rounded.HighQuality,
                title = "Auto select stream",
                subtitle = if (autoSelectStream) "Pick best available server automatically" else "Locked to selected server (no auto-switch)",
                checked = autoSelectStream,
                onCheckedChange = onAutoSelectStreamChange
            )
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (isOfflinePlayback) {
                item(key = "offline_playback_status") {
                    SheetOptionSelectCard(
                        icon = Icons.Default.DownloadDone,
                        title = stringResource(R.string.player_offline_storage_title),
                        subtitle = if (!activeVideoShortLabel.isNullOrBlank()) {
                            stringResource(R.string.player_offline_storage_desc_quality, activeVideoShortLabel)
                        } else {
                            stringResource(R.string.player_offline_storage_desc)
                        },
                        trailingBadge = activeVideoShortLabel ?: stringResource(R.string.player_offline_stream_subtitle),
                        selected = true,
                        onClick = {}
                    )
                }
            }
            if (videoQualityOptions.size >= 2 && onSelectVideoQuality != null) {
                item(key = "header_video_quality") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.ui_video_quality),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = PillShape
                        ) {
                            Text(
                                text = activeVideoShortLabel ?: "1080p",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                if (onSelectAutoMaxQuality != null) {
                    item(key = "vq_auto_max") {
                        SheetOptionSelectCard(
                            icon = Icons.Rounded.HighQuality,
                            title = "Auto (Max available)",
                            subtitle = "Automatically unlock up to 2160p / 1440p",
                            trailingBadge = if (isAutoMaxQuality) activeVideoShortLabel else null,
                            selected = isAutoMaxQuality,
                            onClick = onSelectAutoMaxQuality
                        )
                    }
                }
                items(videoQualityOptions, key = { "vq_${it.key}" }) { vq ->
                    SheetOptionSelectCard(
                        icon = Icons.Rounded.HighQuality,
                        title = vq.shortLabel,
                        subtitle = vq.detailLabel.ifBlank { "Stream resolution track" },
                        trailingBadge = if (vq.isSelected) "Active" else null,
                        selected = !isAutoMaxQuality && vq.isSelected,
                        onClick = { onSelectVideoQuality(vq.key) }
                    )
                }
            }

            val byQuality = !isOfflinePlayback &&
                availableServers.any { VideoQualitySelector.streamHeight(it.name) != null }
            if (byQuality) {
                items(
                    availableServers.sortedByDescending { VideoQualitySelector.streamHeight(it.name) ?: 0 },
                    key = { "q_${it.sourceId}_${it.type}" }
                ) { srv ->
                    val height = VideoQualitySelector.streamHeight(srv.name)
                    SheetOptionSelectCard(
                        icon = Icons.Rounded.HighQuality,
                        title = height?.let { VideoQualitySelector.qualityTitle(it) } ?: srv.name,
                        subtitle = "${srv.type.replaceFirstChar { it.uppercase() }} - ${srv.name}",
                        trailingBadge = if (selectedServer?.sourceId == srv.sourceId) "Active" else null,
                        selected = selectedServer?.sourceId == srv.sourceId,
                        onClick = { onSelectServer(srv) }
                    )
                }
            } else grouped.forEach { (serverName, srvList) ->
                item(key = "header_$serverName") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = serverName,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = PillShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${srvList.size} ${if (srvList.size == 1) "stream" else "streams"}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = IconTint.INDIGO.color,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                items(srvList, key = { "${it.sourceId}_${it.type}" }) { srv ->
                    val isSelected = selectedServer?.sourceId == srv.sourceId ||
                        (selectedServer == null && srv.name == "HD-1" && srv.type == selectedAudioType)
                    val serverAudioTag = srv.type.replaceFirstChar { it.uppercase() }
                    val streamTag = if (isSelected && !activeVideoShortLabel.isNullOrBlank()) {
                        activeVideoShortLabel
                    } else {
                        null
                    }
                    SheetOptionSelectCard(
                        icon = Icons.Default.PlayCircle,
                        title = "${srv.name} - $serverAudioTag",
                        subtitle = if (isSelected) "Currently streaming" else "Tap to switch server",
                        trailingBadge = streamTag,
                        selected = isSelected,
                        onClick = { onSelectServer(srv) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerSubtitlesSheetContent(
    isWide: Boolean,
    subtitleSheetTab: Int,
    onSelectTab: (Int) -> Unit,
    subtitlesEnabled: Boolean,
    onToggleSubtitles: (Boolean) -> Unit,
    canUseOpenSub: Boolean,
    useOpenSubtitle: Boolean,
    isLoadingOpenSubtitles: Boolean,
    openSubStatusText: String,
    onToggleOpenSubtitle: (Boolean) -> Unit,
    hasExternalSubtitles: Boolean,
    subtitleDelayMs: Long,
    subtitleScale: Double,
    isAutoSyncing: Boolean,
    onShiftDelay: (Long) -> Unit,
    onResetDelayAndScale: () -> Unit,
    onSyncToLine: () -> Unit,
    onAutoSync: () -> Unit,
    showHardsubNotice: Boolean,
    secondaryPool: List<String>,
    secondarySubtitleTrack: String?,
    onSelectSecondaryTrack: (String?) -> Unit,
    subOptions: List<String>,
    selectedSubtitleTrack: String,
    onSelectTrackOption: (String) -> Unit,
    captionStyle: CaptionStyleSettings,
    onUpdateCaptionStyle: ((CaptionStyleSettings) -> CaptionStyleSettings) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented Tracks / Style tab switcher
        Surface(
            color = colorScheme.surfaceContainer,
            shape = PillShape,
            border = BorderStroke(0.7.dp, colorScheme.outlineVariant.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Tracks", "Style").forEachIndexed { idx, tabLabel ->
                    val selected = subtitleSheetTab == idx
                    Surface(
                        onClick = { onSelectTab(idx) },
                        color = if (selected) colorScheme.primaryContainer else Color.Transparent,
                        shape = PillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            Text(
                                text = tabLabel,
                                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (subtitleSheetTab == 0) {
            val distinctOptions = remember(subOptions) { subOptions.distinct() }

            @Composable
            fun MasterAndOpenSubSection() {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerSheetSwitchRow(
                        icon = Icons.Default.Subtitles,
                        title = "Subtitles",
                        subtitle = if (subtitlesEnabled) "Captions enabled" else "Captions hidden",
                        checked = subtitlesEnabled,
                        onCheckedChange = onToggleSubtitles
                    )

                    Surface(
                        color = colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.player_use_kopensubtitle),
                                        color = colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (isLoadingOpenSubtitles) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = openSubStatusText,
                                    color = colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = canUseOpenSub && useOpenSubtitle,
                                enabled = canUseOpenSub,
                                onCheckedChange = onToggleOpenSubtitle,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colorScheme.onPrimary,
                                    checkedTrackColor = colorScheme.primary
                                )
                            )
                        }
                    }

                    if (subtitlesEnabled && hasExternalSubtitles) {
                        Surface(
                            color = colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.player_subtitle_sync),
                                            color = colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = stringResource(R.string.player_subtitle_sync_hint),
                                            color = colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val delaySec = subtitleDelayMs / 1000.0
                                    val delayLabel = if (subtitleDelayMs > 0L) {
                                        String.format(Locale.US, "+%.1fs", delaySec)
                                    } else {
                                        String.format(Locale.US, "%.1fs", delaySec)
                                    }
                                    val hasShift = subtitleDelayMs != 0L || subtitleScale != 1.0
                                    Box(
                                        modifier = Modifier
                                            .clip(PillShape)
                                            .background(
                                                if (hasShift) colorScheme.primaryContainer
                                                else colorScheme.surfaceContainerHighest
                                            )
                                            .clickable(enabled = hasShift, onClick = onResetDelayAndScale)
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = if (hasShift) "$delayLabel · ${stringResource(R.string.player_subtitle_sync_reset)}" else delayLabel,
                                            color = if (hasShift) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(-1000L to "-1s", -100L to "-0.1s", 100L to "+0.1s", 1000L to "+1s").forEach { (step, label) ->
                                        KanimeTonalButton(
                                            onClick = { onShiftDelay(step) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    KanimeFilledButton(
                                        onClick = onSyncToLine,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.TouchApp,
                                            contentDescription = null,
                                            tint = IconTint.onPrimary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.player_subtitle_sync_line),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    KanimeTonalButton(
                                        onClick = onAutoSync,
                                        enabled = !isAutoSyncing,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                    ) {
                                        if (isAutoSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                                color = colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.AutoFixHigh,
                                                contentDescription = null,
                                                tint = IconTint.AMBER.color,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.player_subtitle_auto_sync),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.player_subtitle_sync_line_hint),
                                    color = colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    if (secondaryPool.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SheetSectionLabel(stringResource(R.string.player_subtitle_dual_title))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .chipRowScroll(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                KanimeChoiceChip(
                                    selected = secondarySubtitleTrack == null,
                                    onClick = { onSelectSecondaryTrack(null) },
                                    label = { Text(stringResource(R.string.player_subtitle_dual_off)) },
                                    shape = PillShape
                                )
                                secondaryPool.forEach { trackLang ->
                                    val selected = secondarySubtitleTrack.equals(trackLang, ignoreCase = true)
                                    KanimeChoiceChip(
                                        selected = selected,
                                        onClick = { onSelectSecondaryTrack(if (selected) null else trackLang) },
                                        label = { Text(formatShortSubtitleLabel(trackLang)) },
                                        shape = PillShape
                                    )
                                }
                            }
                        }
                    }

                    if (showHardsubNotice) {
                        Surface(
                            color = colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                text = stringResource(R.string.player_hardsub_notice),
                                color = colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.47f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MasterAndOpenSubSection()
                    }

                    VerticalDivider(
                        thickness = 0.7.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.28f),
                        modifier = Modifier.fillMaxHeight()
                    )

                    Column(
                        modifier = Modifier
                            .weight(0.53f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SheetSectionLabel("SUBTITLE TRACKS (${distinctOptions.size})")
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            items(distinctOptions, key = { it }) { opt ->
                                val isSelected = (opt == "Off" && !subtitlesEnabled) ||
                                    (opt != "Off" && subtitlesEnabled && selectedSubtitleTrack.equals(opt, ignoreCase = true))
                                SheetOptionSelectCard(
                                    icon = Icons.Default.Subtitles,
                                    title = opt,
                                    subtitle = if (opt == "Off") "Hide primary captions" else null,
                                    selected = isSelected,
                                    onClick = { onSelectTrackOption(opt) }
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    item(key = "subtitle_controls") {
                        MasterAndOpenSubSection()
                    }
                    item(key = "subtitle_tracks_header") {
                        SheetSectionLabel(
                            text = "SUBTITLE TRACKS (${distinctOptions.size})",
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(distinctOptions, key = { it }) { opt ->
                        val isSelected = (opt == "Off" && !subtitlesEnabled) ||
                            (opt != "Off" && subtitlesEnabled && selectedSubtitleTrack.equals(opt, ignoreCase = true))
                        SheetOptionSelectCard(
                            icon = Icons.Default.Subtitles,
                            title = opt,
                            subtitle = if (opt == "Off") "Hide primary captions" else null,
                            selected = isSelected,
                            onClick = { onSelectTrackOption(opt) }
                        )
                    }
                }
            }
        } else {
            val previewFontFamily = when (captionStyle.font) {
                CaptionFont.CRUNCHY -> FontFamily(Font(R.font.fira_sans_bold, FontWeight.Bold))
                CaptionFont.GEIST -> GeistFontFamily
                CaptionFont.SANS_SERIF -> FontFamily.SansSerif
                CaptionFont.SERIF -> FontFamily.Serif
                CaptionFont.MONOSPACE -> FontFamily.Monospace
                CaptionFont.CASUAL -> FontFamily.Cursive
            }
            val previewShadow = when (captionStyle.edgeStyle) {
                CaptionEdgeStyle.OUTLINE -> Shadow(color = colorScheme.scrim, offset = Offset(0f, 3f), blurRadius = 4f)
                CaptionEdgeStyle.DROP_SHADOW -> Shadow(color = colorScheme.scrim, offset = Offset(3f, 3f), blurRadius = 5f)
                CaptionEdgeStyle.RAISED -> Shadow(color = colorScheme.scrim, offset = Offset(0f, 3f), blurRadius = 3f)
                CaptionEdgeStyle.NONE -> Shadow.None
            }

            @Composable
            fun CaptionPreviewBox(stageModifier: Modifier) {
                Box(
                    modifier = stageModifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF161619),
                                    Color(0xFF242428),
                                    Color(0xFF101012)
                                )
                            )
                        )
                        .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = when (captionStyle.position) {
                        CaptionPosition.LOW -> Alignment.BottomCenter
                        CaptionPosition.NORMAL -> Alignment.Center
                        CaptionPosition.HIGH -> Alignment.TopCenter
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(captionStyle.background.argb))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        if (captionStyle.edgeStyle == CaptionEdgeStyle.OUTLINE) {
                            val strokePx = with(LocalDensity.current) {
                                captionStyle.textSize.previewSp.sp.toPx()
                            } * CAPTION_STROKE_RATIO
                            Text(
                                text = stringResource(R.string.ui_this_is_how_your_anime_captions_look),
                                color = Color.Black,
                                fontFamily = previewFontFamily,
                                fontWeight = if (captionStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                                fontSize = captionStyle.textSize.previewSp.sp,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round)
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                        Text(
                            text = stringResource(R.string.ui_this_is_how_your_anime_captions_look),
                            color = Color(captionStyle.textColor.argb),
                            fontFamily = previewFontFamily,
                            fontWeight = if (captionStyle.isBold) FontWeight.Bold else FontWeight.Normal,
                            fontSize = captionStyle.textSize.previewSp.sp,
                            style = MaterialTheme.typography.bodyMedium.copy(shadow = previewShadow),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            @Composable
            fun StyleControlsColumn(columnModifier: Modifier) {
                Column(
                    modifier = columnModifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Font + Weight card
                    Surface(
                        color = colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SheetSectionLabel("Font Family")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .chipRowScroll(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CaptionFont.entries.forEach { font ->
                                    KanimeChoiceChip(
                                        selected = captionStyle.font == font,
                                        onClick = { onUpdateCaptionStyle { it.copy(font = font) } },
                                        label = { Text(font.label) },
                                        shape = PillShape
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.ui_bold_captions),
                                    color = colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Switch(
                                    checked = captionStyle.isBold,
                                    onCheckedChange = { bold -> onUpdateCaptionStyle { it.copy(isBold = bold) } }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.player_subtitle_preserve_styles),
                                        color = colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.player_subtitle_preserve_styles_desc),
                                        color = colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = captionStyle.preserveEmbeddedStyles,
                                    onCheckedChange = { preserve ->
                                        onUpdateCaptionStyle { it.copy(preserveEmbeddedStyles = preserve) }
                                    }
                                )
                            }
                        }
                    }

                    // Size & Position card
                    Surface(
                        color = colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SheetSectionLabel("Text Size")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CaptionTextSize.entries.forEach { size ->
                                    KanimeChoiceChip(
                                        selected = captionStyle.textSize == size,
                                        onClick = { onUpdateCaptionStyle { it.copy(textSize = size) } },
                                        label = { Text(size.label, maxLines = 1) },
                                        shape = PillShape,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            SheetSectionLabel("Vertical Position")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CaptionPosition.entries.forEach { pos ->
                                    KanimeChoiceChip(
                                        selected = captionStyle.position == pos,
                                        onClick = { onUpdateCaptionStyle { it.copy(position = pos) } },
                                        label = { Text(pos.label, maxLines = 1) },
                                        shape = PillShape,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Color, Edge, Background card
                    Surface(
                        color = colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SheetSectionLabel("Text Color")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .chipRowScroll(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CaptionColor.entries.forEach { col ->
                                    val isSelected = captionStyle.textColor == col
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.clickable {
                                            onUpdateCaptionStyle { it.copy(textColor = col) }
                                        }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(col.argb))
                                                .border(
                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                    color = if (isSelected) colorScheme.primary else colorScheme.outline.copy(alpha = 0.5f),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = col.label,
                                                    tint = IconTint.GREEN.on(Color(col.argb)),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = col.label,
                                            color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }

                            SheetSectionLabel("Edge Style")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .chipRowScroll(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CaptionEdgeStyle.entries.forEach { edge ->
                                    KanimeChoiceChip(
                                        selected = captionStyle.edgeStyle == edge,
                                        onClick = { onUpdateCaptionStyle { it.copy(edgeStyle = edge) } },
                                        label = { Text(edge.label) },
                                        shape = PillShape
                                    )
                                }
                            }

                            SheetSectionLabel("Background")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CaptionBackground.entries.forEach { bg ->
                                    KanimeChoiceChip(
                                        selected = captionStyle.background == bg,
                                        onClick = { onUpdateCaptionStyle { it.copy(background = bg) } },
                                        label = { Text(bg.label, maxLines = 1) },
                                        shape = PillShape,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.39f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SheetSectionLabel("LIVE PREVIEW")
                        CaptionPreviewBox(
                            stageModifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        Surface(
                            color = colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                text = "${captionStyle.font.label} · ${captionStyle.textSize.label} · ${captionStyle.position.label}",
                                color = colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    VerticalDivider(
                        thickness = 0.7.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.28f),
                        modifier = Modifier.fillMaxHeight()
                    )

                    StyleControlsColumn(
                        columnModifier = Modifier
                            .weight(0.61f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    CaptionPreviewBox(
                        stageModifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    StyleControlsColumn(
                        columnModifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerAudioSheetContent(
    soundBoostLevel: SoundBoostLevel,
    soundBoostUnavailable: Boolean,
    onOpenSoundBooster: () -> Unit,
    nightModeAudio: Boolean,
    nightModeSupported: Boolean,
    nightModeUnavailable: Boolean,
    onNightModeToggle: (Boolean) -> Unit,
    passthroughEnabled: Boolean,
    passthroughDolbyTrackActive: Boolean,
    passthroughOutputSupported: Boolean,
    onPassthroughToggle: (Boolean) -> Unit,
    audioDelayMs: Int,
    onAudioDelayChange: (Int) -> Unit,
    embeddedAudioTracks: List<SheetEmbeddedAudioTrack>,
    onSelectEmbeddedTrack: (SheetEmbeddedAudioTrack) -> Unit,
    serverAudioGroups: List<SheetServerAudioOption>,
    onSelectServerAudio: (String) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item(key = "sound_booster") {
            SoundBoosterControls(soundBoostLevel, soundBoostUnavailable, onOpenSoundBooster)
        }
        item(key = "night_mode_audio") {
            NightModeAudioRow(
                enabled = nightModeAudio,
                supported = nightModeSupported,
                unavailable = nightModeUnavailable,
                onToggle = onNightModeToggle
            )
        }
        item(key = "dolby_passthrough") {
            DolbyPassthroughRow(
                enabled = passthroughEnabled,
                dolbyTrackActive = passthroughDolbyTrackActive,
                outputSupported = passthroughOutputSupported,
                onToggle = onPassthroughToggle
            )
        }
        item(key = "audio_delay_sync") {
            AudioDelayControls(
                offsetMs = audioDelayMs,
                onOffsetChange = onAudioDelayChange
            )
        }
        if (embeddedAudioTracks.size > 1) {
            item(key = "embedded_audio_header") {
                SheetSectionLabel(
                    text = "IN-STREAM AUDIO TRACKS",
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(embeddedAudioTracks, key = { it.key }) { track ->
                SheetOptionSelectCard(
                    icon = Icons.Default.GraphicEq,
                    title = track.displayName,
                    subtitle = track.detail.takeIf { it.isNotBlank() },
                    selected = track.isSelected,
                    onClick = { onSelectEmbeddedTrack(track) }
                )
            }
        }

        item(key = "source_audio_header") {
            SheetSectionLabel(
                text = if (embeddedAudioTracks.size > 1) "SOURCE AUDIO STREAMS" else "AVAILABLE AUDIO",
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(serverAudioGroups, key = { "srv_audio_${it.typeKey}" }) { option ->
            val subtitleParts = listOfNotNull(
                "${option.serverCount} ${if (option.serverCount == 1) "server" else "servers"}",
                option.activeTrackDetail.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            SheetOptionSelectCard(
                icon = Icons.Default.RecordVoiceOver,
                title = option.displayName,
                subtitle = subtitleParts,
                selected = option.isSelected,
                onClick = { onSelectServerAudio(option.typeKey) }
            )
        }
    }
}

@Composable
internal fun DolbyPassthroughRow(
    enabled: Boolean,
    dolbyTrackActive: Boolean,
    outputSupported: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.SurroundSound,
                    contentDescription = null,
                    tint = if (enabled) IconTint.GREEN.color else IconTint.VIOLET.color,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.player_audio_passthrough),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            enabled && dolbyTrackActive -> stringResource(R.string.player_audio_passthrough_active)
                            enabled && !outputSupported -> stringResource(R.string.player_audio_passthrough_armed)
                            enabled -> stringResource(R.string.player_audio_passthrough_desc)
                            else -> stringResource(R.string.player_audio_passthrough_decode_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle
            )
        }
    }
}

@Composable
internal fun PlayerSourceSheetContent(
    availablePlugins: List<AnimeSourcePlugin>,
    activeSourceId: String,
    sourceFilterTab: String,
    onSelectFilterTab: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectPlugin: (AnimeSourcePlugin) -> Unit,
    isWide: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val installedCount = remember(availablePlugins) { availablePlugins.count { it.isInstalled } }
    val filteredPlugins = remember(availablePlugins, sourceFilterTab, searchQuery) {
        availablePlugins
            .filter { sourceFilterTab != "Installed" || it.isInstalled }
            .mapNotNull { plugin -> plugin.searchRank(searchQuery)?.let { plugin to it } }
            .sortedWith(
                compareBy<Pair<AnimeSourcePlugin, Int>> { it.first.isExtension }
                    .thenBy { it.second }
                    .thenByDescending { it.first.isInstalled && it.first.isEnabled }
                    .thenByDescending { it.first.isInstalled }
                    .thenBy { it.first.name.lowercase() }
            )
            .map { it.first }
    }

    @Composable
    fun FilterChipsRow(modifier: Modifier = Modifier) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
        ) {
            listOf(
                "Installed" to "Installed ($installedCount)",
                "All Plugins" to "All (${availablePlugins.size})"
            ).forEach { (tabKey, tabLabel) ->
                KanimeChoiceChip(
                    selected = sourceFilterTab == tabKey,
                    onClick = { onSelectFilterTab(tabKey) },
                    label = { Text(tabLabel, maxLines = 1) },
                    shape = PillShape
                )
            }
        }
    }

    @Composable
    fun PluginSearchField(modifier: Modifier = Modifier) {
        Surface(
            modifier = modifier.heightIn(min = 42.dp),
            shape = PillShape,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.28f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = IconTint.TEAL.color,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ui_search_plugins_or_extensions),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    KanimeIconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = IconTint.CORAL.color,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isWide && availablePlugins.size > 3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChipsRow()
                PluginSearchField(modifier = Modifier.weight(1f))
            }
        } else {
            FilterChipsRow(modifier = Modifier.fillMaxWidth())
            if (availablePlugins.size > 3) {
                PluginSearchField(modifier = Modifier.fillMaxWidth())
            }
        }

        if (filteredPlugins.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ExtensionOff,
                        contentDescription = null,
                        tint = IconTint.TEAL.color.copy(alpha = 0.6f),
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = if (sourceFilterTab == "Installed" && searchQuery.isBlank()) "No sources installed yet" else "No matching sources found",
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.ui_install_or_manage_plugins_in_settings_vi),
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val extensionCount = filteredPlugins.count { it.isExtension }
                itemsIndexed(filteredPlugins, key = { _, it -> it.id }) { index, plugin ->
                    if (extensionCount > 0 && (index == 0 || filteredPlugins[index - 1].isExtension != plugin.isExtension)) {
                        SourceGroupHeader(
                            plugin.isExtension,
                            if (plugin.isExtension) extensionCount else filteredPlugins.size - extensionCount
                        )
                    }
                    if (plugin.isExtension) {
                        ExtensionOptionRow(
                            plugin, plugin.id == activeSourceId,
                            if (plugin.id == activeSourceId) "Active" else null
                        ) { onSelectPlugin(plugin) }
                        return@itemsIndexed
                    }
                    val isSelected = plugin.id == activeSourceId
                    val canUse = plugin.isInstalled && plugin.isEnabled
                    val statusText = when {
                        plugin.isInstalled && plugin.isEnabled -> "Installed • Active"
                        plugin.isInstalled -> "Installed • Disabled"
                        else -> "Not Installed"
                    }
                    Surface(
                        onClick = { onSelectPlugin(plugin) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                        border = BorderStroke(
                            width = if (isSelected) 1.dp else 0.8.dp,
                            color = if (isSelected) colorScheme.primary.copy(alpha = 0.45f)
                            else colorScheme.outlineVariant.copy(alpha = 0.22f)
                        ),
                        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    color = when {
                                        isSelected && canUse -> colorScheme.primary.copy(alpha = 0.16f)
                                        canUse -> colorScheme.secondaryContainer
                                        else -> colorScheme.surfaceContainerHighest
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    SourceIcon(plugin.packageName, Modifier.padding(4.dp)) {
                                        Icon(
                                            imageVector = if (canUse) Icons.Default.Extension else Icons.Default.ExtensionOff,
                                            contentDescription = null,
                                            tint = when {
                                                isSelected && canUse -> IconTint.GREEN.color
                                                canUse -> IconTint.TEAL.color
                                                else -> IconTint.TEAL.color.copy(alpha = 0.6f)
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = plugin.name,
                                            color = if (canUse) colorScheme.onSurface else colorScheme.onSurface.copy(alpha = 0.6f),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            color = colorScheme.surfaceContainerHighest,
                                            shape = PillShape
                                        ) {
                                            Text(
                                                text = "v${plugin.installedVersion ?: plugin.version}",
                                                color = colorScheme.primary.copy(alpha = if (canUse) 1f else 0.6f),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "$statusText • ${plugin.author}",
                                        color = when {
                                            plugin.isInstalled && plugin.isEnabled -> colorScheme.primary
                                            plugin.isInstalled -> colorScheme.tertiary
                                            else -> colorScheme.onSurfaceVariant
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (isSelected && canUse) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = IconTint.GREEN.color,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerSpeedSheetContent(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    isWide: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }

    @Composable
    fun SpeedPresetCard(spd: Float, modifier: Modifier = Modifier) {
        val isSelected = abs(playbackSpeed - spd) < 0.01f
        Surface(
            onClick = { onSelectSpeed(spd) },
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainer,
            border = BorderStroke(
                width = if (isSelected) 1.2.dp else 0.8.dp,
                color = if (isSelected) colorScheme.primary else colorScheme.outlineVariant.copy(alpha = 0.24f)
            ),
            modifier = modifier.christmasCardFrame(RoundedCornerShape(14.dp))
        ) {
            Column(
                modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${trimSheetSpeed(spd)}x",
                    color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = if (abs(spd - 1.0f) < 0.01f) "Normal" else if (spd < 1.0f) "Slower" else "Faster",
                    color = if (isSelected) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Fine speed stepper bar
        Surface(
            color = colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                KanimeTonalIconButton(
                    onClick = {
                        val next = ((playbackSpeed - 0.25f).coerceIn(0.5f, 2.0f) * 100f).toInt() / 100f
                        onSelectSpeed(next)
                    },
                    enabled = playbackSpeed > 0.51f,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = IconTint.CORAL.color
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Slower", modifier = Modifier.size(20.dp))
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (abs(playbackSpeed - 1.0f) < 0.01f) "1.0x (Normal)" else "${trimSheetSpeed(playbackSpeed)}x",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.ui_tap_preset_or_step_0_25x),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                KanimeTonalIconButton(
                    onClick = {
                        val next = ((playbackSpeed + 0.25f).coerceIn(0.5f, 2.0f) * 100f).toInt() / 100f
                        onSelectSpeed(next)
                    },
                    enabled = playbackSpeed < 1.99f,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = IconTint.GREEN.color
                    ),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Faster", modifier = Modifier.size(20.dp))
                }
            }
        }

        if (isWide && LocalDensity.current.fontScale < 1.3f) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speeds.forEach { spd ->
                    SpeedPresetCard(spd = spd, modifier = Modifier.weight(1f))
                }
            }
        } else {
            speeds.chunked(3).forEach { rowSpeeds ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowSpeeds.forEach { spd ->
                        SpeedPresetCard(spd = spd, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@UnstableApi
@Composable
internal fun PlayerPictureSheetContent(
    isWide: Boolean,
    pictureMode: VideoPictureMode,
    videoZoom: Float,
    onSelectMode: (VideoPictureMode) -> Unit,
    onZoomChange: (Float) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    fun iconForMode(mode: VideoPictureMode): ImageVector = when (mode) {
        VideoPictureMode.FIT -> Icons.Rounded.FitScreen
        VideoPictureMode.COVER -> Icons.Rounded.CropFree
        VideoPictureMode.STRETCH -> Icons.Rounded.SettingsOverscan
        VideoPictureMode.CLASSIC_4_3 -> Icons.Rounded.AspectRatio
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SheetSectionLabel("ASPECT RATIO & FRAMING")

        if (isWide) {
            VideoPictureMode.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { mode ->
                        Box(modifier = Modifier.weight(1f)) {
                            SheetOptionSelectCard(
                                icon = iconForMode(mode),
                                title = mode.title,
                                subtitle = mode.subtitle,
                                selected = pictureMode == mode,
                                onClick = { onSelectMode(mode) }
                            )
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoPictureMode.entries.forEach { mode ->
                    SheetOptionSelectCard(
                        icon = iconForMode(mode),
                        title = mode.title,
                        subtitle = mode.subtitle,
                        selected = pictureMode == mode,
                        onClick = { onSelectMode(mode) }
                    )
                }
            }
        }

        Surface(
            color = colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ui_video_zoom),
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.0f, 1.15f, 1.3f).forEach { preset ->
                            val isPreset = abs(videoZoom - preset) < 0.02f
                            Surface(
                                onClick = { onZoomChange(preset) },
                                shape = PillShape,
                                color = if (isPreset) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = "${(preset * 100).toInt()}%",
                                    color = if (isPreset) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            shape = PillShape,
                            color = colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${(videoZoom * 100).toInt()}%",
                                color = colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                KanimeSlider(
                    value = videoZoom,
                    onValueChange = onZoomChange,
                    valueRange = 1.0f..1.5f,
                    colors = SliderDefaults.colors(
                        thumbColor = colorScheme.primary,
                        activeTrackColor = colorScheme.primary,
                        inactiveTrackColor = colorScheme.onSurface.copy(alpha = 0.2f)
                    )
                )
            }
        }
    }
}

@Composable
internal fun PlayerEnhanceSheetContent(
    animeEnhancementStatus: AnimeEnhancementStatus?,
    animeUpscaleEnabled: Boolean,
    onUpscaleToggle: (Boolean) -> Unit,
    animeUpscaleQuality: AnimeUpscaleQuality,
    onSelectQualityPreset: (AnimeUpscaleQuality) -> Unit,
    lineSharpeningEnabled: Boolean,
    onLineSharpeningToggle: (Boolean) -> Unit,
    animeSharpenStrength: AnimeSharpenStrength,
    onSelectSharpenStrength: (AnimeSharpenStrength) -> Unit,
    animeDebandEnabled: Boolean,
    onDebandToggle: (Boolean) -> Unit,
    animeTarget4kEnabled: Boolean,
    onTarget4kToggle: (Boolean) -> Unit,
    animeColorProfile: AnimeColorProfile,
    onSelectColorProfile: (AnimeColorProfile) -> Unit,
    splitCompareEnabled: Boolean,
    splitCompareRatio: Float,
    onSplitCompareToggle: (Boolean) -> Unit,
    onSplitCompareRatioChange: (Float) -> Unit,
    onInspectFullscreen: () -> Unit,
    matchDisplayFrameRate: Boolean,
    onMatchDisplayFrameRateToggle: (Boolean) -> Unit,
    smoothMotion60Fps: Boolean = false,
    onSmoothMotion60FpsToggle: (Boolean) -> Unit = {}
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        animeEnhancementStatus?.let { status ->
            Surface(
                color = colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(14.dp))
            ) {
                Text(
                    text = "Active: ${status.detailLabel()}",
                    color = colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // Upscaling & Quality card
        Surface(
            color = colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ui_anime4k_2x_upscaler),
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = animeUpscaleEnabled,
                        onCheckedChange = onUpscaleToggle
                    )
                }

                if (animeUpscaleEnabled || lineSharpeningEnabled) {
                    SheetSectionLabel("CNN Quality Model")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .chipRowScroll(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimeUpscaleQuality.entries.forEach { preset ->
                            KanimeChoiceChip(
                                selected = animeUpscaleQuality == preset,
                                onClick = { onSelectQualityPreset(preset) },
                                label = { Text(preset.label) },
                                shape = PillShape
                            )
                        }
                    }
                    Text(
                        text = animeUpscaleQuality.description,
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Line sharpening & pipeline toggles card
        Surface(
            color = colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ui_anime_line_sharpening),
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = lineSharpeningEnabled,
                        onCheckedChange = onLineSharpeningToggle
                    )
                }

                if (lineSharpeningEnabled) {
                    SheetSectionLabel("Line Sharpening Intensity")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .chipRowScroll(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimeSharpenStrength.entries.forEach { level ->
                            KanimeChoiceChip(
                                selected = animeSharpenStrength == level,
                                onClick = { onSelectSharpenStrength(level) },
                                label = { Text(level.label) },
                                shape = PillShape
                            )
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.25f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ui_pre_deband),
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = animeDebandEnabled,
                        onCheckedChange = onDebandToggle
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.ui_4k_target_2160p),
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = animeTarget4kEnabled,
                        onCheckedChange = onTarget4kToggle
                    )
                }
            }
        }

        // Color grading & compare card
        Surface(
            color = colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SheetSectionLabel("Anime Color Profile")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .chipRowScroll(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimeColorProfile.entries.forEach { profile ->
                        KanimeChoiceChip(
                            selected = animeColorProfile == profile,
                            onClick = { onSelectColorProfile(profile) },
                            label = { Text(profile.label) },
                            shape = PillShape
                        )
                    }
                }
                Text(
                    text = animeColorProfile.description,
                    color = colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.25f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_before_after_split_compare),
                            color = colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.ui_left_original_right_anime4k_color),
                            color = colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = splitCompareEnabled,
                        onCheckedChange = onSplitCompareToggle
                    )
                }

                if (splitCompareEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.ui_orig), style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        KanimeSlider(
                            value = splitCompareRatio,
                            onValueChange = onSplitCompareRatioChange,
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f)
                        )
                        Text(stringResource(R.string.ui_enh), style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                    }
                    KanimeTextButton(
                        onClick = onInspectFullscreen,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(stringResource(R.string.ui_inspect_fullscreen))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_smooth_60fps_motion_gpu_flow),
                            color = colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.ui_interpolates_24fps_anime_to_60fps_with_s),
                            color = colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = smoothMotion60Fps,
                        onCheckedChange = onSmoothMotion60FpsToggle
                    )
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.25f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ui_match_display_refresh_rate),
                            color = colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> "Requires Android 11+ (API 30)"
                                smoothMotion60Fps -> "Syncs 60fps interpolated output to display"
                                else -> "Sync 24fps anime motion to reduce panning stutter"
                            },
                            color = colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = matchDisplayFrameRate,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                        onCheckedChange = onMatchDisplayFrameRateToggle
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = modifier
    )
}

@Composable
private fun SheetOptionSelectCard(
    icon: ImageVector,
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailingBadge: String? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.8.dp,
            color = if (selected) colorScheme.primary.copy(alpha = 0.45f)
            else colorScheme.outlineVariant.copy(alpha = 0.22f)
        ),
        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (selected) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceContainerHighest,
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) IconTint.GREEN.color else IconTint.BLUE.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = if (selected) colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!trailingBadge.isNullOrBlank()) {
                Surface(
                    color = if (selected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                    shape = PillShape
                ) {
                    Text(
                        text = trailingBadge,
                        color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = IconTint.GREEN.color,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PlayerSheetSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            ) {
                Surface(
                    color = colorScheme.surfaceContainerHighest,
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = IconTint.TEAL.color,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@Composable
private fun PlayerSheetNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) colorScheme.primaryContainer else colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (highlighted) 1.dp else 0.8.dp,
            color = if (highlighted) colorScheme.primary.copy(alpha = 0.45f)
            else colorScheme.outlineVariant.copy(alpha = 0.24f)
        ),
        modifier = Modifier.fillMaxWidth().christmasCardFrame(RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = if (highlighted) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceContainerHighest,
                    shape = CircleShape,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (highlighted) IconTint.GREEN.color else IconTint.INDIGO.color,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = if (highlighted) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = if (highlighted) colorScheme.primary else colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = IconTint.GREEN.color,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun trimSheetSpeed(speed: Float): String {
    val twoDecimals = String.format(Locale.US, "%.2f", speed)
    return when {
        twoDecimals.endsWith(".00") -> twoDecimals.dropLast(1)
        twoDecimals.endsWith("0") -> twoDecimals.dropLast(1)
        else -> twoDecimals
    }
}
