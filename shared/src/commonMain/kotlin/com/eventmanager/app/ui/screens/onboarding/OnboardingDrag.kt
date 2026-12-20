package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.onboarding.BoardColumn
import com.eventmanager.app.onboarding.OnboardingPerson
import kotlinx.coroutines.isActive
import kotlin.math.min

/** Auto-scroll: the band along an edge where the board scrolls, and its top speed. */
private val EdgeBand = 64.dp
private const val EDGE_MAX_SPEED = 18f
private const val DRAGGED_ALPHA = 0.35f
private val GhostShape = RoundedCornerShape(12.dp)

/** The card being dragged, from the start of the gesture to its end. */
internal class DraggedCard(
    val person: OnboardingPerson,
    val fromColumnId: String,
    /** Where the card was grabbed, in the card's own pixels. */
    val grab: Offset,
    val widthPx: Int,
    val session: Int,
    /** Every card the drag carries, in board order: the selection when the grabbed card is in it, else the card. */
    val group: List<OnboardingPerson> = listOf(person),
) {
    val groupIds: Set<String> = group.mapTo(LinkedHashSet()) { it.id }
}

/** The insertion line, in the board container's pixels. [shift] moves it by half a gap: -1 up, +1 down. */
internal data class DropSlot(val left: Float, val right: Float, val y: Float, val shift: Int, val top: Float, val bottom: Float)

/** What a column registers so the drag can find it: its bounds, its list's bounds and scroll state. */
internal class DragColumnSlot {
    var column: LayoutCoordinates? = null
    var list: LayoutCoordinates? = null
    var listState: LazyListState? = null
}

private class Hit(val target: DropTarget, val bounds: ColumnBounds, val list: Rect)

/**
 * Drag and drop on the board. Every position it holds is in the board container's own pixels.
 *
 * Only [dragged] changes at the start and end of a drag, so only the overlay recomposes then. The
 * pointer, the target column and the insertion line change on every move; they are read in draw and
 * layer blocks only, never during composition.
 */
@Stable
internal class OnboardingDragState {
    /** Set by the screen on every composition. */
    var enabled = false
    var singleColumn = false
    var fullColumns: List<BoardColumn> = emptyList()
    var shownColumns: List<BoardColumn> = emptyList()
    /** What a drag starting on a card carries; the card alone by default. */
    var groupOf: (OnboardingPerson) -> List<OnboardingPerson> = { listOf(it) }
    /** [people] in board order, to land one after the other between [before] and [after]. */
    var onDrop: (people: List<OnboardingPerson>, columnId: String, before: OnboardingPerson?, after: OnboardingPerson?) -> Unit =
        { _, _, _, _ -> }

    var container: LayoutCoordinates? = null
    var boardScroll: ScrollableState? = null
    private val columns = HashMap<String, DragColumnSlot>()

    var dragged by mutableStateOf<DraggedCard?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var target by mutableStateOf<DropTarget?>(null)
        private set
    var slot by mutableStateOf<DropSlot?>(null)
        private set
    private var session = 0

    fun register(columnId: String, slot: DragColumnSlot) {
        columns[columnId] = slot
    }

    fun unregister(columnId: String, slot: DragColumnSlot) {
        if (columns[columnId] === slot) columns.remove(columnId)
    }

    fun isTarget(columnId: String): Boolean = target?.columnId == columnId

    fun isDragging(personId: String): Boolean = dragged?.groupIds?.contains(personId) == true

    fun isActive(session: Int): Boolean = dragged?.session == session

    /** Starts a drag; null when it cannot start (read-only, another drag running, card gone). */
    fun start(person: OnboardingPerson, columnId: String, grab: Offset, at: Offset, card: LayoutCoordinates): Int? {
        if (!enabled || dragged != null) return null
        val box = container?.takeIf { it.isAttached } ?: return null
        if (!card.isAttached) return null
        val inColumn = fullColumns.firstOrNull { it.column.id == columnId }?.cards?.any { it.id == person.id } == true
        if (!inColumn) return null
        session++
        pointer = box.localPositionOf(card, at)
        val group = groupOf(person).takeIf { carried -> carried.any { it.id == person.id } } ?: listOf(person)
        dragged = DraggedCard(person, columnId, grab, card.size.width, session, group)
        refresh()
        return session
    }

