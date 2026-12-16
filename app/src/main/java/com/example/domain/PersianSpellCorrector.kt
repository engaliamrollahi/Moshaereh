package com.example.domain

import com.example.data.ganj.PoemVerseEntity
import kotlin.math.max
import kotlin.math.min

data class SpellCorrectionResult(
    val originalText: String,
    val correctedVerse: String,
    val matchedPoet: String?,
    val matchedBook: String?,
    val wasAutoCorrected: Boolean
)

object PersianSpellCorrector {

    private val DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670\u0640]")
    private val NON_PERSIAN_SPACE_REGEX = Regex("[^\\p{IsArabic}\\s]")

    /**
     * Phonetic / common-typo normalization for Persian matching.
     * Maps homophones & lookalike letters so common user spelling errors
     * (e.g., ت/ط، س/ص/ث، ز/ذ/ض/ظ، غ/ق، ه/ح، آ/ا، ی/ي، ک/ك) match accurately.
     */
    fun phoneticNormalize(input: String): String {
        val stripped = DIACRITICS_REGEX.replace(input, "")
            .replace('\u200C', ' ')
            .replace('\u064A', 'ی')
            .replace('\u0649', 'ی')
            .replace('\u0626', 'ی')
            .replace('\u0643', 'ک')
            .replace('\u0622', 'ا')
            .replace('\u0623', 'ا')
            .replace('\u0625', 'ا')
            .replace('\u06C0', 'ه')
            .replace('\u0629', 'ه')

        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            when (ch) {
                'ط' -> sb.append('ت')
                'ص', 'ث' -> sb.append('س')
                'ذ', 'ض', 'ظ' -> sb.append('ز')
                'ق' -> sb.append('غ')
                'ح' -> sb.append('ه')
                '/' -> sb.append(' ')
                else -> if (ch in '\u0600'..'\u06FF' || ch.isWhitespace()) {
                    sb.append(ch)
                }
            }
        }
        return NON_PERSIAN_SPACE_REGEX.replace(sb.toString(), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Compares user's input against the offline Ganjoor verse database.
     * If a strong match (>= 0.72 similarity on full couplet or either hemistich) is found
     * and differs from the user's spelling, returns the authentic corrected verse from DB.
     */
    fun correctAgainstDatabase(
        userInput: String,
        verses: List<PoemVerseEntity>
    ): SpellCorrectionResult {
        val trimmed = userInput.trim()
        if (trimmed.isBlank() || verses.isEmpty()) {
            return SpellCorrectionResult(
                originalText = trimmed,
                correctedVerse = trimmed,
                matchedPoet = null,
                matchedBook = null,
                wasAutoCorrected = false
            )
        }

        val cleanExactInput = PersianAlphabet.normalizedForComparison(trimmed)
        val phoneticInput = phoneticNormalize(trimmed)
        val compactInput = phoneticInput.replace(" ", "")

        if (compactInput.length < 6) {
            return SpellCorrectionResult(
                originalText = trimmed,
                correctedVerse = trimmed,
                matchedPoet = null,
                matchedBook = null,
                wasAutoCorrected = false
            )
        }

        var bestMatch: PoemVerseEntity? = null
        var bestScore = 0.0
        var bestCorrectedText = trimmed

        for (entry in verses) {
            // 1. Exact normalized match (already spelled right -> return poet/book attribution!)
            if (entry.normalizedVerse == cleanExactInput) {
                return SpellCorrectionResult(
                    originalText = trimmed,
                    correctedVerse = entry.verse,
                    matchedPoet = entry.poetName,
                    matchedBook = entry.bookTitle,
                    wasAutoCorrected = false
                )
            }

            val entryHemistichs = entry.verse.split("/", "\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            // Exact hemistich match
            val exactHemistich = entryHemistichs.firstOrNull {
                PersianAlphabet.normalizedForComparison(it) == cleanExactInput
            }
            if (exactHemistich != null) {
                return SpellCorrectionResult(
                    originalText = trimmed,
                    correctedVerse = exactHemistich,
                    matchedPoet = entry.poetName,
                    matchedBook = entry.bookTitle,
                    wasAutoCorrected = false
                )
            }

            // 2. Fuzzy similarity against full couplet & each hemistich
            val candidateTexts = buildList {
                add(entry.verse)
                if (entryHemistichs.size > 1 && !trimmed.contains("/") && !trimmed.contains("\n")) {
                    addAll(entryHemistichs)
                }
            }

            for (candidate in candidateTexts) {
                val phoneticCandidate = phoneticNormalize(candidate)
                val compactCandidate = phoneticCandidate.replace(" ", "")
                if (compactCandidate.isEmpty()) continue

                // Quick length ratio prune to keep search super fast
                val lenRatio = min(compactInput.length, compactCandidate.length).toDouble() /
                    max(compactInput.length, compactCandidate.length).toDouble()
                if (lenRatio < 0.62) continue

                val charSim = normalizedSimilarity(compactInput, compactCandidate)
                val tokenSim = wordOverlapSimilarity(phoneticInput, phoneticCandidate)
                val combined = (charSim * 0.72) + (tokenSim * 0.28)

                if (combined > bestScore) {
                    bestScore = combined
                    bestMatch = entry
                    bestCorrectedText = candidate
                }
            }
        }

        return if (bestMatch != null && bestScore >= 0.72) {
            val exactSameText = PersianAlphabet.normalizedForComparison(bestCorrectedText) == cleanExactInput
            SpellCorrectionResult(
                originalText = trimmed,
                correctedVerse = bestCorrectedText,
                matchedPoet = bestMatch.poetName,
                matchedBook = bestMatch.bookTitle,
                wasAutoCorrected = !exactSameText
            )
        } else {
            SpellCorrectionResult(
                originalText = trimmed,
                correctedVerse = trimmed,
                matchedPoet = null,
                matchedBook = null,
                wasAutoCorrected = false
            )
        }
    }

    private fun wordOverlapSimilarity(a: String, b: String): Double {
        val tokensA = a.split(" ").filter { it.isNotBlank() }.toSet()
        val tokensB = b.split(" ").filter { it.isNotBlank() }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val intersection = tokensA.intersect(tokensB).size
        return (2.0 * intersection) / (tokensA.size + tokensB.size).toDouble()
    }

    private fun normalizedSimilarity(a: String, b: String): Double {
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
