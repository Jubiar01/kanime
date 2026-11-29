package com.kanime.app.ui.screens

import com.kanime.app.data.model.Anime
import java.util.Locale

/**
 * Pure suggestion & fuzzy-matching helper for Explore search UI.
 */
object ExploreSearchHelper {

    fun buildSuggestionPool(
        trending: List<Anime>,
        topAiring: List<Anime>,
        seasonal: List<Anime>,
        catalog: List<Anime>,
        searchResults: List<Anime>,
        allKnown: List<Anime>
    ): List<Anime> = (searchResults + trending + topAiring + seasonal + catalog + allKnown)
        .distinctBy { it.id }

    fun rankAnimeSuggestions(
        query: String,
        candidates: List<Anime>,
        limit: Int = 8
    ): List<Anime> {
        val clean = query.trim()
        if (clean.isBlank()) {
            return candidates
                .distinctBy { it.id }
                .sortedWith(
                    compareByDescending<Anime> { it.isTrending }
                        .thenByDescending { it.isTopAiring }
                        .thenByDescending { it.score }
                )
                .take(limit)
        }

        val qLower = clean.lowercase(Locale.ROOT)
        val qTokens = tokenize(qLower)

        return candidates
            .distinctBy { it.id }
            .mapNotNull { anime ->
                val matchScore = scoreCandidate(qLower, qTokens, anime)
                if (matchScore > 0) anime to matchScore else null
            }
            .sortedWith(
                compareByDescending<Pair<Anime, Int>> { it.second }
                    .thenByDescending { it.first.score }
                    .thenBy { it.first.title.length }
            )
            .take(limit)
            .map { it.first }
    }

    fun buildQuerySuggestions(
        query: String,
        candidates: List<Anime>,
        recentSearches: List<String>,
        genres: List<String>,
        limit: Int = 6
    ): List<String> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val qLower = clean.lowercase(Locale.ROOT)
        val qTokens = tokenize(qLower)
        val out = ArrayList<String>(limit)
        val seenLower = HashSet<String>().apply { add(qLower) }

        fun addUnique(value: String?) {
            val v = value?.trim().orEmpty()
            if (v.length < 2) return
            val lower = v.lowercase(Locale.ROOT)
            if (seenLower.add(lower)) {
                out.add(v)
            }
        }

        // 1. Recent queries matching prefix or substring
        for (recent in recentSearches) {
            if (recent.lowercase(Locale.ROOT).contains(qLower)) {
                addUnique(recent)
                if (out.size >= limit) return out
            }
        }

        // 2. Ranked anime titles & alternate titles
        val rankedTitles = rankAnimeSuggestions(clean, candidates, limit = 10)
        for (anime in rankedTitles) {
            val preferredTitle = listOfNotNull(anime.title, anime.englishTitle, anime.romajiTitle)
                .firstOrNull { it.lowercase(Locale.ROOT).contains(qLower) }
                ?: anime.title
            addUnique(preferredTitle)
            if (out.size >= limit) return out
        }

        // 3. Matching genres
        for (genre in genres) {
            if (genre.equals("All", ignoreCase = true)) continue
            val gLower = genre.lowercase(Locale.ROOT)
            if (gLower.contains(qLower) || qTokens.any { gLower.startsWith(it) && it.length >= 2 }) {
                addUnique(genre)
                if (out.size >= limit) return out
            }
        }

        return out
    }

    fun findRelatedQueries(
        query: String,
        results: List<Anime>,
        pool: List<Anime>,
        limit: Int = 5
    ): List<String> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val qLower = clean.lowercase(Locale.ROOT)
        val qTokens = tokenize(qLower)
        val out = ArrayList<String>(limit)
        val seenLower = HashSet<String>().apply { add(qLower) }

        fun addUnique(label: String?) {
            val s = label?.trim().orEmpty()
            if (s.length < 2) return
            if (seenLower.add(s.lowercase(Locale.ROOT))) {
                out.add(s)
            }
        }

        // Pull fuzzy / alternative titles from full pool (helps when user misspells a title)
        val rankedFromPool = rankAnimeSuggestions(clean, pool, limit = 8)
        for (anime in rankedFromPool) {
            addUnique(anime.title)
            if (out.size >= limit) return out
        }

        // If results exist, also surface top shared genres for pivot discovery
        if (results.isNotEmpty()) {
            val topGenres = results
                .flatMap { it.genres }
                .filter { it.isNotBlank() && !it.equals("Anime", ignoreCase = true) }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
            for (g in topGenres) {
                addUnique(g)
                if (out.size >= limit) return out
            }
        } else if (qTokens.isNotEmpty()) {
            // Soft character/bigram fallback across popular pool titles for near-typos
            pool.asSequence()
                .map { it to bigramSimilarity(qLower, it.title.lowercase(Locale.ROOT)) }
                .filter { it.second >= 0.32 }
                .sortedByDescending { it.second }
                .take(limit)
                .forEach { addUnique(it.first.title) }
        }

        return out.take(limit)
    }

    private fun scoreCandidate(qLower: String, qTokens: List<String>, anime: Anime): Int {
        val titles = listOfNotNull(
            anime.title,
            anime.englishTitle,
            anime.romajiTitle,
            anime.japaneseTitle
        ).map { it.trim() }.filter { it.isNotBlank() }

        var best = 0
        for ((index, rawTitle) in titles.withIndex()) {
            val lower = rawTitle.lowercase(Locale.ROOT)
            val primaryBonus = if (index == 0) 40 else 0
            val candidateScore = when {
                lower == qLower -> 1000 + primaryBonus
                lower.startsWith(qLower) -> 760 + primaryBonus
                hasWordPrefix(lower, qLower) -> 620 + primaryBonus
                lower.contains(qLower) -> 480 + primaryBonus
                qTokens.size > 1 && qTokens.all { lower.contains(it) } -> 360 + primaryBonus
                else -> {
                    val sim = bigramSimilarity(qLower, lower)
                    if (sim >= 0.38) (sim * 300).toInt() else 0
                }
            }
            if (candidateScore > best) best = candidateScore
        }

        if (best == 0) {
            if (anime.genres.any { it.lowercase(Locale.ROOT).contains(qLower) }) {
                best = 210
            } else if (anime.studio.lowercase(Locale.ROOT).contains(qLower)) {
                best = 180
            }
        }

        if (best > 0 && anime.nextAiringEpisode != null && anime.nextAiringAtSec != null) {
            best += 15
        }
        return best
    }

    private fun hasWordPrefix(textLower: String, prefixLower: String): Boolean {
        return textLower.split(' ', ':', '-', '/', '(', ')')
            .any { it.startsWith(prefixLower) }
    }

    private fun tokenize(text: String): List<String> =
        text.split(Regex("[\\s:;/,.-]+")).filter { it.length >= 2 }

    internal fun bigramSimilarity(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return 0.0
        val bigramsA = a.windowed(2).toSet()
        val bigramsB = b.windowed(2).toSet()
        if (bigramsA.isEmpty() || bigramsB.isEmpty()) return 0.0
        val intersection = bigramsA.count { it in bigramsB }
        return (2.0 * intersection) / (bigramsA.size + bigramsB.size)
    }
}
