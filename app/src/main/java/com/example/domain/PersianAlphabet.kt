package com.example.domain

/**
 * Canonical 32-letter Persian alphabet and verse boundary letter extraction utilities.
 */
object PersianAlphabet {

    /**
     * All 32 letters of the Persian alphabet in traditional order.
     */
    val LETTERS: List<Char> = listOf(
        'ا', 'ب', 'پ', 'ت', 'ث', 'ج', 'چ', 'ح',
        'خ', 'د', 'ذ', 'ر', 'ز', 'ژ', 'س', 'ش',
        'ص', 'ض', 'ط', 'ظ', 'ع', 'غ', 'ف', 'ق',
        'ک', 'گ', 'ل', 'م', 'ن', 'و', 'ه', 'ی'
    )

    private val LETTER_SET: Set<Char> = LETTERS.toSet()

    private val LETTER_NAMES: Map<Char, String> = mapOf(
        'ا' to "الف",
        'ب' to "ب",
        'پ' to "پ",
        'ت' to "ت",
        'ث' to "ث",
        'ج' to "جیم",
        'چ' to "چ",
        'ح' to "ح",
        'خ' to "خ",
        'د' to "دال",
        'ذ' to "ذال",
        'ر' to "ر",
        'ز' to "ز",
        'ژ' to "ژ",
        'س' to "سین",
        'ش' to "شین",
        'ص' to "صاد",
        'ض' to "ضاد",
        'ط' to "طا",
        'ظ' to "ظا",
        'ع' to "عین",
        'غ' to "غین",
        'ف' to "ف",
        'ق' to "قاف",
        'ک' to "کاف",
        'گ' to "گاف",
        'ل' to "لام",
        'م' to "میم",
        'ن' to "نون",
        'و' to "واو",
        'ه' to "ه",
        'ی' to "ی"
    )

    fun displayName(letter: Char): String {
        val canonical = normalizeChar(letter) ?: letter
        return LETTER_NAMES[canonical] ?: canonical.toString()
    }

    /**
     * Maps Arabic/Persian character variants (آ، أ، إ، ي، ك، ۀ، ة، ؤ، ئ، ...)
     * into one of the 32 canonical Persian letters, or returns null for diacritics/punctuation.
     */
    fun normalizeChar(ch: Char): Char? {
        return when (ch) {
            'آ', 'أ', 'إ', 'ٱ', 'ء' -> 'ا'
            'ك' -> 'ک'
            'ي', 'ى', 'ئ', 'ی' -> 'ی'
            'ۀ', 'ة', 'ھ', 'ه' -> 'ه'
            'ؤ', 'و' -> 'و'
            else -> if (ch in LETTER_SET) ch else null
        }
    }

    /**
     * Extracts only canonical Persian letters from a verse (stripping spaces, ZWNJ,
     * harakat/diacritics, tatweel, and punctuation).
     */
    fun extractCanonicalLetters(text: String): String {
        val sb = StringBuilder()
        for (ch in text) {
            val normalized = normalizeChar(ch)
            if (normalized != null) {
                sb.append(normalized)
            }
        }
        return sb.toString()
    }

    /**
     * Returns the canonical starting letter (from the 32 Persian letters) of the verse,
     * or null if no Persian letter is present.
     */
    fun firstLetter(verse: String): Char? {
        for (ch in verse) {
            val normalized = normalizeChar(ch)
            if (normalized != null) return normalized
        }
        return null
    }

    /**
     * Returns the canonical ending letter (from the 32 Persian letters) of the verse,
     * or null if no Persian letter is present.
     */
    fun lastLetter(verse: String): Char? {
        for (i in verse.length - 1 downTo 0) {
            val normalized = normalizeChar(verse[i])
            if (normalized != null) return normalized
        }
        return null
    }

    /**
     * Normalizes whitespace and line breaks for duplicate comparison.
     */
    fun normalizedForComparison(verse: String): String = extractCanonicalLetters(verse)

    fun randomLetter(excluding: Char? = null): Char {
        val candidates = if (excluding != null) LETTERS.filter { it != excluding } else LETTERS
        return candidates.random()
    }
}
