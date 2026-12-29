package com.kanime.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage

/** The signed-in viewer's avatar. Draws nothing for guests. */
@Composable
internal fun AniListProfileButton(modifier: Modifier = Modifier) {
    val vm = LocalLists.current ?: return
    val account by vm.account.collectAsStateWithLifecycle()
    if (account.viewer == 0) return
    val colors = MaterialTheme.colorScheme
    val attention = account.expired || account.queue.values.any { it.issue.isNotEmpty() }
    val label = "AniList account, ${account.name}" + if (attention) ", needs attention" else ""
    IconButton(
        onClick = { vm.open(ListPage.Settings) },
        modifier = modifier.size(48.dp).semantics { contentDescription = label }
    ) {
        Box(Modifier.size(40.dp)) {
            Surface(
                modifier = Modifier.align(Alignment.Center).size(36.dp),
                shape = CircleShape,
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                border = BorderStroke(2.dp, colors.primary)
            ) {
                // The initial stays visible while the picture loads, or if it can't.
                Box(contentAlignment = Alignment.Center) {
                    Text(account.name.take(1).uppercase(), style = MaterialTheme.typography.labelLarge)
                    if (account.avatar.isNotBlank()) AsyncImage(
                        account.avatar, null, Modifier.fillMaxSize().padding(2.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            if (attention) Surface(
                modifier = Modifier.align(Alignment.TopEnd).size(10.dp),
                shape = CircleShape,
                color = colors.error,
                border = BorderStroke(1.5.dp, colors.surface)
            ) {}
        }
    }
}
