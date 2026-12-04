package com.eventmanager.app.data.cloakroom

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloakroomNumberListTest {
    private fun empty(number: Int) = CloakroomTransitions.newNumber("org", "Groove", number, 10L)
    private fun active(number: Int) = CloakroomTransitions.assign(empty(number), "04A31F" + number.toString(16).padStart(2, '0').uppercase(), 20L)

    @Test
    fun oneNumber() {
        assertEquals(listOf(37), parseCloakroomNumbers(" 37 "))
    }

    @Test
    fun severalNumbersWithAnySeparator() {
        assertEquals(listOf(4, 12, 30), parseCloakroomNumbers("12, 4;30"))
        assertEquals(listOf(4, 12, 30), parseCloakroomNumbers("4 12 30"))
        assertEquals(listOf(4, 12, 30), parseCloakroomNumbers("4.12.30"))
    }

    @Test
    fun rangesAloneMixedAndBackwards() {
        assertEquals((1..10).toList(), parseCloakroomNumbers("1-10"))
        assertEquals(listOf(4, 12, 20, 21, 22), parseCloakroomNumbers("4, 12, 20 - 22"))
        assertEquals(listOf(3, 4, 5), parseCloakroomNumbers("5–3"))
        assertEquals(listOf(1, 2, 3, 9), parseCloakroomNumbers("1-3-9"))
    }

    @Test
    fun repeatedNumbersCountOnce() {
        assertEquals(listOf(4, 5, 6), parseCloakroomNumbers("4-6, 5, 5"))
    }

    @Test
    fun unfinishedTypingKeepsWhatIsThere() {
        assertEquals(listOf(12), parseCloakroomNumbers("12-"))
        assertEquals(listOf(12), parseCloakroomNumbers("12,"))
        assertTrue(parseCloakroomNumbers("").isEmpty())
        assertTrue(parseCloakroomNumbers("-, ").isEmpty())
    }

    @Test
    fun numbersOutOfBoundsAreDropped() {
        assertTrue(parseCloakroomNumbers("0").isEmpty())
        assertTrue(parseCloakroomNumbers("10000").isEmpty())
        assertTrue(parseCloakroomNumbers("99999999999999999999").isEmpty())
        assertEquals(listOf(9998, 9999), parseCloakroomNumbers("9998-20000"))
        assertEquals(listOf(1, 2), parseCloakroomNumbers("0-2"))
    }

    @Test
    fun formatGroupsRuns() {
        assertEquals("4, 12, 20-25", formatCloakroomNumbers(listOf(25, 4, 20, 21, 22, 23, 24, 12)))
        assertEquals("7-8", formatCloakroomNumbers(listOf(7, 8, 8)))
        assertEquals("", formatCloakroomNumbers(emptyList()))
    }

    @Test
    fun formatThenParseGivesTheSameNumbers() {
        val numbers = listOf(1, 2, 3, 7, 9, 10, 40)
        assertEquals(numbers, parseCloakroomNumbers(formatCloakroomNumbers(numbers)))
    }

    @Test
    fun selectionKeepsCardsInUseAndListsTheRest() {
        val lost = CloakroomTransitions.declareLost(active(38), "", 100L)!!
        val cards = listOf(empty(36), active(37), lost, active(39), active(40))
        val selection = cloakroomLossSelection(cards, "36-40, 99")
        assertEquals(listOf(37, 39, 40), selection.cards.map { it.number })
        assertEquals(listOf(36, 38, 99), selection.skipped)
    }

    @Test
    fun selectionOfNothing() {
        val selection = cloakroomLossSelection(listOf(active(37)), "")
        assertTrue(selection.cards.isEmpty())
        assertTrue(selection.skipped.isEmpty())
    }

    @Test
    fun selectingAndUnselectingRewritesTheList() {
        assertEquals("4", setCloakroomNumberSelected("", 4, selected = true))
        assertEquals("4-6", setCloakroomNumberSelected("4, 6", 5, selected = true))
        assertEquals("1-4, 6-10", setCloakroomNumberSelected("1-10", 5, selected = false))
        assertEquals("", setCloakroomNumberSelected("7", 7, selected = false))
        assertEquals("3, 8", setCloakroomNumberSelected("8 3", 3, selected = true))
    }
}
