package com.example

import com.example.domain.PersianAlphabet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianAlphabetTest {

    @Test
    fun alphabetContainsAll32PersianLetters() {
        assertEquals(32, PersianAlphabet.LETTERS.size)
        assertTrue(PersianAlphabet.LETTERS.contains('پ'))
        assertTrue(PersianAlphabet.LETTERS.contains('چ'))
        assertTrue(PersianAlphabet.LETTERS.contains('ژ'))
        assertTrue(PersianAlphabet.LETTERS.contains('گ'))
        assertEquals(32, PersianAlphabet.LETTERS.distinct().size)
    }

    @Test
    fun normalizesVariantsAndIgnoresDiacriticsAndPunctuation() {
        val verse = "«آسمانِ آبیِ شب، آرام است!»"
        assertEquals('ا', PersianAlphabet.firstLetter(verse))
        assertEquals('ت', PersianAlphabet.lastLetter(verse))

        val arabicVariants = "كتابِ يار در خانۀ دل"
        assertEquals('ک', PersianAlphabet.firstLetter(arabicVariants))
        assertEquals('ل', PersianAlphabet.lastLetter(arabicVariants))

        val endsWithTaMarbuta = "در این خانۀ"
        assertEquals('ه', PersianAlphabet.lastLetter(endsWithTaMarbuta))
    }

    @Test
    fun handlesPoeticCoupletsWithSlashAndNewline() {
        val couplet = "بنی آدم اعضای یک پیکرند / که در آفرینش ز یک گوهرند"
        assertEquals('ب', PersianAlphabet.firstLetter(couplet))
        assertEquals('د', PersianAlphabet.lastLetter(couplet))
    }
}
