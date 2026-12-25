package com.eventmanager.app.ui.components.richdoc

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.text.TextRange
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoCell
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.portal.info.InfoRun
import com.mohamedrejeb.richeditor.model.RichTextState

/** One piece of the page: a run of paragraphs in one editor, or a table of editors. */
sealed interface DocSegment {
    class Text(val state: RichTextState) : DocSegment

    class Table(
        val rows: SnapshotStateList<SnapshotStateList<RichTextState>>,
        val header: MutableState<Boolean>,
        val widths: SnapshotStateList<Float>,
    ) : DocSegment {
        val columns: Int get() = rows.firstOrNull()?.size ?: 0
    }
}

data class CellRef(val segment: Int, val row: Int, val col: Int)

/**
 * The document being edited. Text and tables alternate: there is always a text segment before and
 * after every table, so the caret can always reach the space around one.
 */
class RichDocEditorModel(initial: InfoDoc) {
    val segments: SnapshotStateList<DocSegment> = mutableStateListOf()

    /** The editor that has the focus: the toolbar acts on it. */
    var active: RichTextState? by mutableStateOf(null)

    /** Set while the focus is in a table cell. */
    var activeCell: CellRef? by mutableStateOf(null)

    /** An editor that should take the focus (after a paste, a new table, Tab). */
    var focusRequest: RichTextState? by mutableStateOf(null)

    private val history = RichHistory<InfoDoc>()
    private var lastSnapshot = InfoDoc()
    private var recordedKey = ""

    val canUndo: Boolean get() = history.canUndo
    val canRedo: Boolean get() = history.canRedo

    init {
        load(initial)
        lastSnapshot = rawDoc()
        recordedKey = changeKey()
        history.record(lastSnapshot)
    }

    // ---- reading -----------------------------------------------------------------------------

    /** The document as it will be saved. */
    fun toDoc(): InfoDoc = rawDoc().cleaned()

    /** Changes whenever any text, style or table changes; cheap enough to watch while typing. */
    fun changeKey(): String = buildString {
        for (segment in segments) {
            when (segment) {
                is DocSegment.Text -> {
                    segment.state.annotatedString
                    append(segment.state.toHtml()).append('\u0001')
                }
                is DocSegment.Table -> {
                    append(segment.header.value).append(segment.widths.joinToString()).append('\u0002')
                    segment.rows.forEach { row ->
                        row.forEach { cell ->
                            cell.annotatedString
                            append(cell.toHtml()).append('\u0003')
                        }
                    }
                }
            }
        }
    }

    private fun paragraphs(state: RichTextState) = InfoDocHtml.fromEditorHtml(state.toHtml())

    private fun rawDoc() = InfoDoc(
        blocks = segments.flatMap { segment ->
            when (segment) {
                is DocSegment.Text -> paragraphs(segment.state)
                is DocSegment.Table -> listOf(
                    InfoBlock(
                        t = InfoBlock.TABLE,
                        header = segment.header.value,
                        widths = segment.widths.toList(),
                        rows = segment.rows.map { row -> row.map { InfoCell(paragraphs(it)) } },
                    ),
                )
            }
        },
    )

    /** Where [state] sits, when it is a table cell. */
    fun cellOf(state: RichTextState): CellRef? {
        segments.forEachIndexed { s, segment ->
            if (segment is DocSegment.Table) {
                segment.rows.forEachIndexed { r, row ->
                    val c = row.indexOfFirst { it === state }
                    if (c >= 0) return CellRef(s, r, c)
                }
            }
        }
        return null
    }

    /** The selected part of the focused editor, for the app's own copy. */
    fun copySelection(): List<InfoBlock>? = active?.let { RichSplice.selectionBlocks(it) }

    // ---- loading -----------------------------------------------------------------------------

    private fun newState(paragraphs: List<InfoBlock>) =
        RichTextState().apply { setHtml(InfoDocHtml.toEditorHtml(paragraphs)) }

    /** Text before and after every table, and between two tables. */
    private fun shape(blocks: List<InfoBlock>): List<Any> {
        val out = ArrayList<Any>()
        var text = ArrayList<InfoBlock>()
        for (block in blocks) {
            if (block.isTable) {
                if (block.rows.isEmpty() || block.rows.all { it.isEmpty() }) continue
                out.add(text)
                out.add(block)
                text = ArrayList()
            } else {
                text += block
            }
        }
        out.add(text)
        return out
    }

