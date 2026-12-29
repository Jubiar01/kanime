package com.kanime.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.EpisodeProgress
import com.kanime.app.data.download.SMART_DOWNLOAD_NEXT_COUNT_PRESETS
import com.kanime.app.data.download.SmartDownloadPreferences
import com.kanime.app.data.download.SmartDownloadRequest
import com.kanime.app.data.download.canQueueWithinStorageCap
import com.kanime.app.data.download.formatDownloadBytes
import com.kanime.app.data.download.selectNextEpisodesToDownload
import com.kanime.app.data.model.Episode
import com.kanime.app.ui.theme.IconTint

private sealed interface SmartCountChoice {
    data class Next(val count: Int) : SmartCountChoice
    data object AllUnwatched : SmartCountChoice
    data object AllEpisodes : SmartCountChoice
}

/**
 * Bottom sheet for queuing smart batches of episodes (Next 3 / 5 / 10, All unwatched, All),
 * toggling watched/filler/recap filters, warning when exceeding storage cap, and opting into
 * automatic downloads for ongoing series.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SmartDownloadSheet(
    visible: Boolean,
    animeTitle: String,
    episodes: List<Episode>,
    episodeProgress: Map<Int, EpisodeProgress>,
    existingDownloadStates: Map<Int, Int>,
    pendingEpisodeNumbers: Set<Int>,
    startAfterEpisode: Int?,
    totalStoredBytes: Long,
    maxStorageMb: Int,
    estimatedEpisodeBytes: Long,
    downloadWifiOnly: Boolean,
    canAutoDownload: Boolean,
    autoDownloadEnabled: Boolean,
    onAutoDownloadToggle: (Boolean) -> Unit,
    onConfirmQueue: (SmartDownloadRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val initialCount = remember(visible) { SmartDownloadPreferences.defaultNextCount }
    var countChoice by remember(visible) {
        mutableStateOf<SmartCountChoice>(
            if (initialCount in SMART_DOWNLOAD_NEXT_COUNT_PRESETS) {
                SmartCountChoice.Next(initialCount)
            } else {
                SmartCountChoice.Next(SMART_DOWNLOAD_NEXT_COUNT_PRESETS[1])
            }
        )
    }
    var skipWatched by remember(visible) { mutableStateOf(true) }
    var skipFiller by remember(visible) { mutableStateOf(CatalogConfig.skipFillerDownloads) }
    var skipRecap by remember(visible) { mutableStateOf(CatalogConfig.skipRecapDownloads) }

    val fillerCount = remember(episodes) { episodes.count { it.isFiller } }
    val recapCount = remember(episodes) { episodes.count { it.isRecap } }

    val request = remember(countChoice, skipWatched, skipFiller, skipRecap) {
        when (val choice = countChoice) {
            is SmartCountChoice.Next -> SmartDownloadRequest(
                count = choice.count,
                skipWatched = skipWatched,
                skipFiller = skipFiller,
                skipRecap = skipRecap,
            )
            SmartCountChoice.AllUnwatched -> SmartDownloadRequest(
                count = null,
                skipWatched = true,
                skipFiller = skipFiller,
                skipRecap = skipRecap,
            )
            SmartCountChoice.AllEpisodes -> SmartDownloadRequest(
                count = null,
                skipWatched = false,
                skipFiller = skipFiller,
                skipRecap = skipRecap,
            )
        }
    }

    val selection = remember(
        episodes,
        episodeProgress,
        existingDownloadStates,
        pendingEpisodeNumbers,
        request,
        startAfterEpisode,
    ) {
        selectNextEpisodesToDownload(
            episodes = episodes,
            episodeProgress = episodeProgress,
            existingDownloadStates = existingDownloadStates,
            pendingEpisodeNumbers = pendingEpisodeNumbers,
            request = request,
            startAfterEpisode = if (request.skipWatched) startAfterEpisode else null,
        )
    }

    val estimatedBatchBytes = selection.episodes.size * estimatedEpisodeBytes
    val exceedsCap = selection.episodes.isNotEmpty() && !canQueueWithinStorageCap(
        currentBytes = totalStoredBytes,
        maxStorageMb = maxStorageMb,
        estimatedNextBytes = estimatedBatchBytes,
    )

    KanimeBottomSheet(visible = true, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KanimeBottomSheetHeader(
                title = stringResource(R.string.smart_download_sheet_title),
                subtitle = animeTitle,
                icon = Icons.Rounded.Download,
                onCloseClick = onDismiss,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.smart_download_how_many),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SMART_DOWNLOAD_NEXT_COUNT_PRESETS.forEach { preset ->
                        KanimeFilterChip(
                            label = stringResource(R.string.smart_download_next_n, preset),
                            selected = countChoice == SmartCountChoice.Next(preset),
                            onClick = {
                                countChoice = SmartCountChoice.Next(preset)
                                SmartDownloadPreferences.setDefaultNextCount(preset)
                            },
                        )
                    }
                    KanimeFilterChip(
                        label = stringResource(R.string.smart_download_all_unwatched),
                        selected = countChoice == SmartCountChoice.AllUnwatched,
                        onClick = {
                            countChoice = SmartCountChoice.AllUnwatched
                            skipWatched = true
                        },
                    )
                    KanimeFilterChip(
                        label = stringResource(R.string.smart_download_all_episodes),
                        selected = countChoice == SmartCountChoice.AllEpisodes,
                        onClick = {
                            countChoice = SmartCountChoice.AllEpisodes
                            skipWatched = false
                        },
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SmartDownloadSwitchRow(
                        title = stringResource(R.string.smart_download_skip_watched),
                        subtitle = stringResource(R.string.smart_download_skip_watched_desc),
                        checked = skipWatched,
                        enabled = countChoice !is SmartCountChoice.AllEpisodes,
                        onCheckedChange = { checked ->
                            skipWatched = checked
                            if (!checked && countChoice == SmartCountChoice.AllUnwatched) {
                                countChoice = SmartCountChoice.AllEpisodes
                            }
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SmartDownloadSwitchRow(
                        title = stringResource(R.string.smart_download_skip_filler),
                        subtitle = if (fillerCount > 0) {
                            stringResource(R.string.smart_download_filler_count, fillerCount)
                        } else {
                            stringResource(R.string.smart_download_no_filler_tagged)
                        },
                        checked = skipFiller,
                        enabled = true,
                        onCheckedChange = { skipFiller = it },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SmartDownloadSwitchRow(
                        title = stringResource(R.string.smart_download_skip_recap),
                        subtitle = if (recapCount > 0) {
                            stringResource(R.string.smart_download_recap_count, recapCount)
                        } else {
                            stringResource(R.string.smart_download_no_recap_tagged)
                        },
                        checked = skipRecap,
                        enabled = true,
                        onCheckedChange = { skipRecap = it },
                    )
                }
            }

            // Live selection preview
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val summaryTitle = if (selection.episodes.isEmpty()) {
                        stringResource(R.string.smart_download_preview_none)
                    } else {
                        val firstEp = selection.episodes.first().episodeNumber
                        val lastEp = selection.episodes.last().episodeNumber
                        if (selection.episodes.size == 1) {
                            stringResource(R.string.smart_download_preview_single, firstEp)
                        } else {
                            stringResource(
                                R.string.smart_download_preview_range,
                                selection.episodes.size,
                                firstEp,
                                lastEp,
                            )
                        }
                    }
                    Text(
                        text = summaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val details = buildList {
                        if (selection.episodes.isNotEmpty()) {
                            add("Est. ~${formatDownloadBytes(estimatedBatchBytes)}")
                        }
                        if (selection.skippedWatched > 0) {
                            add("${selection.skippedWatched} watched skipped")
                        }
                        if (selection.skippedFiller > 0) {
                            add("${selection.skippedFiller} filler skipped")
                        }
                        if (selection.skippedRecap > 0) {
                            add("${selection.skippedRecap} recap skipped")
                        }
                        if (selection.skippedAlreadyDownloaded > 0) {
                            add("${selection.skippedAlreadyDownloaded} already saved")
                        }
                    }
                    if (details.isNotEmpty()) {
                        Text(
                            text = details.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (exceedsCap) {
                val capBytes = maxStorageMb.toLong() * 1024L * 1024L
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(
                                R.string.smart_download_cap_warning,
                                formatDownloadBytes(totalStoredBytes),
                                formatDownloadBytes(capBytes),
                                formatDownloadBytes(estimatedBatchBytes),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            if (canAutoDownload) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = IconTint.TEAL.color,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.smart_download_auto_new_title),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = stringResource(
                                    if (downloadWifiOnly) {
                                        R.string.smart_download_auto_new_wifi
                                    } else {
                                        R.string.smart_download_auto_new_any
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoDownloadEnabled,
                            onCheckedChange = onAutoDownloadToggle,
                        )
                    }
                }
            }

            KanimeFilledButton(
                onClick = {
                    onConfirmQueue(request)
                    onDismiss()
                },
                enabled = selection.episodes.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        selection.episodes.isEmpty() -> stringResource(R.string.smart_download_nothing_to_queue)
                        exceedsCap -> stringResource(R.string.smart_download_queue_anyway, selection.episodes.size)
                        selection.episodes.size == 1 -> stringResource(
                            R.string.smart_download_queue_single,
                            selection.episodes.first().episodeNumber,
                        )
                        else -> stringResource(R.string.smart_download_queue_count, selection.episodes.size)
                    }
                )
            }
        }
    }
}

@Composable
private fun SmartDownloadSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}
