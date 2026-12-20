package com.eventmanager.app.ui.screens.onboarding

import com.eventmanager.app.onboarding.OnboardingPerson
import kotlin.math.abs

/** Bounds in the board's own coordinates, in pixels. */
data class ColumnBounds(
    val columnId: String,
    val left: Float,
    val right: Float,
    val cardTops: List<Float>,
    val cardBottoms: List<Float>,
    val cardIds: List<String>,
)

/** Where the dragged cards would land. */
data class DropTarget(val columnId: String, val index: Int) // index among the column's cards WITHOUT the dragged ones

/**
 * The column under [pointerX] (or, in a gap, the nearer of the two), and the slot under [pointerY]:
 * the number of cards, the dragged one left out, whose middle is above the pointer. A pointer left
 * of the first column or right of the last one is outside every column: null.
 */
fun dropTarget(pointerX: Float, pointerY: Float, columns: List<ColumnBounds>, draggedId: String): DropTarget? =
    dropTarget(pointerX, pointerY, columns, setOf(draggedId))

/** [dropTarget] for several dragged cards: none of [draggedIds] counts in the slot. */
fun dropTarget(pointerX: Float, pointerY: Float, columns: List<ColumnBounds>, draggedIds: Set<String>): DropTarget? {
    if (columns.isEmpty()) return null
    val left = columns.minOf { it.left }
    val right = columns.maxOf { it.right }
    if (pointerX < left || pointerX > right) return null
    val column = columns.firstOrNull { pointerX >= it.left && pointerX <= it.right }
        ?: columns.minBy { minOf(abs(pointerX - it.left), abs(pointerX - it.right)) }
    var index = 0
    for (i in column.cardIds.indices) {
        if (column.cardIds[i] in draggedIds) continue
        val middle = (column.cardTops[i] + column.cardBottoms[i]) / 2f
        if (middle < pointerY) index++
    }
    return DropTarget(column.columnId, index)
}

/** Neighbours of the drop, for OnboardingService.movePerson. */
fun dropNeighbours(target: DropTarget, cards: List<OnboardingPerson>, draggedId: String): Pair<OnboardingPerson?, OnboardingPerson?> =
    dropNeighbours(target, cards, setOf(draggedId))

/** Neighbours of a drop of several cards, for OnboardingService.movePeople: none of them is one of [draggedIds]. */
fun dropNeighbours(target: DropTarget, cards: List<OnboardingPerson>, draggedIds: Set<String>): Pair<OnboardingPerson?, OnboardingPerson?> {
    val rest = cards.filter { it.id !in draggedIds }
    val index = target.index.coerceIn(0, rest.size)
    return rest.getOrNull(index - 1) to rest.getOrNull(index)
}

/** Pixels per frame to scroll the board: negative near the left edge, positive near the right, 0 elsewhere. */
fun edgeScroll(pointerX: Float, viewportWidth: Float, edge: Float, maxSpeed: Float): Float {
    if (edge <= 0f || viewportWidth <= 0f) return 0f
    return when {
        pointerX < edge -> -maxSpeed * ((edge - pointerX) / edge).coerceAtMost(1f)
        pointerX > viewportWidth - edge -> maxSpeed * ((pointerX - (viewportWidth - edge)) / edge).coerceAtMost(1f)
        else -> 0f
    }
}

/**
 * Turns a slot among the cards on screen ([visibleIds], in order, the dragged card left out) into a
 * slot of the column's full list [cards]. The screen may show only some cards: the rest are scrolled
 * out of the column, or hidden by the search. The card lands next to the visible card the pointer
 * is beside: right after the one above the slot, or right before the first visible one.
 */
internal fun fullListTarget(
    target: DropTarget,
    visibleIds: List<String>,
    cards: List<OnboardingPerson>,
    draggedId: String,
): DropTarget = fullListTarget(target, visibleIds, cards, setOf(draggedId))

/** [fullListTarget] for several dragged cards. */
internal fun fullListTarget(
    target: DropTarget,
    visibleIds: List<String>,
    cards: List<OnboardingPerson>,
    draggedIds: Set<String>,
): DropTarget {
    val rest = cards.filter { it.id !in draggedIds }
    val shown = visibleIds.filter { it !in draggedIds }
    if (shown.isEmpty()) return DropTarget(target.columnId, 0)
    val index = target.index.coerceIn(0, shown.size)
    val fullIndex = if (index > 0) {
        val above = rest.indexOfFirst { it.id == shown[index - 1] }
        if (above < 0) rest.size else above + 1
    } else {
        val below = rest.indexOfFirst { it.id == shown[0] }
        if (below < 0) 0 else below
    }
    return DropTarget(target.columnId, fullIndex)
}

/** True when a drop at [target] (a slot of the full list [cards]) leaves the card where it already is. */
internal fun dropKeepsPlace(target: DropTarget, fromColumnId: String, cards: List<OnboardingPerson>, draggedId: String): Boolean {
    if (target.columnId != fromColumnId) return false
    val current = cards.indexOfFirst { it.id == draggedId }
    return current >= 0 && current == target.index
}

/**
 * True when dropping [draggedIds], in this order, at [target] (a slot of the target column's full list
 * [cards]) leaves the column as it is: every card is already there, together, in this order, at that slot.
 */
internal fun dropKeepsPlace(target: DropTarget, cards: List<OnboardingPerson>, draggedIds: List<String>): Boolean {
    val ids = cards.map { it.id }
    if (draggedIds.isEmpty() || !ids.containsAll(draggedIds)) return false
    val dragged = draggedIds.toSet()
    val rest = ids.filter { it !in dragged }
    val index = target.index.coerceIn(0, rest.size)
    return rest.take(index) + draggedIds + rest.drop(index) == ids
}

/** What one pointer change does to a running drag. */
internal enum class DragStep { MOVE, DROP, CANCEL }

/**
 * A change that lifts the pointer drops the card, unless it reached the drag already consumed: that
 * is how Compose reports a platform cancel (all pointers lifted, consumed), and a cancel writes
 * nothing. A real release reaches the drag unconsumed, because the card's children never saw its
 * down. A change that does not lift the pointer moves the card.
 */
internal fun dragStep(previousPressed: Boolean, pressed: Boolean, consumed: Boolean): DragStep = when {
    !(previousPressed && !pressed) -> DragStep.MOVE
    consumed -> DragStep.CANCEL
    else -> DragStep.DROP
}