    private fun tableSegment(block: InfoBlock): DocSegment.Table {
        val columns = block.rows.maxOf { it.size }.coerceAtLeast(1)
        val widths = block.widths.takeIf { it.size == columns && it.all { w -> w > 0f } }?.let { w -> w.map { it / w.sum() } }
            ?: List(columns) { 1f / columns }
        return DocSegment.Table(
            rows = mutableStateListOf<SnapshotStateList<RichTextState>>().apply {
                block.rows.forEach { row ->
                    add(mutableStateListOf<RichTextState>().apply {
                        for (c in 0 until columns) add(newState(row.getOrNull(c)?.paras.orEmpty()))
                    })
                }
            },
            header = mutableStateOf(block.header),
            widths = mutableStateListOf<Float>().apply { addAll(widths) },
        )
    }

    private fun setKeepingCaret(state: RichTextState, paragraphs: List<InfoBlock>) {
        val html = InfoDocHtml.toEditorHtml(paragraphs)
        if (InfoDocHtml.fromEditorHtml(state.toHtml()) == paragraphs) return
        val selection = state.selection
        state.setHtml(html)
        val length = state.annotatedString.text.length
        state.selection = TextRange(selection.start.coerceIn(0, length), selection.end.coerceIn(0, length))
    }

    /**
     * Shows [doc]. When it has the same segments and table sizes as what is on screen, the editors
     * are kept and only their text changes, so the focus stays where it was.
     */
    fun load(doc: InfoDoc) {
        val parts = shape(doc.blocks)
        val sameShape = parts.size == segments.size && parts.indices.all { i ->
            val part = parts[i]
            val segment = segments[i]
            when (part) {
                is InfoBlock -> segment is DocSegment.Table && segment.rows.size == part.rows.size &&
                    part.rows.all { it.size == segment.columns }
                else -> segment is DocSegment.Text
            }
        }
        if (sameShape) {
            parts.forEachIndexed { i, part ->
                when (val segment = segments[i]) {
                    is DocSegment.Text -> @Suppress("UNCHECKED_CAST") setKeepingCaret(segment.state, part as List<InfoBlock>)
                    is DocSegment.Table -> {
                        part as InfoBlock
                        segment.header.value = part.header
                        val fresh = tableSegment(part)
                        if (segment.widths.toList() != fresh.widths.toList()) {
                            segment.widths.clear()
                            segment.widths.addAll(fresh.widths)
                        }
                        segment.rows.forEachIndexed { r, row ->
                            row.forEachIndexed { c, cell -> setKeepingCaret(cell, part.rows[r][c].paras) }
                        }
                    }
                }
            }
            return
        }
        @Suppress("UNCHECKED_CAST")
        val built = parts.map { if (it is InfoBlock) tableSegment(it) else DocSegment.Text(newState(it as List<InfoBlock>)) }
        segments.clear()
        segments.addAll(built)
        active = null
        activeCell = null
    }

    // ---- history -----------------------------------------------------------------------------

    /** Records the current document as one undo step, when it changed since the last one. */
    fun checkpoint() {
        val key = changeKey()
        if (key == recordedKey) return
        lastSnapshot = rawDoc()
        recordedKey = key
        history.record(lastSnapshot)
    }

    fun undo() {
        checkpoint()
        history.undo(lastSnapshot)?.let(::restore)
    }

    fun redo() {
        checkpoint()
        history.redo(lastSnapshot)?.let(::restore)
    }

    private fun restore(snapshot: InfoDoc) {
        load(snapshot)
        lastSnapshot = snapshot
        recordedKey = changeKey()
        val focused = active?.takeIf { state -> segments.any { it is DocSegment.Text && it.state === state } || cellOf(state) != null }
        val target = focused ?: (segments.firstOrNull() as? DocSegment.Text)?.state
        active = target
        activeCell = target?.let(::cellOf)
        focusRequest = target
    }

    // ---- editing -----------------------------------------------------------------------------

    private fun focus(state: RichTextState) {
        active = state
        activeCell = cellOf(state)
        focusRequest = state
    }

