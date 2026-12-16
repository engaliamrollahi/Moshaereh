package com.example.data

import com.example.data.ganj.GanjRepository
import com.example.data.ganj.PoemVerseEntity
import com.example.domain.PersianAlphabet

class OfflinePoetryRepository(
    private val ganjRepository: GanjRepository
) {

    suspend fun generateOpeningVerse(
        startLetter: Char,
        selectedPoetId: Int?,
        selectedBookTitle: String?
    ): OpeningVerseResult {
        val candidates = findCandidates(
            requiredLetter = startLetter,
            previousVerses = emptyList(),
            selectedPoetId = selectedPoetId,
            selectedBookTitle = selectedBookTitle
        )
        val picked = candidates.randomOrNull()
            ?: throw IllegalStateException("بیتی با حرف «$startLetter» در گنجینه آفلاین یافت نشد.")
        return OpeningVerseResult(
            verse = picked.verse,
            poet = picked.poetName,
            book = picked.bookTitle
        )
    }

    suspend fun validateAndReply(
        userVerse: String,
        expectedAiStartLetter: Char,
        previousVerses: List<String>,
        detectedPoetFromDb: String?,
        detectedBookFromDb: String?,
        selectedPoetId: Int?,
        selectedBookTitle: String?
    ): UserSubmitAiResult {
        val persianWords = userVerse.trim()
            .split(Regex("[\\s/\\n]+"))
            .filter { token -> token.any { it in '\u0600'..'\u06FF' } }

        if (persianWords.size < 2) {
            return UserSubmitAiResult(
                isValidVerse = false,
                validationMessage = "لطفاً دست‌کم یک مصراع کامل فارسی (حداقل دو واژه) وارد کنید.",
                correctedUserVerse = "",
                detectedPoet = "",
                detectedBook = "",
                isFullCouplet = false,
                aiVerse = "",
                aiPoet = "",
                aiBook = ""
            )
        }

        val candidates = findCandidates(
            requiredLetter = expectedAiStartLetter,
            previousVerses = previousVerses + userVerse,
            selectedPoetId = selectedPoetId,
            selectedBookTitle = selectedBookTitle
        )
        val picked = candidates.randomOrNull()

        return UserSubmitAiResult(
            isValidVerse = true,
            validationMessage = "",
            correctedUserVerse = userVerse,
            detectedPoet = detectedPoetFromDb?.takeIf { it.isNotBlank() } ?: "سروده کاربر",
            detectedBook = detectedBookFromDb.orEmpty(),
            isFullCouplet = userVerse.contains("/") || userVerse.contains("\n"),
            aiVerse = picked?.verse.orEmpty(),
            aiPoet = picked?.poetName ?: "گنجینه آفلاین",
            aiBook = picked?.bookTitle.orEmpty()
        )
    }

    suspend fun generateHint(
        requiredLetter: Char,
        previousVerses: List<String>,
        selectedPoetId: Int?,
        selectedBookTitle: String?
    ): HintAiResult {
        val candidates = findCandidates(
            requiredLetter = requiredLetter,
            previousVerses = previousVerses,
            selectedPoetId = selectedPoetId,
            selectedBookTitle = selectedBookTitle
        )
        val picked = candidates.randomOrNull()
            ?: return HintAiResult(
                clue = "بیتی با حرف «$requiredLetter» (${PersianAlphabet.displayName(requiredLetter)}) در ذهنتان مرور کنید.",
                suggestedVerse = "",
                poet = "گنجینه آفلاین",
                book = ""
            )
        val firstWords = picked.verse.split(Regex("\\s+")).take(2).joinToString(" ")
        return HintAiResult(
            clue = "بیتی از ${picked.poetName} (${picked.bookTitle}) که با «$firstWords...» آغاز می‌شود.",
            suggestedVerse = picked.verse,
            poet = picked.poetName,
            book = picked.bookTitle
        )
    }

    private suspend fun findCandidates(
        requiredLetter: Char,
        previousVerses: List<String>,
        selectedPoetId: Int?,
        selectedBookTitle: String?
    ): List<PoemVerseEntity> {
        val usedNormalized = previousVerses
            .map { PersianAlphabet.normalizedForComparison(it) }
            .toSet()

        val allByLetter = ganjRepository.getVersesByStartLetter(requiredLetter)
            .filter { PersianAlphabet.normalizedForComparison(it.verse) !in usedNormalized }

        if (allByLetter.isEmpty()) return emptyList()

        // 1. Exact poet + book match if scoped
        if (selectedPoetId != null && !selectedBookTitle.isNullOrBlank()) {
            val bookMatches = allByLetter.filter {
                it.poetId == selectedPoetId && it.bookTitle == selectedBookTitle
            }
            if (bookMatches.isNotEmpty()) return bookMatches
        }

        // 2. Selected poet across all their books
        if (selectedPoetId != null) {
            val poetMatches = allByLetter.filter { it.poetId == selectedPoetId }
            if (poetMatches.isNotEmpty()) return poetMatches
        }

        // 3. Fallback to any poet in offline DB so the game never deadlocks
        return allByLetter
    }
}
