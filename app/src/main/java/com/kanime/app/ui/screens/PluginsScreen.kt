package com.kanime.app.ui.screens

import androidx.compose.material.icons.filled.Search
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.R
import com.kanime.app.data.manga.KEI_PACKAGE
import com.kanime.app.data.manga.isEnglishBackup
import com.kanime.app.data.manga.MANGA_DEX

import com.kanime.app.data.manga.keiLabels
import com.kanime.app.data.manga.MangaStore
import com.kanime.app.data.manga.mangaSource
import com.kanime.app.data.manga.englishFallback
import com.kanime.app.data.plugin.AnimeSourcePlugin
import com.kanime.app.data.plugin.CatalogUpdateInfo
import com.kanime.app.data.plugin.PluginBridge
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeBottomSheet
import com.kanime.app.ui.components.KanimeBottomSheetHeader
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.KanimeTopAppBar
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.PillShape
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.LocalGlassTheme
import kotlinx.coroutines.launch

@Composable
fun PluginsScreen(
    onBackClick: () -> Unit,
    openManga: Boolean = false,
    openExtensions: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var extensions by rememberSaveable(openExtensions) { mutableStateOf(openExtensions) }
    var extensionQuery by rememberSaveable { mutableStateOf("") }
    var extensionManga by rememberSaveable(openManga) { mutableStateOf(openManga) }
    if (extensions) {
        val leave = { if (openExtensions) onBackClick() else extensions = false }
        BackHandler { leave() }
        ExtensionsScreen(extensionManga, extensionQuery) { leave() }
        return
    }

    val catalogPlugins by PluginManager.plugins.collectAsStateWithLifecycle()
    val plugins = remember(catalogPlugins) {
        if (android.os.Build.VERSION.SDK_INT >= 26) catalogPlugins
        else catalogPlugins.filterNot { it.packageName == KEI_PACKAGE }
    }
    val configVersion by PluginManager.pluginConfigVersionFlow.collectAsStateWithLifecycle()
    val lastFetchedCatalog by PluginManager.lastFetchedCatalogFlow.collectAsStateWithLifecycle()
    val dismissedVersion by PluginManager.dismissedCatalogVersionFlow.collectAsStateWithLifecycle()

    var whatsNewInfo by remember { mutableStateOf<CatalogUpdateInfo?>(null) }
    var isCheckingCatalog by remember { mutableStateOf(false) }
    var downloadingPluginId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var pendingDownloadPlugin by remember { mutableStateOf<AnimeSourcePlugin?>(null) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showAddJsonDialog by remember { mutableStateOf(false) }
    var jsonInputText by remember { mutableStateOf("") }
    var pluginToUpdate by remember { mutableStateOf<AnimeSourcePlugin?>(null) }
    var pluginToUninstall by remember { mutableStateOf<AnimeSourcePlugin?>(null) }
    var testingPluginId by remember { mutableStateOf<String?>(null) }
    val testResults = remember { mutableStateMapOf<String, Pair<Boolean, String>>() }
    var preferredAudio by remember { mutableStateOf("Sub") }
    var preferredServer by remember { mutableStateOf("MegaCloud") }

    val hasPendingCatalogBadge = remember(lastFetchedCatalog, configVersion) {
        val fetched = lastFetchedCatalog
        fetched != null && (fetched.catalogUpdateAvailable || fetched.newVersion > configVersion || fetched.pluginUpdatesAvailable)
    }

    fun showMessage(msg: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun executePluginDownload(plugin: AnimeSourcePlugin) {
        coroutineScope.launch {
            try {
                downloadingPluginId = plugin.id
                downloadProgress = 0f
                val res = PluginManager.downloadPluginApk(context, plugin) { progress ->
                    downloadProgress = progress
                }
                if (res.isFailure) {
                    showMessage(context.getString(R.string.plugins_msg_download_failed))
                }
            } finally {
                downloadingPluginId = null
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val queued = pendingDownloadPlugin
        pendingDownloadPlugin = null
        if (treeUri != null) {
            PluginManager.setPluginFolderUri(context, treeUri)
            if (queued != null) {
                executePluginDownload(queued)
            }
        }
    }

    fun startPluginDownload(plugin: AnimeSourcePlugin) {
        if (PluginManager.getValidPluginFolderUri(context) == null) {
            pendingDownloadPlugin = plugin
            showMessage(context.getString(R.string.plugins_msg_choose_folder))
            folderPickerLauncher.launch(null)
            return
        }
        executePluginDownload(plugin)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coroutineScope.launch {
                    PluginManager.checkPluginStatusAsync(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Throttled background check (skips if checked < 15 min ago; respects dismissed version/signature)
    LaunchedEffect(Unit) {
        PluginManager.checkPluginStatusAsync(context)
        if (PluginManager.shouldAutoCheckCatalog(context) && isNetworkAvailable(context)) {
            PluginManager.checkForCatalogUpdate(context, force = false).onSuccess { info ->
                if (PluginManager.shouldShowUpdatePopup(context, info)) {
                    whatsNewInfo = info
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PluginsScreenContent(
            onExtensions = { term, manga ->
                extensionQuery = term
                extensionManga = manga
                extensions = true
            },
            openManga = openManga,
            plugins = plugins,
            configVersion = configVersion,
            hasPendingUpdateBadge = hasPendingCatalogBadge && dismissedVersion > 0 || hasPendingCatalogBadge,
            isCheckingCatalog = isCheckingCatalog,
            downloadingPluginId = downloadingPluginId,
            downloadProgress = downloadProgress,
            onBackClick = onBackClick,
            onShowReleaseNotes = {
                whatsNewInfo = PluginManager.getReleaseNotesSnapshot(context)
            },
            onCheckUpdates = {
                coroutineScope.launch {
                    if (!isNetworkAvailable(context)) {
                        showMessage(context.getString(R.string.plugins_msg_offline))
                        return@launch
                    }
                    isCheckingCatalog = true
                    val res = PluginManager.checkForCatalogUpdate(context, force = true)
                    isCheckingCatalog = false
                    res.onSuccess { info ->
                        if (info.hasAnyUpdate) {
                            whatsNewInfo = info
                        } else {
                            showMessage(context.getString(R.string.plugins_msg_up_to_date, info.currentVersion))
                        }
                    }.onFailure {
                        showMessage(context.getString(R.string.plugins_msg_check_failed))
                    }
                }
            },
            onAddJsonClick = { showAddJsonDialog = true },
            testingPluginId = testingPluginId,
            testResults = testResults,
            onTogglePlugin = { plugin, enabled ->
                PluginManager.setPluginEnabled(context, plugin.id, enabled)
                showMessage(
                    context.getString(
                        if (enabled) R.string.plugins_msg_enabled else R.string.plugins_msg_turned_off,
                        plugin.name
                    )
                )
            },
            onTestConnection = { plugin ->
                if (testingPluginId == null) {
                    coroutineScope.launch {
                        testingPluginId = plugin.id
                        testResults.remove(plugin.id)
                        testResults[plugin.id] = PluginBridge.testConnection(context, plugin.providerAuthority)
                        testingPluginId = null
                    }
                }
            },
            onDownloadPlugin = { startPluginDownload(it) },
            onInstallPlugin = { PluginManager.installPluginApk(context, it) },
            onUninstallPlugin = { pluginToUninstall = it },
            onUpdateDetailsClick = { pluginToUpdate = it },
            onConfigureClick = { showConfigDialog = true }
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(KanimeSpacing.lg)
        ) { data ->
            Surface(
                shape = PillShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 4.dp,
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }
    }

    // Uninstall / delete confirmation (destructive actions are never one tap)
    pluginToUninstall?.let { target ->
        AlertDialog(
            onDismissRequest = { pluginToUninstall = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    stringResource(
                        if (target.isInstalled) R.string.plugins_uninstall_title else R.string.plugins_delete_title,
                        target.name
                    )
                )
            },
            text = { Text(stringResource(R.string.plugins_uninstall_body)) },
            confirmButton = {
                KanimeFilledButton(
                    onClick = {
                        pluginToUninstall = null
                        testResults.remove(target.id)
                        PluginManager.uninstallPlugin(context, target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(if (target.isInstalled) R.string.action_uninstall else R.string.action_delete))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { pluginToUninstall = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Plugin Update / Reinstall Dialog
    pluginToUpdate?.let { target ->
        val notes = target.resolvedChangelogItems
        AlertDialog(
            onDismissRequest = { pluginToUpdate = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(
                    text = if (target.hasUpdate) stringResource(R.string.plugins_update_available) else target.name
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    Text(
                        text = buildString {
                            append(
                                stringResource(
                                    R.string.plugins_version_upgrade,
                                    target.installedVersion ?: target.version,
                                    target.version
                                )
                            )
                            if (target.apkSize.isNotBlank()) {
                                append(" · ")
                                append(target.apkSize)
                            }
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (notes.isNotEmpty()) {
                        BulletNotesList(notes = notes)
                    } else {
                        Text(
                            text = stringResource(R.string.plugins_no_notes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (target.canDownload) {
                    KanimeFilledButton(onClick = {
                        pluginToUpdate = null
                        startPluginDownload(target)
                    }) {
                        Text(stringResource(if (target.hasUpdate) R.string.plugins_update_now else R.string.plugins_reinstall))
                    }
                } else {
                    Text(stringResource(R.string.plugins_local_install, target.apkFileName))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { pluginToUpdate = null }) {
                    Text(stringResource(R.string.action_later))
                }
            }
        )
    }

    // Add JSON Dialog
    if (showAddJsonDialog) {
        AlertDialog(
            onDismissRequest = { showAddJsonDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.plugins_add_json)) },
            text = {
                OutlinedTextField(
                    value = jsonInputText,
                    onValueChange = { jsonInputText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    placeholder = { Text("{\"id\":\"...\",\"name\":\"...\"}") },
                    shape = MaterialTheme.shapes.small
                )
            },
            confirmButton = {
                KanimeFilledButton(onClick = {
                    if (jsonInputText.isNotBlank()) {
                        val res = PluginManager.addPluginFromJson(context, jsonInputText)
                        if (res.isSuccess) {
                            showMessage(context.getString(R.string.plugins_msg_saved))
                            showAddJsonDialog = false
                            jsonInputText = ""
                        } else {
                            showMessage(context.getString(R.string.plugins_msg_invalid_json))
                        }
                    }
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                KanimeTextButton(onClick = { showAddJsonDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Plugin Config Dialog
    if (showConfigDialog) {
        AlertDialog(
            onDismissRequest = { showConfigDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.plugins_configure)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
                    Text(stringResource(R.string.player_audio), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                        listOf("Sub", "Dub").forEach { audio ->
                            KanimeFilterChip(
                                label = audio,
                                selected = preferredAudio == audio,
                                onClick = { preferredAudio = audio }
                            )
                        }
                    }
                    Text(stringResource(R.string.player_servers), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                        listOf("MegaCloud", "Vidstream").forEach { srv ->
                            KanimeFilterChip(
                                label = srv,
                                selected = preferredServer == srv,
                                onClick = { preferredServer = srv }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                KanimeFilledButton(onClick = { showConfigDialog = false }) {
                    Text(stringResource(R.string.action_done))
                }
            }
        )
    }

    KanimeBottomSheet(
        visible = whatsNewInfo != null,
        onDismiss = {
            whatsNewInfo?.let { info ->
                if (info.hasAnyUpdate) {
                    PluginManager.dismissUpdatePopup(context, info)
                }
            }
            whatsNewInfo = null
        }
    ) {
        val info = whatsNewInfo ?: return@KanimeBottomSheet
        WhatsNewSheetBody(
            info = info,
            downloadingPluginId = downloadingPluginId,
            downloadProgress = downloadProgress,
            onDismissLater = {
                if (info.hasAnyUpdate) {
                    PluginManager.dismissUpdatePopup(context, info)
                }
                whatsNewInfo = null
            },
            onApplyCatalog = {
                PluginManager.applyCatalogUpdate(context, info)
                showMessage(context.getString(R.string.plugins_msg_catalog_applied, info.newVersion))
                whatsNewInfo = if (info.pluginUpdatesAvailable) {
                    info.copy(
                        catalogUpdateAvailable = false,
                        currentVersion = info.newVersion,
                        newVersion = info.newVersion
                    )
                } else {
                    null
                }
            },
            onUpdatePlugin = { plugin ->
                startPluginDownload(plugin)
            }
        )
    }
}

@Composable
fun MainUpdatePopupHost(visible: Boolean) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val pendingInfo by PluginManager.pendingUpdatePopupFlow.collectAsStateWithLifecycle()

    var downloadingPluginId by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var pendingDownloadPlugin by remember { mutableStateOf<AnimeSourcePlugin?>(null) }

    fun executeDownload(plugin: AnimeSourcePlugin) {
        coroutineScope.launch {
            try {
                downloadingPluginId = plugin.id
                downloadProgress = 0f
                val res = PluginManager.downloadPluginApk(context, plugin) { progress ->
                    downloadProgress = progress
                }
                if (res.isFailure) {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.plugins_msg_download_failed),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                downloadingPluginId = null
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val queued = pendingDownloadPlugin
        pendingDownloadPlugin = null
        if (treeUri != null) {
            PluginManager.setPluginFolderUri(context, treeUri)
            if (queued != null) {
                executeDownload(queued)
            }
        }
    }

    fun startDownload(plugin: AnimeSourcePlugin) {
        if (PluginManager.getValidPluginFolderUri(context) == null) {
            pendingDownloadPlugin = plugin
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.plugins_msg_choose_folder),
                android.widget.Toast.LENGTH_SHORT
            ).show()
            folderPickerLauncher.launch(null)
            return
        }
        executeDownload(plugin)
    }

    val currentInfo = pendingInfo
    KanimeBottomSheet(
        visible = visible && currentInfo != null,
        onDismiss = {
            currentInfo?.let { PluginManager.dismissUpdatePopup(context, it) }
        }
    ) {
        val activeInfo = pendingInfo ?: return@KanimeBottomSheet
        WhatsNewSheetBody(
            info = activeInfo,
            downloadingPluginId = downloadingPluginId,
            downloadProgress = downloadProgress,
            onDismissLater = {
                PluginManager.dismissUpdatePopup(context, activeInfo)
            },
            onApplyCatalog = {
                PluginManager.applyCatalogUpdate(context, activeInfo)
                android.widget.Toast.makeText(
                    context,
                    context.getString(R.string.plugins_msg_catalog_applied, activeInfo.newVersion),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onUpdatePlugin = { plugin ->
                startDownload(plugin)
            }
        )
    }
}

@Composable
internal fun WhatsNewSheetBody(
    info: CatalogUpdateInfo,
    downloadingPluginId: String?,
    onDismissLater: () -> Unit,
    onApplyCatalog: () -> Unit,
    onUpdatePlugin: (AnimeSourcePlugin) -> Unit,
    downloadProgress: Float = 0f
) {
    val showCatalogSection = info.catalogUpdateAvailable || info.releaseNotes.isNotEmpty()
    val pluginsForSheet = remember(info.updatedPlugins, info.plugins) {
        if (info.updatedPlugins.isNotEmpty()) {
            info.updatedPlugins
        } else {
            info.plugins.filter { it.resolvedChangelogItems.isNotEmpty() }
        }
    }
    val showPluginsSection = pluginsForSheet.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = KanimeSpacing.lg)
            .padding(bottom = KanimeSpacing.xl)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
    ) {
        // Header: clear "What's new" + explicit "Catalog vN" label
        KanimeBottomSheetHeader(
            title = stringResource(R.string.plugins_release_notes),
            subtitle = buildString {
                append(
                    if (info.catalogUpdateAvailable && info.newVersion > info.currentVersion) {
                        stringResource(R.string.plugins_catalog_upgrade, info.currentVersion, info.newVersion)
                    } else {
                        stringResource(R.string.plugins_catalog_label, info.newVersion)
                    }
                )
                if (!info.releaseDate.isNullOrBlank()) {
                    append(" · ")
                    append(info.releaseDate)
                }
            },
            icon = Icons.Default.SystemUpdate,
            onCloseClick = onDismissLater
        )

        // Section (a): Catalog notes & Apply CTA
        if (showCatalogSection) {
            Text(
                text = stringResource(R.string.plugins_section_catalog),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            KanimeCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(KanimeSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                ) {
                    if (info.releaseNotes.isNotEmpty()) {
                        BulletNotesList(notes = info.releaseNotes)
                    } else {
                        Text(
                            text = stringResource(R.string.plugins_no_notes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (info.catalogUpdateAvailable) {
                        KanimeButton(
                            text = stringResource(R.string.plugins_apply_template),
                            icon = Icons.Default.SystemUpdate,
                            style = KanimeButtonStyle.Primary,
                            onClick = onApplyCatalog,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Section (b): Plugin updates / changelogs
        if (showPluginsSection) {
            Text(
                text = stringResource(R.string.plugins_section_plugins),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            pluginsForSheet.forEach { plugin ->
                val notes = plugin.resolvedChangelogItems
                val isDownloadingThis = downloadingPluginId == plugin.id
                KanimeCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(KanimeSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = plugin.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val verText = buildString {
                                    if (plugin.hasUpdate && !plugin.installedVersion.isNullOrBlank()) {
                                        append(
                                            stringResource(
                                                R.string.plugins_version_upgrade,
                                                plugin.installedVersion,
                                                plugin.version
                                            )
                                        )
                                    } else {
                                        append("v${plugin.version}")
                                    }
                                    if (plugin.apkSize.isNotBlank()) {
                                        append(" · ")
                                        append(plugin.apkSize)
                                    }
                                }
                                Text(
                                    text = verText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (plugin.hasUpdate && plugin.canDownload) {
                                KanimeFilledButton(
                                    onClick = { onUpdatePlugin(plugin) },
                                    enabled = downloadingPluginId == null,
                                    shape = PillShape
                                ) {
                                    Text(
                                        stringResource(
                                            if (isDownloadingThis) R.string.plugins_downloading else R.string.action_update
                                        )
                                    )
                                }
                            }
                        }

                        if (isDownloadingThis) {
                            LinearProgressIndicator(
                                progress = { downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(PillShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }

                        if (notes.isNotEmpty()) {
                            BulletNotesList(notes = notes)
                        }
                    }
                }
            }
        }

        if (!showCatalogSection && !showPluginsSection) {
            Text(
                text = stringResource(R.string.plugins_no_notes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        KanimeButton(
            text = stringResource(if (info.hasAnyUpdate) R.string.action_later else R.string.action_done),
            style = if (info.hasAnyUpdate) KanimeButtonStyle.Outlined else KanimeButtonStyle.Primary,
            onClick = onDismissLater,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BulletNotesList(notes: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        notes.forEach { item ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private enum class PluginFilter(val label: Int, val section: Int, val icon: ImageVector) {
    All(R.string.plugins_filter_all, R.string.plugins_section_plugins, Icons.Default.Extension),
    Video(R.string.plugins_filter_video, R.string.plugins_section_video, Icons.Default.PlayCircle),
    Manga(R.string.detail_tab_manga, R.string.plugins_section_manga, Icons.Default.MenuBook),
    Subtitles(R.string.plugins_filter_subtitles, R.string.plugins_section_subtitles, Icons.Default.Subtitles);

    fun includes(plugin: AnimeSourcePlugin) = when (this) {
        All -> true
        Video -> plugin.isVideoPlugin
        Manga -> plugin.isMangaPlugin
        Subtitles -> plugin.isSubtitlePlugin
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PluginsScreenContent(
    plugins: List<AnimeSourcePlugin>,
    configVersion: Int,
    hasPendingUpdateBadge: Boolean,
    isCheckingCatalog: Boolean,
    downloadingPluginId: String?,
    downloadProgress: Float,
    testingPluginId: String?,
    testResults: Map<String, Pair<Boolean, String>>,
    onBackClick: () -> Unit,
    onShowReleaseNotes: () -> Unit,
    onCheckUpdates: () -> Unit,
    onAddJsonClick: () -> Unit,
    onTogglePlugin: (AnimeSourcePlugin, Boolean) -> Unit,
    onDownloadPlugin: (AnimeSourcePlugin) -> Unit,
    onInstallPlugin: (AnimeSourcePlugin) -> Unit,
    onUninstallPlugin: (AnimeSourcePlugin) -> Unit,
    onUpdateDetailsClick: (AnimeSourcePlugin) -> Unit,
    onTestConnection: (AnimeSourcePlugin) -> Unit,
    onConfigureClick: () -> Unit,
    openManga: Boolean = false,
    onExtensions: (String, Boolean) -> Unit = { _, _ -> }
) {
    val updates = remember(plugins) { plugins.filter { it.hasUpdate } }
    val activeCount = remember(plugins) { plugins.count { it.isInstalled && it.isEnabled } }
    var filter by rememberSaveable(openManga) {
        mutableStateOf(if (openManga) PluginFilter.Manga else PluginFilter.All)
    }
    var query by rememberSaveable { mutableStateOf("") }
    val matching = remember(plugins, query) {
        plugins.mapNotNull { plugin -> plugin.searchRank(query)?.let { plugin to it } }
            .sortedBy { it.second }.map { it.first }
    }
    val groups = remember(matching, filter) {
        PluginFilter.entries.filter { it != PluginFilter.All && (filter == PluginFilter.All || filter == it) }
            .associateWith { type -> matching.filter(type::includes) }.filterValues { it.isNotEmpty() }
    }
    val runtimeSources by PluginManager.sources.collectAsStateWithLifecycle()
    val extensionMatches = remember(runtimeSources, query) {
        if (query.isBlank()) emptyList()
        else runtimeSources.filter { it.isExtension && it.searchRank(query) != null }
    }


    @Composable
    fun cardFor(plugin: AnimeSourcePlugin) {
        PluginCard(
            plugin = plugin,
            isDownloading = downloadingPluginId == plugin.id,
            anyDownloading = downloadingPluginId != null,
            downloadProgress = downloadProgress,
            isTesting = testingPluginId == plugin.id,
            testResult = testResults[plugin.id],
            onToggle = { onTogglePlugin(plugin, it) },
            onDownload = { onDownloadPlugin(plugin) },
            onInstall = { onInstallPlugin(plugin) },
            onUninstall = { onUninstallPlugin(plugin) },
            onUpdateDetails = { onUpdateDetailsClick(plugin) },
            onTestConnection = { onTestConnection(plugin) },
            onConfigure = onConfigureClick
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = if (LocalGlassTheme.current) Color.Transparent else MaterialTheme.colorScheme.background,
        topBar = {
            KanimeTopAppBar(
                navigationIcon = {
                    KanimeIconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = IconTint.GREEN.color
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.clickable(onClick = onShowReleaseNotes)
                    ) {
                        Text(
                            text = stringResource(R.string.plugins_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (hasPendingUpdateBadge) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                },
                actions = {
                    KanimeIconButton(onClick = onCheckUpdates, enabled = !isCheckingCatalog) {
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
                                tint = IconTint.TEAL.color
                            )
                        }
                    }
                    KanimeIconButton(onClick = onAddJsonClick) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.plugins_add_json),
                            tint = IconTint.GREEN.color
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .padding(horizontal = KanimeSpacing.lg),
                contentPadding = PaddingValues(
                    top = KanimeSpacing.md,
                    bottom = KanimeSpacing.xl
                ),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
            ) {
                item(key = "search", contentType = "search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = PillShape,
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = if (query.isEmpty()) null else {
                            {
                                KanimeIconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.action_clear))
                                }
                            }
                        },
                        placeholder = { Text(stringResource(R.string.ui_search_plugins), maxLines = 1) }
                    )
                }
                if (query.isBlank()) item(key = "overview", contentType = "overview") {
                    PluginsOverview(
                        activeCount = activeCount,
                        total = plugins.size,
                        configVersion = configVersion,
                        updates = updates,
                        onUpdateDetailsClick = onUpdateDetailsClick
                    )
                }
                item(key = "filters", contentType = "filters") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                        PluginFilter.entries.forEach { type ->
                            KanimeFilterChip(
                                label = stringResource(type.label),
                                selected = filter == type,
                                onClick = { filter = type },
                                leadingIcon = type.icon
                            )
                        }
                    }
                }
                if (groups.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        if (query.isBlank()) PluginsEmptyState(onAddJsonClick = onAddJsonClick)
                        else Text(
                            "No plugins match \"$query\"",
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                groups.forEach { (type, members) ->
                    item(key = "label_$type", contentType = "label") {
                        PluginSectionLabel(type, members)
                    }
                    items(members, key = { it.id }, contentType = { "plugin_card" }) { cardFor(it) }
                }
                if (query.isNotBlank()) item(key = "extension_matches", contentType = "extension_matches") {
                    KanimeTonalButton(
                        onClick = {
                            onExtensions(query, extensionMatches.firstOrNull()?.isMangaPlugin
                                ?: (filter == PluginFilter.Manga))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Search, null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (extensionMatches.isEmpty()) "Search \"$query\" in Extensions"
                            else "${extensionMatches.size} enabled in Extensions: " +
                                extensionMatches.take(3).joinToString { it.extensionName },
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginSectionLabel(type: PluginFilter, members: List<AnimeSourcePlugin>) {
    val context = LocalContext.current
    val ready = members.filter { it.isInstalled && it.isEnabled }
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(type.section), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.settings_plugins_active, ready.size),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (type == PluginFilter.Manga) {
            val runtime by PluginManager.sources.collectAsStateWithLifecycle()
            val sources = rememberMangaSources(runtime.filter { it.isMangaPlugin && it.isInstalled && it.isEnabled })
            MangaPreferences(sources.choices)
            if (sources.hasHost) {
                val count = sources.choices.count { it.id in keiLabels }
                KanimeTonalButton(modifier = Modifier.fillMaxWidth(), onClick = openExtensionManager()) {
                    Icon(Icons.Default.Extension, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_manage_extensions_kkeiyoushi))
                }
                Text(sources.error ?: when {
                    sources.loading -> "Checking installed extensions…"
                    count == 0 -> "Install a supported extension, then trust and enable it under Installed."
                    count == 1 -> "1 enabled extension"
                    else -> "$count enabled extensions"
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (type == PluginFilter.Subtitles && ready.any { it.id == "kopensubtitle" }) {
            var enabled by remember { mutableStateOf(PluginManager.isUseOpenSubtitleInPlayer(context)) }
            KanimeFilterChip(label = stringResource(R.string.player_use_kopensubtitle),
                selected = enabled, onClick = {
                    enabled = !enabled
                    PluginManager.setUseOpenSubtitleInPlayer(context, enabled)
                })
        }
    }
}

internal fun mangaLanguageName(code: String): String = mangaLanguages[code]
    ?: java.util.Locale.forLanguageTag(code).getDisplayName(java.util.Locale.ENGLISH)
        .ifBlank { code.uppercase() }

private val mangaLanguages = linkedMapOf(
    "en" to "English", "tl" to "Filipino", "ja" to "Japanese", "es" to "Spanish",
    "es-la" to "Spanish (Latin America)", "pt-br" to "Portuguese (Brazil)", "pt" to "Portuguese",
    "fr" to "French", "de" to "German", "it" to "Italian", "id" to "Indonesian",
    "ms" to "Malay", "vi" to "Vietnamese", "th" to "Thai", "ko" to "Korean",
    "zh" to "Chinese", "zh-hk" to "Chinese (Traditional)", "ru" to "Russian",
    "ar" to "Arabic", "tr" to "Turkish", "pl" to "Polish", "hi" to "Hindi"
)

@Composable
private fun MangaPreferences(ready: List<AnimeSourcePlugin>) {
    val context = LocalContext.current
    val store = remember(context) { MangaStore(context) }
    var preferred by remember { mutableStateOf(store.source) }
    var language by remember { mutableStateOf(store.language) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val current = ready.mangaSource(preferred)
    var backup by remember { mutableStateOf(store.englishBackup) }
    val backupChoices = ready.filter { it.id.isEnglishBackup() }
    KanimeTonalButton(onClick = { showSettings = true }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Tune, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(listOfNotNull(stringResource(R.string.manga_settings), current?.name,
            mangaLanguages[language] ?: language).joinToString(" · "))
    }
    if (current != null) ready.englishFallback(current.id, backup)?.let {
        Text("${it.name} fills missing English chapters from KMangaDex in Auto mode.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(stringResource(R.string.manga_settings)) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    if (ready.isNotEmpty()) {
                        item { Text(stringResource(R.string.manga_default), style = MaterialTheme.typography.titleSmall) }
                        items(ready) { source ->
                            KanimeFilterChip(label = source.name, selected = source.id == current?.id,
                                onClick = { store.source = source.id; preferred = source.id })
                        }
                    }
                    if (ready.any { it.id == MANGA_DEX }) {
                        item {
                            Text(stringResource(R.string.ui_mangadex_english_backup), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.ui_applies_in_auto_mode_pinned_sources_stay),
                                style = MaterialTheme.typography.bodySmall)
                            if (backup.isNotEmpty() && backupChoices.none { it.id == backup }) {
                                Text(stringResource(R.string.ui_backup_unavailable_enable_it_or_choose_a))
                            }
                            KanimeFilterChip(label = "Off", selected = backup.isEmpty(),
                                onClick = { store.englishBackup = ""; backup = "" })
                        }
                        items(backupChoices) { source ->
                            KanimeFilterChip(label = source.name, selected = backup == source.id,
                                onClick = { store.englishBackup = source.id; backup = source.id })
                        }
                    }
                    item { Text(stringResource(R.string.manga_language), style = MaterialTheme.typography.titleSmall) }
                    items(mangaLanguages.keys.toList()) { code ->
                        KanimeFilterChip(label = mangaLanguages.getValue(code), selected = code == language,
                            onClick = { store.language = code; language = code })
                    }
                }
            },
            confirmButton = {
                KanimeFilledButton(onClick = { showSettings = false }) { Text(stringResource(R.string.action_done)) }
            }
        )
    }
}

@Composable
private fun PluginsOverview(
    activeCount: Int,
    total: Int,
    configVersion: Int,
    updates: List<AnimeSourcePlugin>,
    onUpdateDetailsClick: (AnimeSourcePlugin) -> Unit
) {
    KanimeCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(KanimeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
            ) {
                Surface(
                    color = if (activeCount > 0) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = null,
                            tint = if (activeCount > 0) IconTint.TEAL.color else IconTint.INDIGO.color
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.plugins_overview_active, activeCount, total),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.plugins_catalog_label, configVersion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (updates.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = pluralStringResource(R.plurals.plugins_updates_count, updates.size, updates.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary
                )
                updates.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    R.string.plugins_version_upgrade,
                                    p.installedVersion ?: p.version,
                                    p.version
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        KanimeTonalButton(
                            onClick = { onUpdateDetailsClick(p) },
                            shape = PillShape
                        ) {
                            Text(stringResource(R.string.action_update))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginsEmptyState(onAddJsonClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
    ) {
        Icon(
            imageVector = Icons.Default.Extension,
            contentDescription = null,
            tint = IconTint.TEAL.color.copy(alpha = 0.6f),
            modifier = Modifier.size(40.dp)
        )
        Text(
            text = stringResource(R.string.plugins_empty),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        KanimeTextButton(onClick = onAddJsonClick) {
            Text(stringResource(R.string.plugins_add_json))
        }
    }
}

@Composable
private fun PluginMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = KanimeSpacing.md)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginCard(
    plugin: AnimeSourcePlugin,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    downloadProgress: Float,
    isTesting: Boolean,
    testResult: Pair<Boolean, String>?,
    onToggle: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onUpdateDetails: () -> Unit,
    onTestConnection: () -> Unit,
    onConfigure: () -> Unit
) {
    var expanded by rememberSaveable(plugin.id) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val isLive = plugin.isInstalled && plugin.isEnabled
    val reducedMotion = LocalReducedMotion.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reducedMotion) snap() else KanimeMotion.pressSpring(),
        label = "chevron"
    )

    val statusColor = when {
        plugin.hasUpdate -> MaterialTheme.colorScheme.tertiary
        isLive -> MaterialTheme.colorScheme.primary
        plugin.isApkDownloaded && !plugin.isInstalled -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline
    }
    val statusText = when {
        plugin.hasUpdate -> stringResource(R.string.plugins_update_available)
        isLive -> stringResource(R.string.plugins_active)
        plugin.isInstalled -> stringResource(R.string.plugins_disabled)
        plugin.isApkDownloaded -> stringResource(R.string.plugins_ready)
        else -> stringResource(R.string.plugins_not_installed)
    }
    val versionText = if (plugin.hasUpdate) {
        stringResource(R.string.plugins_version_upgrade, plugin.installedVersion ?: plugin.version, plugin.version)
    } else {
        "v${plugin.installedVersion ?: plugin.version}"
    }

    KanimeCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = if (reducedMotion) Modifier else Modifier.animateContentSize()) {
            // ── Header (tap to expand) ─────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = KanimeSpacing.lg, end = KanimeSpacing.sm, top = KanimeSpacing.md, bottom = KanimeSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
            ) {
                Surface(
                    color = if (isLive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                plugin.isMangaPlugin -> Icons.Default.MenuBook
                                plugin.isSubtitlePlugin -> Icons.Default.Subtitles
                                isLive -> Icons.Default.PlayCircle
                                else -> Icons.Default.Extension
                            },
                            contentDescription = null,
                            tint = when {
                                isLive -> IconTint.onPrimary
                                plugin.isSubtitlePlugin -> IconTint.VIOLET.color
                                else -> IconTint.TEAL.color
                            }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plugin.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = "$statusText · $versionText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (plugin.isInstalled) {
                    Switch(
                        checked = isLive,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggle(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedIconColor = IconTint.GREEN.color,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedIconColor = IconTint.CORAL.on(MaterialTheme.colorScheme.onSurfaceVariant)
                        ),
                        thumbContent = {
                            Icon(
                                imageVector = if (isLive) Icons.Default.Check else Icons.Default.Close,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize)
                            )
                        }
                    )
                }
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.plugins_collapse else R.string.plugins_expand),
                    tint = IconTint.INDIGO.color,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(chevronRotation)
                )
            }

            // ── Primary action (only when something needs doing) ───
            if (plugin.hasUpdate || !plugin.isInstalled) {
                Column(
                    modifier = Modifier.padding(start = KanimeSpacing.lg, end = KanimeSpacing.lg, bottom = KanimeSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                ) {
                    when {
                        plugin.hasUpdate && plugin.canDownload -> KanimeFilledButton(
                            onClick = onUpdateDetails,
                            shape = PillShape,
                            enabled = !anyDownloading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = IconTint.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_update))
                        }

                        plugin.isApkDownloaded -> KanimeFilledButton(
                            onClick = onInstall,
                            shape = PillShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.InstallMobile,
                                contentDescription = null,
                                tint = IconTint.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_install))
                        }

                        !plugin.canDownload -> Text(
                            text = stringResource(R.string.plugins_local_install, plugin.apkFileName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> KanimeFilledButton(
                            onClick = onDownload,
                            enabled = !anyDownloading,
                            shape = PillShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = IconTint.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(if (isDownloading) R.string.plugins_downloading else R.string.action_download))
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isDownloading) {
                Column(
                    modifier = Modifier.padding(start = KanimeSpacing.lg, end = KanimeSpacing.lg, bottom = KanimeSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PillShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Text(
                        text = "${(downloadProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // ── Details (expanded) ─────────────────────────────────
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = KanimeSpacing.lg, end = KanimeSpacing.lg, bottom = KanimeSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    if (plugin.description.isNotBlank()) {
                        Text(
                            text = plugin.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (plugin.author.isNotBlank()) {
                            PluginMetaRow(stringResource(R.string.plugins_label_author), plugin.author)
                        }
                        if (plugin.apkSize.isNotBlank()) {
                            PluginMetaRow(stringResource(R.string.plugins_label_size), plugin.apkSize)
                        }
                        if (plugin.isInstalled && !plugin.installedVersion.isNullOrBlank()) {
                            PluginMetaRow(stringResource(R.string.plugins_label_installed), "v${plugin.installedVersion}")
                        }
                    }

                    if (plugin.capabilities.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            plugin.capabilities.forEach { cap ->
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    shape = PillShape
                                ) {
                                    Text(
                                        text = cap,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = testResult != null) {
                        val ok = testResult?.first == true
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) IconTint.GREEN.color else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = testResult?.second.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)
                    ) {
                        if (plugin.isInstalled) {
                            KanimeTonalButton(
                                onClick = onTestConnection,
                                enabled = !isTesting,
                                shape = PillShape
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.NetworkCheck,
                                        contentDescription = null,
                                        tint = IconTint.TEAL.color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(if (isTesting) R.string.plugins_testing else R.string.plugins_test_connection))
                            }
                            if (plugin.isVideoPlugin) {
                                KanimeTonalButton(onClick = onConfigure, shape = PillShape) {
                                    Icon(
                                        Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = IconTint.INDIGO.color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.plugins_configure))
                                }
                            }
                        }
                        if (plugin.isInstalled || plugin.isApkDownloaded) {
                            KanimeTextButton(
                                onClick = onUninstall,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(if (plugin.isInstalled) R.string.action_uninstall else R.string.action_delete))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Plugins Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Plugins Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Preview(name = "Plugins Light Tablet", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.TABLET)
@Composable
private fun PluginsScreenPreview() {
    val samplePlugins = listOf(
        PluginManager.defaultKanikotoPlugin.copy(isInstalled = true, isEnabled = true)
    )
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PluginsScreenContent(
                plugins = samplePlugins,
                configVersion = 1,
                hasPendingUpdateBadge = true,
                isCheckingCatalog = false,
                downloadingPluginId = null,
                downloadProgress = 0f,
                testingPluginId = null,
                testResults = emptyMap(),
                onBackClick = {},
                onShowReleaseNotes = {},
                onCheckUpdates = {},
                onAddJsonClick = {},
                onTogglePlugin = { _, _ -> },
                onDownloadPlugin = {},
                onInstallPlugin = {},
                onUninstallPlugin = {},
                onUpdateDetailsClick = {},
                onTestConnection = {},
                onConfigureClick = {}
            )
        }
    }
}