    /** Puts [blocks] at the caret of [target], replacing its selection, as one undo step. */
    fun paste(target: RichTextState, blocks: List<InfoBlock>) {
        if (blocks.isEmpty()) return
        checkpoint()
        val inCell = cellOf(target) != null
        val index = segments.indexOfFirst { it is DocSegment.Text && it.state === target }
        if (inCell || index < 0 || blocks.none { it.isTable }) {
            val (before, after) = RichSplice.split(target)
            RichSplice.write(target, before, if (inCell) flatten(blocks) else blocks.filter { !it.isTable }, after)
            focus(target)
        } else {
            placeWithTables(index, blocks, caretInFirstCell = false)
        }
        checkpoint()
    }

    /** A new empty table at the caret of the focused text, the caret in its first cell. */
    fun insertTable(rows: Int, cols: Int) {
        val target = active ?: return
        val index = segments.indexOfFirst { it is DocSegment.Text && it.state === target }
        if (index < 0) return
        checkpoint()
        val table = InfoBlock(
            t = InfoBlock.TABLE,
            widths = List(cols) { 1f / cols },
            rows = List(rows.coerceAtLeast(1)) { List(cols.coerceAtLeast(1)) { InfoCell() } },
        )
        placeWithTables(index, listOf(table), caretInFirstCell = true)
        checkpoint()
    }

    /** Cuts the text segment at [index] at its caret and puts [blocks] (with tables) there. */
    private fun placeWithTables(index: Int, blocks: List<InfoBlock>, caretInFirstCell: Boolean) {
        val target = (segments[index] as DocSegment.Text).state
        val (before, after) = RichSplice.split(target)
        val texts = ArrayList<List<InfoBlock>>()
        val tables = ArrayList<InfoBlock>()
        var current = ArrayList<InfoBlock>()
        for (block in blocks) {
            if (block.isTable) {
                texts += current
                tables += block
                current = ArrayList()
            } else {
                current += block
            }
        }
        texts += current

        val head = before.lastOrNull() ?: InfoBlock()
        val first = texts.first()
        val firstText = when {
            first.isNotEmpty() -> before.dropLast(1) + RichSplice.merged(RichSplice.propsFor(head, first.first()), head.runs + first.first().runs) + first.drop(1)
            head.isBlank -> before.dropLast(1)
            else -> before
        }
        val tail = after.firstOrNull() ?: InfoBlock()
        val last = texts.last()
        val mark = RichSplice.markRun
        val lastText = when {
            last.isNotEmpty() -> last.dropLast(1) + RichSplice.merged(RichSplice.propsFor(tail, last.last()), last.last().runs + mark + tail.runs) + after.drop(1)
            tail.isBlank && after.size > 1 -> listOf(RichSplice.merged(after[1], listOf(mark) + after[1].runs)) + after.drop(2)
            else -> listOf(RichSplice.merged(tail, listOf(mark) + tail.runs)) + after.drop(1)
        }

        target.setHtml(InfoDocHtml.toEditorHtml(firstText))
        val added = ArrayList<DocSegment>()
        tables.forEachIndexed { i, table ->
            added += tableSegment(table)
            if (i < tables.lastIndex) added += DocSegment.Text(newState(texts[i + 1]))
        }
        val end = RichTextState()
        RichSplice.writeMarked(end, lastText)
        added += DocSegment.Text(end)
        segments.addAll(index + 1, added)

        if (caretInFirstCell) {
            focus((added.first() as DocSegment.Table).rows[0][0])
        } else {
            focus(end)
        }
    }

    /** Tables pasted in a cell: one line per row, cells separated by " · " (spaces collapse in the editor). */
    private fun flatten(blocks: List<InfoBlock>): List<InfoBlock> = blocks.flatMap { block ->
        if (!block.isTable) return@flatMap listOf(block)
        block.rows.mapNotNull { row ->
            val runs = ArrayList<InfoRun>()
            row.forEach { cell ->
                val cellRuns = cell.paras.filter { !it.isBlank }.flatMapIndexed { i, p -> (if (i > 0) listOf(InfoRun(" ")) else emptyList()) + p.runs }
                if (cellRuns.isEmpty()) return@forEach
                if (runs.isNotEmpty()) runs += InfoRun(" · ")
                runs += cellRuns
            }
            if (runs.isEmpty()) null else InfoBlock(runs = runs)
        }
    }

