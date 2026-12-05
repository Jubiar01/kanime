package com.kanime.plugin.kanipm

import com.kanime.plugin.kanipm.models.AnipmSearchResult
import java.text.Normalizer
import java.util.Locale

/**
 * Port of Anivexa-API's title search query builder and marker-aware title scoring
 * (from core/new-provider-utils.js) so KAnime's title-only `findSlug` resolves
 * the exact season/part/movie/OVA on anipm.pk reliably.
 */
object TitleMatcher {

    private val TITLE_STOP_WORDS = setOf(
        "a", "an", "and", "of", "the", "to", "in", "on", "for", "no", "wa",
        "season", "series", "part", "stage", "cour", "chapter", "chapters", "episode",
        "episodes", "movie", "film", "tv", "ova", "ona", "special", "specials",
        "final", "finale", "arc",
        "ファイナルシリーズ", "ファイナルシーズン", "ファイナル"
    )

    private val ORDINAL_VALUES = mapOf(
        "one" to 1, "first" to 1, "two" to 2, "second" to 2, "three" to 3, "third" to 3,
        "four" to 4, "fourth" to 4, "five" to 5, "fifth" to 5, "six" to 6, "sixth" to 6,
        "seven" to 7, "seventh" to 7, "eight" to 8, "eighth" to 8,
        "nine" to 9, "ninth" to 9, "ten" to 10, "tenth" to 10
    )

    private val ROMAN_NUMERALS = mapOf(
        "1" to "I", "2" to "II", "3" to "III", "4" to "IV", "5" to "V",
        "6" to "VI", "7" to "VII", "8" to "VIII", "9" to "IX", "10" to "X"
    )

    private val NUMBER_WORDS = mapOf(
        "1" to "First", "2" to "Second", "3" to "Third", "4" to "Fourth", "5" to "Fifth",
        "6" to "Sixth", "7" to "Seventh", "8" to "Eighth", "9" to "Ninth", "10" to "Tenth"
    )

    private val MARKER_TOKEN_PATTERN =
        """(\d+(?:st|nd|rd|th)?|one|first|two|second|three|third|four|fourth|five|fifth|six|sixth|seven|seventh|eight|eighth|nine|ninth|ten|tenth|[ivxlcdm]+)"""

    private val EXPLICIT_MARKERS = listOf("season", "part", "stage", "cour")
    private val ALL_MARKERS = listOf("season", "part", "stage", "cour", "numbered", "final", "format")

    private val COMBINING_DIACRITICS = Regex("[\\u0300-\\u036f]")
    private val NON_LETTER_OR_DIGIT = Regex("[^\\p{L}\\p{N}]+")
    private val NON_ASCII_ALNUM = Regex("[^a-z0-9]")
    private val AUDIO_VARIANT_SUFFIX = Regex("""\s+(?:english\s+)?(?:subbed|dubbed|sub|dub)$""", RegexOption.IGNORE_CASE)
    private val ROMAN_VALIDATOR = Regex("""^(?=.)M{0,3}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})$""")

    private fun norm(s: String): String =
        s.lowercase(Locale.ROOT).replace(NON_ASCII_ALNUM, "")

    private fun titleText(value: String): String {
        val decomposed = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        val withoutLatinAccents = COMBINING_DIACRITICS.replace(decomposed, "")
        val recomposed = Normalizer.normalize(withoutLatinAccents, Normalizer.Form.NFKC)
        return NON_LETTER_OR_DIGIT.replace(recomposed, " ").trim()
    }

    private fun stripAudioVariant(value: String): String =
        AUDIO_VARIANT_SUFFIX.replace(value, "").trim()

    fun romanValue(value: String): Int {
        val roman = value.uppercase(Locale.ROOT)
        if (!ROMAN_VALIDATOR.matches(roman)) return 0
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0
        for (i in roman.indices) {
            val cur = values[roman[i]] ?: 0
            val next = if (i + 1 < roman.length) (values[roman[i + 1]] ?: 0) else 0
            total += if (cur < next) -cur else cur
        }
        return total
    }

    private fun markerNumber(value: String): String? {
        val raw = value.lowercase(Locale.ROOT)
        ORDINAL_VALUES[raw]?.let { return it.toString() }
        val token = raw.replace(Regex("(?:st|nd|rd|th)$", RegexOption.IGNORE_CASE), "")
        if (token.matches(Regex("\\d+"))) return token.toIntOrNull()?.toString()
        ORDINAL_VALUES[token]?.let { return it.toString() }
        val roman = romanValue(token)
        return if (roman in 1..20) roman.toString() else null
    }

