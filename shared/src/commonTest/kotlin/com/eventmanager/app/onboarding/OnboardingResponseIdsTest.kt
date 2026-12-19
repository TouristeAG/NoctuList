package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingResponseIdsTest {
    @Test
    fun aTimestampRowUsesItsFirstCell() {
        assertEquals(listOf("12/12/2026 14:02:11"), tableResponseIds(listOf(listOf("12/12/2026 14:02:11", "Léa"))))
    }

    @Test
    fun aRowWithoutTimestampUsesItsHash() {
        val row = listOf("Léa", "Martin")
        assertEquals(listOf(rowHash(row)), tableResponseIds(listOf(row)))
    }

    @Test
    fun twoRowsWithTheSameTimestampGetDistinctIds() {
        val t = "12/12/2026 14:02:11"
        val rows = listOf(listOf(t, "A"), listOf(t, "B"), listOf(t, "C"))
        assertEquals(listOf(t, "$t#2", "$t#3"), tableResponseIds(rows))
    }

    @Test
    fun oneOddRowDoesNotChangeTheOtherIds() {
        val r1 = listOf("12/12/2026 14:02:11", "A")
        val r3 = listOf("12/12/2026 15:00:00", "C")
        val without = tableResponseIds(listOf(r1, r3))
        val with = tableResponseIds(listOf(r1, listOf("à rappeler", "B"), r3))
        assertEquals(without[0], with[0])
        assertEquals(without[1], with[2])
    }

    @Test
    fun twoIdenticalRowsWithoutTimestampAreOneResponse() {
        val row = listOf("Léa", "Martin")
        val ids = tableResponseIds(listOf(row, row))
        assertEquals(ids[0], ids[1])
    }

    @Test
    fun anEmptyRowHasNoId() {
        assertEquals(listOf(""), tableResponseIds(listOf(listOf("", "  "))))
    }

    @Test
    fun aSheetIsTimestampedWhenEmptyOrWhenARowIs() {
        assertTrue(tableIsTimestamped(emptyList()))
        assertTrue(tableIsTimestamped(listOf(listOf("Léa"), listOf("12/12/2026 14:02:11", "x"))))
        assertFalse(tableIsTimestamped(listOf(listOf("Léa"), listOf("Max"))))
    }

    @Test
    fun aGeneratedSuffixNeverCollidesWithARealId() {
        val t = "12/12/2026 14:02:11"
        assertEquals(listOf(t, "$t#2", "$t#2#2"), tableResponseIds(listOf(listOf(t), listOf(t), listOf("$t#2"))))
        assertEquals(listOf("$t#2", t, "$t#3"), tableResponseIds(listOf(listOf("$t#2"), listOf(t), listOf(t))))
    }

    @Test
    fun noBreakSpaceAndBomAreWhitespaceForIds() {
        val t = "12/12/2026 14:02:11"
        assertEquals(listOf(t), tableResponseIds(listOf(listOf("\uFEFF$t", "x"))))
        assertEquals(rowHash(listOf("Léa", "Martin")), rowHash(listOf("\u00A0Léa\u00A0", "Martin")))
        assertEquals(listOf(""), tableResponseIds(listOf(listOf("\u00A0", "\u001F"))))
    }
}