    fun moveTo(session: Int, card: LayoutCoordinates?, at: Offset) {
        if (!isActive(session)) return
        val box = container?.takeIf { it.isAttached } ?: return
        if (card == null || !card.isAttached) return
        pointer = box.localPositionOf(card, at)
    }

    /** Ends the drag without writing anything. */
    fun cancel(session: Int) {
        if (isActive(session)) finish()
    }

    /**
     * Ends the drag and moves the cards, unless it is outside every column or leaves them where they
     * were. Cards of the group gone from the board meanwhile are left out.
     */
    fun drop(session: Int) {
        val card = dragged?.takeIf { it.session == session } ?: return
        val hit = hit()
        finish()
        if (hit == null || !enabled) return
        val id = card.person.id
        val from = fullColumns.firstOrNull { column -> column.cards.any { it.id == id } } ?: return
        if (from.column.id != card.fromColumnId) return
        val full = fullColumns.firstOrNull { it.column.id == hit.target.columnId }?.cards ?: return
        val current = fullColumns.flatMap { it.cards }.associateBy { it.id }
        val people = card.group.mapNotNull { current[it.id] }
        val ids = card.groupIds
        val slot = fullListTarget(hit.target, hit.bounds.cardIds, full, ids)
        if (dropKeepsPlace(slot, full, people.map { it.id })) return
        val (before, after) = dropNeighbours(slot, full, ids)
        onDrop(people, hit.target.columnId, before, after)
    }

    /** Called after each new snapshot: a card deleted or moved elsewhere meanwhile ends the drag. */
    fun onData() {
        val card = dragged ?: return
        val stillThere = fullColumns.firstOrNull { it.column.id == card.fromColumnId }?.cards?.any { it.id == card.person.id } == true
        if (!stillThere || !enabled) finish()
    }

    /** One frame of a drag: scroll near the edges, then follow what moved under the pointer. */
    fun onFrame(edgePx: Float) {
        if (dragged == null) return
        val box = container?.takeIf { it.isAttached } ?: return
        val p = pointer
        val width = box.size.width.toFloat()
        val inside = p.y >= 0f && p.y <= box.size.height
        val scroll = boardScroll
        if (!singleColumn && inside && scroll != null) {
            val dx = edgeScroll(p.x, width, edgePx, EDGE_MAX_SPEED)
            if (dx != 0f) scroll.dispatchRawDelta(dx)
        }
        val hit = hit()
        if (hit != null) {
            val list = columns[hit.target.columnId]?.listState
            val height = hit.list.height
            if (list != null && height > 0f) {
                val dy = edgeScroll(p.y - hit.list.top, height, min(edgePx, height / 3f), EDGE_MAX_SPEED)
                if (dy != 0f) list.dispatchRawDelta(dy)
            }
        }
        apply(hit)
    }

    private fun refresh() = apply(hit())

    private fun apply(hit: Hit?) {
        target = hit?.target
        slot = hit?.let { slotOf(it) }
    }

    private fun finish() {
        dragged = null
        target = null
        slot = null
    }

