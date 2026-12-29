package com.kanime.app.ui.screens

import androidx.compose.material.icons.filled.Storage
import com.kanime.app.ui.theme.LocalClassicTheme
import com.kanime.app.ui.components.KanimeChoiceGroup
import android.content.res.Configuration
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.VolumeUp
import com.kanime.app.SoundBoosterActivity
import com.kanime.app.ui.player.label
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.crash.CrashHandler
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.download.SMART_DOWNLOAD_AUTO_LIMIT_PRESETS
import com.kanime.app.data.download.SMART_DOWNLOAD_STORAGE_PRESETS_MB
import com.kanime.app.data.download.SmartDownloadPreferences
import com.kanime.app.data.download.SmartDownloadWorkerScheduler
import com.kanime.app.data.download.formatDownloadBytes
import com.kanime.app.data.notify.EpisodeAlerts
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import com.kanime.app.ui.notify.rememberEpisodeAlertsToggle
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.OnboardingPreferences
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.ThemeStyle
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: AnimeViewModel,
    uiState: AnimeUiState,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val plugins by PluginManager.plugins.collectAsStateWithLifecycle()
    val pluginFolderUri by PluginManager.pluginFolderUriFlow.collectAsStateWithLifecycle()
    val pluginFolderName = remember(pluginFolderUri) {
        PluginManager.getPluginFolderDisplayName(context, pluginFolderUri)
    }
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            PluginManager.setPluginFolderUri(context, treeUri)
            coroutineScope.launch {
                PluginManager.checkPluginStatusAsync(context, force = true)
            }
        }
    }
    val themeMode by ThemePreferences.themeModeFlow.collectAsStateWithLifecycle()
    val dynamicColor by ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle()
    val themeStyle by ThemePreferences.themeStyleFlow.collectAsStateWithLifecycle()
    val tmdbApiKey by CatalogConfig.tmdbApiKeyFlow.collectAsStateWithLifecycle()
    val autoPlayNext by CatalogConfig.autoPlayNextFlow.collectAsStateWithLifecycle()
    val spoilerFree by CatalogConfig.spoilerFreeFlow.collectAsStateWithLifecycle()
    val animeUpscaleEnabled by CatalogConfig.animeUpscaleEnabledFlow.collectAsStateWithLifecycle()
    val lineSharpeningEnabled by CatalogConfig.animeLineSharpeningFlow.collectAsStateWithLifecycle()
    val animeUpscaleQuality by CatalogConfig.animeUpscaleQualityFlow.collectAsStateWithLifecycle()
    val animeSharpenStrength by CatalogConfig.animeSharpenStrengthFlow.collectAsStateWithLifecycle()
    val animeDebandEnabled by CatalogConfig.animeDebandEnabledFlow.collectAsStateWithLifecycle()
    val animeTarget4kEnabled by CatalogConfig.animeTarget4kEnabledFlow.collectAsStateWithLifecycle()
    val autoSkipIntroOutro by CatalogConfig.autoSkipIntroOutroFlow.collectAsStateWithLifecycle()
    val smoothMotion60Fps by CatalogConfig.smoothMotion60FpsFlow.collectAsStateWithLifecycle()
    val matchDisplayFrameRate by CatalogConfig.matchDisplayFrameRateFlow.collectAsStateWithLifecycle()
    val rememberAnimePrefs by CatalogConfig.rememberAnimePrefsFlow.collectAsStateWithLifecycle()
    val downloadWifiOnly by CatalogConfig.downloadWifiOnlyFlow.collectAsStateWithLifecycle()
    val autoDeleteWatched by CatalogConfig.autoDeleteWatchedFlow.collectAsStateWithLifecycle()
    val keepLastWatchedDownload by CatalogConfig.keepLastWatchedDownloadFlow.collectAsStateWithLifecycle()
    val skipFillerDownloads by CatalogConfig.skipFillerDownloadsFlow.collectAsStateWithLifecycle()
    val skipRecapDownloads by CatalogConfig.skipRecapDownloadsFlow.collectAsStateWithLifecycle()
    val downloadMaxStorageMb by CatalogConfig.downloadMaxStorageMbFlow.collectAsStateWithLifecycle()
    val autoDownloadLimitPerSeries by CatalogConfig.autoDownloadLimitPerSeriesFlow.collectAsStateWithLifecycle()
    val autoDownloadSubs by SmartDownloadPreferences.subscriptionsFlow.collectAsStateWithLifecycle()
    val allDownloads by DownloadEngine.downloads.collectAsStateWithLifecycle()
    val totalStoredDownloadBytes = remember(allDownloads) {
        allDownloads.values.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
    }
    val (episodeAlertsEnabled, setEpisodeAlertsEnabled) = rememberEpisodeAlertsToggle()

    val activePluginCount = remember(plugins) { plugins.count { it.isInstalled && it.isEnabled } }
    val lastFetchedCatalog by PluginManager.lastFetchedCatalogFlow.collectAsStateWithLifecycle()
    val configVersion by PluginManager.pluginConfigVersionFlow.collectAsStateWithLifecycle()
    val catalogUpdatePending = remember(lastFetchedCatalog, configVersion) {
        if (
            lastFetchedCatalog?.catalogUpdateAvailable == true &&
            (lastFetchedCatalog?.newVersion ?: 0) > configVersion
        ) 1 else 0
    }
    val pluginUpdateCount = remember(plugins, catalogUpdatePending) {
        plugins.count { it.hasUpdate } + catalogUpdatePending
    }

    LaunchedEffect(Unit) {
        PluginManager.checkPluginStatusAsync(context)
    }

    SettingsScreenContent(
        episodeAlertsEnabled = episodeAlertsEnabled,
        onEpisodeAlertsChange = setEpisodeAlertsEnabled,
        themeMode = themeMode,
        dynamicColor = dynamicColor,
        themeStyle = themeStyle,
        supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        activePluginCount = activePluginCount,
        pluginUpdateCount = pluginUpdateCount,
        pluginFolderName = pluginFolderName,
        autoPlayNext = autoPlayNext,
        spoilerFree = spoilerFree,
        onSpoilerFreeChange = CatalogConfig::setSpoilerFree,
        animeUpscaleEnabled = animeUpscaleEnabled,
        animeUpscaleQuality = animeUpscaleQuality,
        lineSharpeningEnabled = lineSharpeningEnabled,
        animeSharpenStrength = animeSharpenStrength,
        animeDebandEnabled = animeDebandEnabled,
        animeTarget4kEnabled = animeTarget4kEnabled,
        tmdbApiKey = tmdbApiKey,
        onThemeModeChange = { ThemePreferences.setThemeMode(context, it) },
        onDynamicColorChange = { ThemePreferences.setDynamicColor(context, it) },
        onThemeStyleChange = { ThemePreferences.setThemeStyle(context, it) },
        onOpenPlugins = { viewModel.openPlugins() },
        onOpenExtensions = { viewModel.openPlugins(extensions = true) },
        onChoosePluginFolder = { folderPickerLauncher.launch(null) },
        onOpenSetup = { OnboardingPreferences.reset(context) },
        onAutoPlayNextChange = { viewModel.setAutoPlayNext(it) },
        autoSkipIntroOutro = autoSkipIntroOutro,
        onAutoSkipIntroOutroChange = CatalogConfig::setAutoSkipIntroOutro,
        smoothMotion60Fps = smoothMotion60Fps,
        onSmoothMotion60FpsChange = CatalogConfig::setSmoothMotion60Fps,
        matchDisplayFrameRate = matchDisplayFrameRate,
        onMatchDisplayFrameRateChange = CatalogConfig::setMatchDisplayFrameRate,
        rememberAnimePrefs = rememberAnimePrefs,
        onRememberAnimePrefsChange = CatalogConfig::setRememberAnimePrefs,
        downloadWifiOnly = downloadWifiOnly,
        onDownloadWifiOnlyChange = { enabled ->
            CatalogConfig.setDownloadWifiOnly(enabled)
            DownloadEngine.applyWifiOnlyRequirement(context, enabled)
            SmartDownloadWorkerScheduler.rescheduleForWifiPreference(context)
        },
        autoDeleteWatched = autoDeleteWatched,
        onAutoDeleteWatchedChange = CatalogConfig::setAutoDeleteWatched,
        keepLastWatchedDownload = keepLastWatchedDownload,
        onKeepLastWatchedDownloadChange = CatalogConfig::setKeepLastWatchedDownload,
        skipFillerDownloads = skipFillerDownloads,
        onSkipFillerDownloadsChange = CatalogConfig::setSkipFillerDownloads,
        skipRecapDownloads = skipRecapDownloads,
        onSkipRecapDownloadsChange = CatalogConfig::setSkipRecapDownloads,
        downloadMaxStorageMb = downloadMaxStorageMb,
        onDownloadMaxStorageMbChange = CatalogConfig::setDownloadMaxStorageMb,
        totalStoredDownloadBytes = totalStoredDownloadBytes,
        autoDownloadSubCount = autoDownloadSubs.size,
        autoDownloadLimitPerSeries = autoDownloadLimitPerSeries,
        onAutoDownloadLimitChange = CatalogConfig::setAutoDownloadLimitPerSeries,
        onClearAutoDownloadSubs = {
            SmartDownloadPreferences.clearAllSubscriptions()
            SmartDownloadWorkerScheduler.cancelAll(context)
            EpisodeAlerts.cancelIfUnused(context)
            Toast.makeText(
                context,
                context.getString(R.string.settings_auto_download_cleared),
                Toast.LENGTH_SHORT
            ).show()
        },
        onUpscaleEnabledChange = { viewModel.setAnimeUpscaleEnabled(it) },
        onUpscaleQualityChange = { viewModel.setAnimeUpscaleQuality(it) },
        onLineSharpeningChange = { viewModel.setAnimeLineSharpening(it) },
        onSharpenStrengthChange = { viewModel.setAnimeSharpenStrength(it) },
        onDebandChange = { viewModel.setAnimeDebandEnabled(it) },
        onTarget4kChange = { viewModel.setAnimeTarget4kEnabled(it) },
        onSaveTmdbKey = { viewModel.saveTmdbApiKey(it) },
        onClearCache = { viewModel.clearCatalogCache() },
        topContentPadding = topContentPadding,
        bottomContentPadding = bottomContentPadding,
        showHeaderTitle = showHeaderTitle
    )
}

