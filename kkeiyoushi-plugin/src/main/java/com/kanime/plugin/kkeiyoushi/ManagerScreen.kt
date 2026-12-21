package com.kanime.plugin.kkeiyoushi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal enum class ExtensionTab(val label: String, val icon: ImageVector) {
    INSTALLED("Installed", Icons.Rounded.CheckCircle),
    BROWSE("Browse", Icons.Rounded.Explore),
    UPDATES("Updates", Icons.Rounded.SystemUpdateAlt)
}

internal enum class ExtensionAction { INSTALL, ENABLE, DISABLE, CHECK, REMOVE }

@Composable
internal fun ManagerScreen(
    installed: Map<Pilot, Installation>, releases: List<Release>, tab: ExtensionTab,
    query: String, showMixed: Boolean, suggestPill: Boolean, busy: Boolean, message: String?,
    onTab: (ExtensionTab) -> Unit, onQuery: (String) -> Unit, onMixed: (Boolean) -> Unit,
    onRefresh: () -> Unit, onBack: () -> Unit, clearMessage: () -> Unit,
    onAction: (Pilot, ExtensionAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val style = LocalManagerStyle.current
    val available = remember(releases) { releases.associateBy { it.pilot } }
    val updates = installed.keys.filter { (available[it]?.code ?: 0) > installed.getValue(it).code }
    val visible = Pilot.entries.filter {
        when (tab) {
            ExtensionTab.INSTALLED -> it in installed
            ExtensionTab.UPDATES -> it in updates
            ExtensionTab.BROWSE -> !it.mixed || showMixed || it in installed
        } && it.title.contains(query.trim(), ignoreCase = true)
    }.sortedByDescending { suggestPill && it == Pilot.PILL }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        if (message != null) {
            snack.showSnackbar(message, withDismissAction = true, duration = SnackbarDuration.Long)
            clearMessage()
        }
    }

    val background = if (style.glass) Modifier.background(Brush.linearGradient(
        listOf(colors.primaryContainer, colors.background, colors.secondaryContainer)
    )) else Modifier.background(colors.background)
    Scaffold(
        modifier = Modifier.fillMaxSize().then(background).imePadding(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Row(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                .padding(horizontal = 4.dp).fillMaxWidth().heightIn(min = 64.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to KAnime", tint = style.back)
                }
                Text("KKeiyoushi", Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onRefresh, enabled = !busy) {
                    Icon(Icons.Rounded.Refresh, "Refresh extension catalog")
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ManagerCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Tile(Icons.Rounded.Extension)
                            Column(Modifier.weight(1f)) {
                                val count = installed.values.count { it.enabled }
                                Text(when (count) {
                                    0 -> "No active extensions"
                                    1 -> "1 active extension"
                                    else -> "$count active extensions"
                                }, style = MaterialTheme.typography.titleMedium)
                                Text("English · ${installed.size} installed · ${updates.size} updates",
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                        Text("Choose a source here, then search for manga in KAnime’s Manga tab.",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExtensionTab.entries.forEach { option ->
                            val label = if (option == ExtensionTab.UPDATES && updates.isNotEmpty())
                                "Updates (${updates.size})" else option.label
                            FilterChip(selected = tab == option, onClick = { onTab(option) }, shape = CircleShape,
                                leadingIcon = { Icon(option.icon, null, Modifier.size(18.dp)) },
                                label = { Text(label) })
                        }
                    }
                }
                item {
                    OutlinedTextField(value = query, onValueChange = { onQuery(it.take(80)) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        placeholder = { Text("Filter extensions by name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                                Icon(Icons.Rounded.Close, "Clear extension filter")
                            }
                        })
                }
                if (tab == ExtensionTab.BROWSE) item {
                    Row(Modifier.fillMaxWidth().toggleable(showMixed, role = Role.Switch, onValueChange = onMixed)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Show mixed-content sources", style = MaterialTheme.typography.titleSmall)
                            Text(if (suggestPill && Pilot.PILL !in installed && !showMixed)
                                "Turn this on to find MangaPill. It includes mature titles."
                                else "Includes extensions with both general and mature titles.",
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Switch(checked = showMixed, onCheckedChange = null)
                    }
                }
                if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (visible.isEmpty() && !busy) item {
                    ManagerCard {
                        Text(when {
                            query.isNotBlank() -> "No matching extensions"
                            tab == ExtensionTab.INSTALLED -> "No extensions installed"
                            releases.isEmpty() -> "Couldn’t load the catalog"
                            else -> "No updates available"
                        }, style = MaterialTheme.typography.titleMedium)
                        when {
                            query.isNotBlank() -> {
                                Text(if (!showMixed && tab == ExtensionTab.BROWSE && Pilot.PILL.title.contains(query.trim(), true))
                                    "MangaPill is a mixed-content extension. Enable the option above to see it."
                                    else "This filter searches extension names. To find a series, use Change Manga in KAnime.")
                                TextButton(onClick = { onQuery("") }) { Text("Clear filter") }
                            }
                            tab == ExtensionTab.INSTALLED -> FilledTonalButton(onClick = { onTab(ExtensionTab.BROWSE) }) {
                                Text("Browse extensions")
                            }
                            else -> TextButton(onClick = onRefresh) { Text("Check again") }
                        }
                    }
                }
                items(visible, key = { it.pkg }) { pilot ->
                    ExtensionCard(pilot, installed[pilot], available[pilot], busy) { onAction(pilot, it) }
                }
                item {
                    Text("Only compatible releases are listed. Updates require your approval before the extension can run again.",
                        modifier = Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ManagerCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val glass = LocalManagerStyle.current.glass
    Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceContainerLow.copy(alpha = if (glass) 0.72f else 1f),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = if (glass) 0.8f else 0.55f))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Tile(icon: ImageVector) {
    Surface(Modifier.size(44.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = LocalManagerStyle.current.accent) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionCard(
    pilot: Pilot, current: Installation?, release: Release?, busy: Boolean,
    action: (ExtensionAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val status = when {
        current == null -> "Not installed"
        current.problem != null -> "Unavailable"
        current.enabled -> "Enabled"
        else -> "Disabled"
    }
    ManagerCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(if (pilot == Pilot.TCB) Icons.Rounded.MenuBook else Icons.Rounded.AutoStories)
            Column(Modifier.weight(1f)) {
                Text(pilot.title, style = MaterialTheme.typography.titleMedium)
                Text(listOfNotNull("English", (current?.version ?: release?.version)?.let { "v$it" },
                    "Mixed content".takeIf { pilot.mixed }).joinToString(" · "),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            if (current != null && current.problem == null) {
                Switch(checked = current.enabled, enabled = !busy, onCheckedChange = {
                    action(if (it) ExtensionAction.ENABLE else ExtensionAction.DISABLE)
                }, modifier = Modifier.semantics { contentDescription = "Enable ${pilot.title}" })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(if (current?.enabled == true) Icons.Rounded.CheckCircle else Icons.Rounded.Info, null,
                Modifier.size(18.dp), tint = if (current?.enabled == true) LocalManagerStyle.current.accent else colors.onSurfaceVariant)
            Text(current?.problem ?: status, style = MaterialTheme.typography.labelMedium,
                color = if (current?.problem != null) colors.error else colors.onSurfaceVariant)
        }
        Text(when (pilot) {
            Pilot.TCB -> "Selected series translated by TCB Scans."
            Pilot.PILL -> "A broader manga catalog with English and Japanese title search."
        }, style = MaterialTheme.typography.bodyMedium)
        if (current == null && release == null && !busy) {
            Text("No compatible release found. Refresh the catalog.", color = colors.error)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (release != null && (current == null || release.code > current.code)) {
                Button(onClick = { action(ExtensionAction.INSTALL) }, enabled = !busy) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (current == null) "Install" else "Update to ${release.version}")
                }
            }
            if (current != null) {
                if (current.problem == null) FilledTonalButton(enabled = !busy, onClick = {
                    action(if (current.enabled) ExtensionAction.CHECK else ExtensionAction.ENABLE)
                }) { Text(if (current.enabled) "Check source" else "Trust and enable") }
                TextButton(enabled = !busy, onClick = { action(ExtensionAction.REMOVE) }) {
                    Text("Uninstall", color = colors.error)
                }
            }
        }
    }
}