    /** The column and slot under the pointer, from the cards on screen right now. */
    private fun hit(): Hit? {
        val card = dragged ?: return null
        val box = container?.takeIf { it.isAttached } ?: return null
        val p = pointer
        if (p.x < 0f || p.y < 0f || p.x > box.size.width || p.y > box.size.height) return null
        val candidates = ArrayList<Pair<ColumnBounds, Rect>>()
        for (boardColumn in shownColumns) {
            val id = boardColumn.column.id
            if (singleColumn && id != card.fromColumnId) continue
            val registered = columns[id] ?: continue
            val columnCoords = registered.column?.takeIf { it.isAttached } ?: continue
            val listCoords = registered.list?.takeIf { it.isAttached } ?: continue
            val info = registered.listState?.layoutInfo ?: continue
            val visible = box.localBoundingBoxOf(columnCoords, clipBounds = true)
            if (visible.width <= 0f || visible.height <= 0f) continue
            val bounds = box.localBoundingBoxOf(columnCoords, clipBounds = false)
            val list = box.localBoundingBoxOf(listCoords, clipBounds = false)
            val tops = ArrayList<Float>()
            val bottoms = ArrayList<Float>()
            val ids = ArrayList<String>()
            for (item in info.visibleItemsInfo) {
                val key = item.key as? String ?: continue
                val top = list.top + item.offset - info.viewportStartOffset
                val bottom = top + item.size
                if (bottom <= list.top || top >= list.bottom) continue
                tops += top
                bottoms += bottom
                ids += key
            }
            candidates += ColumnBounds(id, bounds.left, bounds.right, tops, bottoms, ids) to list
        }
        val only = candidates.singleOrNull()?.first
        val x = if (singleColumn && only != null) p.x.coerceIn(only.left, only.right) else p.x
        val target = dropTarget(x, p.y, candidates.map { it.first }, card.groupIds) ?: return null
        val (bounds, list) = candidates.first { it.first.columnId == target.columnId }
        return Hit(target, bounds, list)
    }

    private fun slotOf(hit: Hit): DropSlot {
        val bounds = hit.bounds
        val draggedIds = dragged?.groupIds.orEmpty()
        val shown = bounds.cardIds.indices.filter { bounds.cardIds[it] !in draggedIds }
        val index = hit.target.index
        val (y, shift) = when {
            shown.isEmpty() -> hit.list.top to 1
            index <= 0 -> bounds.cardTops[shown.first()] to -1
            index >= shown.size -> bounds.cardBottoms[shown.last()] to 1
            else -> (bounds.cardBottoms[shown[index - 1]] + bounds.cardTops[shown[index]]) / 2f to 0
        }
        return DropSlot(bounds.left, bounds.right, y, shift, hit.list.top, hit.list.bottom)
    }
}

/** Holds a card's latest coordinates for its gesture. */
private class CardCoordinates {
    var value: LayoutCoordinates? = null
}

/** A card in place while it is dragged, alone or with the selection: drawn at 35 %. Read in the layer block, so no recomposition. */
internal fun Modifier.onboardingDragFade(state: OnboardingDragState?, personId: String): Modifier =
    if (state == null) this else graphicsLayer { alpha = if (state.isDragging(personId)) DRAGGED_ALPHA else 1f }

/**
 * Makes a card draggable. Applied inside the card's click handler and around its chips and menu
 * button, so a press those children took (consumed) never starts a drag.
 *
 * The pointer type of the first down decides: a mouse drags once it moves past the touch slop, so a
 * plain click still opens the card; a finger or a stylus drags after a long press, so a short tap
 * still opens the card and a swipe still scrolls the board or the column.
 */