@Composable
internal fun SettingsScreenContent(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    supportsDynamicColor: Boolean,
    activePluginCount: Int,
    pluginUpdateCount: Int,
    pluginFolderName: String?,
    autoPlayNext: Boolean,
    animeUpscaleEnabled: Boolean,
    animeUpscaleQuality: AnimeUpscaleQuality,
    lineSharpeningEnabled: Boolean,
    animeSharpenStrength: AnimeSharpenStrength,
    tmdbApiKey: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    themeStyle: ThemeStyle = ThemeStyle.CLASSIC,
    onThemeStyleChange: (ThemeStyle) -> Unit = {},
    onOpenPlugins: () -> Unit,
    onChoosePluginFolder: () -> Unit,
    onOpenSetup: () -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onUpscaleEnabledChange: (Boolean) -> Unit,
    onUpscaleQualityChange: (AnimeUpscaleQuality) -> Unit,
    onLineSharpeningChange: (Boolean) -> Unit,
    onSharpenStrengthChange: (AnimeSharpenStrength) -> Unit,
    onSaveTmdbKey: (String) -> Unit,
    onClearCache: () -> Unit,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    showHeaderTitle: Boolean = true,
    episodeAlertsEnabled: Boolean = false,
    onEpisodeAlertsChange: (Boolean) -> Unit = {},
    animeDebandEnabled: Boolean = true,
    onDebandChange: (Boolean) -> Unit = {},
    animeTarget4kEnabled: Boolean = false,
    onTarget4kChange: (Boolean) -> Unit = {},
    spoilerFree: Boolean = false,
    onSpoilerFreeChange: (Boolean) -> Unit = {},
    autoSkipIntroOutro: Boolean = false,
    onAutoSkipIntroOutroChange: (Boolean) -> Unit = {},
    smoothMotion60Fps: Boolean = false,
    onSmoothMotion60FpsChange: (Boolean) -> Unit = {},
    matchDisplayFrameRate: Boolean = true,
    onMatchDisplayFrameRateChange: (Boolean) -> Unit = {},
    rememberAnimePrefs: Boolean = true,
    onRememberAnimePrefsChange: (Boolean) -> Unit = {},
    downloadWifiOnly: Boolean = true,
    onDownloadWifiOnlyChange: (Boolean) -> Unit = {},
    autoDeleteWatched: Boolean = false,
    onAutoDeleteWatchedChange: (Boolean) -> Unit = {},
    keepLastWatchedDownload: Boolean = true,
    onKeepLastWatchedDownloadChange: (Boolean) -> Unit = {},
    skipFillerDownloads: Boolean = false,
    onSkipFillerDownloadsChange: (Boolean) -> Unit = {},
    skipRecapDownloads: Boolean = false,
    onSkipRecapDownloadsChange: (Boolean) -> Unit = {},
    downloadMaxStorageMb: Int = 0,
    onDownloadMaxStorageMbChange: (Int) -> Unit = {},
    totalStoredDownloadBytes: Long = 0L,
    autoDownloadSubCount: Int = 0,
    autoDownloadLimitPerSeries: Int = 3,
    onAutoDownloadLimitChange: (Int) -> Unit = {},
    onClearAutoDownloadSubs: () -> Unit = {},
    onOpenExtensions: () -> Unit = {},
) {
    val windowSize = LocalWindowSizeClass.current
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val horizontalPad = windowSize.horizontalPadding

    var pageOrdinal by rememberSaveable { mutableIntStateOf(-1) }
    val page = SettingsPage.entries.getOrNull(pageOrdinal)
    var showTmdbDialog by remember { mutableStateOf(false) }
    var tmdbInput by remember(tmdbApiKey) { mutableStateOf(tmdbApiKey) }
    var cacheCleared by remember { mutableStateOf(false) }

    val values = SettingsValues(
        themeMode = themeMode,
        dynamicColor = dynamicColor,
        supportsDynamicColor = supportsDynamicColor,
        themeStyle = themeStyle,
        spoilerFree = spoilerFree,
        activePluginCount = activePluginCount,
        pluginUpdateCount = pluginUpdateCount,
        pluginFolderName = pluginFolderName,
        autoPlayNext = autoPlayNext,
        autoSkipIntroOutro = autoSkipIntroOutro,
        matchDisplayFrameRate = matchDisplayFrameRate,
        smoothMotion60Fps = smoothMotion60Fps,
        rememberAnimePrefs = rememberAnimePrefs,
        downloadWifiOnly = downloadWifiOnly,
        autoDeleteWatched = autoDeleteWatched,
        keepLastWatchedDownload = keepLastWatchedDownload,
        skipFillerDownloads = skipFillerDownloads,
        skipRecapDownloads = skipRecapDownloads,
        downloadMaxStorageMb = downloadMaxStorageMb,
        totalStoredDownloadBytes = totalStoredDownloadBytes,
        autoDownloadSubCount = autoDownloadSubCount,
        autoDownloadLimitPerSeries = autoDownloadLimitPerSeries,
        episodeAlertsEnabled = episodeAlertsEnabled,
        animeUpscaleEnabled = animeUpscaleEnabled,
        animeUpscaleQuality = animeUpscaleQuality,
        lineSharpeningEnabled = lineSharpeningEnabled,
        animeSharpenStrength = animeSharpenStrength,
        animeDebandEnabled = animeDebandEnabled,
        animeTarget4kEnabled = animeTarget4kEnabled,
        tmdbApiKey = tmdbApiKey,
        cacheCleared = cacheCleared
    )
    val actions = SettingsActions(
        onThemeModeChange = onThemeModeChange,
        onDynamicColorChange = onDynamicColorChange,
        onThemeStyleChange = onThemeStyleChange,
        onSpoilerFreeChange = onSpoilerFreeChange,
        onOpenPlugins = onOpenPlugins,
        onOpenExtensions = onOpenExtensions,
        onChoosePluginFolder = onChoosePluginFolder,
        onEditTmdbKey = {
            tmdbInput = tmdbApiKey
            showTmdbDialog = true
        },
        onAutoPlayNextChange = onAutoPlayNextChange,
        onAutoSkipIntroOutroChange = onAutoSkipIntroOutroChange,
        onMatchDisplayFrameRateChange = onMatchDisplayFrameRateChange,
        onSmoothMotion60FpsChange = onSmoothMotion60FpsChange,
        onRememberAnimePrefsChange = onRememberAnimePrefsChange,
        onDownloadWifiOnlyChange = onDownloadWifiOnlyChange,
        onAutoDeleteWatchedChange = onAutoDeleteWatchedChange,
        onKeepLastWatchedDownloadChange = onKeepLastWatchedDownloadChange,
        onSkipFillerDownloadsChange = onSkipFillerDownloadsChange,
        onSkipRecapDownloadsChange = onSkipRecapDownloadsChange,
        onDownloadMaxStorageMbChange = onDownloadMaxStorageMbChange,
        onAutoDownloadLimitChange = onAutoDownloadLimitChange,
        onClearAutoDownloadSubs = onClearAutoDownloadSubs,
        onEpisodeAlertsChange = onEpisodeAlertsChange,
        onUpscaleEnabledChange = onUpscaleEnabledChange,
        onUpscaleQualityChange = onUpscaleQualityChange,
        onLineSharpeningChange = onLineSharpeningChange,
        onSharpenStrengthChange = onSharpenStrengthChange,
        onDebandChange = onDebandChange,
        onTarget4kChange = onTarget4kChange,
        onOpenSetup = onOpenSetup,
        onClearCache = {
            onClearCache()
            cacheCleared = true
        }
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Measure after the rail and system insets have taken their space.
        val usable = minOf(maxWidth, KanimeSpacing.maxContentWidth) - horizontalPad * 2 - KanimeSpacing.xl
        val minPane = if (LocalDensity.current.fontScale > 1.3f) 380.dp else 320.dp
        val twoPane = windowSize.useTwoPaneDetail && usable >= minPane * 2
        BackHandler(enabled = !twoPane && page != null) { pageOrdinal = -1 }
        if (twoPane) {
            val current = page ?: SettingsPage.APPEARANCE
            val listWidth = (usable * 0.44f).coerceIn(minPane, 380.dp)
            Row(
                modifier = Modifier
                    .widthIn(max = KanimeSpacing.maxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.xl)
            ) {
                Column(
                    modifier = Modifier
                        .width(listWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(top = topContentPadding, bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
                ) {
                    if (showHeaderTitle) {
                        SettingsScreenTitle()
                    }
                    SettingsHub(
                        selected = current,
                        pluginUpdateCount = pluginUpdateCount,
                        onSelect = { pageOrdinal = it.ordinal }
                    )
                }
                key(current) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(top = topContentPadding, bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
                    ) {
                        SettingsPageTitle(text = stringResource(current.titleRes))
                        SettingsPageBody(page = current, values = values, actions = actions)
                    }
                }
            }
        } else {
            Crossfade(
                targetState = page,
                animationSpec = tween(if (reducedMotion) 0 else 200),
                modifier = Modifier
                    .widthIn(max = KanimeSpacing.maxReadingWidth)
                    .fillMaxSize(),
                label = "SettingsPage"
            ) { target ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = topContentPadding,
                            bottom = bottomContentPadding
                        ),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
                ) {
                    if (target == null) {
                        if (showHeaderTitle) {
                            SettingsScreenTitle()
                        }
                        SettingsHub(
                            selected = null,
                            pluginUpdateCount = pluginUpdateCount,
                            onSelect = { pageOrdinal = it.ordinal }
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                        ) {
                            KanimeIconButton(onClick = { pageOrdinal = -1 }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.settings_back),
                                    tint = IconTint.GREEN.color
                                )
                            }
                            SettingsPageTitle(text = stringResource(target.titleRes))
                        }
                        SettingsPageBody(page = target, values = values, actions = actions)
                    }
                }
            }
        }
    }

    if (showTmdbDialog) {
        AlertDialog(
            onDismissRequest = { showTmdbDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.settings_tmdb_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    Text(
                        text = stringResource(R.string.settings_tmdb_dialog_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = tmdbInput,
                        onValueChange = { tmdbInput = it },
                        placeholder = { Text(stringResource(R.string.settings_tmdb_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                KanimeFilledButton(onClick = {
                    onSaveTmdbKey(tmdbInput)
                    showTmdbDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { showTmdbDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private enum class SettingsPage(
    val icon: ImageVector,
    val iconTint: IconTint,
    val titleRes: Int,
    val subtitleRes: Int
) {
    APPEARANCE(Icons.Default.Palette, IconTint.VIOLET, R.string.settings_appearance, R.string.settings_appearance_desc),
    CONTENT(Icons.Default.Explore, IconTint.TEAL, R.string.settings_content_discovery, R.string.settings_content_discovery_desc),
    PLAYBACK(Icons.Default.PlayArrow, IconTint.CORAL, R.string.settings_playback, R.string.settings_playback_desc),
    ENHANCEMENT(Icons.Default.AutoAwesome, IconTint.AMBER, R.string.settings_enhancement, R.string.settings_enhancement_desc),
    DOWNLOADS(Icons.Default.DownloadForOffline, IconTint.GREEN, R.string.settings_downloads_alerts, R.string.settings_downloads_alerts_desc),
    ADVANCED(Icons.Default.Tune, IconTint.INDIGO, R.string.settings_advanced, R.string.settings_advanced_desc),
    ABOUT(Icons.Default.Info, IconTint.BLUE, R.string.settings_about, R.string.settings_about_desc)
}

private val SettingsGroups = listOf(
    listOf(SettingsPage.APPEARANCE, SettingsPage.CONTENT),
    listOf(SettingsPage.PLAYBACK, SettingsPage.ENHANCEMENT),
    listOf(SettingsPage.DOWNLOADS, SettingsPage.ADVANCED, SettingsPage.ABOUT)
)

private class SettingsValues(
    val themeMode: ThemeMode,
    val dynamicColor: Boolean,
    val supportsDynamicColor: Boolean,
    val themeStyle: ThemeStyle,
    val spoilerFree: Boolean,
    val activePluginCount: Int,
    val pluginUpdateCount: Int,
    val pluginFolderName: String?,
    val autoPlayNext: Boolean,
    val autoSkipIntroOutro: Boolean,
    val matchDisplayFrameRate: Boolean,
    val smoothMotion60Fps: Boolean,
    val rememberAnimePrefs: Boolean,
    val downloadWifiOnly: Boolean,
    val autoDeleteWatched: Boolean,
    val keepLastWatchedDownload: Boolean,
    val skipFillerDownloads: Boolean,
    val skipRecapDownloads: Boolean,
    val downloadMaxStorageMb: Int,
    val totalStoredDownloadBytes: Long,
    val autoDownloadSubCount: Int,
    val autoDownloadLimitPerSeries: Int,
    val episodeAlertsEnabled: Boolean,
    val animeUpscaleEnabled: Boolean,
    val animeUpscaleQuality: AnimeUpscaleQuality,
    val lineSharpeningEnabled: Boolean,
    val animeSharpenStrength: AnimeSharpenStrength,
    val animeDebandEnabled: Boolean,
    val animeTarget4kEnabled: Boolean,
    val tmdbApiKey: String,
    val cacheCleared: Boolean
)

private class SettingsActions(
    val onThemeModeChange: (ThemeMode) -> Unit,
    val onDynamicColorChange: (Boolean) -> Unit,
    val onThemeStyleChange: (ThemeStyle) -> Unit,
    val onSpoilerFreeChange: (Boolean) -> Unit,
    val onOpenPlugins: () -> Unit,
    val onOpenExtensions: () -> Unit,
    val onChoosePluginFolder: () -> Unit,
    val onEditTmdbKey: () -> Unit,
    val onAutoPlayNextChange: (Boolean) -> Unit,
    val onAutoSkipIntroOutroChange: (Boolean) -> Unit,
    val onMatchDisplayFrameRateChange: (Boolean) -> Unit,
    val onSmoothMotion60FpsChange: (Boolean) -> Unit,
    val onRememberAnimePrefsChange: (Boolean) -> Unit,
    val onDownloadWifiOnlyChange: (Boolean) -> Unit,
    val onAutoDeleteWatchedChange: (Boolean) -> Unit,
    val onKeepLastWatchedDownloadChange: (Boolean) -> Unit,
    val onSkipFillerDownloadsChange: (Boolean) -> Unit,
    val onSkipRecapDownloadsChange: (Boolean) -> Unit,
    val onDownloadMaxStorageMbChange: (Int) -> Unit,
    val onAutoDownloadLimitChange: (Int) -> Unit,
    val onClearAutoDownloadSubs: () -> Unit,
    val onEpisodeAlertsChange: (Boolean) -> Unit,
    val onUpscaleEnabledChange: (Boolean) -> Unit,
    val onUpscaleQualityChange: (AnimeUpscaleQuality) -> Unit,
    val onLineSharpeningChange: (Boolean) -> Unit,
    val onSharpenStrengthChange: (AnimeSharpenStrength) -> Unit,
    val onDebandChange: (Boolean) -> Unit,
    val onTarget4kChange: (Boolean) -> Unit,
    val onOpenSetup: () -> Unit,
    val onClearCache: () -> Unit
)

private val SettingsTileShape = RoundedCornerShape(14.dp)
private val SettingsDividerInset = 76.dp

@Composable
private fun SettingsScreenTitle() {
    Text(
        text = stringResource(R.string.settings_title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
private fun SettingsPageTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() }
    )
}

@Composable
internal fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(horizontal = KanimeSpacing.sm)
            .semantics { heading() }
    )
}

@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    KanimeCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = SettingsDividerInset),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )
}

@Composable
private fun SettingsIconTile(icon: ImageVector, iconTint: IconTint, selected: Boolean) {
    val colorScheme = MaterialTheme.colorScheme
    val container = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(if (selected && !LocalClassicTheme.current) PillShape else SettingsTileShape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint.on(container),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
internal fun SettingsRow(
    icon: ImageVector,
    iconTint: IconTint,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = Color.Unspecified,
    subtitleMaxLines: Int = Int.MAX_VALUE,
    selected: Boolean = false,
    role: Role = Role.Button,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val rowModifier = modifier
        .fillMaxWidth()
        .background(if (selected) colorScheme.primaryContainer.copy(alpha = 0.28f) else Color.Transparent)
        .then(if (onClick != null) Modifier.clickable(role = role, onClick = onClick) else Modifier)
        .heightIn(min = 72.dp)
        .padding(horizontal = KanimeSpacing.lg, vertical = 14.dp)
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
    ) {
        SettingsIconTile(icon = icon, iconTint = iconTint, selected = selected)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (subtitleColor == Color.Unspecified) colorScheme.onSurfaceVariant else subtitleColor,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: IconTint,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    SettingsRow(
        icon = icon,
        iconTint = iconTint,
        title = title,
        subtitle = subtitle,
        role = Role.Switch,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null
            )
        }
    )
}

@Composable
internal fun SettingsChevron() {
    Icon(
        imageVector = Icons.Default.ChevronRight,
        contentDescription = null,
        tint = IconTint.GREEN.color
    )
}

@Composable
private fun SettingsChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = SettingsDividerInset, end = KanimeSpacing.lg, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
    ) {
        content()
    }
}

@Composable
private fun SettingsCountPill(text: String, container: Color, content: Color) {
    Surface(color = container, shape = PillShape) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SettingsHub(
    selected: SettingsPage?,
    pluginUpdateCount: Int,
    onSelect: (SettingsPage) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
        val lists = LocalLists.current
        val account by com.kanime.app.data.anilist.AniListAccount.state.collectAsStateWithLifecycle()
        var showLogin by remember { mutableStateOf(false) }
        SettingsCard {
            SettingsRow(
                icon = Icons.Default.AutoAwesome, iconTint = IconTint.INDIGO, title = "AniList",
                subtitle = when {
                    account.expired -> "Reconnect your AniList account"
                    account.viewer == 0 && !com.kanime.app.data.anilist.bundledClient -> "Sign in with your AniList access token"
                    account.viewer == 0 -> "Sign in to sync anime and manga"
                    account.queue.isEmpty() -> "${account.name} · All synced"
                    else -> "${account.name} · ${account.queue.size} pending changes"
                },
                onClick = { if (lists != null) lists.open(ListPage.Settings) else showLogin = true },
                trailing = { SettingsChevron() }
            )
        }
        if (showLogin) AlertDialog(
            onDismissRequest = { showLogin = false },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { AniListSignIn(account) } },
            confirmButton = { KanimeTextButton(onClick = { showLogin = false }) { Text(stringResource(R.string.action_close)) } }
        )
        SettingsGroups.forEach { group ->
            SettingsCard {
                group.forEachIndexed { index, item ->
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        icon = item.icon,
                        iconTint = item.iconTint,
                        title = stringResource(item.titleRes),
                        subtitle = stringResource(item.subtitleRes),
                        selected = item == selected,
                        onClick = { onSelect(item) },
                        trailing = if (item == SettingsPage.CONTENT && pluginUpdateCount > 0) {
                            {
                                SettingsCountPill(
                                    text = pluralStringResource(
                                        R.plurals.plugins_updates_count,
                                        pluginUpdateCount,
                                        pluginUpdateCount
                                    ),
                                    container = MaterialTheme.colorScheme.tertiaryContainer,
                                    content = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        } else null
                    )
                }
            }
        }
        if (com.kanime.app.BuildConfig.WRAPPED) SettingsCard { StatisticsSettings() }
    }
}

@Composable
private fun SettingsPageBody(
    page: SettingsPage,
    values: SettingsValues,
    actions: SettingsActions
) {
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)) {
        when (page) {
            SettingsPage.APPEARANCE -> AppearanceOptions(
                themeMode = values.themeMode,
                themeStyle = values.themeStyle,
                dynamicColor = values.dynamicColor,
                supportsDynamicColor = values.supportsDynamicColor,
                onThemeModeChange = actions.onThemeModeChange,
                onThemeStyleChange = actions.onThemeStyleChange,
                onDynamicColorChange = actions.onDynamicColorChange
            )
            SettingsPage.CONTENT -> ContentPage(values, actions)
            SettingsPage.PLAYBACK -> PlaybackPage(values, actions)
            SettingsPage.ENHANCEMENT -> EnhancementPage(values, actions)
            SettingsPage.DOWNLOADS -> DownloadsPage(values, actions)
            SettingsPage.ADVANCED -> AdvancedPage(values, actions)
            SettingsPage.ABOUT -> AboutPage()
        }
    }
}

@Composable
internal fun AppearanceOptions(
    themeMode: ThemeMode,
    themeStyle: ThemeStyle,
    dynamicColor: Boolean,
    supportsDynamicColor: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onThemeStyleChange: (ThemeStyle) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit
) {
    SettingsCard {
        SettingsRow(
            icon = Icons.Default.DarkMode,
            iconTint = IconTint.INDIGO,
            title = stringResource(R.string.settings_theme)
        )
        val modePadding = Modifier
            .fillMaxWidth()
            .padding(start = KanimeSpacing.lg, end = KanimeSpacing.lg, bottom = 14.dp)
        @Composable
        fun modeLabel(mode: ThemeMode) = stringResource(
            when (mode) {
                ThemeMode.SYSTEM -> R.string.settings_theme_system
                ThemeMode.LIGHT -> R.string.settings_theme_light
                ThemeMode.DARK -> R.string.settings_theme_dark
            }
        )
        BoxWithConstraints(modePadding) {
            // Let large text wrap into another row instead of clipping the mode names.
            if (themeStyle == ThemeStyle.CLASSIC || maxWidth < 228.dp * LocalDensity.current.fontScale) {
                FlowRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        KanimeFilterChip(
                            label = modeLabel(mode),
                            selected = mode == themeMode,
                            onClick = { onThemeModeChange(mode) }
                        )
                    }
                }
            } else {
                KanimeChoiceGroup(
                    options = ThemeMode.entries,
                    selectedOption = themeMode,
                    onSelect = onThemeModeChange,
                    equalWidths = true
                ) { modeLabel(it) }
            }
        }
        if (supportsDynamicColor && themeStyle == ThemeStyle.CLASSIC) {
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Default.Palette,
                iconTint = IconTint.VIOLET,
                title = stringResource(R.string.settings_dynamic_color),
                subtitle = stringResource(R.string.settings_dynamic_color_desc),
                checked = dynamicColor,
                onCheckedChange = onDynamicColorChange
            )
        }
    }
    SettingsSectionTitle(stringResource(R.string.settings_theme_style))
    SettingsCard(modifier = Modifier.selectableGroup()) {
        @Composable
        fun StyleOption(
            style: ThemeStyle,
            icon: ImageVector,
            tint: IconTint,
            title: String,
            subtitle: String? = null
        ) {
            val selected = style == themeStyle
            SettingsRow(
                icon = icon,
                iconTint = tint,
                title = title,
                subtitle = subtitle,
                selected = selected,
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = { onThemeStyleChange(style) }
                ),
                trailing = { RadioButton(selected = selected, onClick = null) }
            )
        }
        StyleOption(
            ThemeStyle.CLASSIC, Icons.Default.Brush, IconTint.VIOLET,
            stringResource(R.string.settings_classic_style),
            stringResource(R.string.settings_classic_style_desc)
        )
        SettingsDivider()
        StyleOption(
            ThemeStyle.FROSTED_GLASS, Icons.Default.WaterDrop, IconTint.BLUE,
            stringResource(R.string.settings_frosted_glass),
            stringResource(R.string.settings_frosted_glass_desc)
        )
        SettingsDivider()
        StyleOption(
            ThemeStyle.LIQUID_GLASS, Icons.Default.BubbleChart, IconTint.INDIGO,
            stringResource(R.string.settings_liquid_glass),
            stringResource(R.string.settings_liquid_glass_desc)
        )
        SettingsDivider()
        StyleOption(
            ThemeStyle.CHRISTMAS, Icons.Default.AcUnit, IconTint.GREEN,
            stringResource(R.string.settings_christmas),
            stringResource(R.string.settings_christmas_desc)
        )
    }
}