    private fun activeTable(): Pair<CellRef, DocSegment.Table>? {
        val ref = activeCell ?: return null
        val table = segments.getOrNull(ref.segment) as? DocSegment.Table ?: return null
        return ref to table
    }

    private fun emptyCells(count: Int) = mutableStateListOf<RichTextState>().apply { repeat(count) { add(RichTextState()) } }

    private fun moveTo(ref: CellRef, table: DocSegment.Table) {
        val row = ref.row.coerceIn(0, table.rows.lastIndex)
        val col = ref.col.coerceIn(0, table.columns - 1)
        activeCell = CellRef(ref.segment, row, col)
        active = table.rows[row][col]
        focusRequest = active
    }

    fun addRow(below: Boolean) {
        val (ref, table) = activeTable() ?: return
        checkpoint()
        table.rows.add(if (below) ref.row + 1 else ref.row, emptyCells(table.columns))
        moveTo(if (below) ref else ref.copy(row = ref.row + 1), table)
        checkpoint()
    }

    fun addColumn(right: Boolean) {
        val (ref, table) = activeTable() ?: return
        checkpoint()
        val at = if (right) ref.col + 1 else ref.col
        val n = table.columns
        val width = 1f / (n + 1)
        val scaled = table.widths.map { it * (1f - width) }
        table.widths.clear()
        table.widths.addAll(scaled)
        table.widths.add(at, width)
        table.rows.forEach { it.add(at, RichTextState()) }
        moveTo(if (right) ref else ref.copy(col = ref.col + 1), table)
        checkpoint()
    }

    fun removeRow() {
        val (ref, table) = activeTable() ?: return
        if (table.rows.size <= 1) return removeTable()
        checkpoint()
        table.rows.removeAt(ref.row)
        moveTo(ref, table)
        checkpoint()
    }

    fun removeColumn() {
        val (ref, table) = activeTable() ?: return
        if (table.columns <= 1) return removeTable()
        checkpoint()
        table.rows.forEach { it.removeAt(ref.col) }
        table.widths.removeAt(ref.col)
        val sum = table.widths.sum()
        val normal = table.widths.map { it / sum }
        table.widths.clear()
        table.widths.addAll(normal)
        moveTo(ref, table)
        checkpoint()
    }

    fun toggleHeader() {
        val (_, table) = activeTable() ?: return
        checkpoint()
        table.header.value = !table.header.value
        checkpoint()
    }

    /** Removes the table with the focus; the text around it is joined, the caret between. */
    fun removeTable() {
        val ref = activeCell ?: return
        val previous = segments.getOrNull(ref.segment - 1) as? DocSegment.Text ?: return
        val next = segments.getOrNull(ref.segment + 1) as? DocSegment.Text ?: return
        checkpoint()
        val before = paragraphs(previous.state)
        val after = paragraphs(next.state)
        val mark = RichSplice.markRun
        val joined = when {
            before.isNotEmpty() -> before.dropLast(1) + RichSplice.merged(before.last(), before.last().runs + mark) + after
            after.isNotEmpty() -> listOf(RichSplice.merged(after.first(), listOf(mark) + after.first().runs)) + after.drop(1)
            else -> listOf(InfoBlock(runs = listOf(mark)))
        }
        RichSplice.writeMarked(previous.state, joined)
        segments.removeAt(ref.segment + 1)
        segments.removeAt(ref.segment)
        focus(previous.state)
        checkpoint()
    }

    /** Tab and Shift+Tab in a table. Tab in the last cell adds a row. */
    fun nextCell(backwards: Boolean): RichTextState? {
        val (ref, table) = activeTable() ?: return null
        var row = ref.row
        var col = ref.col + if (backwards) -1 else 1
        if (col >= table.columns) {
            col = 0
            row++
        } else if (col < 0) {
            col = table.columns - 1
            row--
        }
        if (row < 0) return null
        if (row >= table.rows.size) {
            checkpoint()
            table.rows.add(emptyCells(table.columns))
            checkpoint()
        }
        moveTo(CellRef(ref.segment, row, col), table)
        return active
    }
}
