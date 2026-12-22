package com.kanime.app.ui.screens

import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Subtitles
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.data.anilist.AniListAccount
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.R
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.plugin.CatalogUpdateInfo
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.components.KanimeBrandIcon
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemeStyle
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBackdrop
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private const val STEP_WELCOME = 0
private const val STEP_APPEARANCE = 1
private const val STEP_PERMISSIONS = 2
private const val STEP_PLUGIN = 3
private const val STEP_DONE = 4
private const val TOTAL_STEPS = 5

internal fun canInstallUnknownApps(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true // API 24–25 uses a global Security setting; no runtime per-app toggle
    }
}

internal fun isNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        true
    }
}

private fun openUnknownSourcesSettings(context: Context): Boolean {
    return try {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context): Boolean {
    return try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val account by AniListAccount.state.collectAsStateWithLifecycle()
    val themeMode by ThemePreferences.themeModeFlow.collectAsStateWithLifecycle()
    val themeStyle by ThemePreferences.themeStyleFlow.collectAsStateWithLifecycle()
    val dynamicColor by ThemePreferences.dynamicColorFlow.collectAsStateWithLifecycle()
    val plugins by PluginManager.plugins.collectAsStateWithLifecycle()
    val catalogVersion by PluginManager.pluginConfigVersionFlow.collectAsStateWithLifecycle()
    val pluginFolderUri by PluginManager.pluginFolderUriFlow.collectAsStateWithLifecycle()
    val pluginFolderName = remember(pluginFolderUri) {
        PluginManager.getPluginFolderDisplayName(context, pluginFolderUri)
    }

    var pendingDownloadAfterFolder by remember { mutableStateOf<List<AnimeSourcePlugin>?>(null) }

    var installPermGranted by remember { mutableStateOf(canInstallUnknownApps(context)) }
    var attemptedInstallPerm by remember { mutableStateOf(false) }
    var isOnline by remember { mutableStateOf(isNetworkAvailable(context)) }
    var isCheckingCatalog by remember { mutableStateOf(false) }
    var catalogCheckFailed by remember { mutableStateOf(false) }
    var pendingCatalogUpdate by remember { mutableStateOf<CatalogUpdateInfo?>(null) }
    var downloadingPluginId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadErrorPluginId by remember { mutableStateOf<String?>(null) }
    var routedForPermission by remember { mutableStateOf(false) }

    fun runSequentialDownloads(targets: List<AnimeSourcePlugin>) {
        coroutineScope.launch {
            for (target in targets) {
                if (target.isApkDownloaded && !target.hasUpdate) {
                    PluginManager.installPluginApk(context, target)
                    continue
                }
                downloadingPluginId = target.id
                downloadErrorPluginId = null
                downloadProgress = 0f
                val result = PluginManager.downloadPluginApk(context, target) { p ->
                    downloadProgress = p
                }
                downloadingPluginId = null
                if (result.isFailure) {
                    downloadErrorPluginId = target.id
                    break
                }
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val queued = pendingDownloadAfterFolder
        pendingDownloadAfterFolder = null
        if (treeUri != null) {
            PluginManager.setPluginFolderUri(context, treeUri)
            coroutineScope.launch {
                PluginManager.checkPluginStatusAsync(context, force = true)
                if (!queued.isNullOrEmpty()) {
                    runSequentialDownloads(queued)
                }
            }
        }
    }

    fun checkLatestCatalog() {
        if (!isNetworkAvailable(context)) {
            isOnline = false
            catalogCheckFailed = true
            return
        }
        coroutineScope.launch {
            isCheckingCatalog = true
            catalogCheckFailed = false
            val res = PluginManager.checkForCatalogUpdate(context, force = true)
            isCheckingCatalog = false
            res.onSuccess { info ->
                pendingCatalogUpdate = if (info.catalogUpdateAvailable || info.metadataUpdatedCount > 0) info else null
            }.onFailure {
                catalogCheckFailed = true
            }
        }
    }

    // Automatically check for the latest catalog template once during onboarding
    LaunchedEffect(Unit) {
        PluginManager.checkPluginStatusAsync(context)
        if (isNetworkAvailable(context)) {
            checkLatestCatalog()
        }
    }

    // Re-check permissions, connectivity, and plugin install status whenever returning from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installPermGranted = canInstallUnknownApps(context)
                isOnline = isNetworkAvailable(context)
                PluginManager.getValidPluginFolderUri(context)
                if (installPermGranted) routedForPermission = false
                coroutineScope.launch {
                    PluginManager.checkPluginStatusAsync(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun ensureFolderThenDownload(targets: List<AnimeSourcePlugin>, goToPermissions: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canInstallUnknownApps(context)) {
            routedForPermission = true
            goToPermissions()
            return
        }
        val needsDownload = targets.any { !it.isApkDownloaded || it.hasUpdate }
        if (needsDownload && PluginManager.getValidPluginFolderUri(context) == null) {
            pendingDownloadAfterFolder = targets
            folderPickerLauncher.launch(null)
            return
        }
        runSequentialDownloads(targets)
    }

    OnboardingContent(
        themeMode = themeMode,
        themeStyle = themeStyle,
        onThemeStyleChange = { ThemePreferences.setThemeStyle(context, it) },
        dynamicColor = dynamicColor,
        supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        supportsPerAppInstallPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O,
        installPermGranted = installPermGranted,
        showOpenSettingsFallback = attemptedInstallPerm && !installPermGranted,
        routedForPermission = routedForPermission,
        isOnline = isOnline,
        pluginFolderName = pluginFolderName,
        plugins = plugins.filterNot { it.isMangaPlugin },
        catalogVersion = catalogVersion,
        isCheckingCatalog = isCheckingCatalog,
        catalogCheckFailed = catalogCheckFailed,
        pendingCatalogUpdate = pendingCatalogUpdate,
        downloadingPluginId = downloadingPluginId,
        downloadProgress = downloadProgress,
        downloadErrorPluginId = downloadErrorPluginId,
        onThemeModeChange = { ThemePreferences.setThemeMode(context, it) },
        onDynamicColorChange = { ThemePreferences.setDynamicColor(context, it) },
        onRequestInstallPermission = {
            attemptedInstallPerm = true
            openUnknownSourcesSettings(context)
        },
        onOpenAppSettings = { openAppDetailsSettings(context) },
        onChoosePluginFolder = { folderPickerLauncher.launch(null) },
        onCheckCatalog = { checkLatestCatalog() },
        onApplyCatalogUpdate = { info ->
            PluginManager.applyCatalogUpdate(context, info)
            pendingCatalogUpdate = null
        },
        onDownloadOrInstallPlugin = { target, goToPermissions ->
            ensureFolderThenDownload(listOf(target), goToPermissions)
        },
        onInstallAllPending = { pendingList, goToPermissions ->
            ensureFolderThenDownload(pendingList, goToPermissions)
        },
        accountName = account.name.takeIf { account.viewer > 0 && !account.expired }.orEmpty(),
        onFinish = onFinished
    )
}

@Composable
internal fun OnboardingContent(
    themeMode: ThemeMode,
    themeStyle: ThemeStyle,
    onThemeStyleChange: (ThemeStyle) -> Unit,
    dynamicColor: Boolean,
    supportsDynamicColor: Boolean,
    supportsPerAppInstallPerm: Boolean,
    installPermGranted: Boolean,
    showOpenSettingsFallback: Boolean,
    routedForPermission: Boolean,
    isOnline: Boolean,
    pluginFolderName: String?,
    plugins: List<AnimeSourcePlugin>,
    catalogVersion: Int,
    isCheckingCatalog: Boolean,
    catalogCheckFailed: Boolean,
    pendingCatalogUpdate: CatalogUpdateInfo?,
    downloadingPluginId: String?,
    downloadProgress: Float,
    downloadErrorPluginId: String?,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onRequestInstallPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onChoosePluginFolder: () -> Unit,
    onCheckCatalog: () -> Unit,
    onApplyCatalogUpdate: (CatalogUpdateInfo) -> Unit,
    onDownloadOrInstallPlugin: (AnimeSourcePlugin, goToPermissions: () -> Unit) -> Unit,
    onInstallAllPending: (List<AnimeSourcePlugin>, goToPermissions: () -> Unit) -> Unit,
    onFinish: () -> Unit,
    initialPage: Int = STEP_WELCOME,
    accountName: String = ""
) {
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { TOTAL_STEPS })
    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = LocalReducedMotion.current
    val windowSize = LocalWindowSizeClass.current

    fun goToStep(step: Int) {
        val target = step.coerceIn(0, TOTAL_STEPS - 1)
        coroutineScope.launch {
            if (reduceMotion) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(
                    page = target,
                    animationSpec = KanimeMotion.pageTween(false)
                )
            }
        }
    }

    val page = pagerState.currentPage
    val wide = windowSize.screenWidthDp >= 760
    val colors = MaterialTheme.colorScheme
    val pending = remember(plugins) { plugins.filter { !it.isInstalled || it.hasUpdate } }
    val canWatch = plugins.any { it.isVideoPlugin && it.isInstalled && it.isEnabled }
    val headerWidth = if (wide) 944.dp else 520.dp
    BackHandler(enabled = page > STEP_WELCOME) { goToStep(page - 1) }

    Surface(
        modifier = Modifier.fillMaxSize().glassBackdrop(),
        color = if (LocalGlassTheme.current) Color.Transparent else colors.background,
        contentColor = colors.onBackground
    ) {
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = .09f), Color.Transparent)))
                .statusBarsPadding().navigationBarsPadding().displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.padding(horizontal = 16.dp).widthIn(max = headerWidth).fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (page > STEP_WELCOME) {
                        KanimeIconButton(onClick = { goToStep(page - 1) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                        }
                    } else {
                        KanimeBrandIcon(Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.onboarding_setup), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.onboarding_step_cd, page + 1, TOTAL_STEPS),
                            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                    if (page < STEP_DONE) KanimeTextButton(onClick = onFinish) {
                        Text(stringResource(R.string.action_skip))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(TOTAL_STEPS) { index ->
                        Box(Modifier.weight(1f).height(5.dp).background(
                            if (index <= page) colors.primary else colors.outlineVariant, PillShape))
                    }
                }
            }

            HorizontalPager(
                state = pagerState, beyondViewportPageCount = 0,
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()
            ) { step ->
                Box(Modifier.fillMaxSize().padding(horizontal = KanimeSpacing.lg).graphicsLayer {
                    if (!reduceMotion) {
                        val distance = ((pagerState.currentPage - step) + pagerState.currentPageOffsetFraction)
                            .absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - distance
                        scaleX = lerp(1f, .96f, distance)
                        scaleY = scaleX
                    }
                }, contentAlignment = Alignment.Center) {
                    when (step) {
                        STEP_WELCOME, STEP_DONE -> {
                            val done = step == STEP_DONE
                            val title = when {
                                done -> stringResource(R.string.onboarding_done_title)
                                accountName.isNotBlank() -> stringResource(R.string.onboarding_welcome_user, accountName)
                                else -> stringResource(R.string.onboarding_welcome_title)
                            }
                            SetupPage(title, stringResource(when {
                                !done -> R.string.onboarding_welcome_tagline
                                canWatch -> R.string.onboarding_done_subtitle
                                else -> R.string.onboarding_done_later
                            }), if (done) Icons.Default.CheckCircle else null, wide) {
                                SetupOverview(accountName.isNotBlank(), themeStyle, themeMode, pluginFolderName,
                                    plugins.count { it.isInstalled }, plugins.size,
                                    appearance = { goToStep(STEP_APPEARANCE) },
                                    permissions = { goToStep(STEP_PERMISSIONS) },
                                    plugins = { goToStep(STEP_PLUGIN) })
                            }
                        }
                        STEP_APPEARANCE -> SetupPage(stringResource(R.string.onboarding_appearance_title),
                            stringResource(R.string.onboarding_appearance_subtitle), Icons.Default.Palette, wide) {
                            SetupAppearance(themeMode, themeStyle, dynamicColor, supportsDynamicColor,
                                onThemeModeChange, onThemeStyleChange, onDynamicColorChange)
                        }
                        STEP_PERMISSIONS -> SetupPage(stringResource(R.string.onboarding_permissions_title),
                            stringResource(R.string.onboarding_permissions_subtitle), Icons.Default.Security, wide) {
                            PermissionsStepBody(supportsPerAppInstallPerm, installPermGranted, showOpenSettingsFallback,
                                routedForPermission, isOnline, pluginFolderName, onRequestInstallPermission,
                                onOpenAppSettings, onChoosePluginFolder)
                        }
                        STEP_PLUGIN -> SetupPage(stringResource(R.string.onboarding_plugin_title),
                            stringResource(R.string.onboarding_plugin_subtitle), Icons.Default.Extension, wide) {
                            PluginStepBody(plugins, catalogVersion, isCheckingCatalog, catalogCheckFailed,
                                pendingCatalogUpdate, pluginFolderName, downloadingPluginId, downloadProgress,
                                downloadErrorPluginId, onCheckCatalog) { plugin ->
                                onDownloadOrInstallPlugin(plugin) { goToStep(STEP_PERMISSIONS) }
                            }
                        }
                    }
                }
            }

            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 520.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page == STEP_PLUGIN) {
                    if (pending.isNotEmpty() || pendingCatalogUpdate != null) {
                        KanimeTextButton(onClick = { goToStep(STEP_DONE) }) {
                            Text(stringResource(R.string.action_later))
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        PluginAction(pending, plugins.isNotEmpty(), downloadingPluginId, pluginFolderName,
                            pendingCatalogUpdate, onChoosePluginFolder, onApplyCatalogUpdate,
                            onInstallAllPending = { targets ->
                                onInstallAllPending(targets) { goToStep(STEP_PERMISSIONS) }
                            }, onContinue = { goToStep(STEP_DONE) })
                    }
                } else {
                    KanimeButton(
                        text = stringResource(when (page) {
                            STEP_WELCOME -> R.string.onboarding_get_started
                            STEP_DONE -> if (canWatch) R.string.onboarding_start_watching else R.string.onboarding_done_browse
                            else -> R.string.action_next
                        }),
                        icon = if (page == STEP_DONE) Icons.Default.PlayArrow else Icons.AutoMirrored.Filled.ArrowForward,
                        style = KanimeButtonStyle.Primary,
                        onClick = { if (page == STEP_DONE) onFinish() else goToStep(page + 1) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionsStepBody(
    supportsPerAppInstallPerm: Boolean,
    installPermGranted: Boolean,
    showOpenSettingsFallback: Boolean,
    routedForPermission: Boolean,
    isOnline: Boolean,
    pluginFolderName: String?,
    onRequestInstallPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onChoosePluginFolder: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    @Composable fun PermissionCard(
        icon: ImageVector, title: String, info: String, ready: Boolean, status: String,
        action: @Composable () -> Unit
    ) {
        KanimeCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SetupBadgeIcon(icon)
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Surface(shape = PillShape, color = if (ready) colors.primaryContainer else colors.surfaceContainerHighest) {
                        Text(status, Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                Text(info, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                action()
            }
        }
    }
    if (routedForPermission) {
        Text(stringResource(R.string.onboarding_perm_install_needed_notice),
            color = colors.primary, style = MaterialTheme.typography.titleMedium)
    }
    PermissionCard(Icons.Default.InstallMobile, stringResource(R.string.onboarding_perm_install_title),
        stringResource(if (supportsPerAppInstallPerm) R.string.onboarding_perm_install_reason
            else R.string.onboarding_perm_install_legacy_hint), installPermGranted, stringResource(when {
            !supportsPerAppInstallPerm -> R.string.onboarding_perm_status_info
            installPermGranted -> R.string.onboarding_perm_status_granted
            else -> R.string.onboarding_perm_status_needed
        })) {
        if (supportsPerAppInstallPerm && !installPermGranted) {
            KanimeButton(stringResource(R.string.onboarding_perm_grant), onRequestInstallPermission, Modifier.fillMaxWidth())
            if (showOpenSettingsFallback) {
                KanimeButton(stringResource(R.string.action_open_settings), onOpenAppSettings,
                    Modifier.fillMaxWidth(), style = KanimeButtonStyle.Outlined)
            }
        }
    }
    val chosen = !pluginFolderName.isNullOrBlank()
    PermissionCard(Icons.Default.FolderOpen, stringResource(R.string.onboarding_perm_folder_title),
        pluginFolderName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.onboarding_perm_folder_reason),
        chosen, stringResource(if (chosen) R.string.onboarding_perm_folder_selected else R.string.onboarding_perm_folder_needed)) {
        KanimeButton(stringResource(if (chosen) R.string.onboarding_perm_folder_change else R.string.onboarding_perm_folder_choose),
            onChoosePluginFolder, Modifier.fillMaxWidth())
    }
    if (!isOnline) {
        KanimeCard(Modifier.fillMaxWidth(), containerColor = colors.errorContainer) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.WifiOff, null)
                Column {
                    Text(stringResource(R.string.onboarding_perm_offline_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.onboarding_perm_offline_reason), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PluginStepBody(
    plugins: List<AnimeSourcePlugin>,
    catalogVersion: Int,
    isCheckingCatalog: Boolean,
    catalogCheckFailed: Boolean,
    pendingCatalogUpdate: CatalogUpdateInfo?,
    pluginFolderName: String?,
    downloadingPluginId: String?,
    downloadProgress: Float,
    downloadErrorPluginId: String?,
    onCheckCatalog: () -> Unit,
    onPluginAction: (AnimeSourcePlugin) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        KanimeCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = if (pendingCatalogUpdate != null) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = KanimeSpacing.lg, vertical = KanimeSpacing.md),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isCheckingCatalog -> stringResource(R.string.onboarding_catalog_checking)
                                pendingCatalogUpdate != null -> stringResource(
                                    R.string.plugins_catalog_upgrade,
                                    pendingCatalogUpdate.currentVersion,
                                    pendingCatalogUpdate.newVersion
                                )
                                catalogCheckFailed -> stringResource(R.string.onboarding_catalog_check_failed)
                                else -> stringResource(R.string.onboarding_catalog_up_to_date, catalogVersion)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (catalogCheckFailed) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = pluginFolderName ?: stringResource(R.string.onboarding_plugin_choose_folder_first),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pluginFolderName == null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    KanimeIconButton(
                        onClick = onCheckCatalog,
                        enabled = !isCheckingCatalog && downloadingPluginId == null
                    ) {
                        if (isCheckingCatalog) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(R.string.plugins_check_updates),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (pendingCatalogUpdate != null && pendingCatalogUpdate.releaseNotes.isNotEmpty()) {
                    pendingCatalogUpdate.releaseNotes.take(3).forEach { note ->
                        Text(
                            text = "· $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Text(
            if (plugins.isEmpty()) stringResource(R.string.onboarding_no_plugins)
            else stringResource(R.string.onboarding_source_count, plugins.count { it.isInstalled }, plugins.size),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
        ) {
            plugins.forEach { plugin ->
                val isDownloadingThis = downloadingPluginId == plugin.id
                val hasErrorThis = downloadErrorPluginId == plugin.id
                val installedAndLatest = plugin.isInstalled && !plugin.hasUpdate
                val readyToInstall = plugin.isApkDownloaded && !plugin.isInstalled

                KanimeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(KanimeSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SetupBadgeIcon(if (plugin.isSubtitlePlugin) Icons.Default.Subtitles else Icons.Default.PlayArrow)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = plugin.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val sub = buildList {
                                    if (plugin.hasUpdate && !plugin.installedVersion.isNullOrBlank()) {
                                        add("v${plugin.installedVersion} → v${plugin.version}")
                                    } else {
                                        add("v${plugin.version}")
                                    }
                                    if (plugin.apkSize.isNotBlank()) add(plugin.apkSize)
                                }.joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.width(KanimeSpacing.sm))

                            if (installedAndLatest) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = PillShape
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.onboarding_plugin_installed),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            } else {
                                KanimeTonalButton(
                                    onClick = { onPluginAction(plugin) },
                                    enabled = downloadingPluginId == null,
                                    shape = PillShape
                                ) {
                                    Text(
                                        text = when {
                                            hasErrorThis -> stringResource(R.string.action_retry)
                                            plugin.hasUpdate -> stringResource(R.string.action_update)
                                            readyToInstall -> stringResource(R.string.action_install)
                                            else -> stringResource(R.string.action_download)
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        if (isDownloadingThis) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(PillShape),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                                Text(
                                    text = stringResource(R.string.onboarding_plugin_downloading, (downloadProgress * 100).toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (hasErrorThis) {
                            Text(
                                text = stringResource(R.string.onboarding_plugin_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun PluginAction(
    pending: List<AnimeSourcePlugin>,
    hasPlugins: Boolean,
    downloading: String?,
    folder: String?,
    update: CatalogUpdateInfo?,
    chooseFolder: () -> Unit,
    applyUpdate: (CatalogUpdateInfo) -> Unit,
    onInstallAllPending: (List<AnimeSourcePlugin>) -> Unit,
    onContinue: () -> Unit
) {
    val single = pending.singleOrNull()
    val ready = single != null && single.isApkDownloaded && !single.hasUpdate
    val next = update == null && (!hasPlugins || pending.isEmpty())
    val needsFolder = !next && update == null && folder.isNullOrBlank() &&
        pending.any { !it.isApkDownloaded || it.hasUpdate }
    val label = when {
        update != null -> stringResource(R.string.onboarding_catalog_update_cta, update.currentVersion, update.newVersion)
        next -> stringResource(R.string.action_next)
        needsFolder -> stringResource(R.string.onboarding_perm_folder_choose)
        single == null -> stringResource(R.string.onboarding_plugin_install_all, pending.size)
        ready -> stringResource(R.string.onboarding_plugin_install_ready, single.name)
        else -> stringResource(R.string.onboarding_plugin_cta, single.name)
    }
    KanimeFilledButton(
        onClick = {
            when {
                update != null -> applyUpdate(update)
                next -> onContinue()
                needsFolder -> chooseFolder()
                else -> onInstallAllPending(pending)
            }
        },
        enabled = downloading == null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
        Icon(when {
            update != null -> Icons.Default.SystemUpdate
            next -> Icons.AutoMirrored.Filled.ArrowForward
            needsFolder -> Icons.Default.FolderOpen
            ready -> Icons.Default.InstallMobile
            else -> Icons.Default.CloudDownload
        }, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

// Previews — Every Step (Light / Dark, Phone / Tablet)
// ============================================================================

@Composable
private fun OnboardingStepPreview(step: Int, offline: Boolean = false) {
    KAnimeTheme(animateTransition = false) {
        OnboardingContent(
            themeMode = ThemeMode.SYSTEM,
            themeStyle = ThemeStyle.CLASSIC,
            onThemeStyleChange = {},
            dynamicColor = ThemePreferences.DEFAULT_DYNAMIC_COLOR,
            supportsDynamicColor = true,
            supportsPerAppInstallPerm = true,
            installPermGranted = false,
            showOpenSettingsFallback = false,
            routedForPermission = false,
            isOnline = !offline,
            pluginFolderName = "Download/Kanime",
            plugins = listOf(PluginManager.defaultKanikotoPlugin),
            catalogVersion = 1,
            isCheckingCatalog = false,
            catalogCheckFailed = false,
            pendingCatalogUpdate = CatalogUpdateInfo(
                catalogUpdateAvailable = true,
                currentVersion = 1,
                newVersion = 2,
                releaseNotes = listOf("Added latest streaming sources")
            ),
            downloadingPluginId = null,
            downloadProgress = 0f,
            downloadErrorPluginId = null,
            onThemeModeChange = {},
            onDynamicColorChange = {},
            onRequestInstallPermission = {},
            onOpenAppSettings = {},
            onChoosePluginFolder = {},
            onCheckCatalog = {},
            onApplyCatalogUpdate = {},
            onDownloadOrInstallPlugin = { _, _ -> },
            onInstallAllPending = { _, _ -> },
            onFinish = {},
            initialPage = step
        )
    }
}

@Preview(name = "Step 1 Welcome Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Step 1 Welcome Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Composable
private fun PreviewOnboardingWelcome() = OnboardingStepPreview(STEP_WELCOME)

@Preview(name = "Step 2 Appearance Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Step 2 Appearance Dark Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.TABLET)
@Composable
private fun PreviewOnboardingAppearance() = OnboardingStepPreview(STEP_APPEARANCE)

@Preview(name = "Step 3 Permissions Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Step 3 Permissions Dark Offline", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Composable
private fun PreviewOnboardingPermissions() = OnboardingStepPreview(STEP_PERMISSIONS, offline = true)

@Preview(name = "Step 4 Plugin Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Step 4 Plugin Dark Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.TABLET)
@Composable
private fun PreviewOnboardingPlugin() = OnboardingStepPreview(STEP_PLUGIN)

@Preview(name = "Step 5 Done Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Step 5 Done Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Composable
private fun PreviewOnboardingDone() = OnboardingStepPreview(STEP_DONE)
