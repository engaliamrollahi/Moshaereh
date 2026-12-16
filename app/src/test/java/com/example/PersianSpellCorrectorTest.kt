package com.example

import com.example.data.ganj.GanjVerseSeedData
import com.example.domain.PersianSpellCorrector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianSpellCorrectorTest {

    private val seedVerses = GanjVerseSeedData.buildSeedVerses()

    @Test
    fun `auto corrects common Persian homophone and typo errors from database`() {
        // Common typos: "بنام ... خرت ... برنگزرد"
        val result = PersianSpellCorrector.correctAgainstDatabase(
            userInput = "بنام خداوند جان و خرت / کزین برتر اندیشه برنگزرد",
            verses = seedVerses
        )

        assertTrue("Expected typo to be auto-corrected", result.wasAutoCorrected)
        assertEquals(
            "به نام خداوند جان و خرد / کزین برتر اندیشه برنگذرد",
            result.correctedVerse
        )
        assertEquals("فردوسی", result.matchedPoet)
    }

    @Test
    fun `auto corrects phonetic single hemistich typo`() {
        val result = PersianSpellCorrector.correctAgainstDatabase(
            userInput = "بشنو از نی چون هکایت میکند",
            verses = seedVerses
        )

        assertTrue("Expected single hemistich typo to be auto-corrected", result.wasAutoCorrected)
        assertEquals("بشنو از نی چون حکایت می‌کند", result.correctedVerse)
        assertEquals("مولانا", result.matchedPoet)
    }

    @Test
    fun `does not alter already correct verse`() {
        val exact = "بنی آدم اعضای یک پیکرند / که در آفرینش ز یک گوهرند"
        val result = PersianSpellCorrector.correctAgainstDatabase(
            userInput = exact,
            verses = seedVerses
        )

        assertFalse("Exact verse should not be flagged as auto-corrected", result.wasAutoCorrected)
        assertEquals(exact, result.correctedVerse)
        assertEquals("سعدی", result.matchedPoet)
    }

    @Test
    fun `leaves unrelated original verse unchanged`() {
        val custom = "در شب تاریک دل از عشق تو روشن شود / هر که نامت بر زبان آورد خرم شود"
        val result = PersianSpellCorrector.correctAgainstDatabase(
            userInput = custom,
            verses = seedVerses
        )

        assertFalse("Unrelated verse should remain unchanged", result.wasAutoCorrected)
        assertEquals(custom, result.correctedVerse)
    }
}