    private fun titleWords(value: String): Set<String> {
        val words = titleText(stripAudioVariant(value)).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val markers = setOf("season", "part", "stage", "cour")
        return words.filterIndexed { index, word ->
            word.length > 1 &&
                word !in TITLE_STOP_WORDS &&
                !Regex("^\\d+(?:st|nd|rd|th)?$").matches(word) &&
                !(markerNumber(word) != null && ((index > 0 && words[index - 1] in markers) || (index + 1 < words.size && words[index + 1] in markers)))
        }.toSet()
    }

    internal fun markerValues(value: String): Map<String, Set<String>> {
        val normalized = titleText(value)
        val text = normalized.replace(Regex("\\s+"), "")
        val markers = LinkedHashMap<String, MutableSet<String>>()

        val wordToNum = mapOf(
            "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
            "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10",
            "first" to "1", "second" to "2", "third" to "3", "fourth" to "4", "fifth" to "5"
        )

        for (marker in EXPLICIT_MARKERS) {
            val values = LinkedHashSet<String>()
            Regex("$marker(\\d+)").findAll(text).forEach { values.add(it.groupValues[1]) }
            Regex("(\\d+)(?:st|nd|rd|th)$marker").findAll(text).forEach { values.add(it.groupValues[1]) }
            Regex("((?:\\d+(?:st|nd|rd|th))+?)$marker").findAll(text).forEach { m ->
                Regex("(\\d+)(?:st|nd|rd|th)").findAll(m.groupValues[1]).forEach { ord ->
                    values.add(ord.groupValues[1])
                }
            }
            for ((word, num) in wordToNum) {
                if (text.contains("$marker$word") || text.contains("$word$marker")) values.add(num)
            }
            Regex("\\b$marker\\s*$MARKER_TOKEN_PATTERN\\b", RegexOption.IGNORE_CASE).findAll(normalized).forEach { m ->
                markerNumber(m.groupValues[1])?.let { values.add(it) }
            }
            Regex("\\b$MARKER_TOKEN_PATTERN\\s*$marker\\b", RegexOption.IGNORE_CASE).findAll(normalized).forEach { m ->
                markerNumber(m.groupValues[1])?.let { values.add(it) }
            }
            if (values.isNotEmpty()) markers[marker] = values
        }

        val jpNumMap = mapOf('一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9, '十' to 10)
        Regex("第(\\d+|[一二三四五六七八九十]+)(期|部|クール)").findAll(text).forEach { m ->
            val numeral = m.groupValues[1]
            val number = if (numeral.length == 1) jpNumMap[numeral[0]] ?: numeral.toIntOrNull() else numeral.toIntOrNull()
            if (number != null && number >= 1) {
                val marker = when (m.groupValues[2]) {
                    "期" -> "season"
                    "部" -> "part"
                    else -> "cour"
                }
                markers.getOrPut(marker) { LinkedHashSet() }.add(number.toString())
            }
        }

        val finalMarkers = LinkedHashSet<String>()
        Regex("final(season|seasons|series|chapters?|part|arc)").findAll(text).forEach { m ->
            val v = m.groupValues[1]
            finalMarkers.add(
                when {
                    v.startsWith("chapter") -> "chapters"
                    v.startsWith("series") || v.startsWith("season") -> "season"
                    else -> v
                }
            )
        }
        if (text.contains("ファイナルシリーズ") || text.contains("ファイナルシーズン") || text.contains("完結編")) {
            finalMarkers.add("season")
        }
        if (text.contains("最終章")) {
            finalMarkers.add("chapters")
        }
        if (finalMarkers.isNotEmpty()) markers["final"] = finalMarkers

        if (Regex("movie|film|gekijouban").containsMatchIn(text)) {
            markers["format"] = linkedSetOf("movie")
        }
        Regex("\\b(ova|ona|special)\\b").find(normalized)?.let {
            markers["format"] = linkedSetOf(it.groupValues[1])
        }

        val ending = normalized.split(Regex("\\s+")).lastOrNull().orEmpty()
        val endingNum = Regex("^(\\d{1,2})(?:st|nd|rd|th)?$").find(ending)?.groupValues?.get(1)
            ?: Regex("(?:^|\\s)s(\\d{1,2})$", RegexOption.IGNORE_CASE).find(normalized)?.groupValues?.get(1)
        val endingValue = when {
            endingNum != null -> endingNum.toIntOrNull()?.toString()
            Regex("^[ivxlcdm]+$", RegexOption.IGNORE_CASE).matches(ending) -> markerNumber(ending)
            else -> null
        }
        val alreadyMarked = endingValue != null &&
            EXPLICIT_MARKERS.any { markers[it]?.contains(endingValue) == true }
        if (endingValue != null && !alreadyMarked) {
            markers["numbered"] = linkedSetOf(endingValue)
        }
        Regex("(?:movie|film)(\\d+)").findAll(text).forEach { m ->
            markers.getOrPut("numbered") { LinkedHashSet() }.add(m.groupValues[1])
        }
        return markers
    }

    internal fun titleMarkersConflict(
        targetTitles: List<String>,
        candidateTitles: List<String>,
        allowMissing: Boolean = true
    ): Boolean {
        fun collect(titles: List<String>): LinkedHashMap<String, MutableSet<String>> {
            val out = LinkedHashMap<String, MutableSet<String>>()
            for (t in titles) {
                for ((k, vals) in markerValues(t)) {
                    out.getOrPut(k) { LinkedHashSet() }.addAll(vals)
                }
            }
            return out
        }

        val targets = targetTitles.filter { it.isNotBlank() }
        if (targets.isEmpty()) return false
        val found = collect(candidateTitles)

        fun conflictsForTarget(expected: Map<String, Set<String>>): Boolean {
            val expectedExplicit = EXPLICIT_MARKERS.flatMap { expected[it].orEmpty() }.toSet()
            val candidateExplicit = EXPLICIT_MARKERS.flatMap { found[it].orEmpty() }.toSet()
            val expectedPartCour = (expected["part"].orEmpty() + expected["cour"].orEmpty())
            val candidatePartCour = (found["part"].orEmpty() + found["cour"].orEmpty())
            val partCourMatch = expectedPartCour.any { it in candidatePartCour }
            val expectedNumbered = expected["numbered"]
            val candidateNumbered = found["numbered"]
            val candidateNumMatchesExpected = candidateNumbered?.any { it in expectedExplicit } == true
            val expectedNumMatchesCandidate = expectedNumbered?.any { it in candidateExplicit } == true

            for (marker in ALL_MARKERS) {
                val expectedValues = expected[marker]
                val candidateValues = found[marker]
                    ?: if (marker == "part" || marker == "cour") found[if (marker == "part") "cour" else "part"] else null

                if ((marker == "part" || marker == "cour") && partCourMatch) continue
                if (marker in EXPLICIT_MARKERS && candidateValues == null && expectedValues != null &&
                    candidateNumbered != null && expectedValues.any { it in candidateNumbered }
                ) continue
                if (marker in EXPLICIT_MARKERS && expectedValues == null && candidateValues != null &&
                    expectedNumbered != null && candidateValues.any { it in expectedNumbered }
                ) continue
                if (marker == "numbered" && expectedValues == null && candidateValues != null && candidateNumMatchesExpected) continue
                if (marker == "numbered" && expectedValues != null && candidateValues == null && expectedNumMatchesCandidate) continue
                if (expectedValues != null && candidateValues == null && marker == "format") continue
                if (expectedValues != null && candidateValues != null && expectedValues.none { it in candidateValues }) return true
                if (expectedValues != null && candidateValues == null && !allowMissing && marker != "format") return true
                if (expectedValues == null && candidateValues != null) return true
            }
            return false
        }

        return targets.all { conflictsForTarget(collect(listOf(it))) }
    }

    private fun unicodeDice(a: String, b: String): Double {
        val left = titleText(a).replace(Regex("\\s+"), "")
        val right = titleText(b).replace(Regex("\\s+"), "")
        if (left == right) return 1.0
        if (left.length < 2 || right.length < 2) return 0.0
        val bigrams = HashMap<String, Int>()
        for (i in 0 until left.length - 1) {
            val pair = left.substring(i, i + 2)
            bigrams[pair] = (bigrams[pair] ?: 0) + 1
        }
        var hits = 0
        for (i in 0 until right.length - 1) {
            val pair = right.substring(i, i + 2)
            val count = bigrams[pair] ?: 0
            if (count > 0) {
                hits++
                bigrams[pair] = count - 1
            }
        }
        return (2.0 * hits) / (left.length + right.length - 2)
    }

    internal fun diceCoeff(a: String, b: String): Double {
        val na = norm(a)
        val nb = norm(b)
        if (na == nb) return 1.0
        if (na.length < 2 || nb.length < 2) return 0.0
        val bigrams = HashMap<String, Int>()
        for (i in 0 until na.length - 1) {
            val bg = na.substring(i, i + 2)
            bigrams[bg] = (bigrams[bg] ?: 0) + 1
        }
        var hits = 0
        for (i in 0 until nb.length - 1) {
            val bg = nb.substring(i, i + 2)
            val count = bigrams[bg] ?: 0
            if (count > 0) {
                hits++
                bigrams[bg] = count - 1
            }
        }
        return (2.0 * hits) / (na.length + nb.length - 2)
    }

    fun titleIdentityScore(titles: List<String>, candidates: List<String>): Double {
        val targetTitles = titles.filter { it.isNotBlank() }
        val candidateTitles = candidates.filter { it.isNotBlank() }
        var best = 0.0
        for (title in targetTitles) {
            val targetMarkers = markerValues(title)
            val queryWords = titleWords(title)
            for (candidate in candidateTitles) {
                val candidateWords = titleWords(candidate)
                val coreTitle = queryWords.joinToString(" ").ifBlank { title }
                val coreCandidate = candidateWords.joinToString(" ").ifBlank { candidate }
                val lexical = unicodeDice(coreTitle, coreCandidate)
                if (queryWords.isEmpty() || candidateWords.isEmpty()) {
                    if (lexical < 0.86) continue
                }
                val candidateMarkers = markerValues(candidate)
                val targetNumbered = targetMarkers["numbered"]
                val candidateNumbered = candidateMarkers["numbered"]
                val targetExplicit = EXPLICIT_MARKERS.flatMap { targetMarkers[it].orEmpty() }.toSet()
                val candidateExplicit = EXPLICIT_MARKERS.flatMap { candidateMarkers[it].orEmpty() }.toSet()
                val numberedMatchesCandidate = targetNumbered?.any { it in candidateExplicit } == true
                val numberedMatchesTarget = candidateNumbered?.any { it in targetExplicit } == true

                var markerConflict = false
                var markerPenalty = 0.0
                for ((marker, queryValues) in targetMarkers) {
                    val candidateValues = candidateMarkers[marker]
                        ?: if (marker == "part" || marker == "cour") candidateMarkers[if (marker == "part") "cour" else "part"] else null
                    if (marker in EXPLICIT_MARKERS && candidateValues == null &&
                        candidateNumbered != null && queryValues.any { it in candidateNumbered }
                    ) continue
                    if (marker == "numbered" && candidateValues == null && numberedMatchesCandidate) continue
                    if (candidateValues != null && queryValues.none { it in candidateValues }) {
                        markerConflict = true
                        break
                    }
                    if (candidateValues == null && !(marker == "season" && candidateMarkers.containsKey("final"))) {
                        markerPenalty += if (marker in EXPLICIT_MARKERS) 0.22 else 0.16
                    }
                }
                if (markerConflict) continue

                for (marker in candidateMarkers.keys) {
                    if (marker in EXPLICIT_MARKERS && !targetMarkers.containsKey(marker) &&
                        targetNumbered != null && candidateMarkers[marker]?.any { it in targetNumbered } == true
                    ) continue
                    if (marker == "numbered" && !targetMarkers.containsKey(marker) && numberedMatchesTarget) continue
                    if (!targetMarkers.containsKey(marker)) {
                        markerPenalty += if (marker in EXPLICIT_MARKERS) 0.18 else 0.12
                    }
                }
                markerPenalty = minOf(0.48, markerPenalty)
                val shared = queryWords.count { it in candidateWords }
                val coverage = if (queryWords.isNotEmpty() && candidateWords.isNotEmpty()) {
                    minOf(shared.toDouble() / queryWords.size, shared.toDouble() / candidateWords.size)
                } else {
                    lexical
                }
                if (minOf(queryWords.size, candidateWords.size) < 3) {
                    if (lexical < 0.76) continue
                } else if (coverage < 0.5) {
                    continue
                }
                best = maxOf(best, maxOf(0.0, lexical * 0.7 + coverage * 0.3 - markerPenalty))
            }
        }
        return best
    }

    fun titleScore(query: String, candidate: String, slug: String = ""): Double {
        val cleanQuery = stripAudioVariant(query)
        val cleanCandidate = stripAudioVariant(candidate)
        val cleanSlug = stripAudioVariant(slug.replace('-', ' '))
        val candBase = diceCoeff(cleanQuery, cleanCandidate)
        val slugBase = if (cleanSlug.isNotBlank()) diceCoeff(cleanQuery, cleanSlug) else 0.0
        val useCandidateAsRef = candBase >= slugBase || cleanSlug.isBlank()
        val base = maxOf(candBase, slugBase)
        val numRef = if (useCandidateAsRef) cleanCandidate else cleanSlug
        val queryFirstNum = Regex("\\d+").find(norm(cleanQuery))?.value.orEmpty()
        val refFirstNum = Regex("\\d+").find(norm(numRef))?.value.orEmpty()
        if (queryFirstNum.isNotEmpty() && refFirstNum.isNotEmpty() && queryFirstNum != refFirstNum) return base * 0.65
        if (queryFirstNum.isNotEmpty() && refFirstNum.isEmpty()) return base * 0.65
        if (queryFirstNum.isEmpty() && refFirstNum.isNotEmpty()) {
            val n = refFirstNum.toIntOrNull()
            if (n != null && n in 2..20) return base * maxOf(0.60, 1.0 - 0.06 * (n - 1))
        }
        val isMovieQuery = Regex("\\b(movie|film|the movie)\\b", RegexOption.IGNORE_CASE).containsMatchIn(cleanQuery)
        val isMovieMatch = Regex("\\b(movie|film)\\b", RegexOption.IGNORE_CASE).containsMatchIn(cleanCandidate) ||
            cleanSlug.ifBlank { cleanCandidate }.lowercase(Locale.ROOT).let { it.contains("movie") || it.contains("film") }
        if (isMovieQuery && !isMovieMatch) return base * 0.4
        val qLen = norm(cleanQuery).length
        val sLen = norm(numRef).length
        return if (sLen > qLen * 1.6 + 4) base * 0.8 else base
    }

    /**
     * Generates clean search query variants from a single title string (mirroring `buildTitleSearchQueries`).
     */
    fun buildSearchQueries(title: String, limit: Int = 8): List<String> {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return emptyList()
        val queries = LinkedHashMap<String, String>()
        val minLen = if (trimmed.length < 3) trimmed.length else 3

        fun add(value: String?) {
            val q = value?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (q.length >= minLen) queries.putIfAbsent(q.lowercase(Locale.ROOT), q)
        }

        fun ordinal(num: String): String = when (num) {
            "1" -> "1st"
            "2" -> "2nd"
            "3" -> "3rd"
            else -> "${num}th"
        }

        add(trimmed)
        val noPossessive = trimmed.replace(Regex("[’']s\\b", RegexOption.IGNORE_CASE), "")
        val noApostrophe = trimmed.replace(Regex("[’']"), "")
        add(noPossessive)
        add(noApostrophe)
        if (trimmed.contains('+')) add(trimmed.replace("+", " "))

        val seasonExpressions = listOf(
            Regex("\\bseason\\s*$MARKER_TOKEN_PATTERN\\b", RegexOption.IGNORE_CASE),
            Regex("\\b$MARKER_TOKEN_PATTERN\\s+season\\b", RegexOption.IGNORE_CASE)
        )
        for (expr in seasonExpressions) {
            for (m in expr.findAll(trimmed)) {
                val number = markerNumber(m.groupValues[1]) ?: continue
                val base = trimmed.replace(m.value, " ").replace(Regex("\\s+"), " ").trim()
                if (base.isEmpty()) continue
                add("$base Season $number")
                add("$base ${ordinal(number)} Season")
                NUMBER_WORDS[number]?.let {
                    add("$base $it Season")
                    add("$base Season $it")
                }
                ROMAN_NUMERALS[number]?.let { add("$base Season $it") }
            }
        }

        for (m in Regex("\\bpart\\s*$MARKER_TOKEN_PATTERN\\b", RegexOption.IGNORE_CASE).findAll(trimmed)) {
            val number = markerNumber(m.groupValues[1]) ?: continue
            val base = trimmed.replace(m.value, " ").replace(Regex("\\s+"), " ").trim()
            if (base.isEmpty()) continue
            add("$base Part $number")
            add("$base ${ordinal(number)} Part")
            NUMBER_WORDS[number]?.let {
                add("$base $it Part")
                add("$base $it Cour")
            }
            add("$base ${ordinal(number)} Cour")
            add("$base Cour $number")
            ROMAN_NUMERALS[number]?.let { add("$base Part $it") }
        }

        add(trimmed.replace(NON_LETTER_OR_DIGIT, " "))
        val words = trimmed.split(Regex("\\s+"))
        if (words.size > 4) add(words.take(4).joinToString(" "))
        if (words.size > 3) add(words.take(3).joinToString(" "))

        for (seg in trimmed.split(Regex("[:\\u2013\\u2014|]"))) {
            val s = seg.trim()
            if (s.length >= 4) add(s)
        }

        val broad = trimmed
            .replace(Regex("\\b(?:season|part|cour|stage|chapter|episode)\\s*(?:\\d+|one|two|three|four|five|final)?\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(?:\\d+)(?:st|nd|rd|th)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\bthe\\s+final\\s+chapters?\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        add(broad)

        return queries.values.take(limit)
    }

    internal fun extractYear(value: String): Int? {
        val parenYear = Regex("""\(\s*((?:19|20)\d{2})\s*\)""").find(value)?.groupValues?.get(1)?.toIntOrNull()
        if (parenYear != null) return parenYear
        val trailingYear = Regex("""\b((?:19|20)\d{2})\b\s*$""").find(value.trim())?.groupValues?.get(1)?.toIntOrNull()
        return trailingYear
    }

    /**
     * Scores and ranks [candidates] against [queryTitle], rejecting conflicting season/part/spinoff markers
     * and preferring items with available episodes.
     */
    fun rankMatches(queryTitle: String, candidates: List<AnipmSearchResult>): List<AnipmSearchResult> {
        if (queryTitle.isBlank() || candidates.isEmpty()) return emptyList()
        val targets = listOf(queryTitle)
        val queryNorm = norm(queryTitle)
        val queryYear = extractYear(queryTitle)

        data class Scored(val item: AnipmSearchResult, val score: Double, val identity: Double)

        val scored = ArrayList<Scored>()
        for (item in candidates) {
            val candidateTitles = buildList {
                if (item.title.isNotBlank()) add(item.title)
                if (!item.nativeTitle.isNullOrBlank()) add(item.nativeTitle)
                for (pt in item.providerTitles) {
                    if (pt.isNotBlank()) add(pt)
                }
            }.distinct()
            val slugTitle = item.slug.replace(Regex("-[a-z0-9]{4,6}$", RegexOption.IGNORE_CASE), "").replace('-', ' ')
            val allCandidateNames = (candidateTitles + slugTitle).filter { it.isNotBlank() }.distinct()
            if (allCandidateNames.isEmpty()) continue

            val yearQualifiedExactAlias = queryYear != null &&
                (item.year == null || item.year == queryYear) &&
                allCandidateNames.any { norm(it) == queryNorm }

            if (!yearQualifiedExactAlias &&
                titleMarkersConflict(targets, candidateTitles.ifEmpty { allCandidateNames }, allowMissing = true)
            ) {
                continue
            }

            var bestLexical = 0.0
            for (cand in allCandidateNames) {
                bestLexical = maxOf(bestLexical, titleScore(queryTitle, cand, slugTitle))
            }
            val identity = titleIdentityScore(targets, allCandidateNames)
            val exactBonus = if (allCandidateNames.any { norm(it) == queryNorm }) 0.15 else 0.0
            val populatedBonus = if (item.hasAnyEpisodes) 0.08 else -0.25
            val settlarBonus = if (item.source.equals("settlar", ignoreCase = true)) 0.05 else 0.0
            val yearAdjust = when {
                queryYear == null || item.year == null -> 0.0
                item.year == queryYear -> 0.25
                else -> -0.50
            }

            if (identity >= 0.60 && bestLexical >= 0.50) {
                val combined = bestLexical * 0.65 + identity * 0.35 + exactBonus + populatedBonus + settlarBonus + yearAdjust
                scored.add(Scored(item, combined, identity))
            }
        }

        return scored.sortedWith(
            compareByDescending<Scored> { it.item.hasAnyEpisodes }
                .thenByDescending { it.score }
                .thenByDescending { it.identity }
        ).map { it.item }
    }

    /**
     * Scores and ranks [candidates] against [queryTitle], rejecting conflicting season/part/spinoff markers
     * and preferring items with available episodes.
     */
    fun pickBestMatch(queryTitle: String, candidates: List<AnipmSearchResult>): AnipmSearchResult? {
        return rankMatches(queryTitle, candidates).firstOrNull()
    }
}