@Composable
private fun ContentPage(values: SettingsValues, actions: SettingsActions) {
    SettingsSectionTitle(stringResource(R.string.settings_sources))
    SettingsCard {
        SettingsRow(
            icon = Icons.Default.Extension,
            iconTint = IconTint.TEAL,
            title = stringResource(R.string.settings_plugins),
            onClick = actions.onOpenPlugins,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (values.pluginUpdateCount > 0) {
                        SettingsCountPill(
                            text = pluralStringResource(
                                R.plurals.plugins_updates_count,
                                values.pluginUpdateCount,
                                values.pluginUpdateCount
                            ),
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    if (values.activePluginCount > 0) {
                        SettingsCountPill(
                            text = stringResource(R.string.settings_plugins_active, values.activePluginCount),
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        SettingsCountPill(
                            text = stringResource(R.string.settings_plugins_inactive),
                            container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            content = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SettingsChevron()
                }
            }
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.FolderOpen,
            iconTint = IconTint.AMBER,
            title = stringResource(R.string.settings_plugin_folder),
            subtitle = values.pluginFolderName?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.settings_plugin_folder_default),
            onClick = actions.onChoosePluginFolder,
            trailing = { SettingsChevron() }
        )
    }

    val runtimeSources by PluginManager.sources.collectAsStateWithLifecycle()
    val enabledExtensions = runtimeSources.count { it.isExtension }
    SettingsSectionTitle("Extensions")
    SettingsCard {
        SettingsRow(
            icon = Icons.Default.Storage,
            iconTint = IconTint.VIOLET,
            title = "Extensions & repositories",
            subtitle = "Third-party sources from repositories you add",
            onClick = actions.onOpenExtensions,
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (enabledExtensions > 0) {
                        SettingsCountPill(
                            text = "$enabledExtensions enabled",
                            container = MaterialTheme.colorScheme.tertiaryContainer,
                            content = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    SettingsChevron()
                }
            }
        )
    }

    SettingsSectionTitle(stringResource(R.string.settings_discovery))
    SettingsCard {
        SettingsSwitchRow(
            icon = Icons.Default.VisibilityOff,
            iconTint = IconTint.VIOLET,
            title = stringResource(R.string.settings_spoiler_free),
            subtitle = stringResource(R.string.settings_spoiler_free_hint),
            checked = values.spoilerFree,
            onCheckedChange = actions.onSpoilerFreeChange
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.Image,
            iconTint = IconTint.BLUE,
            title = stringResource(R.string.settings_tmdb_key),
            subtitle = stringResource(
                if (values.tmdbApiKey.isNotBlank()) R.string.settings_tmdb_active else R.string.settings_tmdb_unset
            ),
            trailing = {
                KanimeTonalButton(
                    onClick = actions.onEditTmdbKey,
                    shape = PillShape
                ) {
                    Text(stringResource(if (values.tmdbApiKey.isNotBlank()) R.string.action_edit else R.string.action_set))
                }
            }
        )
    }
}

@Composable
private fun PlaybackPage(values: SettingsValues, actions: SettingsActions) {
    val context = LocalContext.current
    val boost by CatalogConfig.soundBoostLevelFlow.collectAsStateWithLifecycle()
    SettingsCard {
        SettingsRow(
            icon = Icons.Default.VolumeUp,
            iconTint = IconTint.TEAL,
            title = stringResource(R.string.player_sound_booster),
            subtitle = boost.label(),
            onClick = { SoundBoosterActivity.open(context) },
            trailing = { SettingsChevron() }
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.PlayCircleOutline,
            iconTint = IconTint.CORAL,
            title = stringResource(R.string.settings_autoplay),
            checked = values.autoPlayNext,
            onCheckedChange = actions.onAutoPlayNextChange
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.FastForward,
            iconTint = IconTint.AMBER,
            title = stringResource(R.string.settings_auto_skip),
            checked = values.autoSkipIntroOutro,
            onCheckedChange = actions.onAutoSkipIntroOutroChange
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.Speed,
            iconTint = IconTint.TEAL,
            title = stringResource(R.string.settings_match_frame_rate),
            checked = values.matchDisplayFrameRate,
            onCheckedChange = actions.onMatchDisplayFrameRateChange
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.SlowMotionVideo,
            iconTint = IconTint.BLUE,
            title = stringResource(R.string.settings_smooth_60fps),
            checked = values.smoothMotion60Fps,
            onCheckedChange = actions.onSmoothMotion60FpsChange
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.History,
            iconTint = IconTint.INDIGO,
            title = stringResource(R.string.settings_remember_anime_prefs),
            checked = values.rememberAnimePrefs,
            onCheckedChange = actions.onRememberAnimePrefsChange
        )
    }
}

@Composable
private fun EnhancementPage(values: SettingsValues, actions: SettingsActions) {
    val showQuality = values.animeUpscaleEnabled || values.lineSharpeningEnabled
    SettingsCard {
        SettingsSwitchRow(
            icon = Icons.Default.AutoAwesome,
            iconTint = IconTint.AMBER,
            title = stringResource(R.string.settings_upscaler),
            checked = values.animeUpscaleEnabled,
            onCheckedChange = actions.onUpscaleEnabledChange
        )
        if (showQuality) {
            SettingsChipRow {
                AnimeUpscaleQuality.entries.forEach { preset ->
                    KanimeFilterChip(
                        label = preset.label,
                        selected = values.animeUpscaleQuality == preset,
                        onClick = { actions.onUpscaleQualityChange(preset) }
                    )
                }
            }
        }
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.Brush,
            iconTint = IconTint.ROSE,
            title = stringResource(R.string.settings_sharpening),
            checked = values.lineSharpeningEnabled,
            onCheckedChange = actions.onLineSharpeningChange
        )
        if (values.lineSharpeningEnabled) {
            SettingsChipRow {
                AnimeSharpenStrength.entries.forEach { level ->
                    KanimeFilterChip(
                        label = level.label,
                        selected = values.animeSharpenStrength == level,
                        onClick = { actions.onSharpenStrengthChange(level) }
                    )
                }
            }
        }
        if (showQuality) {
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Default.AutoAwesome,
                iconTint = IconTint.VIOLET,
                title = stringResource(R.string.settings_deband),
                checked = values.animeDebandEnabled,
                onCheckedChange = actions.onDebandChange
            )
        }
        if (values.animeUpscaleEnabled) {
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Default.HighQuality,
                iconTint = IconTint.TEAL,
                title = stringResource(R.string.settings_target_4k),
                checked = values.animeTarget4kEnabled,
                onCheckedChange = actions.onTarget4kChange
            )
        }
    }
}

