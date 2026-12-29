package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.kanime.app.data.extension.ExtensionStore
import com.kanime.app.data.extension.ExtensionSettingsActivity
import com.kanime.app.data.extension.Medium
import com.kanime.app.data.extension.Repository
import com.kanime.app.data.extension.Row as ExtensionRow
import com.kanime.app.data.plugin.PluginManager
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.components.KanimeTonalButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeOutlinedButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeFilterChip
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeTopAppBar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class CatalogFilter(val label: String) {
    ALL("All"), INSTALLED("Installed"), UPDATES("Updates")
}

private fun Repository.displayName(): String {
    val uri = Uri.parse(url)
    val parts = uri.pathSegments
    return if (uri.host in setOf("github.com", "raw.githubusercontent.com") && parts.size >= 2)
        parts.take(2).joinToString("/") else uri.host ?: url
}

internal fun languageLabel(code: String): String = when (code.lowercase()) {
    "all", "multi" -> "Multiple languages"
    "other", "" -> "Other"
    else -> Locale.forLanguageTag(code.replace('_', '-')).getDisplayName(Locale.ENGLISH)
        .ifBlank { code.uppercase() }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ExtensionsScreen(openManga: Boolean, initialQuery: String = "", back: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { ExtensionStore(context) }
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    var medium by rememberSaveable { mutableStateOf(if (openManga) Medium.MANGA else Medium.ANIME) }
    var filter by rememberSaveable { mutableStateOf(CatalogFilter.ALL) }
    val listState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var address by rememberSaveable(medium) { mutableStateOf("") }
    var language by rememberSaveable(medium) { mutableStateOf("") }
    var choosingLanguage by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Repository?>(null) }
    var trusting by remember { mutableStateOf<ExtensionRow?>(null) }
    var dialogError by remember(adding, trusting) { mutableStateOf<String?>(null) }
    var repos by remember { mutableStateOf(emptyList<Repository>()) }
    var rows by remember { mutableStateOf(emptyList<ExtensionRow>()) }
    var busy by remember { mutableStateOf(false) }
    var pendingPackage by remember { mutableStateOf<String?>(null) }
    val visibleRepos = remember(repos, medium) { repos.filter { it.medium == medium } }
    val catalog = remember(rows, medium) { rows.filter { it.repo.medium == medium } }
    val languages = remember(catalog) {
        catalog.map { it.release.language }.distinct().associateWith(::languageLabel)
    }
    val counts = remember(catalog) {
        mapOf(CatalogFilter.ALL to catalog.size, CatalogFilter.INSTALLED to catalog.count { it.isInstalled },
            CatalogFilter.UPDATES to catalog.count { it.hasUpdate })
    }
    fun rank(row: ExtensionRow) = searchRank(query, row.release.name, row.release.pkg,
        row.release.language, languageLabel(row.release.language))
    val suggestions = remember(visibleRepos, medium) {
        repositoryTemplates.filter { template ->
            template.medium == medium && visibleRepos.none { it.url == template.url }
        }
    }
    val visibleRows = remember(catalog, query, filter, language) {
        catalog.filter { language.isEmpty() || it.release.language == language }.filter { row ->
            when (filter) {
                CatalogFilter.ALL -> true
                CatalogFilter.INSTALLED -> row.isInstalled
                CatalogFilter.UPDATES -> row.hasUpdate
            }
        }.mapNotNull { row -> rank(row)?.let { row to it } }.sortedBy { it.second }.map { it.first }
    }
    val otherMatches = remember(rows, medium, query) {
        if (query.isBlank()) emptyList()
        else rows.filter { it.repo.medium != medium && rank(it) != null }
    }

    fun message(text: String) {
        scope.launch {
            messages.currentSnackbarData?.dismiss()
            messages.showSnackbar(text)
        }
    }

    fun runAction(leavesApp: Boolean = false, pkg: String? = null, fromDialog: Boolean = false,
                  action: suspend () -> Unit = {}) {
        if (busy) return
        if (fromDialog) dialogError = null
        busy = true
        pendingPackage = pkg
        scope.launch {
            try {
                action()
                if (leavesApp) return@launch // ON_RESUME refreshes after Android has finished.
                val snapshot = withContext(Dispatchers.IO) {
                    val list = store.repositories()
                    val next = store.rows(list).sortedWith(compareByDescending<ExtensionRow> { it.hasUpdate }
                        .thenByDescending { it.enabled }.thenByDescending { it.isInstalled })
                    PluginManager.refreshExtensions(context)
                    list to next
                }
                repos = snapshot.first
                rows = snapshot.second
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("KAnimeExtensions", "Manager error: ${e.javaClass.simpleName}")
                val reason = e.message?.take(180) ?: "Could not complete the extension request."
                if (fromDialog && (adding || trusting != null)) dialogError = reason else message(reason)
            } finally {
                busy = false
                pendingPackage = null
            }
        }
    }

    fun addRepository(input: String, fromDialog: Boolean) {
        runAction(pkg = if (fromDialog) null else input, fromDialog = fromDialog) {
            withContext(Dispatchers.IO) { store.sync(medium, input) }
            adding = false
            address = ""
            query = ""
            language = ""
            filter = CatalogFilter.ALL
            tab = 0
            listState.scrollToItem(0)
            message("Repository added")
        }
    }

    fun refreshAll() {
        runAction {
            val failed = withContext(Dispatchers.IO) {
                visibleRepos.count { runCatching { store.sync(it.medium, it.url, it) }.isFailure }
            }
            message(if (failed == 0) "All repositories refreshed" else "Could not refresh $failed of ${visibleRepos.size}")
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { runAction() }

    Scaffold(
        topBar = {
            KanimeTopAppBar(title = { Text(stringResource(R.string.ui_extensions)) }, navigationIcon = {
                KanimeIconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            }, actions = {
                KanimeIconButton(onClick = { adding = true }, enabled = !busy) {
                    Icon(Icons.Default.Add, "Add repository")
                }
            })
        },
        snackbarHost = { SnackbarHost(messages) },
        containerColor = if (LocalGlassTheme.current) Color.Transparent else MaterialTheme.colorScheme.background
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Medium.entries.forEachIndexed { i, type ->
                            SegmentedButton(
                                selected = medium == type, enabled = !busy,
                                shape = SegmentedButtonDefaults.itemShape(i, Medium.entries.size),
                                onClick = { medium = type; query = ""; filter = CatalogFilter.ALL },
                                label = { Text(type.label) }
                            )
                        }
                    }
                    if (visibleRepos.isNotEmpty()) PrimaryTabRow(selectedTabIndex = tab,
                        containerColor = Color.Transparent) {
                        listOf("Extensions", "Repositories (${visibleRepos.size})").forEachIndexed { index, title ->
                            Tab(selected = tab == index, onClick = { tab = index }, text = { Text(title) })
                        }
                    }
                    if (busy && pendingPackage == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (visibleRepos.isEmpty()) {
                    item {
                        KanimeCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Default.Storage, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Add a ${medium.label.lowercase()} repository", style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.ui_pick_a_suggested_repository_below_or_pas),
                                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                KanimeFilledButton(onClick = { adding = true }, enabled = !busy) { Text(stringResource(R.string.ui_add_by_url)) }
                            }
                        }
                    }
                    item(key = "suggestions") {
                        SuggestedRepositories(suggestions, busy, pendingPackage, "Add") { addRepository(it.url, false) }
                    }
                } else if (tab == 1) {
                    if (visibleRepos.size > 1) item(key = "refresh_all") {
                        KanimeTonalButton(onClick = { refreshAll() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.ui_refresh_all))
                        }
                    }
                    items(visibleRepos, key = { it.key }) { repo ->
                        RepositoryCard(repo, catalog.filter { it.repo.key == repo.key }, busy,
                            onRefresh = {
                                runAction {
                                    withContext(Dispatchers.IO) { store.sync(repo.medium, repo.url, repo) }
                                    message("Repository refreshed")
                                }
                            },
                            onRemove = { removing = repo })
                    }
                    item {
                        KanimeOutlinedButton(onClick = { adding = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.extension_add_repository))
                        }
                    }
                    item(key = "suggestions") {
                        SuggestedRepositories(suggestions, busy, pendingPackage, "Add") { addRepository(it.url, false) }
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                                modifier = Modifier.fillMaxWidth(), shape = CircleShape,
                                leadingIcon = { Icon(Icons.Default.Search, null) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) KanimeIconButton(onClick = { query = "" }) {
                                        Icon(Icons.Default.Close, "Clear search")
                                    }
                                },
                                placeholder = { Text(stringResource(R.string.ui_search_extensions_or_language), maxLines = 1, overflow = TextOverflow.Ellipsis) })
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CatalogFilter.entries.forEach { choice ->
                                    KanimeFilterChip(label = "${choice.label}  ${counts.getValue(choice)}",
                                        selected = filter == choice, onClick = { filter = choice })
                                }
                                if (languages.size > 1) Box {
                                    KanimeFilterChip(
                                        label = if (language.isEmpty()) "All languages" else languageLabel(language),
                                        selected = language.isNotEmpty(), onClick = { choosingLanguage = true })
                                    DropdownMenu(expanded = choosingLanguage,
                                        onDismissRequest = { choosingLanguage = false }) {
                                        DropdownMenuItem(text = { Text(stringResource(R.string.ui_all_languages)) },
                                            onClick = { language = ""; choosingLanguage = false })
                                        languages.entries.sortedBy { it.value }.forEach { (code, label) ->
                                            DropdownMenuItem(text = { Text(label) },
                                                onClick = { language = code; choosingLanguage = false })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (otherMatches.isNotEmpty()) item(key = "other_medium") {
                        val other = otherMatches.first().repo.medium
                        KanimeTonalButton(onClick = { medium = other; filter = CatalogFilter.ALL },
                            enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text("${otherMatches.size} matching in ${other.label}")
                        }
                    }
                    if (visibleRows.isEmpty() && !busy) item {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(when {
                                query.isNotBlank() -> "No matching extensions. Try another name or language."
                                filter == CatalogFilter.UPDATES -> "No updates available."
                                filter == CatalogFilter.INSTALLED -> "No installed extensions in these repositories."
                                else -> "No extensions found."
                            }, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (query.isNotEmpty() || language.isNotEmpty() || filter != CatalogFilter.ALL) {
                                KanimeTextButton(onClick = { query = ""; language = ""; filter = CatalogFilter.ALL }) {
                                    Text(stringResource(R.string.ui_clear_filters))
                                }
                            }
                        }
                    }
                    listOf(
                        "Updates available" to visibleRows.filter { it.hasUpdate },
                        "Installed" to visibleRows.filter { it.isInstalled && !it.hasUpdate },
                        "Available" to visibleRows.filter { !it.isInstalled }
                    ).forEach { (title, group) ->
                        if (group.isNotEmpty()) {
                            item(key = "header:$title") {
                                Text("$title (${group.size})", Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            items(group, key = { it.repo.key + "|" + it.release.pkg }) { row ->
                                ExtensionCard(row, languages.getValue(row.release.language), busy,
                                    pendingPackage == row.release.pkg, visibleRepos.size > 1,
                                    onInstall = {
                                        runAction(leavesApp = true, pkg = row.release.pkg) {
                                            if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                                                context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                    Uri.parse("package:${context.packageName}")))
                                                message("Allow installation, then tap Install or Update again.")
                                            } else {
                                                val intent = withContext(Dispatchers.IO) { store.installer(row) }
                                                context.startActivity(intent)
                                            }
                                        }
                                    },
                                    onToggle = {
                                        if (row.enabled) runAction(pkg = row.release.pkg) { withContext(Dispatchers.IO) { store.disable(row.release.pkg) } }
                                        else trusting = row
                                    },
                                    onSettings = {
                                        runAction(leavesApp = true) {
                                            context.startActivity(ExtensionSettingsActivity.intent(context, row))
                                        }
                                    },
                                    onUninstall = {
                                        runAction(leavesApp = true) {
                                            context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${row.release.pkg}")))
                                        }
                                    })
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) AddRepositoryDialog(
        medium = medium, address = address, busy = busy, error = dialogError,
        onAddressChange = { address = it; dialogError = null },
        onDismiss = { adding = false },
        suggestions = suggestions,
        onSubmit = { addRepository(it, true) }
    )
    removing?.let { repo ->
        AlertDialog(onDismissRequest = { removing = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, title = { Text(stringResource(R.string.ui_remove_repository)) },
            text = { Text("${repo.url}\n\nThis disables its sources. Android keeps the installed APKs.") },
            confirmButton = { KanimeTextButton(onClick = {
                removing = null
                runAction { withContext(Dispatchers.IO) { store.remove(repo) } }
            }) { Text(stringResource(R.string.explore_remove_recent)) } },
            dismissButton = { KanimeTextButton(onClick = { removing = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
    trusting?.let { row ->
        TrustExtensionDialog(
            row = row, busy = busy, error = dialogError,
            onDismiss = { trusting = null },
            onConfirm = {
                runAction(pkg = row.release.pkg, fromDialog = true) {
                    withContext(Dispatchers.IO) { store.enable(row) }
                    trusting = null
                    message("Enabled. Choose this source in ${if (medium == Medium.ANIME) "episode sources" else "manga settings"}.")
                }
            }
        )
    }
}

@Composable
internal fun ExtensionIcon(row: ExtensionRow) {
    val context = LocalContext.current
    val release = row.release
    val request = remember(context, release) {
        // Legacy indexes publish icons alongside the apk directory.
        val icon = release.icon ?: release.apk.takeIf {
            it.startsWith("https://raw.githubusercontent.com/") && it.substringBeforeLast('/').endsWith("/apk")
        }?.let { it.substringBeforeLast("/apk/") + "/icon/" + release.pkg + ".png" }
        icon?.let { ImageRequest.Builder(context).data(it).size(128, 128).build() }
    }
    var failed by remember(request) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center) {
        if (request != null && !failed) {
            AsyncImage(model = request, contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit,
                onError = { failed = true })
        } else {
            Text(release.name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = colors.primary)
        }
    }
}

@Composable
private fun ExtensionBadge(label: String, icon: ImageVector, warning: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (warning) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (warning) colors.onErrorContainer else colors.onSecondaryContainer
    ) {
        Row(Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionCard(
    row: ExtensionRow, language: String, busy: Boolean, pending: Boolean, showRepo: Boolean,
    onInstall: () -> Unit, onToggle: () -> Unit, onSettings: () -> Unit, onUninstall: () -> Unit
) {
    val release = row.release
    val installed = row.installed
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    var expanded by rememberSaveable { mutableStateOf(false) }
    val version = if (row.hasUpdate) "v${installed?.version} → v${release.version}"
        else "v${installed?.version ?: release.version}"
    val state = if (expanded) "Expanded" else "Collapsed"
    KanimeCard(Modifier.fillMaxWidth().semantics { stateDescription = state }, onClick = { expanded = !expanded }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtensionIcon(row)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(release.name, style = typography.titleMedium,
                        maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
                    Text("$language, $version", style = typography.bodySmall, color = colors.onSurfaceVariant)
                    if (showRepo) Text(remember(row.repo.url) { row.repo.displayName() },
                        style = typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (release.warning) ExtensionBadge("Mature", Icons.Default.WarningAmber, warning = true)
                }
                when {
                    row.problem != null -> KanimeTextButton(enabled = !busy, onClick = onUninstall) {
                        Text(stringResource(R.string.action_uninstall), color = colors.error)
                    }
                    installed == null -> KanimeTonalButton(enabled = !busy, onClick = onInstall) { Text(stringResource(R.string.action_install)) }
                    row.hasUpdate -> KanimeFilledButton(enabled = !busy, onClick = onInstall) { Text(stringResource(R.string.plugins_update_now)) }
                    else -> {
                        if (row.configurable) KanimeIconButton(enabled = !busy, onClick = onSettings) {
                            Icon(Icons.Default.Settings, "Settings for ${release.name}")
                        }
                        Switch(checked = row.enabled, enabled = !busy, onCheckedChange = { onToggle() },
                            modifier = Modifier.semantics { contentDescription = "Enable ${release.name}" })
                    }
                }
            }
            if (row.problem != null) Text(row.problem, style = typography.bodyMedium, color = colors.error)
            if (pending) LinearProgressIndicator(Modifier.fillMaxWidth())
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider()
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExtensionDetail("Package", release.pkg)
                            ExtensionDetail("Repository", row.repo.url)
                            if (installed != null) ExtensionDetail("Installed signer · SHA-256", installed.signer)
                        }
                    }
                    if (installed != null && row.problem == null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (row.configurable && row.hasUpdate) {
                                KanimeTextButton(enabled = !busy, onClick = onSettings) { Text(stringResource(R.string.settings_title)) }
                            }
                            if (row.hasUpdate) {
                                KanimeTextButton(enabled = !busy, onClick = onToggle) {
                                    Text(if (row.enabled) "Disable" else "Enable")
                                }
                            }
                            KanimeTextButton(enabled = !busy, onClick = onUninstall,
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) { Text(stringResource(R.string.action_uninstall)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionDetail(label: String, value: String) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RepositoryCard(
    repo: Repository, rows: List<ExtensionRow>, busy: Boolean, onRefresh: () -> Unit, onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val name = remember(repo.url) { repo.displayName() }
    val installed = rows.count { it.isInstalled }
    val updates = rows.count { it.hasUpdate }
    KanimeCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(colors.primaryContainer),
                    contentAlignment = Alignment.Center) {
                    Text(name.take(1).uppercase(), style = typography.titleLarge, color = colors.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(name, style = typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(repo.url, style = typography.bodySmall, color = colors.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("${repo.releases.size} extensions, $installed installed" +
                if (updates > 0) ", $updates to update" else "", style = typography.bodyMedium)
            Text(if (repo.signer.isEmpty()) "No signing key declared"
                else "Signing key ${repo.signer.take(8)}…${repo.signer.takeLast(8)}",
                style = typography.bodySmall, color = colors.onSurfaceVariant)
            HorizontalDivider(color = colors.outlineVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                KanimeTextButton(enabled = !busy, onClick = onRefresh,
                    modifier = Modifier.semantics { contentDescription = "Refresh ${repo.url}" }) { Text(stringResource(R.string.action_refresh)) }
                KanimeTextButton(enabled = !busy, onClick = onRemove,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                    modifier = Modifier.semantics { contentDescription = "Remove ${repo.url}" }) { Text(stringResource(R.string.explore_remove_recent)) }
            }
        }
    }
}
