package com.kanime.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.ui.theme.IconTint

@Composable
internal fun EpisodeActionsSheet(
    animeId: String,
    animeTitle: String,
    number: Int,
    title: String,
    progress: EpisodeProgress?,
    onSetCompleted: (Boolean) -> Unit,
    onOpenHistory: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onPlayback: (() -> Unit)?,
    playing: Boolean? = null,
    onDownload: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val snackbar = LocalKanimeSnackbar.current
    val spoilers = LocalEpisodeSpoilers.current
    val hidden = spoilers.hides(animeId, number)
    val label = stringResource(R.string.episode_number, number)
    val visibleTitle = title.takeUnless { hidden || it.isBlank() || it == label }
    val watched = progress?.isWatched == true

    KanimeBottomSheet(visible = true, onDismiss = onDismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KanimeBottomSheetHeader(
                title = label,
                subtitle = visibleTitle ?: animeTitle,
                onCloseClick = onDismiss,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            EpisodeAction(
                if (watched) R.string.episode_mark_unwatched else R.string.episode_mark_completed,
                if (watched) Icons.Rounded.VisibilityOff else Icons.Rounded.CheckCircle,
                if (watched) IconTint.AMBER else IconTint.GREEN
            ) {
                onDismiss()
                onSetCompleted(!watched)
                if (!watched) {
                    snackbar?.showMessage(
                        message = context.getString(R.string.episode_completed_in_history, number),
                        actionLabel = onOpenHistory?.let { context.getString(R.string.action_view_history) },
                        onAction = onOpenHistory
                    )
                }
            }
            if (onPlayback != null) {
                val action = when {
                    playing == true -> R.string.action_pause
                    playing == false || progress?.isInProgress == true -> R.string.action_resume
                    else -> R.string.action_play
                }
                EpisodeAction(action, if (playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, IconTint.CORAL) {
                    onDismiss()
                    onPlayback()
                }
            }
            if (progress?.isInProgress == true) {
                EpisodeAction(R.string.episode_clear_progress, Icons.Rounded.RestartAlt, IconTint.AMBER) {
                    onDismiss()
                    onSetCompleted(false)
                }
            }
            if (onDownload != null) {
                EpisodeAction(R.string.action_download, Icons.Rounded.Download, IconTint.TEAL) {
                    onDismiss()
                    onDownload()
                }
            }
            if (hidden) {
                EpisodeAction(R.string.episode_reveal, Icons.Rounded.Visibility, IconTint.VIOLET) {
                    onDismiss()
                    spoilers.reveal(animeId, number)
                }
            }
            EpisodeAction(R.string.episode_copy_info, Icons.Rounded.ContentCopy, IconTint.BLUE) {
                val info = listOfNotNull(animeTitle, label, visibleTitle).joinToString(" · ")
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, info))
                if (Build.VERSION.SDK_INT < 33) {
                    Toast.makeText(context, R.string.episode_info_copied, Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            }
        }
    }
}

@Composable
private fun EpisodeAction(label: Int, icon: ImageVector, tint: IconTint, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint.color)
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
        }
    }
}
