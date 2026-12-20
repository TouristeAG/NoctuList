package com.eventmanager.app.ui.screens.onboarding

import com.eventmanager.app.onboarding.BoardColumn
import com.eventmanager.app.onboarding.OnboardingColumn
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingSource
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.OnboardingStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OnboardingSelectionTest {
    private fun person(id: String, column: String = "a") = OnboardingPerson(
        id, OnboardingStatus.ACTIVE, column, 0.0, true, 0L, 0L, 0L,
        OnboardingSource(OnboardingSourceKind.MANUAL), emptyMap(), emptySet(), emptyMap(), "",
    )

    private fun col(id: String, vararg ids: String) = BoardColumn(OnboardingColumn(id, id), ids.map { person(it, id) })

    private val board = listOf(col("a", "a1", "a2", "a3"), col("b", "b1", "b2"), col("c"))

    @Test
    fun selectingStartsTheModeWithThatCard() {
        val s = BoardSelection.NONE.start("a2")
        assertTrue(s.active)
        assertEquals(setOf("a2"), s.ids)
        assertFalse(BoardSelection.NONE.active)
    }

    @Test
    fun aClickTogglesOnlyInTheMode() {
        val s = BoardSelection.NONE.start("a1").toggle("b1")
        assertEquals(setOf("a1", "b1"), s.ids)
        val off = s.toggle("a1").toggle("b1")
        // Nothing left selected: the mode stays.
        assertTrue(off.active)
        assertTrue(off.ids.isEmpty())
        assertSame(BoardSelection.NONE, BoardSelection.NONE.toggle("a1"))
    }

    @Test
    fun selectAllAddsAColumnAndEntersTheMode() {
        val fromNone = BoardSelection.NONE.addAll(listOf("b1", "b2"))
        assertTrue(fromNone.active)
        assertEquals(setOf("b1", "b2"), fromNone.ids)
        assertEquals(setOf("a1", "b1", "b2"), BoardSelection.NONE.start("a1").addAll(listOf("b1", "b2")).ids)
    }

    @Test
    fun idsThatLeftTheBoardAreDropped() {
        val s = BoardSelection.NONE.start("a1").toggle("b1").toggle("gone")
        val pruned = s.pruned(setOf("a1", "b1", "b2"))
        assertEquals(setOf("a1", "b1"), pruned.ids)
        assertTrue(pruned.active)
        // Nothing to drop: the same value, so no recomposition.
        assertSame(pruned, pruned.pruned(setOf("a1", "b1")))
        assertSame(BoardSelection.NONE, BoardSelection.NONE.pruned(emptySet()))
    }

    @Test
    fun theSelectionFollowsTheBoardOrder() {
        val ids = setOf("b2", "a3", "a1", "b1")
        assertEquals(listOf("a1", "a3", "b1", "b2"), selectedInBoardOrder(ids, board).map { it.id })
        assertTrue(selectedInBoardOrder(emptySet(), board).isEmpty())
    }

    @Test
    fun aSelectedCardDragsTheWholeSelection() {
        val s = BoardSelection.NONE.start("b2").toggle("a1")
        assertEquals(listOf("a1", "b2"), dragGroup(board[1].cards[1], s, board).map { it.id })
        // An unselected card in the mode moves alone.
        assertEquals(listOf("a2"), dragGroup(board[0].cards[1], s, board).map { it.id })
        // Outside the mode a drag is one card.
        assertEquals(listOf("a1"), dragGroup(board[0].cards[0], BoardSelection.NONE, board).map { it.id })
    }

    @Test
    fun aMoveByTheMenuLeavesTheCardsAlreadyThere() {
        val chosen = selectedInBoardOrder(setOf("a1", "b1", "a3"), board)
        assertEquals(listOf("a1", "a3"), bulkMovers(chosen, "b", board).map { it.id })
        assertEquals(listOf("a1", "a3", "b1"), bulkMovers(chosen, "c", board).map { it.id })
    }

    @Test
    fun failuresStaySelected() {
        assertSame(BoardSelection.NONE, BoardSelection.NONE.withFailed(emptyList()))
        val failed = BoardSelection.NONE.withFailed(listOf("a1", "b2"))
        assertTrue(failed.active)
        assertEquals(setOf("a1", "b2"), failed.ids)
        // A selection started meanwhile keeps its cards and gets the failed ones.
        assertEquals(setOf("c1", "a1"), BoardSelection.NONE.start("c1").withFailed(listOf("a1")).ids)
    }
}
