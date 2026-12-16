package com.example

import com.example.data.ganj.GanjSeedData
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
}
