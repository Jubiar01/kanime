package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kanime.app.data.extension.Medium
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeTonalButton

internal data class RepositoryTemplate(val name: String, val medium: Medium, val url: String)

internal val repositoryTemplates = listOf(
    RepositoryTemplate("Yuzono", Medium.ANIME,
        "https://raw.githubusercontent.com/yuzono/anime-repo/repo/index.min.json"),
    RepositoryTemplate("Salman Bappi", Medium.ANIME,
        "https://raw.githubusercontent.com/salmanbappi/extensions-repo/main/index.min.json"),
    RepositoryTemplate("Keiyoushi", Medium.MANGA,
        "https://github.com/keiyoushi/extensions/raw/repo/index.pb")
)

@Composable
internal fun SuggestedRepositories(
    templates: List<RepositoryTemplate>,
    busy: Boolean,
    pendingUrl: String?,
    action: String,
    onPick: (RepositoryTemplate) -> Unit
) {
    if (templates.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.ui_suggested_repositories), style = typography.titleSmall, color = colors.primary)
        templates.forEach { template ->
            KanimeCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(template.name, style = typography.titleMedium)
                            Text(template.url.removePrefix("https://"), style = typography.bodySmall,
                                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        KanimeTonalButton(onClick = { onPick(template) }, enabled = !busy,
                            modifier = Modifier.semantics { contentDescription = "$action ${template.name}" }) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(action)
                        }
                    }
                    if (pendingUrl == template.url) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
}