@Composable
private fun DownloadsPage(values: SettingsValues, actions: SettingsActions) {
    var showStorageDialog by remember { mutableStateOf(false) }
    var showAutoLimitDialog by remember { mutableStateOf(false) }

    val capLabel = if (values.downloadMaxStorageMb <= 0) {
        stringResource(R.string.settings_download_storage_unlimited)
    } else {
        formatDownloadBytes(values.downloadMaxStorageMb.toLong() * 1024L * 1024L)
    }

    SettingsCard {
        SettingsSwitchRow(
            icon = Icons.Default.DownloadForOffline,
            iconTint = IconTint.GREEN,
            title = stringResource(R.string.settings_downloads_wifi_only),
            subtitle = stringResource(R.string.settings_downloads_wifi_only_desc),
            checked = values.downloadWifiOnly,
            onCheckedChange = actions.onDownloadWifiOnlyChange
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.NotificationsActive,
            iconTint = IconTint.AMBER,
            title = stringResource(R.string.settings_episode_alerts),
            subtitle = stringResource(R.string.settings_episode_alerts_hint),
            checked = values.episodeAlertsEnabled,
            onCheckedChange = actions.onEpisodeAlertsChange
        )
    }

    SettingsSectionTitle(stringResource(R.string.smart_download_sheet_title))
    SettingsCard {
        SettingsSwitchRow(
            icon = Icons.Default.DeleteOutline,
            iconTint = IconTint.CORAL,
            title = stringResource(R.string.settings_auto_delete_watched),
            subtitle = stringResource(R.string.settings_auto_delete_watched_desc),
            checked = values.autoDeleteWatched,
            onCheckedChange = actions.onAutoDeleteWatchedChange
        )
        if (values.autoDeleteWatched) {
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Default.History,
                iconTint = IconTint.BLUE,
                title = stringResource(R.string.settings_keep_last_watched),
                subtitle = stringResource(R.string.settings_keep_last_watched_desc),
                checked = values.keepLastWatchedDownload,
                onCheckedChange = actions.onKeepLastWatchedDownloadChange
            )
        }
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.Tune,
            iconTint = IconTint.VIOLET,
            title = stringResource(R.string.settings_skip_filler_downloads),
            subtitle = stringResource(R.string.settings_skip_filler_downloads_desc),
            checked = values.skipFillerDownloads,
            onCheckedChange = actions.onSkipFillerDownloadsChange
        )
        SettingsDivider()
        SettingsSwitchRow(
            icon = Icons.Default.FastForward,
            iconTint = IconTint.INDIGO,
            title = stringResource(R.string.settings_skip_recap_downloads),
            subtitle = stringResource(R.string.settings_skip_recap_downloads_desc),
            checked = values.skipRecapDownloads,
            onCheckedChange = actions.onSkipRecapDownloadsChange
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.Storage,
            iconTint = IconTint.TEAL,
            title = stringResource(R.string.settings_download_storage_limit),
            subtitle = stringResource(
                R.string.settings_download_storage_desc,
                formatDownloadBytes(values.totalStoredDownloadBytes),
                capLabel,
            ),
            onClick = { showStorageDialog = true },
            trailing = { SettingsChevron() }
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.AutoAwesome,
            iconTint = IconTint.GREEN,
            title = stringResource(R.string.settings_auto_download_subs),
            subtitle = if (values.autoDownloadSubCount > 0) {
                stringResource(
                    R.string.settings_auto_download_subs_active,
                    values.autoDownloadSubCount,
                    values.autoDownloadLimitPerSeries,
                )
            } else {
                stringResource(
                    R.string.settings_auto_download_subs_none,
                    values.autoDownloadLimitPerSeries,
                )
            },
            onClick = { showAutoLimitDialog = true },
            trailing = { SettingsChevron() }
        )
    }

    if (showStorageDialog) {
        AlertDialog(
            onDismissRequest = { showStorageDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.settings_download_storage_limit)) },
            text = {
                Column(modifier = Modifier.selectableGroup()) {
                    SMART_DOWNLOAD_STORAGE_PRESETS_MB.forEach { presetMb ->
                        val selected = values.downloadMaxStorageMb == presetMb
                        val label = if (presetMb <= 0) {
                            stringResource(R.string.settings_download_storage_unlimited)
                        } else {
                            formatDownloadBytes(presetMb.toLong() * 1024L * 1024L)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        actions.onDownloadMaxStorageMbChange(presetMb)
                                        showStorageDialog = false
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                KanimeTextButton(onClick = { showStorageDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showAutoLimitDialog) {
        AlertDialog(
            onDismissRequest = { showAutoLimitDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.settings_auto_download_limit_dialog_title)) },
            text = {
                Column(modifier = Modifier.selectableGroup()) {
                    SMART_DOWNLOAD_AUTO_LIMIT_PRESETS.forEach { limit ->
                        val selected = values.autoDownloadLimitPerSeries == limit
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        actions.onAutoDownloadLimitChange(limit)
                                        showAutoLimitDialog = false
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(
                                stringResource(R.string.settings_auto_download_limit_option, limit),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            dismissButton = if (values.autoDownloadSubCount > 0) {
                {
                    KanimeTextButton(onClick = {
                        actions.onClearAutoDownloadSubs()
                        showAutoLimitDialog = false
                    }) {
                        Text(
                            stringResource(R.string.settings_auto_download_clear_all),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else null,
            confirmButton = {
                KanimeTextButton(onClick = { showAutoLimitDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun AdvancedPage(values: SettingsValues, actions: SettingsActions) {
    val context = LocalContext.current
    var reportsVersion by remember { mutableIntStateOf(0) }
    val crashReports = remember(reportsVersion) { CrashHandler.reportFiles(context) }
    val latestReport = crashReports.firstOrNull()

    SettingsCard {
        SettingsRow(
            icon = Icons.Default.Cached,
            iconTint = IconTint.TEAL,
            title = stringResource(R.string.settings_cache),
            subtitle = stringResource(
                if (values.cacheCleared) R.string.settings_cache_cleared else R.string.settings_cache_desc
            ),
            subtitleColor = if (values.cacheCleared) MaterialTheme.colorScheme.primary else Color.Unspecified,
            trailing = {
                KanimeTonalButton(
                    onClick = actions.onClearCache,
                    shape = PillShape
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            }
        )
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.RocketLaunch,
            iconTint = IconTint.VIOLET,
            title = stringResource(R.string.settings_setup),
            subtitle = stringResource(R.string.settings_setup_desc),
            onClick = actions.onOpenSetup,
            trailing = { SettingsChevron() }
        )
    }

    BackupRestoreSettings()

    SettingsSectionTitle(stringResource(R.string.settings_diagnostics))
    SettingsCard {
        SettingsRow(
            icon = Icons.Default.BugReport,
            iconTint = IconTint.CORAL,
            title = if (latestReport != null) {
                stringResource(R.string.crash_latest, CrashHandler.reportTimestamp(latestReport))
            } else {
                stringResource(R.string.crash_none)
            },
            subtitle = latestReport?.let { CrashHandler.reportSummary(it) },
            subtitleMaxLines = 3
        )
        if (latestReport != null) {
            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = KanimeSpacing.md, vertical = KanimeSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
            ) {
                KanimeTextButton(onClick = {
                    if (CrashHandler.copyToClipboard(context, latestReport)) {
                        Toast.makeText(context, context.getString(R.string.crash_copied_toast), Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = IconTint.BLUE.on(MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.crash_copy))
                }
                KanimeTextButton(onClick = {
                    runCatching { context.startActivity(CrashHandler.shareIntent(context, latestReport)) }
                }) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = IconTint.TEAL.on(MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.crash_share))
                }
                KanimeTextButton(onClick = {
                    CrashHandler.deleteReports(context)
                    reportsVersion += 1
                }) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.crash_clear), color = MaterialTheme.colorScheme.error)
                }
            }
        }
        SettingsDivider()
        SettingsRow(
            icon = Icons.Default.BugReport,
            iconTint = IconTint.INDIGO,
            title = stringResource(R.string.crash_test_write),
            onClick = {
                CrashHandler.writeTestReport(context)
                reportsVersion += 1
                Toast.makeText(context, context.getString(R.string.crash_test_written), Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun AboutPage() {
    SettingsCard {
        SettingsRow(
            icon = Icons.Default.Info,
            iconTint = IconTint.BLUE,
            title = stringResource(R.string.settings_version),
            trailing = {
                Text(
                    text = "1.0.0",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
}

@Preview(name = "Settings Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Settings Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Settings Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Preview(name = "Settings Dark Foldable", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.FOLDABLE)
@Composable
private fun SettingsScreenPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SettingsScreenContent(
                themeMode = ThemeMode.SYSTEM,
                dynamicColor = ThemePreferences.DEFAULT_DYNAMIC_COLOR,
                supportsDynamicColor = true,
                activePluginCount = 1,
                pluginUpdateCount = 0,
                pluginFolderName = "Download/Kanime",
                autoPlayNext = true,
                animeUpscaleEnabled = false,
                animeUpscaleQuality = AnimeUpscaleQuality.AUTO,
                lineSharpeningEnabled = false,
                animeSharpenStrength = AnimeSharpenStrength.BALANCED,
                tmdbApiKey = "",
                onThemeModeChange = {},
                onDynamicColorChange = {},
                onOpenPlugins = {},
                onChoosePluginFolder = {},
                onOpenSetup = {},
                onAutoPlayNextChange = {},
                onUpscaleEnabledChange = {},
                onUpscaleQualityChange = {},
                onLineSharpeningChange = {},
                onSharpenStrengthChange = {},
                onSaveTmdbKey = {},
                onClearCache = {}
            )
        }
    }
}
