package com.kanime.app.ui.screens

import com.kanime.app.data.anilist.Account
import com.kanime.app.data.anilist.Entry
import com.kanime.app.data.anilist.Pending

internal fun Entry.newReleases(now: Long = System.currentTimeMillis() / 1000): Int {
    if (media.manga || media.next <= 1 || (status != "CURRENT" && status != "REPEATING")) return 0
    val released = if (media.airing in 1..now) media.next else media.next - 1
    return (released - progress).coerceAtLeast(0)
}

internal fun Account.nextProgress(key: String, now: Long = System.currentTimeMillis() / 1000): Pending? {
    val queued = queue[key]
    if (queued != null && (queued.delete || queued.issue.isNotEmpty())) return null
    val entry = queued?.proposed ?: entries[key] ?: return null
    if (entry.entryId == 0 || (entry.status != "CURRENT" && entry.status != "REPEATING")) return null
    val number = entry.progress + 1
    val media = entry.media
    if (media.count > 0 && number > media.count) return null
    if (!media.manga && media.next > 0 && number >= media.next && media.airing > now) return null
    val change = "progress" to number.toString()
    return queued?.copy(changes = queued.changes + change, automatic = false)
        ?: Pending(entry, mapOf(change))
}
