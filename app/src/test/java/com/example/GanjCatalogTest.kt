package com.example

import com.example.data.ganj.GanjSeedData
import com.example.data.ganj.GanjVerseSeedData
import com.example.domain.PersianAlphabet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GanjCatalogTest {

    @Test
    fun `seed catalog contains Ganjoor poets and valid book links`() {
        val poets = GanjSeedData.buildSeedPoets()
        val books = GanjSeedData.buildSeedBooks()

        assertTrue("Expected at least 80 Ganjoor poets", poets.size >= 80)
        assertTrue("Expected at least 200 books", books.size >= 200)
        assertTrue(
            "Every poet should have a Ganjoor image URL",
            poets.all { it.imageUrl.startsWith("https://api.ganjoor.net/api/ganjoor/poet/image/") }
        )

        val poetIds = poets.map { it.id }.toSet()
        assertEquals("Poet IDs must be unique", poets.size, poetIds.size)
        assertTrue("Every book must link to an existing poet", books.all { it.poetId in poetIds })

        val hafez = checkNotNull(poets.firstOrNull { it.name == "حافظ" }) { "Expected Hafez in catalog" }
        assertTrue("Expected Hafez books", books.any { it.poetId == hafez.id && it.title.contains("غزلیات") })

        val saadi = checkNotNull(poets.firstOrNull { it.name == "سعدی" }) { "Expected Saadi in catalog" }
        assertTrue(
            "Expected Bostan and Golestan",
            books.any { it.poetId == saadi.id && it.title.contains("بوستان") } &&
                books.any { it.poetId == saadi.id && it.title.contains("گلستان") }
        )
    }

    @Test
    fun `offline verse seed covers all 32 Persian alphabet letters`() {
        val verses = GanjVerseSeedData.buildSeedVerses()
        val coveredStartLetters = verses.map { it.startLetter }.toSet()

        assertTrue("Expected over 120 offline verses", verses.size >= 120)
        for (letter in PersianAlphabet.LETTERS) {
            assertTrue(
                "Missing offline seed verses starting with $letter",
                letter.toString() in coveredStartLetters
            )
        }
    }
}