@Composable
internal fun rememberOnboardingDragSource(
    state: OnboardingDragState?,
    person: OnboardingPerson,
    columnId: String,
    enabled: Boolean,
): Modifier {
    if (state == null || !enabled) return Modifier
    val pinnable = LocalPinnableContainer.current
    val coordinates = remember { CardCoordinates() }
    val current by rememberUpdatedState(person)
    return Modifier
        .onGloballyPositioned { coordinates.value = it }
        .pointerInput(state, person.id, columnId) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                // A chip or the menu button under the pointer took the press: leave it to them.
                if (down.isConsumed) return@awaitEachGesture
                val mouse = down.type == PointerType.Mouse
                if (mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                val started: PointerInputChange = (
                    if (mouse) {
                        awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    } else {
                        awaitLongPressOrCancellation(down.id)
                    }
                    ) ?: return@awaitEachGesture
                val card = coordinates.value ?: return@awaitEachGesture
                val session = state.start(current, columnId, down.position, started.position, card)
                    ?: return@awaitEachGesture
                started.consume()
                // Keeps the card composed if its column scrolls it out of view during the drag.
                val pinned = pinnable?.pin()
                var released = false
                try {
                    val pointerId = started.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        // Read before consuming: a platform cancel arrives as an up already consumed.
                        val step = dragStep(change.previousPressed, change.pressed, change.isConsumed)
                        // Consumed in every case, so the card's click does not fire after a drag.
                        change.consume()
                        if (step == DragStep.DROP) released = true
                        if (step != DragStep.MOVE) break
                        state.moveTo(session, coordinates.value, change.position)
                    }
                } finally {
                    pinned?.release()
                    if (released) state.drop(session) else state.cancel(session)
                }
            }
        }
}

/**
 * Drawn above the board while a card is dragged: the insertion line and a lifted copy of the card
 * that follows the pointer. Also runs the auto-scroll, once per frame.
 */
@Composable
internal fun BoxScope.OnboardingDragOverlay(state: OnboardingDragState, content: OnboardingBoardContent) {
    val card = state.dragged ?: return
    val density = LocalDensity.current
    val edgePx = with(density) { EdgeBand.toPx() }
    LaunchedEffect(card.session) {
        while (isActive) {
            withFrameNanos { }
            state.onFrame(edgePx)
        }
    }
    val line = MaterialTheme.colorScheme.primary
    Spacer(
        Modifier.matchParentSize().drawBehind {
            val slot = state.slot ?: return@drawBehind
            val stroke = 2.dp.toPx()
            val inset = 8.dp.toPx()
            val y = (slot.y + slot.shift * 4.dp.toPx()).coerceIn(slot.top + stroke, slot.bottom - stroke)
            drawLine(
                color = line,
                start = Offset(slot.left + inset, y),
                end = Offset(slot.right - inset, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        },
    )
    val targets = content.columns.map { it.column }.filter { it.id != card.fromColumnId }
    val count = card.group.size
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    Box(
        Modifier
            .align(Alignment.TopStart)
            .width(with(density) { card.widthPx.toDp() })
            .graphicsLayer {
                translationX = state.pointer.x - card.grab.x
                translationY = state.pointer.y - card.grab.y
                rotationZ = 2f
                clip = false
            },
    ) {
        // Several cards: two sheets peek out under the grabbed one, then a count in the corner.
        if (count > 1) {
            listOf(10.dp, 5.dp).forEach { by ->
                Box(
                    Modifier
                        .matchParentSize()
                        .offset(x = by, y = by)
                        .graphicsLayer {
                            shadowElevation = 2.dp.toPx()
                            shape = GhostShape
                            clip = true
                        }
                        .background(if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest)
                        .border(1.dp, scheme.outlineVariant.copy(alpha = 0.6f), GhostShape),
                )
            }
        }
        Box(
            Modifier.graphicsLayer {
                shadowElevation = 8.dp.toPx()
                shape = GhostShape
                clip = false
            },
        ) {
            OnboardingCard(
                person = card.person,
                name = content.nameOf(card.person),
                account = content.accountOf(card.person),
                checks = content.checks,
                enabled = false,
                onOpen = {},
                onToggleCheck = { _, _ -> },
                moveTargets = targets,
                onMoveTo = {},
                selecting = content.selection.active,
                selected = card.person.id in content.selection.ids,
            )
        }
        if (count > 1) {
            Text(
                count.toString(),
                style = centeredLabelStyle(12.sp, 16.sp),
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 8.dp, y = (-8).dp)
                    .graphicsLayer { shadowElevation = 4.dp.toPx(); shape = CircleShape; clip = true }
                    .background(scheme.primary)
                    .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            )
        }
    }
}
