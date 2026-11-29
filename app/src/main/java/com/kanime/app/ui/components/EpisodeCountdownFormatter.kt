package com.kanime.app.ui.components

import com.kanime.app.data.model.Anime
import com.kanime.app.data.model.Episode
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class EpisodeCountdownParts(
    val days: Int,
    val hours: Int,
    val minutes: Int,
    val seconds: Int,
    val totalSeconds: Long
)

/**
 * Pure, minSdk 24-compatible formatter and visibility rules for ongoing anime episode countdowns.
 */
object EpisodeCountdownFormatter {

    fun computeParts(airingAtSec: Long, nowMs: Long = System.currentTimeMillis()): EpisodeCountdownParts? {
        if (airingAtSec <= 0L) return null
        val diffMs = (airingAtSec * 1000L) - nowMs
        if (diffMs <= 0L) return null
        val totalSeconds = (diffMs + 999L) / 1000L
        val days = (totalSeconds / 86_400L).toInt()
        val hours = ((totalSeconds % 86_400L) / 3_600L).toInt()
        val minutes = ((totalSeconds % 3_600L) / 60L).toInt()
        val seconds = (totalSeconds % 60L).toInt()
        return EpisodeCountdownParts(
            days = days,
            hours = hours,
            minutes = minutes,
            seconds = seconds,
            totalSeconds = totalSeconds
        )
    }

    fun formatFullCountdown(airingAtSec: Long, nowMs: Long = System.currentTimeMillis()): String? {
        val parts = computeParts(airingAtSec, nowMs) ?: return null
        val m = parts.minutes.toString().padStart(2, '0')
        val s = parts.seconds.toString().padStart(2, '0')
        return when {
            parts.days > 0 -> "${parts.days}d ${parts.hours}h ${m}m ${s}s"
            parts.hours > 0 -> "${parts.hours}h ${m}m ${s}s"
            else -> "${parts.minutes}m ${s}s"
        }
    }

    fun formatCompactCountdown(airingAtSec: Long, nowMs: Long = System.currentTimeMillis()): String? {
        val parts = computeParts(airingAtSec, nowMs) ?: return null
        return when {
            parts.days > 0 -> "${parts.days}d ${parts.hours}h"
            parts.hours > 0 -> "${parts.hours}h ${parts.minutes}m"
            parts.minutes > 0 -> "${parts.minutes}m"
            else -> "${parts.seconds}s"
        }
    }

    fun formatReleaseDateTime(
        airingAtSec: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val date = Date(airingAtSec * 1000L)
        val dayFmt = DateFormat.getDateInstance(DateFormat.FULL, locale).apply { this.timeZone = timeZone }
        val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT, locale).apply { this.timeZone = timeZone }
        return "${dayFmt.format(date)} · ${timeFmt.format(date)}"
    }

    fun formatReleaseDateAndZone(
        airingAtSec: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val base = formatReleaseDateTime(airingAtSec, locale, timeZone)
        val tzShort = formatTimeZoneShort(airingAtSec, locale, timeZone)
        return if (tzShort.isNotBlank()) "$base ($tzShort)" else base
    }

    fun formatTimeZoneShort(
        airingAtSec: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val date = Date(airingAtSec * 1000L)
        return runCatching {
            timeZone.getDisplayName(timeZone.inDaylightTime(date), TimeZone.SHORT, locale).orEmpty().trim()
        }.getOrDefault("")
    }

    fun formatScheduleDateTime(
        airingAtSec: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val date = Date(airingAtSec * 1000L)
        val weekdayFmt = SimpleDateFormat("EEE", locale).apply { this.timeZone = timeZone }
        val dateFmt = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply { this.timeZone = timeZone }
        val timeFmt = DateFormat.getTimeInstance(DateFormat.SHORT, locale).apply { this.timeZone = timeZone }
        return "${weekdayFmt.format(date)}, ${dateFmt.format(date)} · ${timeFmt.format(date)}"
    }

    fun extractMeaningfulEpisodeTitle(
        rawTitle: String?,
        episodeNumber: Int,
        animeTitle: String = ""
    ): String? {
        val trimmed = rawTitle?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val normalized = trimmed.lowercase(Locale.ROOT)
        if (normalized in setOf("tba", "to be announced", "unknown", "null")) return null
        if (Regex("^ep(?:isode)?\\.?\\s*$episodeNumber$", RegexOption.IGNORE_CASE).matches(trimmed)) {
            return null
        }
        if (animeTitle.isNotBlank()) {
            val base = animeTitle.trim()
            if (trimmed.equals("$base - Episode $episodeNumber", ignoreCase = true) ||
                trimmed.equals("$base Episode $episodeNumber", ignoreCase = true)
            ) {
                return null
            }
        }
        return trimmed
    }

    fun shouldShowCountdown(
        anime: Anime,
        displayEpisodes: List<Episode>,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val isOngoingOrUpcoming = AnimeDateFormatter.isAiringStatus(anime.status) ||
            AnimeDateFormatter.isUpcomingStatus(anime.status)
        if (!isOngoingOrUpcoming) return false
        val ep = anime.nextAiringEpisode ?: return false
        val atSec = anime.nextAiringAtSec ?: return false
        if (ep <= 0 || (atSec * 1000L) <= nowMs) return false
        return displayEpisodes.none { it.episodeNumber == ep }
    }

    fun shouldShowPlayerCountdown(
        anime: Anime,
        playingEpisodeNumber: Int,
        nextEpisodeNumber: Int,
        airingAtSec: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val isOngoingOrUpcoming = AnimeDateFormatter.isAiringStatus(anime.status) ||
            AnimeDateFormatter.isUpcomingStatus(anime.status)
        if (!isOngoingOrUpcoming) return false
        if (nextEpisodeNumber <= 0 || (airingAtSec * 1000L) <= nowMs) return false
        if (playingEpisodeNumber >= nextEpisodeNumber) return false
        val alreadyPlayable = anime.episodeList.any {
            it.episodeNumber == nextEpisodeNumber &&
                it.description.startsWith("Streamed via ", ignoreCase = true)
        }
        return !alreadyPlayable
    }
}
