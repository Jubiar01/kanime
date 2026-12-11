package com.kanime.app.ui.screens

import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import android.widget.Toast
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.crash.CrashHandler
import com.kanime.app.data.download.DownloadEngine
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.notify.rememberEpisodeAlertsToggle
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.OnboardingPreferences
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.viewmodel.AnimeUiState
import com.kanime.app.ui.viewmodel.AnimeViewModel
import com.kanime.app.ui.theme.christmasCardFrame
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
    val christmasTheme by ThemePreferences.christmasThemeFlow.collectAsStateWithLifecycle()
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
        christmasTheme = christmasTheme,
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
        onChristmasThemeChange = { ThemePreferences.setChristmasTheme(context, it) },
        onOpenPlugins = { viewModel.openPlugins() },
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
    christmasTheme: Boolean = false,
    onChristmasThemeChange: (Boolean) -> Unit = {},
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
) {
    val windowSize = LocalWindowSizeClass.current
    val horizontalPad = windowSize.horizontalPadding

    var showAdvanced by remember { mutableStateOf(false) }
    var showTmdbDialog by remember { mutableStateOf(false) }
    var tmdbInput by remember(tmdbApiKey) { mutableStateOf(tmdbApiKey) }
    var cacheCleared by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = KanimeSpacing.maxReadingWidth)
                .fillMaxSize()
                .padding(horizontal = horizontalPad),
            contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
        ) {
            if (showHeaderTitle) {
                item(key = "title") {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }

            item(key = "appearance") {
                SettingsGroup(title = stringResource(R.string.settings_appearance)) {
                    Column(
                        modifier = Modifier.padding(KanimeSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            KanimeFilterChip(
                                label = stringResource(R.string.settings_theme_system),
                                selected = themeMode == ThemeMode.SYSTEM,
                                onClick = { onThemeModeChange(ThemeMode.SYSTEM) }
                            )
                            KanimeFilterChip(
                                label = stringResource(R.string.settings_theme_light),
                                selected = themeMode == ThemeMode.LIGHT,
                                onClick = { onThemeModeChange(ThemeMode.LIGHT) }
                            )
                            KanimeFilterChip(
                                label = stringResource(R.string.settings_theme_dark),
                                selected = themeMode == ThemeMode.DARK,
                                onClick = { onThemeModeChange(ThemeMode.DARK) }
                            )
                        }

                        if (supportsDynamicColor) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsSwitchRow(
                                icon = Icons.Default.Palette,
                                title = stringResource(R.string.settings_dynamic_color),
                                checked = dynamicColor,
                                onCheckedChange = onDynamicColorChange
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsSwitchRow(
                            icon = Icons.Default.AcUnit,
                            title = stringResource(R.string.settings_christmas),
                            checked = christmasTheme,
                            onCheckedChange = onChristmasThemeChange
                        )
                        Text(
                            text = stringResource(R.string.settings_christmas_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = KanimeSpacing.minTouchTarget)
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsSwitchRow(
                            icon = Icons.Default.VisibilityOff,
                            title = stringResource(R.string.settings_spoiler_free),
                            checked = spoilerFree,
                            onCheckedChange = onSpoilerFreeChange
                        )
                    }
                }
            }

            item(key = "sources_playback") {
                SettingsGroup(title = stringResource(R.string.settings_sources)) {
                    Column(
                        modifier = Modifier.padding(KanimeSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = KanimeSpacing.minTouchTarget)
                                .clickable(role = Role.Button, onClick = onOpenPlugins),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(KanimeSpacing.md))
                                Text(
                                    text = stringResource(R.string.settings_plugins),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (pluginUpdateCount > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = PillShape
                                    ) {
                                        Text(
                                            text = pluralStringResource(
                                                R.plurals.plugins_updates_count,
                                                pluginUpdateCount,
                                                pluginUpdateCount
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Surface(
                                    color = if (activePluginCount > 0) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                    shape = PillShape
                                ) {
                                    Text(
                                        text = if (activePluginCount > 0) {
                                            stringResource(R.string.settings_plugins_active, activePluginCount)
                                        } else {
                                            stringResource(R.string.settings_plugins_inactive)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (activePluginCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = KanimeSpacing.minTouchTarget)
                                .clickable(role = Role.Button, onClick = onChoosePluginFolder),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(KanimeSpacing.md))
                                Column {
                                    Text(
                                        text = stringResource(R.string.settings_plugin_folder),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (!pluginFolderName.isNullOrBlank()) {
                                        Text(
                                            text = pluginFolderName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.PlayCircleOutline,
                            title = stringResource(R.string.settings_autoplay),
                            checked = autoPlayNext,
                            onCheckedChange = onAutoPlayNextChange
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.FastForward,
                            title = stringResource(R.string.settings_auto_skip),
                            checked = autoSkipIntroOutro,
                            onCheckedChange = onAutoSkipIntroOutroChange
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.Speed,
                            title = stringResource(R.string.settings_match_frame_rate),
                            checked = matchDisplayFrameRate,
                            onCheckedChange = onMatchDisplayFrameRateChange
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.SlowMotionVideo,
                            title = stringResource(R.string.settings_smooth_60fps),
                            checked = smoothMotion60Fps,
                            onCheckedChange = onSmoothMotion60FpsChange
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.History,
                            title = stringResource(R.string.settings_remember_anime_prefs),
                            checked = rememberAnimePrefs,
                            onCheckedChange = onRememberAnimePrefsChange
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.DownloadForOffline,
                            title = stringResource(R.string.settings_downloads_wifi_only),
                            checked = downloadWifiOnly,
                            onCheckedChange = onDownloadWifiOnlyChange
                        )
                        Text(
                            text = stringResource(R.string.settings_downloads_wifi_only_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            icon = Icons.Default.NotificationsActive,
                            title = stringResource(R.string.settings_episode_alerts),
                            checked = episodeAlertsEnabled,
                            onCheckedChange = onEpisodeAlertsChange
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = KanimeSpacing.minTouchTarget)
                                .clickable(role = Role.Button, onClick = onOpenSetup),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RocketLaunch,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(KanimeSpacing.md))
                                Text(
                                    text = stringResource(R.string.settings_setup),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "diagnostics") {
                val context = LocalContext.current
                var reportsVersion by remember { mutableIntStateOf(0) }
                val crashReports = remember(reportsVersion) { CrashHandler.reportFiles(context) }
                val latestReport = crashReports.firstOrNull()

                SettingsGroup(title = stringResource(R.string.settings_diagnostics)) {
                    Column(
                        modifier = Modifier.padding(KanimeSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(KanimeSpacing.md))
                            Column {
                                Text(
                                    text = if (latestReport != null) {
                                        stringResource(R.string.crash_latest, CrashHandler.reportTimestamp(latestReport))
                                    } else {
                                        stringResource(R.string.crash_none)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (latestReport != null) {
                                    Text(
                                        text = CrashHandler.reportSummary(latestReport),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (latestReport != null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                                KanimeTextButton(onClick = {
                                    if (CrashHandler.copyToClipboard(context, latestReport)) {
                                        Toast.makeText(context, context.getString(R.string.crash_copied_toast), Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.crash_copy))
                                }
                                KanimeTextButton(onClick = {
                                    runCatching { context.startActivity(CrashHandler.shareIntent(context, latestReport)) }
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.crash_share))
                                }
                                KanimeTextButton(onClick = {
                                    CrashHandler.deleteReports(context)
                                    reportsVersion += 1
                                }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.crash_clear), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        KanimeTextButton(onClick = {
                            CrashHandler.writeTestReport(context)
                            reportsVersion += 1
                            Toast.makeText(context, context.getString(R.string.crash_test_written), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.crash_test_write))
                        }
                    }
                }
            }

            item(key = "advanced") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().christmasCardFrame(MaterialTheme.shapes.large)
                ) {
                    Column(modifier = Modifier.padding(KanimeSpacing.lg)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = KanimeSpacing.minTouchTarget)
                                .clickable { showAdvanced = !showAdvanced },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(KanimeSpacing.md))
                                Text(
                                    text = stringResource(R.string.settings_advanced),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = showAdvanced) {
                            Column(
                                modifier = Modifier.padding(top = KanimeSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                            ) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                SettingsSwitchRow(
                                    icon = Icons.Default.AutoAwesome,
                                    title = stringResource(R.string.settings_upscaler),
                                    checked = animeUpscaleEnabled,
                                    onCheckedChange = onUpscaleEnabledChange
                                )

                                if (animeUpscaleEnabled || lineSharpeningEnabled) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                                    ) {
                                        AnimeUpscaleQuality.entries.forEach { preset ->
                                            KanimeFilterChip(
                                                label = preset.label,
                                                selected = animeUpscaleQuality == preset,
                                                onClick = { onUpscaleQualityChange(preset) }
                                            )
                                        }
                                    }
                                }

                                SettingsSwitchRow(
                                    icon = Icons.Default.Brush,
                                    title = stringResource(R.string.settings_sharpening),
                                    checked = lineSharpeningEnabled,
                                    onCheckedChange = onLineSharpeningChange
                                )

                                if (lineSharpeningEnabled) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                                    ) {
                                        AnimeSharpenStrength.entries.forEach { level ->
                                            KanimeFilterChip(
                                                label = level.label,
                                                selected = animeSharpenStrength == level,
                                                onClick = { onSharpenStrengthChange(level) }
                                            )
                                        }
                                    }
                                }

                                if (animeUpscaleEnabled || lineSharpeningEnabled) {
                                    SettingsSwitchRow(
                                        icon = Icons.Default.AutoAwesome,
                                        title = stringResource(R.string.settings_deband),
                                        checked = animeDebandEnabled,
                                        onCheckedChange = onDebandChange
                                    )
                                }

                                if (animeUpscaleEnabled) {
                                    SettingsSwitchRow(
                                        icon = Icons.Default.HighQuality,
                                        title = stringResource(R.string.settings_target_4k),
                                        checked = animeTarget4kEnabled,
                                        onCheckedChange = onTarget4kChange
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = KanimeSpacing.minTouchTarget),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(KanimeSpacing.md))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.settings_tmdb_key),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(
                                                    if (tmdbApiKey.isNotBlank()) R.string.settings_tmdb_active else R.string.settings_tmdb_unset
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    KanimeTonalButton(
                                        onClick = {
                                            tmdbInput = tmdbApiKey
                                            showTmdbDialog = true
                                        },
                                        shape = PillShape
                                    ) {
                                        Text(stringResource(if (tmdbApiKey.isNotBlank()) R.string.action_edit else R.string.action_set))
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = KanimeSpacing.minTouchTarget),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Cached,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(KanimeSpacing.md))
                                        Column {
                                            Text(
                                                text = stringResource(R.string.settings_cache),
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (cacheCleared) {
                                                Text(
                                                    text = stringResource(R.string.settings_cache_cleared),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    KanimeTonalButton(
                                        onClick = {
                                            onClearCache()
                                            cacheCleared = true
                                        },
                                        shape = PillShape
                                    ) {
                                        Text(stringResource(R.string.action_clear))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "about") {
                SettingsGroup(title = stringResource(R.string.settings_about)) {
                    Column(
                        modifier = Modifier.padding(KanimeSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AboutRow(stringResource(R.string.settings_version), "1.0.0")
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

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() }
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth().christmasCardFrame(MaterialTheme.shapes.large)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = KanimeSpacing.minTouchTarget)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(KanimeSpacing.md))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.width(KanimeSpacing.sm))
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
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
                dynamicColor = true,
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
