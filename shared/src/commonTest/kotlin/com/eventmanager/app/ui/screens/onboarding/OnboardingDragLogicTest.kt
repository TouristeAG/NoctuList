package com.eventmanager.app.ui.screens.onboarding

import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingSource
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.OnboardingStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingDragLogicTest {
    private fun person(id: String, column: String = "a", order: Double = 0.0) = OnboardingPerson(
        id, OnboardingStatus.ACTIVE, column, order, true, 0L, 0L, 0L,
        OnboardingSource(OnboardingSourceKind.MANUAL), emptyMap(), emptySet(), emptyMap(), "",
    )

    /** A column whose cards are 40 px tall with 10 px between them, starting at y = 100. */
    private fun column(id: String, left: Float, right: Float, vararg cardIds: String): ColumnBounds {
        val tops = cardIds.indices.map { 100f + it * 50f }
        return ColumnBounds(id, left, right, tops, tops.map { it + 40f }, cardIds.toList())
    }

    private val a = column("a", 0f, 200f, "a1", "a2", "a3")
    private val b = column("b", 220f, 420f, "b1", "b2")
    private val c = column("c", 440f, 640f)

    @Test
    fun thePointerPicksTheColumnUnderIt() {
        assertEquals("b", dropTarget(300f, 120f, listOf(a, b, c), "x")?.columnId)
        // Gap between a (ends at 200) and b (starts at 220): 205 is nearer a, 216 nearer b.
        assertEquals("a", dropTarget(205f, 120f, listOf(a, b, c), "x")?.columnId)
        assertEquals("b", dropTarget(216f, 120f, listOf(a, b, c), "x")?.columnId)
        assertNull(dropTarget(300f, 120f, emptyList(), "x"))
    }

    @Test
    fun aPointerBeyondTheOuterColumnsIsOutsideEveryColumn() {
        assertNull(dropTarget(-10f, 120f, listOf(a, b, c), "x"))
        assertNull(dropTarget(700f, 120f, listOf(a, b, c), "x"))
    }

    @Test
    fun theIndexIsTheNumberOfCardsWhoseMiddleIsAbove() {
        // Middles of a1, a2, a3: 120, 170, 220.
        assertEquals(DropTarget("a", 0), dropTarget(100f, 50f, listOf(a), "x"))
        assertEquals(DropTarget("a", 3), dropTarget(100f, 500f, listOf(a), "x"))
        assertEquals(DropTarget("a", 2), dropTarget(100f, 195f, listOf(a), "x"))
        assertEquals(DropTarget("a", 1), dropTarget(100f, 121f, listOf(a), "x"))
    }

    @Test
    fun theDraggedCardDoesNotCountInItsOwnColumn() {
        // Over the middle of a1 while dragging a1: still the first slot.
        assertEquals(DropTarget("a", 0), dropTarget(100f, 125f, listOf(a), "a1"))
        // Below everything while dragging a2: two cards remain.
        assertEquals(DropTarget("a", 2), dropTarget(100f, 500f, listOf(a), "a2"))
    }

    @Test
    fun anEmptyColumnTakesTheCardAtIndexZero() {
        assertEquals(DropTarget("c", 0), dropTarget(500f, 900f, listOf(a, b, c), "a1"))
        assertEquals(DropTarget("c", 0), dropTarget(500f, 0f, listOf(a, b, c), "a1"))
    }

    @Test
    fun neighboursMatchTheIndex() {
        val p1 = person("p1", order = 1.0)
        val p2 = person("p2", order = 2.0)
        val p3 = person("p3", order = 3.0)
        val dragged = person("d", order = 1.5)
        val cards = listOf(p1, dragged, p2, p3)
        assertEquals(null to p1, dropNeighbours(DropTarget("a", 0), cards, "d"))
        assertEquals(p3 to null, dropNeighbours(DropTarget("a", 3), cards, "d"))
        assertEquals(p1 to p2, dropNeighbours(DropTarget("a", 1), cards, "d"))
        assertEquals(p2 to p3, dropNeighbours(DropTarget("a", 2), cards, "d"))
        for (index in 0..3) {
            val (before, after) = dropNeighbours(DropTarget("a", index), cards, "d")
            assertTrue(before?.id != "d" && after?.id != "d")
        }
        assertEquals(null to null, dropNeighbours(DropTarget("a", 0), listOf(dragged), "d"))
        // An index past the end is clamped to the end.
        assertEquals(p3 to null, dropNeighbours(DropTarget("a", 9), cards, "d"))
    }

    @Test
    fun scrollGrowsTowardsTheEdge() {
        assertEquals(0f, edgeScroll(500f, 1000f, 64f, 18f))
        assertEquals(-18f, edgeScroll(0f, 1000f, 64f, 18f))
        assertEquals(18f, edgeScroll(1000f, 1000f, 64f, 18f))
        assertEquals(-9f, edgeScroll(32f, 1000f, 64f, 18f))
        assertEquals(9f, edgeScroll(968f, 1000f, 64f, 18f))
        assertEquals(0f, edgeScroll(64f, 1000f, 64f, 18f))
        assertEquals(0f, edgeScroll(936f, 1000f, 64f, 18f))
        // Beyond the viewport the speed stays at its maximum.
        assertEquals(-18f, edgeScroll(-40f, 1000f, 64f, 18f))
        assertEquals(18f, edgeScroll(1040f, 1000f, 64f, 18f))
    }

    @Test
    fun aSlotAmongVisibleCardsMapsToTheFullList() {
        val full = listOf("p1", "p2", "p3", "p4", "p5", "p6").map { person(it) }
        // Only p3 and p4 are composed (the rest scrolled out). Below p4: before p4, after p5.
        val below = fullListTarget(DropTarget("a", 2), listOf("p3", "p4"), full, "x")
        assertEquals(DropTarget("a", 4), below)
        assertEquals(full[3] to full[4], dropNeighbours(below, full, "x"))
        // Above p3: before p2, after p3.
        val above = fullListTarget(DropTarget("a", 0), listOf("p3", "p4"), full, "x")
        assertEquals(full[1] to full[2], dropNeighbours(above, full, "x"))
    }

    @Test
    fun aFilteredColumnPlacesTheCardNextToTheVisibleOne() {
        val full = listOf("p1", "p2", "p3", "p4").map { person(it) }
        // The search shows p1 and p3 only. Between them: before p1, after p2 (its real follower).
        val between = fullListTarget(DropTarget("a", 1), listOf("p1", "p3"), full, "x")
        assertEquals(full[0] to full[1], dropNeighbours(between, full, "x"))
        // Above p3 alone shown: before p2, after p3.
        val top = fullListTarget(DropTarget("a", 0), listOf("p3"), full, "x")
        assertEquals(full[1] to full[2], dropNeighbours(top, full, "x"))
        // Nothing shown in the column: the top of the full list.
        assertEquals(DropTarget("a", 0), fullListTarget(DropTarget("a", 0), emptyList(), full, "x"))
    }

    @Test
    fun theDraggedCardIsLeftOutOfTheMapping() {
        val full = listOf("p1", "d", "p2", "p3").map { person(it) }
        // Visible ids as the hit-test gives them: the dragged card is never among them.
        val t = fullListTarget(DropTarget("a", 1), listOf("p1", "p2"), full, "d")
        assertEquals(full[0] to full[2], dropNeighbours(t, full, "d"))
    }

    @Test
    fun droppingBackInPlaceChangesNothing() {
        val full = listOf("p1", "d", "p2").map { person(it) }
        assertTrue(dropKeepsPlace(DropTarget("a", 1), "a", full, "d"))
        assertFalse(dropKeepsPlace(DropTarget("a", 0), "a", full, "d"))
        assertFalse(dropKeepsPlace(DropTarget("b", 1), "a", full, "d"))
    }

    @Test
    fun severalDraggedCardsAreAllLeftOutOfTheSlot() {
        // Dragging a1 and a3 over a: only a2 counts. Its middle is at 170.
        assertEquals(DropTarget("a", 0), dropTarget(100f, 160f, listOf(a), setOf("a1", "a3")))
        assertEquals(DropTarget("a", 1), dropTarget(100f, 500f, listOf(a), setOf("a1", "a3")))
        // The single-card form gives the same answer as a set of one.
        for (y in listOf(50f, 125f, 195f, 500f)) {
            assertEquals(dropTarget(100f, y, listOf(a), "a2"), dropTarget(100f, y, listOf(a), setOf("a2")))
        }
    }

    @Test
    fun neighboursSkipEveryDraggedCard() {
        val full = listOf("p1", "d1", "p2", "d2", "p3").map { person(it) }
        val dragged = setOf("d1", "d2")
        assertEquals(full[0] to full[2], dropNeighbours(DropTarget("a", 1), full, dragged))
        assertEquals(full[4] to null, dropNeighbours(DropTarget("a", 3), full, dragged))
        // Only p1 and p3 on screen: below p1 is right after p1 in the list without the dragged ones.
        val t = fullListTarget(DropTarget("a", 1), listOf("p1", "p3"), full, dragged)
        assertEquals(full[0] to full[2], dropNeighbours(t, full, dragged))
    }

    @Test
    fun aGroupDroppedWhereItAlreadyIsChangesNothing() {
        val full = listOf("p1", "d1", "d2", "p2").map { person(it) }
        assertTrue(dropKeepsPlace(DropTarget("a", 1), full, listOf("d1", "d2")))
        assertFalse(dropKeepsPlace(DropTarget("a", 0), full, listOf("d1", "d2")))
        // Gathering two cards that were apart is a change.
        val apart = listOf("d1", "p1", "d2").map { person(it) }
        assertFalse(dropKeepsPlace(DropTarget("a", 0), apart, listOf("d1", "d2")))
        // A card of the group coming from another column is a change.
        assertFalse(dropKeepsPlace(DropTarget("a", 1), full, listOf("d1", "d2", "x")))
        // One card: the same rule as before.
        val one = listOf("p1", "d", "p2").map { person(it) }
        assertTrue(dropKeepsPlace(DropTarget("a", 1), one, listOf("d")))
        assertFalse(dropKeepsPlace(DropTarget("a", 2), one, listOf("d")))
    }

    @Test
    fun aConsumedLiftIsACancelNotADrop() {
        assertEquals(DragStep.DROP, dragStep(previousPressed = true, pressed = false, consumed = false))
        // Compose's synthetic cancel: every pointer lifted, already consumed.
        assertEquals(DragStep.CANCEL, dragStep(previousPressed = true, pressed = false, consumed = true))
        assertEquals(DragStep.MOVE, dragStep(previousPressed = true, pressed = true, consumed = false))
        assertEquals(DragStep.MOVE, dragStep(previousPressed = true, pressed = true, consumed = true))
    }
}
