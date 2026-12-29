package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanime.app.data.extension.EXT_PREFIX
import com.kanime.app.data.plugin.AnimeSourcePlugin
import java.text.Normalizer

@Composable
internal fun SourceIcon(packageName: String, modifier: Modifier = Modifier, fallback: @Composable () -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(packageName).toBitmap(144, 144).asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val bitmap = icon
        if (bitmap == null) fallback()
        else Image(bitmap, null, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)))
    }
}

internal val LocalOpenExtensions = staticCompositionLocalOf<((Boolean) -> Unit)?> { null }

internal val AnimeSourcePlugin.isExtension: Boolean get() = id.startsWith(EXT_PREFIX)

internal val AnimeSourcePlugin.extensionName: String get() = name.substringBeforeLast(" · ")

internal val AnimeSourcePlugin.extensionLanguage: String get() = name.substringAfterLast(" · ", "")

internal val AnimeSourcePlugin.repositoryHost: String
    get() = runCatching { java.net.URI(description).path.trim('/').split('/').take(2).joinToString("/") }
        .getOrNull().orEmpty().ifBlank { "Repository" }

private val accents = Regex("\\p{Mn}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")

private fun searchable(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(accents, "").lowercase().replace(separators, " ").trim()

private fun oneEditApart(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    var start = 0
    while (start < a.length && start < b.length && a[start] == b[start]) start++
    var end = 0
    while (end < a.length - start && end < b.length - start && a[a.lastIndex - end] == b[b.lastIndex - end]) end++
    return maxOf(a.length, b.length) - start - end <= 1
}

internal fun searchRank(query: String, name: String, vararg details: String): Int? {
    val term = searchable(query)
    if (term.isEmpty()) return 0
    val title = searchable(name)
    val compactTitle = title.replace(" ", "")
    val compactTerm = term.replace(" ", "")
    if (compactTitle.startsWith(compactTerm)) return 0
    if (compactTitle.contains(compactTerm)) return 1
    val text = searchable(details.joinToString(" "))
    val words = title.split(' ')
    val matched = term.split(' ').all { token ->
        title.contains(token) || text.contains(token) ||
            (token.length >= 5 && words.any { oneEditApart(it, token) })
    }
    return if (matched) 2 else null
}

internal fun AnimeSourcePlugin.searchRank(query: String): Int? = searchRank(
    query, name, description, author, id.removePrefix(EXT_PREFIX),
    if (isMangaPlugin) "manga" else if (isSubtitlePlugin) "subtitle subtitles" else "anime video",
    if (isExtension) "extension ${languageLabel(extensionLanguage)}" else "plugin"
)

@Composable
internal fun SourceGroupHeader(extension: Boolean, count: Int, onManage: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val tint = if (extension) colors.tertiary else colors.primary
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(if (extension) Icons.Rounded.Hub else Icons.Rounded.Extension, null, Modifier.size(18.dp), tint = tint)
        Column(Modifier.weight(1f)) {
            Text(
                "${if (extension) "Extensions" else "Plugins"} · $count",
                style = MaterialTheme.typography.titleSmall, color = tint, fontWeight = FontWeight.Bold
            )
            Text(
                if (extension) "From repositories you added" else "Built for KAnime",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
            )
        }
        if (onManage != null) TextButton(onClick = onManage) { Text(stringResource(R.string.ui_manage)) }
    }
}

@Composable
internal fun ExtensionOptionRow(
    plugin: AnimeSourcePlugin, selected: Boolean, status: String?, onSelect: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val ink = if (selected) colors.onTertiaryContainer else colors.onSurface
    Surface(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        shape = shape,
        color = if (selected) colors.tertiaryContainer else colors.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.tertiary else colors.outlineVariant)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SourceIcon(plugin.packageName, Modifier.size(44.dp)) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(colors.tertiary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        plugin.extensionName.take(1).uppercase(), color = colors.onTertiary,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    plugin.extensionName, color = ink, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = colors.surfaceContainerHighest) {
                        Text(
                            plugin.extensionLanguage.uppercase(), Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            color = colors.tertiary, style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        listOfNotNull(status, "v${plugin.version}", plugin.repositoryHost).joinToString(" · "),
                        color = if (selected) colors.onTertiaryContainer else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            RadioButton(selected = selected, onClick = null)
        }
    }
}
